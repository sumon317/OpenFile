package com.example.core.media

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

/**
 * Editable batch tag patch (#38). Blank/null fields leave each file's existing tag value unchanged.
 */
data class AudioTagPatch(
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val year: String? = null
) {
    val hasAnyUpdate: Boolean
        get() = listOf(artist, album, genre, year).any { !it.isNullOrBlank() }
}

data class AudioTagReadResult(
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val year: String? = null,
    val title: String? = null
)

data class BatchTagEditResult(
    val updatedCount: Int,
    val skippedUnsupported: Int,
    val failedFiles: List<String>
)

/**
 * Lightweight pure-Kotlin ID3v2.3 tag reader & atomic writer for `.mp3` files (#38).
 * - Preserves existing unrelated frames (including `TIT2` Title and `APIC` embedded cover art).
 * - Writes to a temporary sibling file and atomically replaces the target so partial writes cannot corrupt audio.
 * - Zero external dependencies.
 */
object AudioTagEditor {

    private val PATCH_FRAME_IDS = mapOf(
        "TPE1" to { p: AudioTagPatch -> p.artist?.trim()?.takeIf { it.isNotEmpty() } },
        "TALB" to { p: AudioTagPatch -> p.album?.trim()?.takeIf { it.isNotEmpty() } },
        "TCON" to { p: AudioTagPatch -> p.genre?.trim()?.takeIf { it.isNotEmpty() } },
        "TYER" to { p: AudioTagPatch -> p.year?.trim()?.takeIf { it.isNotEmpty() } }
    )

    fun isSupportedMp3(file: File): Boolean =
        file.exists() && file.isFile && file.extension.equals("mp3", ignoreCase = true)

    fun readMp3Tags(file: File): AudioTagReadResult {
        if (!isSupportedMp3(file)) return AudioTagReadResult()
        val parsed = parseId3v2(file) ?: return AudioTagReadResult()
        val values = HashMap<String, String>()
        for ((id, payload) in parsed.frames) {
            if (id in setOf("TPE1", "TALB", "TCON", "TYER", "TIT2")) {
                decodeTextFrame(payload)?.let { values[id] = it }
            }
        }
        return AudioTagReadResult(
            artist = values["TPE1"],
            album = values["TALB"],
            genre = values["TCON"],
            year = values["TYER"],
            title = values["TIT2"]
        )
    }

    fun applyBatchPatch(
        files: List<File>,
        patch: AudioTagPatch,
        onProgress: ((done: Int, total: Int, name: String) -> Unit)? = null,
        isCancelled: (() -> Boolean)? = null
    ): BatchTagEditResult {
        if (!patch.hasAnyUpdate) return BatchTagEditResult(0, 0, emptyList())
        var updated = 0
        var skipped = 0
        val failed = mutableListOf<String>()
        val total = files.size

        for ((index, file) in files.withIndex()) {
            if (isCancelled?.invoke() == true) break
            onProgress?.invoke(index + 1, total, file.name)
            if (!file.extension.equals("mp3", ignoreCase = true)) {
                skipped++
                continue
            }
            if (!file.exists() || !file.isFile || !file.canWrite()) {
                failed += file.name
                continue
            }
            val ok = runCatching { writeMp3TagsAtomic(file, patch) }.isSuccess
            if (ok) updated++ else failed += file.name
        }
        return BatchTagEditResult(updatedCount = updated, skippedUnsupported = skipped, failedFiles = failed)
    }

