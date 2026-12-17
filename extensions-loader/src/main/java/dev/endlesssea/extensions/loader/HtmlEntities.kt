package dev.endlesssea.extensions.loader

/**
 * §noms-deformes — Décodage des entités HTML pour tout texte venant d'une extension.
 *
 * Les sites écrivent les apostrophes et les accents sous forme d'entités
 * (`L&#39;Attaque des Titans`, `Fr&eacute;re`, `Tom &amp; Jerry`). Jusqu'ici ces
 * textes étaient affichés bruts : titres et synopsis apparaissaient truffés de
 * `&#39;` et `&amp;`. On décode une fois, au point d'entrée du moteur
 * d'extensions, pour que toute l'application reçoive du texte propre.
 *
 * Le décodage est volontairement tolérant : une entité inconnue est laissée
 * telle quelle plutôt que supprimée, pour ne jamais perdre de caractère.
 */
internal object HtmlEntities {

    private val NAMED = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "nbsp" to "\u00A0", "shy" to "", "laquo" to "«", "raquo" to "»",
        "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”",
        "hellip" to "…", "mdash" to "—", "ndash" to "–", "middot" to "·",
        "bull" to "•", "deg" to "°", "euro" to "€", "pound" to "£", "yen" to "¥",
        "copy" to "©", "reg" to "®", "trade" to "™", "times" to "×", "divide" to "÷",
        "agrave" to "à", "acirc" to "â", "aelig" to "æ", "ccedil" to "ç",
        "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "euml" to "ë",
        "icirc" to "î", "iuml" to "ï", "ocirc" to "ô", "oelig" to "œ",
        "ugrave" to "ù", "ucirc" to "û", "uuml" to "ü", "ntilde" to "ñ",
        "Agrave" to "À", "Acirc" to "Â", "AElig" to "Æ", "Ccedil" to "Ç",
        "Eacute" to "É", "Egrave" to "È", "Ecirc" to "Ê", "Euml" to "Ë",
        "Icirc" to "Î", "Iuml" to "Ï", "Ocirc" to "Ô", "OElig" to "Œ",
        "Ugrave" to "Ù", "Ucirc" to "Û", "Uuml" to "Ü", "Ntilde" to "Ñ",
    )

    private val ENTITY = Regex("&(#[xX]?[0-9a-fA-F]+|[a-zA-Z][a-zA-Z0-9]{1,31});")

    /** Décode les entités HTML d'un texte ; `null` et vide passent sans bruit. */
    fun decode(raw: String?): String? {
        if (raw.isNullOrEmpty()) return raw
        if ('&' !in raw) return raw
        return ENTITY.replace(raw) { m ->
            val body = m.groupValues[1]
            when {
                body.startsWith("#x", true) ->
                    body.drop(2).toIntOrNull(16)?.takeIf { it in 1..0x10FFFF }
                        ?.let { String(Character.toChars(it)) } ?: m.value
                body.startsWith("#") ->
                    body.drop(1).toIntOrNull()?.takeIf { it in 1..0x10FFFF }
                        ?.let { String(Character.toChars(it)) } ?: m.value
                else -> NAMED[body] ?: m.value
            }
        }
    }

    /** Variante non nulle, pour les champs obligatoires comme le titre. */
    fun decodeRequired(raw: String): String = decode(raw) ?: raw
}
