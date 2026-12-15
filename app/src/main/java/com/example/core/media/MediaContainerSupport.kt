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

    private val FFMPEG_ROUTED_MIMES = setOf(
        "video/vnd.rn-realvideo",
        "application/vnd.rn-realmedia",
        "application/vnd.rn-realmedia-vbr",
        "video/x-ms-asf",
        "video/x-ms-wmv",
        "video/x-flv",
        "video/mpeg",
        "video/mp2t",
        "video/ogg"
    )

    /** Extension of [path] (or [name]) in lower case, without the dot. */
    fun extensionOf(path: String): String =
        path.substringAfterLast('/', path)
            .substringAfterLast('.', "")
            .lowercase()

    /**
     * True when the file should be demuxed with the FFmpeg extractor.
     * Supports filesystem paths, extensionless `content://` URIs (via [displayName]
     * and [mimeType] fallbacks), and MIME types.
     */
    fun shouldUseFfmpegExtractor(
        path: String,
        displayName: String? = null,
        mimeType: String? = null
    ): Boolean {
        if (extensionOf(path) in FFMPEG_ROUTED_EXTENSIONS) return true
        if (!displayName.isNullOrBlank() && extensionOf(displayName) in FFMPEG_ROUTED_EXTENSIONS) return true
        val normalizedMime = mimeType?.substringBefore(';')?.trim()?.lowercase()
        if (!normalizedMime.isNullOrBlank() && normalizedMime in FFMPEG_ROUTED_MIMES) return true
        return false
    }
}
