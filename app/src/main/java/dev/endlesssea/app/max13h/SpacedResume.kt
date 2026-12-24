package dev.endlesssea.app.max13h

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * §chantier H (inédit transverse) — Reprise espacée.
 *
 * Idée transposée, au niveau du principe, de la répétition espacée des
 * apps de cartes mémoire open source : plus la pause a été longue, plus
 * un petit rembobinage aide à retrouver le fil. La suggestion est
 * proportionnelle au logarithme de la pause (doux, plafonné), jamais
 * imposée : l'appelant affiche « reprendre X min avant ? » et
 * l'utilisateur peut refuser. Aucune donnée ne quitte l'appareil.
 */
data class SpacedResumeSuggestion(
    val title: String,
    val pauseDays: Long,
    /** Rembobinage suggéré (ms), 0 = reprendre exactement où on était. */
    val rewindMs: Long,
    val reasonFr: String,
)

object SpacedResume {

    private const val DAY_MS = 86_400_000L

    /**
     * [positionMs] position enregistrée, [lastWatchedAtMs] dernière
     * activité, [nowMs] instant courant. Pause < 2 jours : aucun
     * rembobinage. Plafond : 10 minutes, et jamais plus que la position
     * déjà vue (on ne rembobine pas avant le début).
     */
    fun suggest(
        title: String,
        positionMs: Long,
        lastWatchedAtMs: Long,
        nowMs: Long,
    ): SpacedResumeSuggestion {
        val pauseMs = max(0L, nowMs - lastWatchedAtMs)
        val pauseDays = pauseMs / DAY_MS
        if (positionMs <= 0L || pauseDays < 2L) {
            return SpacedResumeSuggestion(
                title = title,
                pauseDays = pauseDays,
                rewindMs = 0L,
                reasonFr = "Pause courte : reprenez exactement où vous étiez.",
            )
        }
        // ~1 min à 2 jours, ~3,5 min à 30 jours, ~5,5 min à 180 jours.
        val minutes = 1.0 + ln(pauseDays.toDouble() / 2.0 + 1.0) * 1.6
        val rewind = (minutes * 60_000.0).roundToLong()
            .coerceIn(60_000L, 10L * 60_000L)
            .coerceAtMost(positionMs)
        val rewindMinutes = (rewind / 60_000L).coerceAtLeast(1L)
        return SpacedResumeSuggestion(
            title = title,
            pauseDays = pauseDays,
            rewindMs = rewind,
            reasonFr = "En pause depuis $pauseDays jour(s) : reprendre " +
                "$rewindMinutes min avant aide à retrouver le fil (refusable).",
        )
    }

    /** Suggestions pour une liste de reprises, pauses les plus longues d'abord. */
    fun suggestAll(
        candidates: List<Triple<String, Long, Long>>,
        nowMs: Long,
        limit: Int = 3,
    ): List<SpacedResumeSuggestion> = candidates
        .map { (title, position, updatedAt) -> suggest(title, position, updatedAt, nowMs) }
        .filter { it.rewindMs > 0L }
        .sortedWith(compareByDescending<SpacedResumeSuggestion> { it.pauseDays }.thenBy { it.title.lowercase() })
        .take(limit.coerceAtLeast(0))
}
