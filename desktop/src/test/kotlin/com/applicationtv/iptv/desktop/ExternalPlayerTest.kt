package com.applicationtv.iptv.desktop

import com.applicationtv.iptv.desktop.player.ExternalPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalPlayerTest {

    private fun channel(n: Int) = PlayItem(null, "Chaîne $n", "$n", "http://h/live/u/p/$n.ts", isLive = true, streamId = "$n")

    private fun episode(n: Int) =
        PlayItem("episode_$n", "Série · S1 É$n", "Épisode\n$n", "http://h/series/u/p/$n.mkv", isLive = false, streamId = "$n")

    @Test
    fun liveListStartsAtTheChosenChannelAndKeepsTheOthers() {
        val text = ExternalPlayer.playlistText(listOf(channel(1), channel(2), channel(3)), 1, resumeMs = null)
        val urls = text.lines().filter { it.startsWith("http") }
        assertEquals(listOf("http://h/live/u/p/2.ts", "http://h/live/u/p/3.ts", "http://h/live/u/p/1.ts"), urls)
        assertTrue(text.startsWith("#EXTM3U\n#EXTINF:-1,Chaîne 2\n"))
        assertTrue(text.contains("#EXTVLCOPT:http-reconnect=true"))
        assertFalse(text.contains("start-time"))
    }

    @Test
    fun episodesContinueWithTheNextOnesAndResume() {
        val text = ExternalPlayer.playlistText(listOf(episode(1), episode(2), episode(3)), 1, resumeMs = 125_000)
        val urls = text.lines().filter { it.startsWith("http") }
        assertEquals(listOf("http://h/series/u/p/2.mkv", "http://h/series/u/p/3.mkv"), urls)
        assertTrue(text.contains("#EXTINF:-1,Série · S1 É2 – Épisode 2\n#EXTVLCOPT:start-time=125\nhttp://h/series/u/p/2.mkv"))
        assertEquals(1, Regex("start-time").findAll(text).count())
    }

    @Test
    fun recognisesKnownPlayers() {
        assertEquals("VLC", ExternalPlayer.nameOf("C:\\Program Files\\VideoLAN\\VLC\\vlc.exe"))
        assertEquals("PotPlayer", ExternalPlayer.nameOf("C:\\Program Files\\DAUM\\PotPlayer\\PotPlayerMini64.exe"))
        assertEquals("MPC-HC", ExternalPlayer.nameOf("C:\\Program Files\\MPC-HC\\mpc-hc64.exe"))
        assertEquals("monlecteur", ExternalPlayer.nameOf("D:\\Outils\\monlecteur.exe"))
    }
}
