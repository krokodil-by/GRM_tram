package fr.tramreims.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI

/** Jetons de validation HTTP : évitent de retélécharger un fichier inchangé. */
data class Validators(val etag: String?, val lastModified: String?)

/**
 * Accès réseau minimal, fondé sur le client HTTP d'Android (compression gzip comprise).
 *
 * Aucune donnée personnelle n'est transmise : seules partent les deux requêtes vers les adresses
 * publiques des horaires.
 */
class HttpClient(private val userAgent: String) {

    /** Télécharge une petite ressource en mémoire. */
    @Throws(IOException::class)
    fun fetch(url: String, maxBytes: Int): ByteArray = request(url, null) { connection ->
        val output = ByteArrayOutputStream(1 shl 16)
        connection.inputStream.use { it.copyTo(output, maxBytes.toLong()) }
        output.toByteArray()
    } ?: throw IOException("Réponse 304 inattendue")

    /**
     * Télécharge [url] dans [target] si la ressource a changé.
     *
     * @return les nouveaux jetons de validation, ou null si la ressource est inchangée.
     */
    @Throws(IOException::class)
    fun download(url: String, target: File, known: Validators?, maxBytes: Long): Validators? =
        request(url, known) { connection ->
            target.outputStream().buffered().use { output ->
                connection.inputStream.use { it.copyTo(output, maxBytes) }
            }
            Validators(connection.getHeaderField("ETag"), connection.getHeaderField("Last-Modified"))
        }

    private fun <T : Any> request(url: String, known: Validators?, read: (HttpURLConnection) -> T): T? {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
            connection.readTimeout = READ_TIMEOUT_MILLIS
            connection.setRequestProperty("User-Agent", userAgent)
            known?.etag?.let { connection.setRequestProperty("If-None-Match", it) }
            known?.lastModified?.let { connection.setRequestProperty("If-Modified-Since", it) }
            return when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> read(connection)
                HttpURLConnection.HTTP_NOT_MODIFIED -> null
                else -> throw IOException("Réponse HTTP $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun InputStream.copyTo(output: OutputStream, limit: Long) {
        val buffer = ByteArray(1 shl 14)
        var total = 0L
        while (true) {
            val count = read(buffer)
            if (count < 0) return
            total += count
            if (total > limit) throw IOException("Réponse trop volumineuse")
            output.write(buffer, 0, count)
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 6_000
        const val READ_TIMEOUT_MILLIS = 8_000
    }
}
