package com.applicationtv.iptv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistTest {

    @Test
    fun hostIsExtractedFromUrls() {
        assertEquals("pro.ipcover.lol", Playlist.hostOf("http://pro.ipcover.lol:8080/"))
        assertEquals("exemple.com", Playlist.hostOf("https://exemple.com/get.php?username=a&password=b"))
        assertEquals("", Playlist.hostOf(""))
    }

    @Test
    fun defaultNames() {
        assertEquals(
            "michel · pro.ipcover.lol",
            Playlist.defaultName(LoginMode.XTREAM, "http://pro.ipcover.lol:8080/", " michel ", ""),
        )
        assertEquals("exemple.com", Playlist.defaultName(LoginMode.M3U, "", "", "http://exemple.com/liste.m3u"))
        assertEquals("Liste M3U", Playlist.defaultName(LoginMode.M3U, "", "", ""))
        assertEquals("Ma playlist", Playlist.defaultName(LoginMode.XTREAM, "", "", ""))
    }

    @Test
    fun descriptionMentionsTypeHostAndUser() {
        val xtream = Playlist("1", "Salon", LoginMode.XTREAM, "http://pro.ipcover.lol:8080/", "michel", "secret")
        assertEquals("Xtream Codes · pro.ipcover.lol · michel", xtream.description)
        val m3u = Playlist("2", "Sport", LoginMode.M3U, m3uUrl = "https://exemple.com/a.m3u")
        assertEquals("Lien M3U · exemple.com", m3u.description)
    }

    @Test
    fun eachPlaylistHasItsOwnStoragePrefix() {
        assertEquals("", AppSettings.storagePrefix(AppSettings.LEGACY_XTREAM))
        assertEquals("m3u_", AppSettings.storagePrefix(AppSettings.LEGACY_M3U))
        assertEquals("pl_abc_", AppSettings.storagePrefix("abc"))
        assertEquals("", AppSettings.storagePrefix(null))
    }
}
