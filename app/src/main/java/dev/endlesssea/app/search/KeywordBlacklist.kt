package dev.endlesssea.app.search

import dev.endlesssea.core.identity.CanonicalIdentity

/**
 * §es-230 (tranche 3) — liste noire de mots-clés **locale**, logique pure.
 *
 * Un titre dont le titre normalisé contient un mot-clé bloqué (en mot entier
 * ou en expression) est masqué des résultats de recherche. Aucun envoi,
 * aucune liste par défaut : vide tant que l'utilisateur n'ajoute rien.
 * Le masquage est compté et affiché (« N résultat(s) masqué(s) »), jamais
 * silencieux, et réversible en retirant le mot-clé.
 */
object KeywordBlacklist {

    const val MAX_KEYWORDS: Int = 50
    const val MAX_KEYWORD_LENGTH: Int = 40

    /** Nettoie une saisie : trim, longueur bornée, doublon normalisé rejeté. */
    fun sanitize(raw: String, existing: List<String>): String? {
        val clean = raw.trim().take(MAX_KEYWORD_LENGTH)
        if (clean.length < 2) return null
        val normalized = CanonicalIdentity.normalizeTitle(clean)
        if (normalized.isEmpty()) return null
        if (existing.size >= MAX_KEYWORDS) return null
        if (existing.any { CanonicalIdentity.normalizeTitle(it) == normalized }) return null
        return clean
    }

    /**
     * Vrai si [title] contient un mot-clé bloqué. Comparaison sur titres
     * normalisés (accents/casse ignorés), en frontière de mot : bloquer
     * « air » ne masque pas « Akira ».
     */
    fun isBlocked(title: String, keywords: List<String>): Boolean {
        if (keywords.isEmpty()) return false
        val normalizedTitle = " ${CanonicalIdentity.normalizeTitle(title)} "
        if (normalizedTitle.isBlank()) return false
        return keywords.any { keyword ->
            val needle = CanonicalIdentity.normalizeTitle(keyword)
            needle.isNotEmpty() && normalizedTitle.contains(" $needle ")
        }
    }

    /** Sépare résultats visibles et nombre masqué (jamais de perte silencieuse). */
    fun <T> partition(
        items: List<T>,
        keywords: List<String>,
        titleOf: (T) -> String,
    ): Pair<List<T>, Int> {
        if (keywords.isEmpty()) return items to 0
        val visible = items.filterNot { isBlocked(titleOf(it), keywords) }
        return visible to (items.size - visible.size)
    }
}
