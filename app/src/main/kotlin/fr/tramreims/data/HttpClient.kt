package fr.tramreims.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI

/** Jetons de validation HTTP : évitent de retélécharger un contenu inchangé. */
data class Validators(val etag: String?, val lastModified: String?) {
    val isEmpty: Boolean get() = etag == null && lastModified == null

    companion object {
        fun of(connection: HttpURLConnection) = Validators(
            // Le serveur des horaires envoie « * » en guise d'ETag. Le lui renvoyer signifierait
            // « n'importe quelle version » : il répondrait toujours que rien n'a changé.
            etag = connection.getHeaderField("ETag")?.takeIf { it.endsWith('"') },
            lastModified = connection.getHeaderField("Last-Modified"),
        )
    }
}

/** Contenu reçu, avec les jetons qui permettront de savoir s'il a changé. */
class Download(val bytes: ByteArray, val validators: Validators)

/**
 * Accès réseau minimal, fondé sur le client HTTP d'Android.
 *
 * Aucune donnée personnelle n'est transmise : seules partent les requêtes vers les adresses
 * publiques des horaires.
 */
class HttpClient(private val userAgent: String) {

    /**
     * Télécharge une petite ressource en mémoire, ou renvoie null si elle n'a pas changé.
     *
     * Le serveur du temps réel ne traite pas les requêtes conditionnelles : il renvoie toujours le
     * flux entier. Ses seuls en-têtes sont donc consultés d'abord ; ils pèsent 300 fois moins.
     */
    @Throws(IOException::class)
    fun fetch(url: String, known: Validators?, maxBytes: Int): Download? {
        if (known != null && !known.isEmpty && currentValidators(url) == known) return null
        return open(url) { connection ->
            requireOk(connection.responseCode)
            val output = ByteArrayOutputStream(1 shl 18)
            connection.inputStream.use { it.copyTo(output, maxBytes.toLong()) }
            Download(output.toByteArray(), Validators.of(connection))
        }
    }

    /**
     * Télécharge [url] dans [target] si la ressource a changé.
     *
     * @return les nouveaux jetons de validation, ou null si la ressource est inchangée.
     */
    @Throws(IOException::class)
    fun download(url: String, target: File, known: Validators?, maxBytes: Long): Validators? = open(url) { connection ->
        known?.etag?.let { connection.setRequestProperty("If-None-Match", it) }
        known?.lastModified?.let { connection.setRequestProperty("If-Modified-Since", it) }
        val code = connection.responseCode
        if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
            null
        } else {
            requireOk(code)
            target.outputStream().buffered().use { output ->
                connection.inputStream.use { it.copyTo(output, maxBytes) }
            }
            Validators.of(connection)
        }
    }

    /** Null si le serveur refuse ce type de requête : le contenu est alors simplement téléchargé. */
    private fun currentValidators(url: String): Validators? = open(url) { connection ->
        connection.requestMethod = "HEAD"
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return@open null
        connection.inputStream.close()
        Validators.of(connection)
    }

    private fun <T> open(url: String, exchange: (HttpURLConnection) -> T): T {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        var completed = false
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
            connection.readTimeout = READ_TIMEOUT_MILLIS
            connection.setRequestProperty("User-Agent", userAgent)
            return exchange(connection).also { completed = true }
        } finally {
            // Après un échange complet, la connexion reste ouverte quelques instants : la requête
            // suivante évite ainsi une nouvelle négociation TLS.
            if (!completed) connection.disconnect()
        }
    }

    private fun requireOk(code: Int) {
        if (code != HttpURLConnection.HTTP_OK) throw IOException("Réponse HTTP $code")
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
