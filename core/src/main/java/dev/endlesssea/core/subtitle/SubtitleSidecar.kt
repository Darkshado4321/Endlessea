package dev.endlesssea.core.subtitle

/** Subtitle or extra audio file stored next to a download. No secrets, only public URLs or local URIs. */
data class SidecarTrack(
    val url: String,
    val lang: String = "",
    val label: String = "",
    val format: String = "UNKNOWN",
)

fun encodeSidecars(tracks: List<SidecarTrack>): String {
    if (tracks.isEmpty()) return "[]"
    return tracks.joinToString(",", "[", "]") { track ->
        """{"url":"${esc(track.url)}","lang":"${esc(track.lang)}","label":"${esc(track.label)}","format":"${esc(track.format)}"}"""
    }
}

/**
 * Lecture tolérante mais exacte : l'ancien découpage par expression
 * régulière perdait toute piste dont le libellé contenait une accolade,
 * et le déséchappement en deux passes corrompait les séquences `\\"`.
 * Ici, balayage caractère par caractère en respectant les chaînes JSON.
 */
fun decodeSidecars(json: String): List<SidecarTrack> {
    val out = mutableListOf<SidecarTrack>()
    var i = 0
    while (i < json.length) {
        if (json[i] != '{') {
            i++
            continue
        }
        val fields = linkedMapOf<String, String>()
        i++
        var closed = false
        while (i < json.length) {
            while (i < json.length && (json[i].isWhitespace() || json[i] == ',')) i++
            if (i >= json.length) break
            if (json[i] == '}') {
                closed = true
                i++
                break
            }
            val (key, afterKey) = readJsonString(json, i) ?: break
            i = afterKey
            while (i < json.length && (json[i].isWhitespace() || json[i] == ':')) i++
            val (value, afterValue) = readJsonString(json, i) ?: break
            i = afterValue
            fields[key] = value
        }
        if (closed) {
            fields["url"]?.takeIf { it.isNotBlank() }?.let { url ->
                out += SidecarTrack(
                    url = url,
                    lang = fields["lang"].orEmpty(),
                    label = fields["label"].orEmpty(),
                    format = fields["format"]?.ifBlank { "UNKNOWN" } ?: "UNKNOWN",
                )
            }
        }
    }
    return out
}

/** Lit une chaîne JSON à partir de [start]; renvoie valeur et index suivant. */
private fun readJsonString(json: String, start: Int): Pair<String, Int>? {
    if (start >= json.length || json[start] != '"') return null
    val sb = StringBuilder()
    var i = start + 1
    while (i < json.length) {
        val c = json[i]
        when {
            c == '"' -> return sb.toString() to (i + 1)
            c == '\\' && i + 1 < json.length -> {
                when (val e = json[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'b' -> { sb.append('\b'); i += 2 }
                    'f' -> { sb.append('\u000C'); i += 2 }
                    'u' -> {
                        val hex = json.substring(i + 2, minOf(i + 6, json.length))
                        val code = hex.toIntOrNull(16)
                        if (code != null && hex.length == 4) {
                            sb.append(code.toChar()); i += 6
                        } else {
                            sb.append(e); i += 2
                        }
                    }
                    else -> { sb.append(e); i += 2 }
                }
            }
            else -> { sb.append(c); i++ }
        }
    }
    return null
}

fun sidecarFileName(videoName: String, role: String, extension: String): String {
    val stem = videoName.removeSuffix(".part").substringBeforeLast('.').ifBlank { "video" }
    val safeRole = role.lowercase().replace(Regex("""[^a-z0-9]+"""), "-").trim('-').ifBlank { "sub" }
    val ext = extension.lowercase().removePrefix(".").ifBlank { "vtt" }
    val suffix = ".$safeRole.$ext"
    // Tronquer la tige, jamais le suffixe : un nom coupé à 140 caractères
    // perdait son extension et le sidecar n'était plus reconnu à la lecture.
    val maxStem = (140 - suffix.length).coerceAtLeast(1)
    return stem.take(maxStem).trimEnd('.', ' ').ifBlank { "video" } + suffix
}

private fun esc(value: String): String = buildString(value.length) {
    for (c in value) {
        when (c) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
        }
    }
}
