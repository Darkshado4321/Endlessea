package dev.endlesssea.app.ui.components

/**
 * Logique pure des surfaces (chantier D) : aucune dépendance Android/Compose,
 * testable en unitaire. Trois fiabilités qui manquaient aux écrans :
 *
 * 1. **Clés Lazy stables et uniques** — une extension peut renvoyer deux
 *    titres avec le même id (ou un id vide) dans la même rangée/grille ;
 *    `items(key = { it.id })` lève alors `IllegalArgumentException :
 *    Key... was already used` et l'écran entier tombe. [stableLazyKeys]
 *    rend des clés uniques déterministes sans masquer ni fusionner de titre.
 * 2. **Clé de cache mémoire image dimensionnée** — `memoryCacheKey(url)`
 *    seul faisait partager la même entrée Coil entre une vignette 52 dp et
 *    une bannière 900 dp : la grande réutilisait le bitmap flou de la petite
 *    (ou la petite gardait le bitmap énorme de la grande en mémoire).
 * 3. **Libellé d'accessibilité de carte unique et anti-spoiler** — le titre
 *    réel fuyait vers TalkBack via la description de l'image alors même que
 *    le voile « Spoiler » le masquait à l'écran, et la carte était lue en
 *    trois arrêts (image, titre, badges). Un seul libellé, spoiler-safe.
 */
object EsSurfaceLogic {

    /**
     * Clés uniques pour une liste Lazy, dans l'ordre d'entrée.
     *
     * - première occurrence : la clé brute (préfixée), inchangée — la
     *   mémoire de focus et l'état des items existants ne bougent pas ;
     * - doublons : suffixe `#2`, `#3`… en évitant toute collision avec une
     *   clé brute qui porterait déjà ce suffixe ;
     * - clé vide/blanche : repli positionnel `prefix:blank:<index>`.
     */
    fun stableLazyKeys(rawKeys: List<String>, prefix: String = ""): List<String> {
        if (rawKeys.isEmpty()) return emptyList()
        val used = HashSet<String>(rawKeys.size * 2)
        return rawKeys.mapIndexed { index, raw ->
            val trimmed = raw.trim()
            val base = when {
                trimmed.isEmpty() -> "$prefix:blank:$index"
                prefix.isEmpty() -> trimmed
                else -> "$prefix:$trimmed"
            }
            if (used.add(base)) {
                base
            } else {
                var occurrence = 2
                var candidate = "$base#$occurrence"
                while (!used.add(candidate)) {
                    occurrence++
                    candidate = "$base#$occurrence"
                }
                candidate
            }
        }
    }

    /**
     * Clé de cache mémoire Coil incluant la taille de décodage demandée.
     * Null si l'URL est absente (Coil retombe sur sa clé par défaut).
     * Les dimensions sont bornées pour qu'une valeur aberrante ne crée pas
     * une entrée de cache par pixel près.
     */
    fun imageMemoryCacheKey(url: String?, widthPx: Int, heightPx: Int): String? {
        val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val w = widthPx.coerceIn(1, 4096)
        val h = heightPx.coerceIn(1, 4096)
        return "$clean@${w}x$h"
    }

    /**
     * Libellé TalkBack unique d'une carte média.
     *
     * En mode spoiler, ni le titre ni le sous-titre (qui peut le contenir)
     * ne sont exposés : seul « Spoiler » + les faits non identifiants
     * (année, progression, hors-ligne) sont lus, comme à l'écran.
     * Les parties vides et les doublons exacts sont retirés ; la note est
     * formatée sans dépendre de la locale (`8.5/10`, jamais `8,5` ambigu
     * pour un lecteur d'écran réglé dans une autre langue).
     */
    fun cardAccessibilityLabel(
        title: String,
        spoiler: Boolean,
        subtitle: String? = null,
        year: Int? = null,
        rating: Double? = null,
        progress: Float? = null,
        offline: Boolean = false,
        originLabel: String? = null,
        spoilerLabel: String = "Spoiler",
        offlineLabel: String = "Hors ligne",
        progressLabel: (Int) -> String = { percent -> "Progression $percent %" },
    ): String {
        val parts = mutableListOf<String>()
        if (spoiler) {
            parts += spoilerLabel
        } else {
            title.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
            subtitle?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
        }
        year?.takeIf { it in 1800..2200 }?.let { parts += it.toString() }
        rating?.takeIf { it.isFinite() && it > 0.0 }?.let { note ->
            val clamped = note.coerceIn(0.0, 10.0)
            val rounded = Math.round(clamped * 10.0) / 10.0
            parts += if (rounded == rounded.toLong().toDouble()) {
                "${rounded.toLong()}/10"
            } else {
                "$rounded/10"
            }
        }
        progress?.takeIf { it.isFinite() && it > 0f }?.let { fraction ->
            val percent = (fraction.coerceIn(0f, 1f) * 100f).toInt().coerceIn(0, 100)
            if (percent > 0) parts += progressLabel(percent)
        }
        originLabel?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
        if (offline) parts += offlineLabel
        return parts.distinct().joinToString(", ")
    }

    /**
     * Fenêtre d'indicateurs de carrousel : au plus [maxDots] points, toujours
     * centrée sur la page courante quand il y a plus de pages que de points.
     * Avant, `repeat(minOf(size, 8))` ne montrait aucun point actif dès la
     * 9e page. Retourne les indices de pages représentés, dans l'ordre.
     */
    fun carouselIndicatorWindow(pageCount: Int, currentPage: Int, maxDots: Int = 8): List<Int> {
        if (pageCount <= 0 || maxDots <= 0) return emptyList()
        if (pageCount <= maxDots) return (0 until pageCount).toList()
        val current = currentPage.coerceIn(0, pageCount - 1)
        val start = (current - maxDots / 2).coerceIn(0, pageCount - maxDots)
        return (start until start + maxDots).toList()
    }
}
