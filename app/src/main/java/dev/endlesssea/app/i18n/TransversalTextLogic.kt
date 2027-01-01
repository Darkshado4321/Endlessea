package dev.endlesssea.app.i18n

/**
 * Tranche 15, chantier F : logique pure des textes transversaux.
 *
 * Trois bugs de mots corrigés ici, pour tous les écrans, sans toucher
 * aux écrans eux-mêmes :
 * 1. Pluriels « (s) » : quand le nombre est dans la même phrase
 *    (« 3 épisode(s) hors-ligne »), la forme est choisie selon le nombre
 *    le plus proche avant le mot, en français comme en anglais.
 *    Sans nombre dans la phrase, « (s) » est conservé : le compteur est
 *    alors concaténé hors de `t()` et deviner l'accord serait faux une
 *    fois sur deux (voir [tn] pour ces appels).
 * 2. Gabarits interpolés : `Tout reprendre (N)` ne pouvait jamais
 *    matcher une clé de dictionnaire ; les gabarits § de
 *    [transversalTemplates] le permettent.
 * 3. Compteur en préfixe/suffixe : « 3 résultat(s)… » et « … (3) »
 *    retombent sur la traduction du reste de la phrase.
 */
internal object TransversalTextLogic {

    private val pluralMarker = Regex("""([\p{L}]+)\(s\)""")
    private val number = Regex("""\d+""")
    private val leadingCount = Regex("""^(\d+)\s+(.*)$""", RegexOption.DOT_MATCHES_ALL)
    private val trailingCount = Regex("""^(.*)\s\((\d+)\)$""", RegexOption.DOT_MATCHES_ALL)

    /** Mots où « (s) » n'est pas un pluriel (http(s), https…). */
    private val notPlural = setOf("http", "https")

    /**
     * Choisit singulier/pluriel pour chaque « mot(s) » selon le dernier
     * nombre vu avant lui dans la phrase. Sans nombre : inchangé.
     */
    fun resolvePlurals(text: String, english: Boolean): String {
        if (!text.contains("(s)")) return text
        val out = StringBuilder()
        var lastCount: Int? = null
        var pos = 0
        // Parcours fusionné nombres + marqueurs, dans l'ordre du texte.
        val tokens = (number.findAll(text).map { it.range.first to it } +
            pluralMarker.findAll(text).map { it.range.first to it })
            .sortedBy { it.first }
        for ((start, match) in tokens) {
            if (start < pos) continue
            out.append(text, pos, start)
            val word = match.groupValues.getOrNull(1)
            if (word == null) {
                lastCount = match.value.toIntOrNull()
                out.append(match.value)
            } else if (word.lowercase() in notPlural || lastCount == null) {
                out.append(match.value)
            } else {
                out.append(pluralForm(word, lastCount, english))
            }
            pos = match.range.last + 1
        }
        out.append(text, pos, text.length)
        return out.toString()
    }

    private fun pluralForm(word: String, count: Int, english: Boolean): String {
        val plural = if (english) count != 1 else count > 1
        if (!plural) return word
        if (english) {
            val lower = word.lowercase()
            return when {
                lower.endsWith("y") && lower.length > 1 &&
                    lower[lower.length - 2] !in "aeiou" ->
                    word.dropLast(1) + "ies"
                lower.endsWith("s") || lower.endsWith("x") ||
                    lower.endsWith("ch") || lower.endsWith("sh") -> word + "es"
                else -> word + "s"
            }
        }
        val lower = word.lowercase()
        return if (lower.endsWith("s") || lower.endsWith("x") || lower.endsWith("z")) {
            word
        } else {
            word + "s"
        }
    }

    /**
     * Apparie [text] à un gabarit français § et réinjecte les segments
     * capturés dans le gabarit anglais. Null si aucun gabarit ne colle.
     * Le gabarit au préfixe littéral le plus long gagne (plus spécifique).
     */
    fun applyTemplate(
        text: String,
        templates: List<Pair<String, String>>,
    ): String? {
        var best: Pair<Int, String>? = null
        for ((frTemplate, enTemplate) in templates) {
            val parts = frTemplate.split("§")
            if (parts.size < 2) continue
            val captures = matchParts(text, parts) ?: continue
            val enParts = enTemplate.split("§")
            if (enParts.size != parts.size) continue
            val built = StringBuilder(enParts[0])
            captures.forEachIndexed { i, capture ->
                built.append(capture).append(enParts[i + 1])
            }
            val specificity = parts[0].length
            if (best == null || specificity > best.first) {
                best = specificity to built.toString()
            }
        }
        return best?.second
    }

    private fun matchParts(text: String, parts: List<String>): List<String>? {
        if (!text.startsWith(parts[0])) return null
        if (!text.endsWith(parts.last())) return null
        val captures = mutableListOf<String>()
        var pos = parts[0].length
        for (i in 1 until parts.size) {
            val literal = parts[i]
            if (i == parts.size - 1) {
                val end = text.length - literal.length
                if (end < pos) return null
                captures += text.substring(pos, end)
            } else {
                val idx = text.indexOf(literal, pos)
                if (idx < 0) return null
                captures += text.substring(pos, idx)
                pos = idx + literal.length
            }
        }
        // Un segment vide ou démesuré signale un faux appariement.
        if (captures.any { it.isEmpty() || it.length > 120 }) return null
        return captures
    }

    /** « 3 résultat(s)… » → compteur + reste, si le reste est traduisible. */
    fun splitLeadingCount(text: String): Pair<Int, String>? {
        val m = leadingCount.matchEntire(text) ?: return null
        val count = m.groupValues[1].toIntOrNull() ?: return null
        return count to m.groupValues[2]
    }

    /** « Tout reprendre (3) » → base + compteur. */
    fun splitTrailingCount(text: String): Pair<String, Int>? {
        val m = trailingCount.matchEntire(text) ?: return null
        val count = m.groupValues[2].toIntOrNull() ?: return null
        return m.groupValues[1] to count
    }
}

/**
 * Forme comptée prête à brancher là où le compteur est concaténé hors
 * de `t()` : `tn(n, "résultat", "résultats")` rend « 3 résultats » en
 * français et la traduction du fragment en anglais, accordée.
 * Le fragment anglais est cherché sous la clé « singulier(s) » puis
 * « singulier », comme dans les appels existants.
 */
fun tn(count: Int, singularFr: String, pluralFr: String): String {
    val lang = AppText.languageFlow.value
    if (lang == "fr") {
        return "$count ${if (count > 1) pluralFr else singularFr}"
    }
    val fragment = AppText.tr("$singularFr(s)").takeIf { it != "$singularFr(s)" }
        ?: AppText.tr(singularFr)
    val resolved = TransversalTextLogic.resolvePlurals(
        "$count $fragment",
        english = true,
    )
    return resolved
}
