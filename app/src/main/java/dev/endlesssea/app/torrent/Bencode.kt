package dev.endlesssea.app.torrent

/** Bencode decoder that keeps the raw bytes of a named dictionary value (the torrent `info` dict). */
class Bencode(private val data: ByteArray) {
    private var pos = 0
    private var elements = 0
    var captured: ByteArray? = null
        private set

    fun parse(captureKey: String? = null): BValue {
        val value = readValue(captureKey, depth = 0)
        return value
    }

    private fun readValue(captureKey: String?, depth: Int): BValue {
        if (depth > 32 || pos >= data.size) error("bencode tronqué")
        if (++elements > 200_000) error("bencode trop d'éléments")
        return when (val marker = data[pos].toInt().toChar()) {
            'i' -> BValue.Int(readInt())
            'l' -> readList(captureKey, depth)
            'd' -> readDict(captureKey, depth)
            in '0'..'9' -> BValue.Bytes(readBytes())
            else -> error("bencode illisible ($marker)")
        }
    }

    private fun readInt(): Long {
        pos++
        val start = pos
        if (pos < data.size && data[pos].toInt().toChar() == '-') pos++
        while (pos < data.size && data[pos].toInt().toChar() in '0'..'9') pos++
        if (pos >= data.size || data[pos].toInt().toChar() != 'e') error("entier bencode incomplet")
        // toLongOrNull : un entier hors limites doit donner une erreur
        // lisible, pas une NumberFormatException nue.
        val value = data.decodeToString(start, pos).toLongOrNull()
            ?: error("entier bencode hors limites")
        pos++
        return value
    }

    private fun readBytes(): ByteArray {
        val start = pos
        while (pos < data.size && data[pos].toInt().toChar() in '0'..'9') pos++
        if (pos >= data.size || data[pos].toInt().toChar() != ':') error("chaîne bencode incomplète")
        val length = data.decodeToString(start, pos).toIntOrNull()
            ?: error("chaîne bencode trop longue")
        if (length < 0 || length > data.size - pos - 1) error("chaîne bencode trop longue")
        pos++
        val bytes = data.copyOfRange(pos, pos + length)
        pos += length
        return bytes
    }

    private fun readList(captureKey: String?, depth: Int): BValue.List {
        pos++
        val values = mutableListOf<BValue>()
        while (pos < data.size && data[pos].toInt().toChar() != 'e') {
            values += readValue(captureKey, depth + 1)
            if (values.size > 100_000) error("liste bencode trop longue")
        }
        if (pos >= data.size) error("liste bencode non fermée")
        pos++
        return BValue.List(values)
    }

    private fun readDict(captureKey: String?, depth: Int): BValue.Dict {
        pos++
        val entries = mutableListOf<Pair<ByteArray, BValue>>()
        while (pos < data.size && data[pos].toInt().toChar() != 'e') {
            val key = readBytes()
            val capture = captureKey != null && depth == 0 && key.contentEquals(captureKey.toByteArray())
            val start = pos
            val value = readValue(null, depth + 1)
            if (capture) captured = data.copyOfRange(start, pos)
            entries += key to value
            if (entries.size > 100_000) error("dictionnaire bencode trop long")
        }
        if (pos >= data.size) error("dictionnaire bencode non fermé")
        pos++
        return BValue.Dict(entries)
    }
}

sealed class BValue {
    data class Int(val value: Long) : BValue()
    data class Bytes(val value: ByteArray) : BValue() {
        val text: String get() = value.toString(Charsets.UTF_8)
        override fun equals(other: Any?) = other is Bytes && value.contentEquals(other.value)
        override fun hashCode() = value.contentHashCode()
    }
    data class List(val value: kotlin.collections.List<BValue>) : BValue()
    data class Dict(val value: kotlin.collections.List<Pair<ByteArray, BValue>>) : BValue() {
        fun get(key: String): BValue? = value.firstOrNull { it.first.contentEquals(key.toByteArray()) }?.second
    }
}

fun bdecode(data: ByteArray, captureKey: String? = null): Pair<BValue, ByteArray?> {
    val decoder = Bencode(data)
    return decoder.parse(captureKey) to decoder.captured
}

fun bencode(value: BValue): ByteArray = when (value) {
    is BValue.Int -> "i${value.value}e".toByteArray()
    is BValue.Bytes -> "${value.value.size}:".toByteArray() + value.value
    is BValue.List -> "l".toByteArray() + value.value.fold(ByteArray(0)) { acc, item -> acc + bencode(item) } + "e".toByteArray()
    is BValue.Dict -> {
        val body = value.value.fold(ByteArray(0)) { acc, (key, item) ->
            acc + bencode(BValue.Bytes(key)) + bencode(item)
        }
        "d".toByteArray() + body + "e".toByteArray()
    }
}
