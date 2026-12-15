package com.example

import com.example.core.iptv.IptvEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IptvEngineTest {

    @Test
    fun parsesExtM3uAttributesGroupsAndDeduplicatesUrls() {
        val sample = """
            #EXTM3U
            #EXTINF:-1 tvg-id="news1" tvg-name="World News" tvg-logo="https://example.com/logo.png" group-title="News",World News HD
            https://stream.example.com/live/news.m3u8
            #EXTINF:-1 group-title="Movies",Classic Cinema
            https://stream.example.com/live/movies.m3u8
            #EXTINF:-1 group-title="News",Duplicate Stream
            https://stream.example.com/live/news.m3u8
            #EXTINF:-1,No Attrs Channel
            http://stream.example.com/live/raw.ts
            invalid-non-url-line
        """.trimIndent()

        val channels = IptvEngine.parseM3u(sample)
        assertEquals(3, channels.size)

        assertEquals("World News HD", channels[0].name)
        assertEquals("News", channels[0].groupTitle)
        assertEquals("https://example.com/logo.png", channels[0].logoUrl)
        assertEquals("https://stream.example.com/live/news.m3u8", channels[0].streamUrl)

        assertEquals("Classic Cinema", channels[1].name)
        assertEquals("Movies", channels[1].groupTitle)
        assertNull(channels[1].logoUrl)

        assertEquals("No Attrs Channel", channels[2].name)
        assertEquals("General", channels[2].groupTitle)
    }
}
