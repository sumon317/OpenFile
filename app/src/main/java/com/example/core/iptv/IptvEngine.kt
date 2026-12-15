package com.example.core.iptv

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class IptvChannel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val groupTitle: String = "General",
    val logoUrl: String? = null,
    val country: String? = null,
    val isCustom: Boolean = false
)

data class IptvPlaylistSource(
    val id: String,
    val title: String,
    val subtitle: String,
    val m3uUrl: String,
    val isCustom: Boolean = false
)

/**
 * IPTV & Free-TV M3U/M3U8 playlist loader, parser, and custom-stream store.
 */
object IptvEngine {

    private const val PREFS_NAME = "openfile_iptv_prefs"
    private const val KEY_CUSTOM_PLAYLISTS = "custom_playlists_v1"
    private const val KEY_CUSTOM_STREAMS = "custom_streams_v1"

    /** Public, open-source Free-to-Air M3U playlists (Free-TV & iptv-org). */
    val builtInPlaylists: List<IptvPlaylistSource> = listOf(
        IptvPlaylistSource(
            id = "freetv_global",
            title = "Free-TV",
            subtitle = "Curated global free-to-air channels",
            m3uUrl = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"
        ),
        IptvPlaylistSource(
            id = "iptv_india",
            title = "India",
            subtitle = "Free Indian live TV channels",
            m3uUrl = "https://iptv-org.github.io/iptv/countries/in.m3u"
        ),
        IptvPlaylistSource(
            id = "iptv_news",
            title = "News",
            subtitle = "24/7 international & live news",
            m3uUrl = "https://iptv-org.github.io/iptv/categories/news.m3u"
        ),
        IptvPlaylistSource(
            id = "iptv_movies",
            title = "Movies",
            subtitle = "Free movie & cinema streams",
            m3uUrl = "https://iptv-org.github.io/iptv/categories/movies.m3u"
        ),
        IptvPlaylistSource(
            id = "iptv_sports",
            title = "Sports",
            subtitle = "Live sports & highlights",
            m3uUrl = "https://iptv-org.github.io/iptv/categories/sports.m3u"
        ),
        IptvPlaylistSource(
            id = "iptv_music",
            title = "Music",
            subtitle = "Music TV & live concerts",
            m3uUrl = "https://iptv-org.github.io/iptv/categories/music.m3u"
        ),
        IptvPlaylistSource(
            id = "iptv_global",
            title = "All IPTV",
            subtitle = "Full iptv-org public directory",
            m3uUrl = "https://iptv-org.github.io/iptv/index.m3u"
        )
    )

    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")

