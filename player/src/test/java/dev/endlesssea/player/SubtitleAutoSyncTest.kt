package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** §es-105 : AutoSync local borné, double validation, refus honnêtes. */
class SubtitleAutoSyncTest {

    private fun cues(offsetMs: Long, count: Int = 60): List<SubtitleCue> =
        (0 until count).map { i ->
            val start = offsetMs + i * 7_000L + (i % 5) * 900L
            SubtitleCue(start, start + 2_500L, "Réplique numéro $i du dialogue")
        }

    @Test
    fun alignsShiftedTarget() {
        val reference = cues(0)
        val target = cues(4_200)
        val outcome = SubtitleAutoSync.alignCues(reference, target)
        assertTrue(outcome is SubtitleAutoSync.Outcome.Aligned)
        val result = (outcome as SubtitleAutoSync.Outcome.Aligned).result
        assertTrue("écart=${result.shiftMs}", abs(result.shiftMs - 4_200L) <= 300L)
        assertEquals(-result.shiftMs, result.delayToApplyMs)
        assertTrue(result.withinPlayerDelayRange)
        assertTrue(result.confidence > 0.5f)
    }

    @Test
    fun alignsNegativeShift() {
        val outcome = SubtitleAutoSync.alignCues(cues(10_000), cues(6_500))
        assertTrue(outcome is SubtitleAutoSync.Outcome.Aligned)
        val result = (outcome as SubtitleAutoSync.Outcome.Aligned).result
        assertTrue("écart=${result.shiftMs}", abs(result.shiftMs + 3_500L) <= 300L)
    }

    @Test
    fun refusesTooFewCues() {
        val outcome = SubtitleAutoSync.alignCues(cues(0, 4), cues(1_000, 4))
        assertTrue(outcome is SubtitleAutoSync.Outcome.Refused)
    }

    @Test
    fun refusesUnrelatedTracks() {
        // Rythmes sans rapport : pas d'alignement fiable à appliquer.
        val reference = (0 until 40).map { i ->
            SubtitleCue(i * 11_000L, i * 11_000L + 1_000L, "Alpha $i")
        }
        val target = (0 until 40).map { i ->
            SubtitleCue(i * 3_700L + 500L, i * 3_700L + 3_200L, "Beta $i")
        }
        val outcome = SubtitleAutoSync.alignCues(reference, target)
        assertTrue(
            "attendu refus, obtenu $outcome",
            outcome is SubtitleAutoSync.Outcome.Refused,
        )
    }

    @Test
    fun shiftBeyondBoundIsNotInvented() {
        // Écart de 5 min : hors fenêtre ±2 min, jamais appliqué tel quel.
        val outcome = SubtitleAutoSync.alignCues(cues(0), cues(300_000))
        if (outcome is SubtitleAutoSync.Outcome.Aligned) {
            assertTrue(abs(outcome.result.shiftMs) <= SubtitleAutoSync.MAX_SHIFT_MS)
        }
    }

    @Test
    fun energyAlignment() {
        // Énergie de parole synthétique alignée sur la référence.
        val reference = cues(0)
        val binMs = 100L
        val size = 4_500
        val energy = FloatArray(size) { 0.05f }
        for (cue in reference) {
            val from = (cue.startMs / binMs).toInt()
            val to = (cue.endMs / binMs).toInt()
            for (i in from..minOf(to, size - 1)) energy[i] = 0.9f
        }
        val outcome = SubtitleAutoSync.alignToEnergy(energy, binMs, cues(2_800))
        assertTrue(outcome is SubtitleAutoSync.Outcome.Aligned)
        val result = (outcome as SubtitleAutoSync.Outcome.Aligned).result
        assertTrue("écart=${result.shiftMs}", abs(result.shiftMs - 2_800L) <= 400L)
        assertEquals("energie", result.method)
    }
}
