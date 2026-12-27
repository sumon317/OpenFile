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
    val year: String? = null,
    val title: String? = null
) {
    val hasAnyUpdate: Boolean
        get() = listOf(artist, album, genre, year, title).any { !it.isNullOrBlank() }
}

data class AudioTagReadResult(
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val year: String? = null,
    val title: String? = null,
    val coverArtBytes: ByteArray? = null,
    val coverArtMimeType: String? = null
)

data class SingleAudioTagEdit(
    val title: String,
    val artist: String,
    val album: String,
    val newCoverArtBytes: ByteArray? = null,
    val newCoverArtMimeType: String = "image/png",
    val removeCoverArt: Boolean = false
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
        "TIT2" to { p: AudioTagPatch -> p.title?.trim()?.takeIf { it.isNotEmpty() } },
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
        var coverMime: String? = null
        var coverBytes: ByteArray? = null
        for ((id, payload) in parsed.frames) {
            if (id in setOf("TPE1", "TALB", "TCON", "TYER", "TIT2")) {
                decodeTextFrame(payload)?.let { values[id] = it }
            } else if (id == "APIC" && coverBytes == null) {
                decodeApicFrame(payload)?.let { (mime, data) ->
                    coverMime = mime
                    coverBytes = data
                }
            }
        }
        return AudioTagReadResult(
            artist = values["TPE1"],
            album = values["TALB"],
            genre = values["TCON"],
            year = values["TYER"],
            title = values["TIT2"],
            coverArtBytes = coverBytes,
            coverArtMimeType = coverMime
        )
    }

    /**
     * Edits title, artist, album, and embedded cover art on a single `.mp3` file atomically (#59).
     * Surfaces a descriptive failure without modifying the file for unsupported or read-only formats.
     */
    fun applySingleTagEdit(file: File, edit: SingleAudioTagEdit): Result<Unit> {
        if (!file.exists() || !file.isFile) {
            return Result.failure(IllegalArgumentException("Audio file could not be found on disk."))
        }
        if (!file.extension.equals("mp3", ignoreCase = true)) {
            val fmt = file.extension.uppercase().ifBlank { "This format" }
            return Result.failure(
                UnsupportedOperationException(
                    "$fmt tag writing is not supported by the built-in editor. Only MP3 (ID3v2) files can be edited safely without re-encoding."
                )
            )
        }
        if (!file.canWrite()) {
            return Result.failure(
                SecurityException("This file is read-only or lacks write permission.")
            )
        }
        return runCatching {
            val existing = parseId3v2(file)
            val audioOffset = existing?.audioDataOffset ?: 0L
            val keptFrames = existing?.frames?.toMutableList() ?: mutableListOf()

            fun setOrRemoveText(frameId: String, raw: String) {
                keptFrames.removeAll { it.first == frameId }
                val clean = raw.trim()
                if (clean.isNotEmpty()) {
                    keptFrames.add(frameId to encodeUtf16TextFrame(clean))
                }
            }

            setOrRemoveText("TIT2", edit.title)
            setOrRemoveText("TPE1", edit.artist)
            setOrRemoveText("TALB", edit.album)

            when {
                edit.removeCoverArt -> {
                    keptFrames.removeAll { it.first == "APIC" }
                }
                edit.newCoverArtBytes != null && edit.newCoverArtBytes.isNotEmpty() -> {
                    keptFrames.removeAll { it.first == "APIC" }
                    keptFrames.add(
                        "APIC" to encodeApicFrame(edit.newCoverArtBytes, edit.newCoverArtMimeType)
                    )
                }
            }

            val tagBytes = buildId3v23HeaderAndFrames(keptFrames)
            writeAtomicWithAudioTail(file, tagBytes, audioOffset)
        }
    }

    /**
     * Exports embedded artwork bytes to `destDir` using `.png` by default for lossless images (#59).
     */
    fun exportCoverArt(
        imageBytes: ByteArray,
        mimeType: String?,
        destDir: File,
        baseName: String
    ): Result<File> = runCatching {
        if (imageBytes.isEmpty()) error("No cover artwork available to export.")
        if (!destDir.exists() && !destDir.mkdirs()) {
            error("Could not create export folder: ${destDir.absolutePath}")
        }
        val ext = when (mimeType?.lowercase()) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/webp" -> "webp"
            else -> "png"
        }
        val safeBase = baseName
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .trim()
            .ifBlank { "cover_art" }
        var target = File(destDir, "${safeBase}_cover.$ext")
        var counter = 1
        while (target.exists()) {
            target = File(destDir, "${safeBase}_cover_$counter.$ext")
            counter++
        }
        target.writeBytes(imageBytes)
        target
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
        writeAtomicWithAudioTail(file, tagBytes, audioOffset)
    }

    private fun writeAtomicWithAudioTail(file: File, tagBytes: ByteArray, audioOffset: Long) {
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

    private fun encodeApicFrame(imageBytes: ByteArray, mimeType: String): ByteArray {
        val cleanMime = mimeType.trim().lowercase().ifBlank { "image/png" }
        val mimeBytes = cleanMime.toByteArray(StandardCharsets.ISO_8859_1)
        val out = ByteArrayOutputStream(1 + mimeBytes.size + 1 + 1 + 1 + imageBytes.size)
        out.write(0) // ISO-8859-1 description encoding
        out.write(mimeBytes)
        out.write(0) // MIME terminator
        out.write(3) // Picture type: Front Cover
        out.write(0) // Empty description terminator
        out.write(imageBytes)
        return out.toByteArray()
    }

    private fun decodeApicFrame(payload: ByteArray): Pair<String, ByteArray>? {
        if (payload.size < 4) return null
        val encoding = payload[0].toInt() and 0xFF
        var idx = 1
        val mimeEnd = payload.indexOfNull(idx) ?: return null
        val mime = String(payload, idx, mimeEnd - idx, StandardCharsets.ISO_8859_1)
            .trim()
            .ifBlank { "image/jpeg" }
        idx = mimeEnd + 1
        if (idx >= payload.size) return null
        // Skip picture type byte
        idx += 1
        if (idx >= payload.size) return null
        // Skip null-terminated description according to encoding
        idx = if (encoding == 1 || encoding == 2) {
            var p = idx
            var found = -1
            while (p + 1 < payload.size) {
                if (payload[p].toInt() == 0 && payload[p + 1].toInt() == 0) {
                    found = p + 2
                    break
                }
                p += 2
            }
            if (found < 0) return null else found
        } else {
            val descEnd = payload.indexOfNull(idx) ?: return null
            descEnd + 1
        }
        if (idx >= payload.size) return null
        val imageData = payload.copyOfRange(idx, payload.size)
        return if (imageData.isEmpty()) null else mime to imageData
    }

    private fun ByteArray.indexOfNull(start: Int): Int? {
        for (i in start until size) {
            if (this[i].toInt() == 0) return i
        }
        return null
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
