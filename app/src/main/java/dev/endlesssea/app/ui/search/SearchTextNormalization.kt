package dev.endlesssea.app.ui.search

import java.text.Normalizer

/**
 * Normalisation commune des recherches locales.
 *
 * Les accents latins sont ignorés, mais les signes combinés indispensables à
 * d'autres écritures (par exemple le dakuten japonais) sont conservés. Une
 * suppression globale de `Mn` transformait « ベンジャーズ » en
 * « ヘンシャース » et rendait les recherches non latines incorrectes.
 */
internal fun normalizeSearchText(value: String): String {
    val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
    val withoutLatinMarks = buildString(decomposed.length) {
        var previousBaseScript: Character.UnicodeScript? = null
        decomposed.forEach { char ->
            val type = Character.getType(char)
            val combining = type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            if (!combining) {
                append(char)
                if (char.isLetter()) previousBaseScript = Character.UnicodeScript.of(char.code)
            } else if (previousBaseScript != Character.UnicodeScript.LATIN) {
                append(char)
            }
        }
    }
    // Recomposer avant de filtrer la ponctuation : les dakuten conservés sont
    // encore des marques combinées en NFD et seraient sinon pris pour des
    // séparateurs par le filtre lettres/chiffres.
    val searchable = Normalizer.normalize(withoutLatinMarks, Normalizer.Form.NFC)
        .lowercase()
        .replace("[^\\p{L}\\p{N}]+".toRegex(), " ")
        .trim()
        .replace("\\s+".toRegex(), " ")
    return Normalizer.normalize(searchable, Normalizer.Form.NFC)
}
