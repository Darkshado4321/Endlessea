package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `shared/src/commonMain/kotlin/Ambient.kt` — image demandée bien plus
 * grande que l'écran ramenée à 1080 de large ; miniature WordPress
 * `cover-175x238.jpg` / Jetpack `?resize=165,225` remontée à l'originale) —
 * **URL d'artwork assainies**.
 *
 * Les extensions natives renvoient des affiches tantôt minuscules (floues
 * en plein écran), tantôt démesurées (lentes, mémoire). Ces transformations
 * pures d'URL, prudentes et réversibles par l'appelant (essayer l'URL
 * améliorée, retomber sur l'originale en cas d'échec), améliorent cartes et
 * fonds sans toucher au réseau ici.
 */
object ArtworkUrl {

    private val largeurDemandee = Regex("""@w=(\d{4,})(?=$|[&,_?])""")
    private val tailleWordPress = Regex("""-(\d{2,4})x\d{2,4}(?=\.(?:jpe?g|png|webp|avif)(?:$|\?))""", RegexOption.IGNORE_CASE)
    private val tailleJetpack = Regex("""[?&]((?:resize|fit)=\d+(?:,|%2C)\d+)""", RegexOption.IGNORE_CASE)

    /**
     * Ramène une image demandée absurdement grande (`@w=3840`) à
     * [largeurMax] de large. `null` si rien à changer.
     */
    fun reduireTropGrande(url: String, largeurMax: Int = 1080): String? {
        val match = largeurDemandee.find(url) ?: return null
        val largeur = match.groupValues[1].toIntOrNull() ?: return null
        if (largeur <= largeurMax) return null
        return url.replaceRange(match.range, "@w=$largeurMax")
    }

    /**
     * Remonte une miniature à son image d'origine quand l'URL le dit :
     * WordPress `cover-175x238.jpg` → `cover.jpg` (seulement si la miniature
     * fait ≤ 500 px de large, sinon c'est peut-être un vrai fichier),
     * Jetpack `?resize=165,225` → `w=720`. Jamais un GIF (animé, lourd).
     * `null` si aucun motif reconnu.
     */
    fun remonterMiniature(url: String): String? {
        if (url.contains(".gif", ignoreCase = true)) return null
        tailleJetpack.find(url)?.let { match ->
            if (url.contains(".wp.com/")) {
                return url.replaceRange(match.groups[1]!!.range, "w=720")
            }
        }
        val wp = tailleWordPress.find(url) ?: return null
        val largeur = wp.groupValues[1].toIntOrNull() ?: return null
        if (largeur > 500) return null
        return url.removeRange(wp.range)
    }

    /**
     * URL à essayer, dans l'ordre : améliorée d'abord (réduite si démesurée,
     * remontée si miniature), originale en repli. Jamais de doublon.
     */
    fun urlsAEssayer(url: String): List<String> {
        if (url.isBlank()) return emptyList()
        val amelioree = reduireTropGrande(url) ?: remonterMiniature(url)
        return listOfNotNull(amelioree, url).distinct()
    }
}
