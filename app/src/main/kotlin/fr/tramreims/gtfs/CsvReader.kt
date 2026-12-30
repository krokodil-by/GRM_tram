package fr.tramreims.gtfs

import java.io.Closeable
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Lecteur CSV minimal et économe (RFC 4180) : une ligne en mémoire à la fois.
 *
 * `stop_times.txt` compte plusieurs centaines de milliers de lignes ; il n'est donc jamais chargé
 * en entier.
 */
class CsvReader(input: InputStream) : Closeable {
    private val reader = InputStreamReader(input, Charsets.UTF_8).buffered(1 shl 16)
    private val fields = ArrayList<String>()
    private val field = StringBuilder()
    private val columns: Map<String, Int>

    init {
        columns = if (readRecord()) {
            fields.withIndex().associate { (index, name) -> name.removePrefix("\uFEFF").trim() to index }
        } else {
            emptyMap()
        }
    }

    /** Position d'une colonne, ou -1 si elle est absente. */
    fun column(name: String): Int = columns[name] ?: -1

    fun requireColumn(name: String): Int =
        columns[name] ?: throw GtfsFormatException("Colonne « $name » absente")

    /** Passe à la ligne suivante ; renvoie faux à la fin du fichier. */
    fun next(): Boolean {
        while (readRecord()) {
            if (fields.size > 1 || fields[0].isNotBlank()) return true
        }
        return false
    }

    /** Valeur de la ligne courante, vide si la colonne ou la valeur manque. */
    operator fun get(column: Int): String =
        if (column in fields.indices) fields[column].trim() else ""

    override fun close() = reader.close()

    private fun readRecord(): Boolean {
        fields.clear()
        field.setLength(0)
        var quoted = false
        var empty = true
        while (true) {
            val c = reader.read()
            if (c == -1) {
                if (empty) return false
                break
            }
            empty = false
            val char = c.toChar()
            if (quoted) {
                if (char != '"') {
                    field.append(char)
                } else {
                    // Un guillemet doublé est un guillemet littéral, sinon c'est la fin du champ.
                    reader.mark(1)
                    if (reader.read() == '"'.code) {
                        field.append('"')
                    } else {
                        reader.reset()
                        quoted = false
                    }
                }
            } else {
                when (char) {
                    '"' -> quoted = true
                    ',' -> endField()
                    '\n' -> break
                    '\r' -> Unit
                    else -> field.append(char)
                }
            }
        }
        endField()
        return true
    }

    private fun endField() {
        fields += field.toString()
        field.setLength(0)
    }
}

class GtfsFormatException(message: String) : Exception(message)
