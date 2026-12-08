package dev.endlesssea.app.ui.details

import dev.endlesssea.app.downloads.MultiLanguageMatcher
import dev.endlesssea.extensions.api.model.VideoLink

/** Fait correspondre une langue choisie, y compris hors français, au nom du serveur ou de la piste. */
object LanguageMatch {
    fun neutral(code: String): Boolean = MultiLanguageMatcher.isNeutral(code)

    fun matches(preferred: String, link: VideoLink): Boolean =
        MultiLanguageMatcher.matches(preferred, link)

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
