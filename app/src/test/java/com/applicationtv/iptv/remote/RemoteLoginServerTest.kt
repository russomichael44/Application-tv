package com.applicationtv.iptv.remote

import com.applicationtv.iptv.data.LoginMode
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

class RemoteLoginServerTest {

    @Test
    fun decodesTheForm() {
        val form = RemoteLoginServer.parseForm(
            "mode=xtream&name=Salon&server=http%3A%2F%2Fpro.ipcover.lol%3A8080%2F" +
                "&username=jean+dupont&password=a%26b%3Dc+d&m3uUrl=",
        )
        assertEquals("http://pro.ipcover.lol:8080/", form["server"])
        assertEquals("jean dupont", form["username"])
        assertEquals("a&b=c d", form["password"])
        assertEquals("", form["m3uUrl"])

        val xtream = RemoteLoginServer.credentialsFrom(form)
        assertEquals(LoginMode.XTREAM, xtream.mode)
        assertEquals("Salon", xtream.name)

        val m3u = RemoteLoginServer.credentialsFrom(mapOf("mode" to "m3u", "m3uUrl" to " http://h/liste.m3u "))
        assertEquals(LoginMode.M3U, m3u.mode)
        assertEquals("http://h/liste.m3u", m3u.m3uUrl)
    }

    @Test
    fun escapesHtml() {
        assertEquals("a&amp;b &lt;x&gt; &quot;q&quot; &#39;s&#39;", RemoteLoginServer.htmlEscape("a&b <x> \"q\" 's'"))
    }

    @Test
    fun servesThePageAndReceivesCredentials() {
        val received = AtomicReference<RemoteCredentials?>()
        val server = RemoteLoginServer(
            page = { "<html>saisie</html>" },
            onReceived = {
                received.set(it)
                CompletableDeferred(RemoteReply(true, "C'est \"fait\""))
            },
        )
        assertTrue(server.start())
        try {
            val base = "http://127.0.0.1:${server.port}/${server.token}"

            val page = URL(base).openConnection() as HttpURLConnection
            assertEquals(200, page.responseCode)
            assertEquals("<html>saisie</html>", page.inputStream.reader().readText())

            // Un ancien lien (autre code) ne fonctionne pas.
            val expired = URL("http://127.0.0.1:${server.port}/ancien0").openConnection() as HttpURLConnection
            assertEquals(404, expired.responseCode)

            val post = URL("$base/envoyer").openConnection() as HttpURLConnection
            post.requestMethod = "POST"
            post.doOutput = true
            post.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
            post.outputStream.use {
                it.write("mode=xtream&server=http%3A%2F%2Fh%3A8080%2F&username=jean&password=%C3%A9t%C3%A9%21".toByteArray())
            }
            assertEquals(200, post.responseCode)
            assertEquals("{\"ok\":true,\"message\":\"C'est \\\"fait\\\"\"}", post.inputStream.reader().readText())

            val credentials = received.get()!!
            assertEquals(LoginMode.XTREAM, credentials.mode)
            assertEquals("http://h:8080/", credentials.server)
            assertEquals("jean", credentials.username)
            assertEquals("été!", credentials.password)
        } finally {
            server.stop()
        }
    }
}
