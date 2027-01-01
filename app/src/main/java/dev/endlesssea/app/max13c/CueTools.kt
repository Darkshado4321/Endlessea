package dev.endlesssea.app.max13c

import dev.endlesssea.player.SubtitleCue
import java.text.Normalizer

/**
 * Chantier C (13) — outils répliques : navigation, recherche, boucle,
 * pause-dialogue, qualité de lecture. Logique pure sur les répliques déjà
 * parsées par [dev.endlesssea.player.SubtitleCueParser] (pistes externes
 * lisibles). Les pistes intégrées à la vidéo n'exposent pas leur liste de
 * répliques via Media3 : l'UI le dit au lieu de promettre.
 *
 * Tous les temps sont en ms « piste » ; l'appelant applique le délai de
 * synchro courant ([shifted]) pour comparer à la position de lecture.
 */
object CueTools {

    // §optimisation-vitesse : Regex pré-compilés une fois. [fold] est
    // appelé pour chaque cue de sous-titre (recherche en boucle).
    private val reCombiningMarks = Regex("""\p{Mn}+""")

    /** Réplique active à [positionMs] (délai déjà appliqué par l'appelant). */
    fun cueAt(cues: List<SubtitleCue>, positionMs: Long): SubtitleCue? =
        cues.lastOrNull { positionMs in it.startMs until it.endMs }

    /** Index de la réplique active ou de la dernière commencée, -1 si aucune. */
    fun indexAt(cues: List<SubtitleCue>, positionMs: Long): Int =
        cues.indexOfLast { it.startMs <= positionMs }

    /**
     * Cible « réplique précédente » : si on est bien avancé dans la réplique
     * courante (> 1,2 s), on la rejoue ; sinon on va à la précédente.
     * (Comportement des lecteurs d'apprentissage type mpv/la référence.)
     */
    fun previousTargetMs(cues: List<SubtitleCue>, positionMs: Long): Long? {
        if (cues.isEmpty()) return null
        val idx = indexAt(cues, positionMs)
        if (idx < 0) return cues.first().startMs
        val current = cues[idx]
        return if (positionMs - current.startMs > 1_200L) {
            current.startMs
        } else {
            cues.getOrNull(idx - 1)?.startMs ?: current.startMs
        }
    }

    /** Cible « réplique suivante », null si on est sur la dernière. */
    fun nextTargetMs(cues: List<SubtitleCue>, positionMs: Long): Long? {
        val idx = indexAt(cues, positionMs)
        return cues.getOrNull(idx + 1)?.startMs
    }

    /** Cible « rejouer cette réplique » (début de la réplique courante). */
    fun replayTargetMs(cues: List<SubtitleCue>, positionMs: Long): Long? {
        val idx = indexAt(cues, positionMs)
        return cues.getOrNull(idx)?.startMs ?: cues.firstOrNull()?.startMs
    }

    /** Plage de boucle de la réplique courante, bornes incluses. */
    fun loopRange(cues: List<SubtitleCue>, positionMs: Long): LongRange? {
        val idx = indexAt(cues, positionMs)
        val cue = cues.getOrNull(idx) ?: return null
        if (cue.endMs <= cue.startMs) return null
        return cue.startMs..cue.endMs
    }

    /**
     * Boucle active : faut-il revenir au début ? Oui si la position a dépassé
     * la fin (+ marge) sans seek volontaire loin devant (au-delà de
     * [escapeMs] après la fin, l'utilisateur a cherché ailleurs : on lâche).
     */
    fun shouldLoopBack(positionMs: Long, range: LongRange, escapeMs: Long = 10_000L): Boolean =
        positionMs > range.last + 150L && positionMs <= range.last + escapeMs

    /**
     * Pause-dialogue (apprentissage) : pause à la fin de la réplique en
     * cours de lecture. Ne déclenche que si on vient de traverser la fin
     * (fenêtre [windowMs]) et que cette réplique n'a pas déjà pausé.
     */
    fun dialoguePauseCue(
        cues: List<SubtitleCue>,
        positionMs: Long,
        lastPausedCueStartMs: Long?,
        windowMs: Long = 600L,
    ): SubtitleCue? {
        val idx = indexAt(cues, positionMs)
        val cue = cues.getOrNull(idx) ?: return null
        if (cue.startMs == lastPausedCueStartMs) return null
        return if (positionMs in cue.endMs..(cue.endMs + windowMs)) cue else null
    }

    /** Recherche tolérante accents/casse dans les répliques, bornée. */
    fun search(cues: List<SubtitleCue>, query: String, limit: Int = 30): List<SubtitleCue> {
        val needle = fold(query.trim())
        if (needle.length < 2) return emptyList()
        return cues.asSequence()
            .filter { fold(it.text).contains(needle) }
            .take(limit.coerceIn(1, 100))
            .toList()
    }

    internal fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(reCombiningMarks, "")
            .lowercase()

    /** Déplace les répliques du délai de synchro (positif = plus tard). */
    fun shifted(cues: List<SubtitleCue>, delayMs: Long): List<SubtitleCue> =
        if (delayMs == 0L) cues
        else cues.map {
            it.copy(
                startMs = (it.startMs + delayMs).coerceAtLeast(0L),
                endMs = (it.endMs + delayMs).coerceAtLeast(0L),
            )
        }

    // ------------------------------------------------------------------
    // Qualité de lecture d'une piste (honnête, locale, sans réseau)
    // ------------------------------------------------------------------

    data class Quality(
        val cueCount: Int,
        /** Caractères/seconde médian approximé (moyenne bornée). */
        val avgCharsPerSecond: Double,
        /** Répliques trop rapides à lire (> 21 cps, seuil usuel sous-titrage). */
        val tooFastCount: Int,
        /** Répliques qui se chevauchent. */
        val overlapCount: Int,
        /** Plus long silence entre répliques, ms. */
        val longestGapMs: Long,
        /** Verdict affichable : "lisible", "dense", "très dense", "vide". */
        val verdict: String,
    )

    fun quality(cues: List<SubtitleCue>): Quality {
        if (cues.isEmpty()) return Quality(0, 0.0, 0, 0, 0L, "vide")
        var cpsSum = 0.0
        var tooFast = 0
        var overlaps = 0
        var longestGap = 0L
        cues.forEachIndexed { i, cue ->
            val durSec = ((cue.endMs - cue.startMs).coerceAtLeast(1L)) / 1000.0
            val cps = cue.text.replace("\n", " ").length / durSec
            cpsSum += cps.coerceAtMost(60.0)
            if (cps > 21.0) tooFast++
            val next = cues.getOrNull(i + 1)
            if (next != null) {
                if (next.startMs < cue.endMs) overlaps++
                longestGap = maxOf(longestGap, next.startMs - cue.endMs)
            }
        }
        val avg = cpsSum / cues.size
        val verdict = when {
            avg <= 15.0 -> "lisible"
            avg <= 20.0 -> "dense"
            else -> "très dense"
        }
        return Quality(cues.size, avg, tooFast, overlaps, longestGap, verdict)
    }
}
