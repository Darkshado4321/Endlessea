package dev.endlesssea.app.max13f

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier F — tests purs (écrits, non lancés : aucune compilation). */
class Max13fLogicTest {

    @Test fun remoteClassification() {
        assertEquals(TvRemoteLogic.RemoteAction.CONFIRM, TvRemoteLogic.classify(23))
        assertEquals(TvRemoteLogic.RemoteAction.ROW_NEXT, TvRemoteLogic.classify(167))
        assertEquals(TvRemoteLogic.RemoteAction.MEDIA_PLAY_PAUSE, TvRemoteLogic.classify(85))
        assertEquals(TvRemoteLogic.RemoteAction.NONE, TvRemoteLogic.classify(9999))
    }

    @Test fun rowJumpKeepsColumnBounded() {
        val rows = listOf(10, 3, 8)
        assertEquals(12, TvRemoteLogic.rowJump(rows, 5, 1)) // rangée 2, colonne bornée à 2
        assertEquals(2, TvRemoteLogic.rowJump(rows, 12, -1))
        assertEquals(0, TvRemoteLogic.rowJump(emptyList(), 0, 1))
    }

    @Test fun initialFocusAndEdgeFeedback() {
        assertEquals(3, TvRemoteLogic.initialFocusIndex(3, 10, listOf(0)))
        assertEquals(2, TvRemoteLogic.initialFocusIndex(99, 10, listOf(2)))
        assertEquals(0, TvRemoteLogic.initialFocusIndex(null, 0, emptyList()))
        val edge = TvRemoteLogic.EdgeFeedback(1_000)
        assertTrue(edge.shouldSignal(true, 0))
        assertFalse(edge.shouldSignal(true, 500))
        assertTrue(edge.shouldSignal(true, 1_500))
        assertFalse(edge.shouldSignal(false, 3_000))
    }

    @Test fun centerLongPressFiresOnceAndConsumesUp() {
        val m = TvRemoteLogic.CenterLongPress(450)
        assertFalse(m.onDown(0, 0))
        assertFalse(m.onDown(200, 1))
        assertTrue(m.onDown(500, 2))
        assertFalse(m.onDown(700, 3))
        assertTrue(m.onUp(800))
        assertFalse(m.onDown(1_000, 0))
        assertFalse(m.onUp(1_100)) // clic court non consommé
        m.onDown(2_000, 0); m.onMove()
        assertFalse(m.onUp(3_000))
    }

    @Test fun contrastAndScrimFloor() {
        val black = A11yLogic.relativeLuminance(0f, 0f, 0f)
        val white = A11yLogic.relativeLuminance(1f, 1f, 1f)
        assertTrue(A11yLogic.contrastRatio(black, white) > 20f)
        // Voile faible sur fond inconnu : pire cas insuffisant.
        assertTrue(A11yLogic.worstCaseGlassContrast(white, 0.02f, 0.30f) < 4.5f)
        val alpha = A11yLogic.minScrimAlphaForContrast(white, 0.02f, 4.5f)
        assertTrue(alpha in 0.4f..1f)
        assertTrue(A11yLogic.worstCaseGlassContrast(white, 0.02f, alpha) >= 4.5f)
    }

    @Test fun a11yHelpers() {
        assertTrue(A11yLogic.targetOk(48f, 48f, false))
        assertFalse(A11yLogic.targetOk(48f, 48f, true))
        assertEquals(1.3f, A11yLogic.boundedFontScale(3f, true), 0.001f)
        assertEquals("Titre, 2024", A11yLogic.dedupeLabel(listOf("Titre", "titre", " 2024 ")))
        val p = A11yLogic.ProgressAnnouncer()
        assertTrue(p.shouldAnnounce(0)); assertFalse(p.shouldAnnounce(10))
        assertTrue(p.shouldAnnounce(30))
    }

    @Test fun materialBudgetTiers() {
        val phone = MaterialBudgetLogic.resolve(false, false, false, false, 34, 512, 1080, 2400)
        assertEquals(MaterialBudgetLogic.Tier.FULL, phone.tier)
        assertTrue(phone.liquidAnimated)
        val tv = MaterialBudgetLogic.resolve(true, false, false, false, 34, 512, 1920, 1080)
        assertEquals(MaterialBudgetLogic.Tier.REDUCED, tv.tier)
        assertFalse(tv.liquidAnimated)
        assertFalse(tv.bloomAllowed)
        assertTrue(tv.scrimFloorTop > phone.scrimFloorTop)
        val weak = MaterialBudgetLogic.resolve(true, true, false, false, 29, 128, 1920, 1080)
        assertEquals(MaterialBudgetLogic.Tier.MINIMAL, weak.tier)
        assertEquals(0, weak.blurCapDp)
        assertEquals(0, weak.grainDensityCap)
        assertEquals(12, MaterialBudgetLogic.cappedBlurDp(32, tv))
        assertTrue(MaterialBudgetLogic.overdrawLayers(weak, true) <= 2)
    }

    @Test fun perfBounds() {
        val tv = PerfLogic.imageCaches(256, false, true, 8L * 1024 * 1024 * 1024)
        assertTrue(tv.diskBytes <= 192L * 1024 * 1024)
        assertTrue(tv.memoryBytes in 16L * 1024 * 1024..96L * 1024 * 1024)
        val weak = PerfLogic.imageCaches(128, true, true, 1L * 1024 * 1024 * 1024)
        assertTrue(weak.diskBytes <= 96L * 1024 * 1024)
        assertEquals(5..20, PerfLogic.prefetchWindow(5, 8, 100, true, 12))
        assertEquals(0..8, PerfLogic.prefetchWindow(5, 8, 100, false, 12))
        val plan = PerfLogic.startupPlan(
            listOf(
                PerfLogic.StartupTask("a", PerfLogic.StartupPhase.CRITICAL, 100),
                PerfLogic.StartupTask("b", PerfLogic.StartupPhase.CRITICAL, 100),
            ), criticalBudgetMs = 120,
        )
        assertEquals(PerfLogic.StartupPhase.FIRST_FRAME, plan[1].phase)
    }
}
