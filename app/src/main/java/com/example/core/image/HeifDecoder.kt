package com.example.core.image

import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import coil.ImageLoader
import coil.decode.DecodeResult
import coil.decode.Decoder
import coil.fetch.SourceResult
import coil.request.Options
import coil.size.Dimension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Coil decoder for HEIF/HEIC (and AVIF) images backed by the platform [ImageDecoder].
 *
 * `BitmapFactory` cannot decode these formats at all, and [ImageDecoder] additionally
 * supports target-size downsampling - so a thumbnail decodes a tiny bitmap instead of
 * a full multi-megapixel one, which is the main source of the slowness.
 *
 * Returns null for anything that is not a HEIF-family image so Coil falls through to
 * its default decoders.
 */
class HeifDecoder(
    private val source: SourceResult,
    private val options: Options
) : Decoder {

    override suspend fun decode(): DecodeResult? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return@withContext null
        if (!looksLikeHeif()) return@withContext null

        val file = source.source.fileOrNull()?.toFile()
        val decoderSource = if (file != null && file.exists() && file.canRead()) {
            ImageDecoder.createSource(file)
        } else {
            val bytes = readBoundedBytes(source.source.source(), MAX_HEIF_BYTES) ?: return@withContext null
            ImageDecoder.createSource(ByteBuffer.wrap(bytes))
        }

        val requested = options.size
        val targetW = (requested.width as? Dimension.Pixels)?.px ?: MAX_PREVIEW_EDGE
        val targetH = (requested.height as? Dimension.Pixels)?.px ?: MAX_PREVIEW_EDGE
        val bitmap = runCatching {
            ImageDecoder.decodeBitmap(decoderSource) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = minOf(
                    targetW.toFloat() / info.size.width,
                    targetH.toFloat() / info.size.height,
                    1f
                )
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1)
                    )
                }
            }
        }.getOrNull() ?: return@withContext null

        DecodeResult(
            drawable = BitmapDrawable(options.context.resources, bitmap),
            isSampled = true
        )
    }

    private fun readBoundedBytes(buffered: okio.BufferedSource, maxBytes: Int): ByteArray? = runCatching {
        buffered.use { src ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = src.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return@runCatching null
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }.getOrNull()

    private fun looksLikeHeif(): Boolean = runCatching {
        val peeked = source.source.source().peek()
        if (!peeked.request(12L)) return@runCatching false
        peeked.skip(4L)
        val header = peeked.readByteArray(8L)
        if (String(header, 0, 4, Charsets.US_ASCII) != "ftyp") return@runCatching false
        String(header, 4, 4, Charsets.US_ASCII).trim() in HEIF_BRANDS
    }.getOrDefault(false)

    /** Registers [HeifDecoder] with Coil's ImageLoader. */
    class Factory : Decoder.Factory {
        override fun create(source: SourceResult, options: Options, imageLoader: ImageLoader): Decoder =
            HeifDecoder(source, options)
    }

    private companion object {
        /** HEIF/HEIC major brands plus AVIF (decodable through ImageDecoder on newer APIs). */
        val HEIF_BRANDS = setOf(
            "heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs",
            "mif1", "msf1", "avif", "avis"
        )

        /** Cap for requests without an explicit size (e.g. full-screen previews). */
        const val MAX_PREVIEW_EDGE = 2048
        const val MAX_HEIF_BYTES = 32 * 1024 * 1024
    }
}
