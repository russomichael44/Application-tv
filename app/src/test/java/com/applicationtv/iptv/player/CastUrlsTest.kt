package com.applicationtv.iptv.player

import org.junit.Assert.assertEquals
import org.junit.Test

class CastUrlsTest {

    @Test
    fun liveTsStreamsAreSentAsHls() {
        assertEquals(
            "http://pro.ipcover.lol:8080/live/user/pass/123.m3u8",
            CastUrls.castUrl("http://pro.ipcover.lol:8080/live/user/pass/123.ts", isLive = true),
        )
        assertEquals(
            "http://exemple.com/live/a/b/1.m3u8?token=x",
            CastUrls.castUrl("http://exemple.com/live/a/b/1.ts?token=x", isLive = true),
        )
    }

    @Test
    fun otherUrlsAreKept() {
        val movie = "http://exemple.com/movie/a/b/9.ts"
        assertEquals(movie, CastUrls.castUrl(movie, isLive = false))
        val hls = "http://exemple.com/live/a/b/1.m3u8"
        assertEquals(hls, CastUrls.castUrl(hls, isLive = true))
        val noExtension = "http://exemple.com/a/b/1"
        assertEquals(noExtension, CastUrls.castUrl(noExtension, isLive = true))
    }

    @Test
    fun contentTypes() {
        assertEquals("application/x-mpegURL", CastUrls.contentType("http://h/live/a/b/1.m3u8", true))
        assertEquals("video/mp4", CastUrls.contentType("http://h/movie/a/b/1.mp4?x=1", false))
        assertEquals("video/x-matroska", CastUrls.contentType("http://h/series/a/b/1.mkv", false))
        assertEquals("video/mp2t", CastUrls.contentType("http://h:8080/a/b/1", true))
        assertEquals("video/mp4", CastUrls.contentType("http://h.example.com/a/b/1", false))
    }
}
