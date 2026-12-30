package fr.tramreims.data

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Échanges réels avec un serveur HTTP local. */
class HttpClientTest {
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private val requests = CopyOnWriteArrayList<Map<String, List<String>>>()
    private val methods = CopyOnWriteArrayList<String>()
    private val client = HttpClient("Essai")
    private val body = ByteArray(50_000) { (it % 7).toByte() }

    private fun serve(answer: (HttpExchange) -> Unit): String {
        server.createContext("/") { exchange ->
            requests += exchange.requestHeaders.toMap()
            methods += exchange.requestMethod
            exchange.use(answer)
        }
        server.start()
        return "http://${server.address.hostString}:${server.address.port}/donnees"
    }

    @After
    fun stop() = server.stop(0)

    @Test
    fun `lit une réponse et n'envoie rien de personnel`() {
        val url = serve { it.sendResponseHeaders(200, body.size.toLong()); it.responseBody.write(body) }
        assertArrayEquals(body, client.fetch(url, null, 1 shl 20)!!.bytes)
        val sent = requests.single()
        assertEquals(listOf("Essai"), sent["User-agent"])
        assertTrue("Cookie" !in sent && "Referer" !in sent)
    }

    @Test
    fun `ne retélécharge pas un fichier inchangé`() {
        val url = serve { exchange ->
            exchange.responseHeaders["ETag"] = "\"abc\""
            exchange.responseHeaders["Last-Modified"] = "Mon, 04 Jan 2027 03:00:00 GMT"
            if (exchange.requestHeaders.getFirst("If-None-Match") == "\"abc\"") {
                exchange.sendResponseHeaders(304, -1)
            } else {
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.write(body)
            }
        }
        val target = File.createTempFile("essai", null)
        val validators = client.download(url, target, null, 1 shl 20)
        assertEquals(Validators("\"abc\"", "Mon, 04 Jan 2027 03:00:00 GMT"), validators)
        assertArrayEquals(body, target.readBytes())

        assertNull(client.download(url, target, validators, 1 shl 20))
        assertEquals(listOf("Mon, 04 Jan 2027 03:00:00 GMT"), requests.last()["If-modified-since"])
    }

    /** Comme le serveur du temps réel : renvoie toujours tout, mais accepte qu'on lise ses seuls en-têtes. */
    private fun serveFeed(headAllowed: Boolean = true) = serve { exchange ->
        exchange.responseHeaders["ETag"] = "\"$version\""
        val head = exchange.requestMethod == "HEAD"
        when {
            head && !headAllowed -> exchange.sendResponseHeaders(405, -1)
            head -> exchange.sendResponseHeaders(200, -1)
            else -> {
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.write(body)
            }
        }
    }

    @Volatile private var version = 1

    @Test
    fun `temps réel - ne lit que les en-têtes tant que le flux n'a pas changé`() {
        val url = serveFeed()
        val first = client.fetch(url, null, 1 shl 20)!!
        assertNull(client.fetch(url, first.validators, 1 shl 20))
        assertEquals(listOf("GET", "HEAD"), methods)

        version = 2
        val second = client.fetch(url, first.validators, 1 shl 20)!!
        assertEquals(Validators("\"2\"", null), second.validators)
        assertEquals(listOf("GET", "HEAD", "HEAD", "GET"), methods)
    }

    @Test
    fun `temps réel - se passe des en-têtes si le serveur les refuse`() {
        val url = serveFeed(headAllowed = false)
        val first = client.fetch(url, null, 1 shl 20)!!
        assertArrayEquals(body, client.fetch(url, first.validators, 1 shl 20)!!.bytes)
    }

    @Test
    fun `ignore un ETag invalide, qui bloquerait les mises à jour`() {
        val url = serve { exchange ->
            exchange.responseHeaders["ETag"] = "*"
            exchange.responseHeaders["Last-Modified"] = "Mon, 04 Jan 2027 03:00:00 GMT"
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.write(body)
        }
        val target = File.createTempFile("essai", null)
        val validators = client.download(url, target, null, 1 shl 20)
        assertEquals(Validators(null, "Mon, 04 Jan 2027 03:00:00 GMT"), validators)
        client.download(url, target, validators, 1 shl 20)
        assertTrue("If-none-match" !in requests.last())
    }

    @Test
    fun `signale les erreurs du serveur et les réponses démesurées`() {
        val url = serve { exchange ->
            val code = if (exchange.requestURI.query == "erreur") 503 else 200
            exchange.sendResponseHeaders(code, body.size.toLong())
            exchange.responseBody.write(body)
        }
        assertThrows(IOException::class.java) { client.fetch("$url?erreur", null, 1 shl 20) }
        assertThrows(IOException::class.java) { client.fetch(url, null, 10_000) }
    }

    @Test
    fun `serveur injoignable`() {
        val url = serve { it.sendResponseHeaders(200, -1) }
        server.stop(0)
        assertThrows(IOException::class.java) { client.fetch(url, null, 1 shl 20) }
    }
}
