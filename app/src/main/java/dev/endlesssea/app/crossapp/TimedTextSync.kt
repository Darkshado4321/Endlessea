package dev.endlesssea.app.crossapp

/**
 * §chantier K — paroles synchronisées → sous-titres navigables.
 * Vérifié dans la référence `ui/component/Lyrics.kt`: ligne courante
 * retrouvée depuis la position, défilement auto centré, aperçu pendant
 * le scrub sans perdre la ligne courante, tap sur une ligne pour y
 * aller, progression mot à mot. Transposé aux sous-titres d'EndlessSea :
 * panneau « texte » où l'on suit, cherche et tape une réplique pour
 * sauter à ce moment — très utile pour retrouver une scène, apprendre
 * une langue, ou recaler des sous-titres décalés.
 *
 * Logique pure, non branchée. L'appelant fournit les cues déjà parsées
 * par le lecteur existant ; aucun nouveau format de sous-titres.
 */

data class TimedLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    /** Traduction optionnelle affichée sous la ligne (double sous-titre). */
    val translation: String? = null,
)

/**
 * Index trié de lignes. Recherche binaire (la référence fait un balayage
 * linéaire ; avec des milliers de cues on fait mieux, idée transposée
 * pas code copié).
 */
class TimedTextIndex(lines: List<TimedLine>) {
    val lines: List<TimedLine> = lines
        .filter { it.text.isNotBlank() }
        .sortedBy { it.startMs }

    val size: Int get() = lines.size
    fun isEmpty(): Boolean = lines.isEmpty()

    /**
     * Index de la ligne active à [positionMs] compte tenu du décalage
     * utilisateur [offsetMs] (positif = sous-titres en retard, on avance
     * la recherche). -1 avant la première ligne. Pendant un silence entre
     * deux répliques, on reste sur la dernière ligne commencée jusqu'à
     * [holdMs] après sa fin, puis -1 (rien à surligner).
     */
    fun activeIndex(positionMs: Long, offsetMs: Long = 0L, holdMs: Long = 1_500L): Int {
        if (lines.isEmpty()) return -1
        val t = positionMs + offsetMs
        var lo = 0
        var hi = lines.lastIndex
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (lines[mid].startMs <= t) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (found < 0) return -1
        val line = lines[found]
        val nextStart = lines.getOrNull(found + 1)?.startMs ?: Long.MAX_VALUE
        return if (t <= maxOf(line.endMs + holdMs, minOf(nextStart, line.endMs + holdMs))) found else -1
    }

    /** Progression 0..1 dans la ligne (surlignage progressif façon karaoké). */
    fun lineProgress(index: Int, positionMs: Long, offsetMs: Long = 0L): Float {
        val line = lines.getOrNull(index) ?: return 0f
        val span = (line.endMs - line.startMs).coerceAtLeast(1L)
        return ((positionMs + offsetMs - line.startMs).toFloat() / span).coerceIn(0f, 1f)
    }

    /** Fenêtre autour de la ligne active pour un affichage compact. */
    fun window(activeIndex: Int, before: Int = 2, after: Int = 3): List<Pair<Int, TimedLine>> {
        if (lines.isEmpty()) return emptyList()
        val center = if (activeIndex < 0) 0 else activeIndex
        val from = (center - before).coerceAtLeast(0)
        val to = (center + after).coerceAtMost(lines.lastIndex)
        return (from..to).map { it to lines[it] }
    }

    /** Cible de seek quand on tape une ligne (léger recul pour le contexte). */
    fun seekTargetMs(index: Int, offsetMs: Long = 0L, leadInMs: Long = 250L): Long? {
        val line = lines.getOrNull(index) ?: return null
        return (line.startMs - offsetMs - leadInMs).coerceAtLeast(0L)
    }

    /** Recherche de réplique (insensible casse/accents simples) → index. */
    fun search(query: String, fromIndex: Int = 0): List<Int> {
        val q = fold(query.trim())
        if (q.isEmpty()) return emptyList()
        val hits = lines.indices.filter { fold(lines[it].text).contains(q) }
        if (hits.isEmpty()) return emptyList()
        val (after, before) = hits.partition { it >= fromIndex }
        return after + before
    }

    /** Répétition A-B d'une réplique (apprentissage) : bornes de boucle. */
    fun loopBounds(index: Int, padMs: Long = 300L): LongRange? {
        val line = lines.getOrNull(index) ?: return null
        return (line.startMs - padMs).coerceAtLeast(0L)..(line.endMs + padMs)
    }

    companion object {
        // §optimisation-vitesse : Regex pré-compilés une fois. [fold] est
        // appelé très fréquemment (indexation, recherche) — avant, le
        // motif était reconstruit à chaque appel.
        private val reCombiningMarks = Regex("""\p{Mn}+""")

        fun fold(s: String): String {
            val n = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
            return n.replace(reCombiningMarks, "")
        }
    }
}

/**
 * Calibrage du décalage par tapotements : l'utilisateur tape quand il
 * entend le début d'une réplique affichée ; on prend la médiane des
 * écarts (robuste aux tapotements ratés), bornée à ±10 s.
 * Répond au signalement de Lea : des réglages qui agissent vraiment,
 * avec un retour chiffré plutôt qu'un curseur à l'aveugle.
 */
class SubtitleOffsetCalibrator(private val maxSamples: Int = 9) {
    private val deltas = mutableListOf<Long>()

    val sampleCount: Int get() = deltas.size

    /** [lineStartMs] début affiché, [tappedAtMs] position réelle au tap. */
    fun addSample(lineStartMs: Long, tappedAtMs: Long): Long? {
        val delta = tappedAtMs - lineStartMs
        if (delta !in -15_000L..15_000L) return currentOffsetMs()
        deltas += delta
        while (deltas.size > maxSamples) deltas.removeAt(0)
        return currentOffsetMs()
    }

    fun currentOffsetMs(): Long? {
        if (deltas.isEmpty()) return null
        val sorted = deltas.sorted()
        val median = if (sorted.size % 2 == 1) sorted[sorted.size / 2]
        else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
        return median.coerceIn(-10_000L, 10_000L)
    }

    /** Confiance simple : dispersion faible + assez d'échantillons. */
    fun confidence(): Float {
        if (deltas.size < 2) return 0f
        val spread = (deltas.max() - deltas.min()).toFloat()
        val base = (deltas.size / 5f).coerceAtMost(1f)
        return (base * (1f - (spread / 4_000f).coerceIn(0f, 1f))).coerceIn(0f, 1f)
    }

    fun reset() = deltas.clear()
}

/**
 * État d'aperçu pendant le scrub (idée de référence `deferredCurrentLineIndex`
 * + `lastPreviewTime`) : pendant qu'on fait défiler le texte à la main,
 * le défilement auto se met en pause puis reprend après un délai, sans
 * saut brutal.
 */
data class TimedTextScrollState(
    val userBrowsingUntilMs: Long = 0L,
    val resumeDelayMs: Long = 4_000L,
) {
    fun onUserScroll(nowMs: Long): TimedTextScrollState =
        copy(userBrowsingUntilMs = nowMs + resumeDelayMs)

    fun shouldAutoScroll(nowMs: Long): Boolean = nowMs >= userBrowsingUntilMs

    /** Bouton « revenir à la réplique en cours » visible seulement si utile. */
    fun showReturnToCurrent(nowMs: Long, activeIndex: Int, firstVisibleIndex: Int): Boolean =
        activeIndex >= 0 && !shouldAutoScroll(nowMs) &&
            kotlin.math.abs(activeIndex - firstVisibleIndex) > 3
}
