package fr.tramreims.realtime

/**
 * Lecteur Protocol Buffers minimal (lecture seule, sans dépendance ni génération de code).
 *
 * Le flux couvre tout le réseau, bus compris : ce lecteur saute les messages inutiles sans les
 * décoder. Son exactitude est vérifiée dans les tests face à la bibliothèque officielle GTFS-RT.
 */
internal class ProtoReader(
    private val data: ByteArray,
    position: Int = 0,
    private val end: Int = data.size,
) {
    var position = position
        private set

    private var wireType = 0

    /** Passe au champ suivant ; renvoie son numéro, ou 0 à la fin du message. */
    fun nextField(): Int {
        if (position >= end) return 0
        val tag = readVarint()
        wireType = (tag and 7).toInt()
        val field = (tag ushr 3).toInt()
        if (field == 0) throw MalformedFeedException("Champ protobuf invalide")
        return field
    }

    fun readLong(): Long {
        expect(VARINT)
        return readVarint()
    }

    /** Entier signé 32 bits : les valeurs négatives (avance) sont codées sur 64 bits. */
    fun readInt(): Int = readLong().toInt()

    fun readString(): String {
        val length = readLength()
        return String(data, advance(length), length, Charsets.UTF_8)
    }

    fun readMessage(): ProtoReader {
        val length = readLength()
        val start = advance(length)
        return ProtoReader(data, start, start + length)
    }

    fun skip() {
        when (wireType) {
            VARINT -> readVarint()
            FIXED64 -> advance(8)
            LENGTH_DELIMITED -> readMessage()
            FIXED32 -> advance(4)
            START_GROUP -> {
                while (true) {
                    if (nextField() == 0) throw MalformedFeedException("Groupe protobuf non terminé")
                    if (wireType == END_GROUP) break
                    skip()
                }
            }
            else -> throw MalformedFeedException("Type protobuf inconnu : $wireType")
        }
    }

    private fun expect(expected: Int) {
        if (wireType != expected) throw MalformedFeedException("Type protobuf inattendu : $wireType")
    }

    private fun readLength(): Int {
        expect(LENGTH_DELIMITED)
        val length = readVarint()
        if (length < 0 || length > end - position) throw MalformedFeedException("Message tronqué")
        return length.toInt()
    }

    private fun advance(count: Int): Int {
        val start = position
        if (count > end - start) throw MalformedFeedException("Message tronqué")
        position = start + count
        return start
    }

    private fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (shift < 64) {
            if (position >= end) throw MalformedFeedException("Message tronqué")
            val byte = data[position++].toInt()
            result = result or ((byte and 0x7F).toLong() shl shift)
            if (byte and 0x80 == 0) return result
            shift += 7
        }
        throw MalformedFeedException("Entier protobuf trop long")
    }

    private companion object {
        const val VARINT = 0
        const val FIXED64 = 1
        const val LENGTH_DELIMITED = 2
        const val START_GROUP = 3
        const val END_GROUP = 4
        const val FIXED32 = 5
    }
}

class MalformedFeedException(message: String) : Exception(message)
