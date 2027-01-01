package dev.endlesssea.core.text

/**
 * §noms-deformes — Décodage des entités HTML, partagé par tous les modules.
 *
 * Les sites écrivent apostrophes et accents sous forme d'entités
 * (`L&#39;Attaque des Titans`, `Fr&eacute;re`, `Tom &amp ; Jerry`). Ce
 * décodeur vivait dans `extensions-loader`, en `internal`: inaccessible
 * depuis `app`. Quatre endroits de `app` avaient donc réimplémenté un
 * décodage à la main — chacun avec un sous-ensemble différent d'entités, et
 * tous avec le même défaut d'ordre.
 *
 * **Le piège de l'ordre.** Une chaîne de `replace` qui traite `&amp;` en
 * premier décode deux fois : `&amp;lt;` devient `&lt;`, puis `<`. Un texte
 * qui voulait afficher littéralement « &lt ; » se transforme en balise. Un
 * décodeur correct lit les entités en **une seule passe** — ce que fait
 * la regex ci-dessous — et la question de l'ordre ne se pose plus.
 *
 * Le décodage est volontairement tolérant : une entité inconnue est laissée
 * telle quelle plutôt que supprimée, pour ne jamais perdre de caractère.
 */
object HtmlEntities {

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
