package dev.endlesssea.core.text

/** Text received from extensions and public metadata, made safe for plain UI labels. */
object DisplayText {
    private val BREAKS = Regex("(?i)<(?:br\\s*/?|/p|/div|/li)\\s*>")
    private val TAGS = Regex("(?s)<[^>]*>")
    private val COMMENTS = Regex("(?s)<!--.*?-->")
    private val SCRIPT_STYLE = Regex("(?is)<(script|style)[^>]*>.*?</\\1\\s*>")
    private val MANY_LINES = Regex("\\n[\\t ]*\\n(?:[\\t ]*\\n)+")
    private val HORIZONTAL_SPACE = Regex("[\\t\\x0B\\f\\r ]+")

    /** Converts HTML-ish source text to readable plain text without interpreting markup. */
    fun plain(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val withoutMarkup = raw
            .replace(SCRIPT_STYLE, "")
            .replace(COMMENTS, "")
            .replace(BREAKS, "\n")
            .replace(TAGS, "")
        return HtmlEntities.decodeRequired(withoutMarkup)
            .lineSequence()
            .joinToString("\n") { HORIZONTAL_SPACE.replace(it, " ").trim() }
            .replace(MANY_LINES, "\n\n")
            .trim()
    }
}