    fun writeMp3TagsAtomic(file: File, patch: AudioTagPatch) {
        val existing = parseId3v2(file)
        val audioOffset = existing?.audioDataOffset ?: 0L
        val keptFrames = existing?.frames?.toMutableList() ?: mutableListOf()

        for ((frameId, extractor) in PATCH_FRAME_IDS) {
            val newValue = extractor(patch) ?: continue
            keptFrames.removeAll { it.first == frameId }
            keptFrames.add(frameId to encodeUtf16TextFrame(newValue))
        }

        val tagBytes = buildId3v23HeaderAndFrames(keptFrames)
        val parent = file.parentFile ?: error("Missing parent directory for ${file.name}")
        val tmpFile = File(parent, ".${file.name}.tagtmp_${System.nanoTime()}")
        try {
            tmpFile.outputStream().use { out ->
                out.write(tagBytes)
                RandomAccessFile(file, "r").use { raf ->
                    raf.seek(audioOffset)
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = raf.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                }
            }
            if (!tmpFile.renameTo(file)) {
                // Fallback copy if rename across filesystem boundary fails
                tmpFile.copyTo(file, overwrite = true)
                tmpFile.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
    }

    private data class ParsedId3v2(
        val audioDataOffset: Long,
        val frames: List<Pair<String, ByteArray>>
    )

    private fun parseId3v2(file: File): ParsedId3v2? {
        if (file.length() < 10L) return null
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(10)
                if (raf.read(header) != 10) return@use null
                if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                    return@use null
                }
                val major = header[3].toInt() and 0xFF
                if (major != 3 && major != 4) return@use null
                val tagSize = readSyncSafeInt(header, 6)
                val audioOffset = 10L + tagSize.toLong()
                if (tagSize <= 0 || audioOffset > file.length()) return@use null

                val body = ByteArray(tagSize)
                raf.readFully(body)

                val frames = mutableListOf<Pair<String, ByteArray>>()
                var pos = 0
                while (pos + 10 <= body.size) {
                    val idByte = body[pos]
                    if (idByte.toInt() == 0) break // padding
                    val frameId = String(body, pos, 4, StandardCharsets.US_ASCII)
                    if (!frameId.all { it in 'A'..'Z' || it in '0'..'9' }) break
                    val frameSize = if (major == 4) readSyncSafeInt(body, pos + 4) else readBigEndianInt(body, pos + 4)
                    if (frameSize <= 0 || pos + 10 + frameSize > body.size) break
                    val payload = body.copyOfRange(pos + 10, pos + 10 + frameSize)
                    frames.add(frameId to payload)
                    pos += 10 + frameSize
                }
                ParsedId3v2(audioDataOffset = audioOffset, frames = frames)
            }
        }.getOrNull()
    }

    private fun buildId3v23HeaderAndFrames(frames: List<Pair<String, ByteArray>>): ByteArray {
        val body = ByteArrayOutputStream()
        for ((frameId, payload) in frames) {
            if (frameId.length != 4) continue
            body.write(frameId.toByteArray(StandardCharsets.US_ASCII))
            writeBigEndianInt(body, payload.size)
            body.write(0) // flag 1
            body.write(0) // flag 2
            body.write(payload)
        }
        val bodyBytes = body.toByteArray()
        val out = ByteArrayOutputStream(10 + bodyBytes.size)
        out.write('I'.code)
        out.write('D'.code)
        out.write('3'.code)
        out.write(3) // ID3v2.3
        out.write(0) // revision
        out.write(0) // flags
        writeSyncSafeInt(out, bodyBytes.size)
        out.write(bodyBytes)
        return out.toByteArray()
    }

    private fun encodeUtf16TextFrame(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(1) // UTF-16 with BOM
        out.write(0xFF)
        out.write(0xFE)
        out.write(text.toByteArray(StandardCharsets.UTF_16LE))
        return out.toByteArray()
    }

    private fun decodeTextFrame(payload: ByteArray): String? {
        if (payload.isEmpty()) return null
        val encoding = payload[0].toInt() and 0xFF
        val data = payload.copyOfRange(1, payload.size)
        val raw = when (encoding) {
            0 -> String(data, StandardCharsets.ISO_8859_1)
            1 -> String(data, StandardCharsets.UTF_16)
            2 -> String(data, StandardCharsets.UTF_16BE)
            3 -> String(data, StandardCharsets.UTF_8)
            else -> String(data, StandardCharsets.UTF_8)
        }
        return raw.trimEnd('\u0000').trim().takeIf { it.isNotEmpty() }
    }

    private fun readSyncSafeInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)

    private fun writeSyncSafeInt(out: ByteArrayOutputStream, value: Int) {
        out.write((value shr 21) and 0x7F)
        out.write((value shr 14) and 0x7F)
        out.write((value shr 7) and 0x7F)
        out.write(value and 0x7F)
    }

    private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)

    private fun writeBigEndianInt(out: ByteArrayOutputStream, value: Int) {
        out.write((value shr 24) and 0xFF)
        out.write((value shr 16) and 0xFF)
        out.write((value shr 8) and 0xFF)
        out.write(value and 0xFF)
    }
}
