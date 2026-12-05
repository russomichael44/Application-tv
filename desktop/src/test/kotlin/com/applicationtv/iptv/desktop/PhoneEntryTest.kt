package com.applicationtv.iptv.desktop

import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.desktop.remote.DesktopNetwork
import com.applicationtv.iptv.desktop.remote.PhoneEntryPage
import com.applicationtv.iptv.remote.RemoteCredentials
import com.applicationtv.iptv.remote.RemoteLoginServer
import com.applicationtv.iptv.remote.RemoteReply
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

/** Saisie des identifiants depuis le téléphone sur la version Windows. */
class PhoneEntryTest {

    @Test
    fun pageTalksAboutThePc() {
        assertTrue(PhoneEntryPage.available)
        val page = PhoneEntryPage.render("http://pro.ipcover.lol:8080/", LoginMode.M3U)
        assertTrue(page.contains("Envoyer sur le PC"))
        assertFalse(page.contains("la TV"))
        assertFalse(page.contains("La TV"))
        assertTrue(page.contains("value=\"http://pro.ipcover.lol:8080/\""))
        assertTrue(page.contains("'m3u' === 'm3u'"))
    }

    @Test
    fun findsTheLocalAddressWithoutCrashing() {
        // Peut être null sur une machine sans réseau local ; ne doit jamais planter.
        val address = DesktopNetwork.address()
        if (address != null) assertTrue(address, address.matches(Regex("""\d+\.\d+\.\d+\.\d+""")))
    }

    @Test
    fun receivesCredentialsFromThePhone() {
        val received = AtomicReference<RemoteCredentials?>()
        val server = RemoteLoginServer(
            page = { PhoneEntryPage.render("http://h:8080/", LoginMode.XTREAM) },
            onReceived = {
                received.set(it)
                CompletableDeferred(RemoteReply(true, "C'est fait"))
            },
            screen = "le PC",
        )
        assertTrue(server.start())
        try {
            val base = "http://127.0.0.1:${server.port}/${server.token}"
            val page = URL(base).openConnection() as HttpURLConnection
            assertEquals(200, page.responseCode)
            assertTrue(page.inputStream.reader().readText().contains("Envoyer sur le PC"))

            val expired = URL("http://127.0.0.1:${server.port}/ancien0").openConnection() as HttpURLConnection
            assertEquals(404, expired.responseCode)
            assertTrue(expired.errorStream.reader().readText().contains("affiché sur le PC"))

            val post = URL("$base/envoyer").openConnection() as HttpURLConnection
            post.requestMethod = "POST"
            post.doOutput = true
            post.outputStream.use { it.write("mode=m3u&m3uUrl=http%3A%2F%2Fh%2Fliste.m3u&name=Bureau".toByteArray()) }
            assertEquals(200, post.responseCode)
            assertEquals(LoginMode.M3U, received.get()?.mode)
            assertEquals("http://h/liste.m3u", received.get()?.m3uUrl)
            assertEquals("Bureau", received.get()?.name)
        } finally {
            server.stop()
        }
    }
}
