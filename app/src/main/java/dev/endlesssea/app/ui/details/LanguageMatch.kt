package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.VideoLink

/** Fait correspondre une langue choisie, y compris hors français, au nom du serveur ou de la piste. */
object LanguageMatch {
    private val aliases = mapOf(
        "vf" to listOf("vf", "french", "français", "francais", "fr-fr", "truefrench"),
        "vfq" to listOf("vfq", "quebec", "fr-ca"),
        "vostfr" to listOf("vostfr", "french sub", "subfr"),
        "vo" to listOf("vo", "original", "japanese", "japonais"),
        "vosten" to listOf("vosten", "english", "anglais"),
        "en" to listOf("en", "eng", "english", "anglais", "vosten"),
        "ja" to listOf("ja", "jp", "jpn", "japanese", "japonais"),
        "es" to listOf("es", "spa", "spanish", "espagnol", "español", "vostes"),
        "de" to listOf("de", "ger", "german", "allemand", "deutsch", "vostde"),
        "pt" to listOf("pt", "por", "portuguese", "portugais", "português", "vostpt"),
        "it" to listOf("it", "ita", "italian", "italien", "vostit"),
        "ar" to listOf("ar", "ara", "arabic", "arabe", "vosta"),
        "zh" to listOf("zh", "chi", "chinese", "chinois"),
        "ko" to listOf("ko", "kor", "korean", "coréen", "coreen"),
        "ru" to listOf("ru", "rus", "russian", "russe"),
        "multi" to listOf("multi"),
    )

    fun neutral(code: String): Boolean = code.isBlank() || code == "auto" || code == "all"

    fun matches(preferred: String, link: VideoLink): Boolean {
        if (neutral(preferred)) return false
        if (link.audioLang.iso.equals(preferred, true)) return true
        val hay = buildString {
            append(link.server.lowercase())
            append(' ')
            append(link.audioLang.name.lowercase())
            link.subtitles.forEach {
                append(' ')
                append(it.lang.lowercase())
                append(' ')
                append(it.label.lowercase())
            }
        }
        val keys = aliases[preferred.lowercase()] ?: listOf(preferred.lowercase())
        return keys.any { token -> token.length >= 2 && hay.contains(token) }
    }

    fun rank(preferred: String, link: VideoLink): Int =
        if (!neutral(preferred) && matches(preferred, link)) 0 else 1

    /** Un badge ne doit pas découper un synopsis. Seul un libellé court reste une pastille. */
    fun shortBadge(text: String?): String? {
        val value = text?.trim().orEmpty()
        if (value.isEmpty() || value.length > 18) return null
        if (value.count { it == ' ' } > 2) return null
        return value
    }
}
