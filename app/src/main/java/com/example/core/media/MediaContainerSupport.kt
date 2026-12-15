package com.example.core.media

/**
 * Decides which file containers are demuxed by NextLib's FFmpeg (libavformat)
 * extractor instead of the platform/ExoPlayer extractor set.
 *
 * These are legacy or less common containers that the default extractors either
 * do not support at all or read unreliably; libavformat covers all of them.
 */
object MediaContainerSupport {

    private val FFMPEG_ROUTED_EXTENSIONS = setOf(
        "rm", "rmvb",       // RealMedia
        "wmv", "asf",       // ASF / Windows Media
        "flv",              // Flash Video (legacy codecs)
        "mpg", "mpeg",      // MPEG-PS / MPEG-ES
        "m2ts", "mts",      // Blu-ray MPEG-TS
        "ogv",              // Ogg / Theora
        "m2v", "f4v"        // MPEG-2 video ES / fragmented MP4
    )

    /** Extension of [path] (or [name]) in lower case, without the dot. */
    fun extensionOf(path: String): String =
        path.substringAfterLast('.', "").lowercase()

    /**
     * True when the file should be demuxed with the FFmpeg extractor.
     * [path] may be a filesystem path or a URI string.
     */
    fun shouldUseFfmpegExtractor(path: String): Boolean =
        extensionOf(path) in FFMPEG_ROUTED_EXTENSIONS
}