    /**
     * Parses an `#EXTM3U` / `#EXTINF` playlist into a deduplicated list of [IptvChannel]s.
     */
    fun parseM3u(content: String, maxChannels: Int = 4_000): List<IptvChannel> {
        val result = ArrayList<IptvChannel>(128)
        val seenUrls = HashSet<String>(128)
        var pendingName: String? = null
        var pendingGroup = "General"
        var pendingLogo: String? = null
        var pendingCountry: String? = null

        val lines = content.lineSequence()
        for (rawLine in lines) {
            if (result.size >= maxChannels) break
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val attrs = mutableMapOf<String, String>()
                attrRegex.findAll(line).forEach { match ->
                    attrs[match.groupValues[1].lowercase()] = match.groupValues[2].trim()
                }
                val commaIdx = line.lastIndexOf(',')
                val titleAfterComma = if (commaIdx >= 0 && commaIdx + 1 < line.length) {
                    line.substring(commaIdx + 1).trim()
                } else {
                    ""
                }
                pendingName = titleAfterComma.ifBlank { attrs["tvg-name"].orEmpty() }.ifBlank { "Live Channel" }
                pendingGroup = attrs["group-title"].orEmpty().ifBlank { "General" }
                pendingLogo = attrs["tvg-logo"]?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                pendingCountry = attrs["tvg-country"]?.takeIf { it.isNotBlank() }
            } else if (!line.startsWith("#")) {
                if ((line.startsWith("http://", ignoreCase = true) ||
                        line.startsWith("https://", ignoreCase = true) ||
                        line.startsWith("rtsp://", ignoreCase = true)) &&
                    seenUrls.add(line)
                ) {
                    val name = pendingName ?: line.substringAfterLast('/').substringBefore('?').ifBlank { "Stream" }
                    result.add(
                        IptvChannel(
                            id = "${line.hashCode()}_${result.size}",
                            name = name,
                            streamUrl = line,
                            groupTitle = pendingGroup,
                            logoUrl = pendingLogo,
                            country = pendingCountry
                        )
                    )
                }
                pendingName = null
                pendingGroup = "General"
                pendingLogo = null
                pendingCountry = null
            }
        }
        return result
    }

    /** Downloads and parses a remote M3U/M3U8 playlist on [Dispatchers.IO]. */
    suspend fun fetchPlaylist(m3uUrl: String): Result<List<IptvChannel>> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(m3uUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "OpenFile-IPTV/1.0")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("Playlist server returned HTTP $code")
                }
                val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseM3u(text)
            } finally {
                conn.disconnect()
            }
        }
    }

    fun loadCustomPlaylists(context: Context): List<IptvPlaylistSource> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getStringSet(KEY_CUSTOM_PLAYLISTS, emptySet()).orEmpty()
        return raw.mapNotNull { entry ->
            val parts = entry.split("\t")
            if (parts.size < 2) return@mapNotNull null
            val title = parts[0].trim()
            val url = parts[1].trim()
            if (url.isBlank()) return@mapNotNull null
            IptvPlaylistSource(
                id = "custom_${url.hashCode()}",
                title = title.ifBlank { "Custom M3U" },
                subtitle = url,
                m3uUrl = url,
                isCustom = true
            )
        }.sortedBy { it.title.lowercase() }
    }

    fun addCustomPlaylist(context: Context, title: String, url: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        val cleanTitle = title.trim().replace("\t", " ").ifBlank { "Custom M3U" }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = prefs.getStringSet(KEY_CUSTOM_PLAYLISTS, emptySet()).orEmpty()
            .filterNot { it.endsWith("\t$cleanUrl") }
            .toMutableSet()
        next.add("$cleanTitle\t$cleanUrl")
        prefs.edit().putStringSet(KEY_CUSTOM_PLAYLISTS, next).apply()
    }

    fun removeCustomPlaylist(context: Context, url: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = prefs.getStringSet(KEY_CUSTOM_PLAYLISTS, emptySet()).orEmpty()
            .filterNot { it.endsWith("\t${url.trim()}") }
            .toSet()
        prefs.edit().putStringSet(KEY_CUSTOM_PLAYLISTS, next).apply()
    }

    fun loadCustomStreams(context: Context): List<IptvChannel> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getStringSet(KEY_CUSTOM_STREAMS, emptySet()).orEmpty()
        return raw.mapNotNull { entry ->
            val parts = entry.split("\t")
            if (parts.size < 2) return@mapNotNull null
            val name = parts[0].trim()
            val url = parts[1].trim()
            if (url.isBlank()) return@mapNotNull null
            IptvChannel(
                id = "custom_stream_${url.hashCode()}",
                name = name.ifBlank { "Direct Stream" },
                streamUrl = url,
                groupTitle = "My Streams",
                isCustom = true
            )
        }.sortedBy { it.name.lowercase() }
    }

    fun addCustomStream(context: Context, name: String, streamUrl: String) {
        val cleanUrl = streamUrl.trim()
        if (cleanUrl.isBlank()) return
        val cleanName = name.trim().replace("\t", " ").ifBlank { "Direct Stream" }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = prefs.getStringSet(KEY_CUSTOM_STREAMS, emptySet()).orEmpty()
            .filterNot { it.endsWith("\t$cleanUrl") }
            .toMutableSet()
        next.add("$cleanName\t$cleanUrl")
        prefs.edit().putStringSet(KEY_CUSTOM_STREAMS, next).apply()
    }

    fun removeCustomStream(context: Context, streamUrl: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = prefs.getStringSet(KEY_CUSTOM_STREAMS, emptySet()).orEmpty()
            .filterNot { it.endsWith("\t${streamUrl.trim()}") }
            .toSet()
        prefs.edit().putStringSet(KEY_CUSTOM_STREAMS, next).apply()
    }
}
