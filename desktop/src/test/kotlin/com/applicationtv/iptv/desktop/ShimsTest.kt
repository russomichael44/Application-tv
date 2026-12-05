package com.applicationtv.iptv.desktop

import android.content.Context
import android.content.FileSharedPreferences
import android.net.Uri
import android.util.Base64
import android.util.JsonReader
import com.applicationtv.iptv.data.AppSettings
import com.applicationtv.iptv.data.AspectMode
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.data.M3uParser
import com.applicationtv.iptv.data.Playlist
import com.applicationtv.iptv.data.readAny
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.StringReader

/** Vérifie que les équivalents Windows des classes Android se comportent comme sur Android. */
class ShimsTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun readsTolerantJson() {
        val reader = JsonReader(StringReader("""{"a":"1","b":2,"c":[true,null,{"d":"é"}],"e":{}}"""))
        reader.isLenient = true
        @Suppress("UNCHECKED_CAST")
        val value = reader.readAny() as Map<String, Any?>
        assertEquals("1", value["a"])
        assertEquals("2", value["b"])
        assertEquals(listOf("true", null, mapOf("d" to "é")), value["c"])
        assertEquals(emptyMap<String, Any?>(), value["e"])
    }

    @Test
    fun keepsPreferencesInAFile() {
        val file = File(temp.root, "test.properties")
        val prefs = FileSharedPreferences(file)
        prefs.edit()
            .putString("mot", "été = \"chaud\"\nligne 2")
            .putBoolean("oui", true)
            .putInt("nombre", 42)
            .putLong("grand", 1L shl 40)
            .apply()
        prefs.edit().putString("efface", "x").remove("efface").commit()

        val reloaded = FileSharedPreferences(file)
        assertEquals("été = \"chaud\"\nligne 2", reloaded.getString("mot", null))
        assertTrue(reloaded.getBoolean("oui", false))
        assertEquals(42, reloaded.getInt("nombre", 0))
        assertEquals(1L shl 40, reloaded.getLong("grand", 0))
        assertFalse(reloaded.contains("efface"))
        assertNull(reloaded.getString("absent", null))

        reloaded.edit().putString("mot", null).commit()
        assertFalse(FileSharedPreferences(file).contains("mot"))
    }

    @Test
    fun encodesLikeAndroid() {
        assertEquals("jean%20dupont", Uri.encode("jean dupont"))
        assertEquals("a%26b%3Dc%2F%C3%A9", Uri.encode("a&b=c/é"))
        assertEquals("A-z_0.9~!'()*", Uri.encode("A-z_0.9~!'()*"))
    }

    @Test
    fun decodesBase64() {
        assertEquals("Journal de 20h", String(Base64.decode("Sm91cm5hbCBkZSAyMGg=", Base64.DEFAULT)))
    }

    @Test
    fun savesPlaylistsAndSettings() {
        val dir = temp.newFolder("reglages")
        val settings = AppSettings(Context(dir))
        val playlist = Playlist(
            id = settings.newPlaylistId(),
            name = "Salon",
            mode = LoginMode.XTREAM,
            server = AppSettings.DEFAULT_SERVER,
            username = "jean",
            password = "été!",
        )
        settings.savePlaylist(playlist)
        settings.setActive(playlist.id)
        settings.preferences = settings.preferences.copy(aspect = AspectMode.ZOOM, autoNext = false)

        val reloaded = AppSettings(Context(dir))
        assertEquals(listOf(playlist), reloaded.playlists)
        assertEquals("Salon", reloaded.activePlaylist?.name)
        assertEquals("été!", reloaded.credentials.password)
        assertEquals(AspectMode.ZOOM, reloaded.preferences.aspect)
        assertFalse(reloaded.preferences.autoNext)
    }

    @Test
    fun parsesM3u() {
        val list = M3uParser.parse(
            """
            #EXTM3U
            #EXTINF:-1 tvg-id="tf1" tvg-logo="http://logo/tf1.png" group-title="France",TF1 HD
            http://h:8080/live/u/p/1.ts
            #EXTINF:-1 group-title="Films",Le Film (2020)
            http://h:8080/movie/u/p/2.mkv
            """.trimIndent(),
        )
        assertEquals("TF1 HD", list.items[ContentType.LIVE]?.single()?.name)
        assertEquals("Le Film (2020)", list.items[ContentType.MOVIE]?.single()?.name)
    }
}
