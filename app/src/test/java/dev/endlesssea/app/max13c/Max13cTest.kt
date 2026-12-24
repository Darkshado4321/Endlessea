package dev.endlesssea.app.max13c

import dev.endlesssea.player.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier C (13) — tests purs matériaux / répliques / confort. Non lancés (consigne sans compilation). */
class Max13cTest {

    // ---- Matériaux : lisibilité d'abord ----

    @Test
    fun everyMaterialKeepsReadableBaseOnWhiteVideo() {
        for (kind in PlayerMaterialKind.entries) {
            for (intensity in listOf(0, 30, 60, 100)) {
                val spec = PlayerMaterials.resolve(kind, intensity)
                assertTrue(
                    "$kind@$intensity base=${spec.baseAlpha}",
                    spec.baseAlpha >= PlayerMaterials.MIN_BASE_ALPHA,
                )
                assertTrue(
                    "$kind@$intensity contrast=${spec.whiteGlyphContrastOnWhiteVideo()}",
                    spec.whiteGlyphContrastOnWhiteVideo() >= 3.0,
                )
            }
        }
    }

    @Test
    fun defaultLiquidGlassReachesTextContrast() {
        val spec = PlayerMaterials.resolve(
            PlayerMaterialKind.LIQUID_GLASS,
            PlayerMaterials.DEFAULT_INTENSITY,
        )
        assertTrue(spec.whiteGlyphContrastOnWhiteVideo() >= 4.0)
        assertTrue(spec.specularAlpha > 0f)
        assertTrue(spec.borderAlpha > 0f)
    }

    @Test
    fun intensityReallyChangesSpecularAndBorder() {
        val low = PlayerMaterials.resolve(PlayerMaterialKind.LIQUID_GLASS, 0)
        val high = PlayerMaterials.resolve(PlayerMaterialKind.LIQUID_GLASS, 100)
        assertTrue(high.specularAlpha > low.specularAlpha)
        assertTrue(high.borderAlpha > low.borderAlpha)
        assertTrue(high.glowAlpha > low.glowAlpha)
        assertEquals(0, PlayerMaterials.resolve(PlayerMaterialKind.NEON, -50).intensity)
        assertEquals(100, PlayerMaterials.resolve(PlayerMaterialKind.NEON, 500).intensity)
    }

    @Test
    fun fallbacksCutGlowAndAnimation() {
        val hc = PlayerMaterials.resolve(
            PlayerMaterialKind.NEON, 100,
            MaterialConditions(highContrast = true),
        )
        assertEquals(0f, hc.glowAlpha, 0.001f)
        assertTrue(hc.baseAlpha >= PlayerMaterials.HIGH_CONTRAST_BASE_ALPHA)
        assertTrue(hc.fallbackReason != null)

        val lowPower = PlayerMaterials.resolve(
            PlayerMaterialKind.LIQUID_GLASS, 80,
            MaterialConditions(lowPower = true),
        )
        assertEquals(0f, lowPower.glowAlpha, 0.001f)
        assertFalse(lowPower.animatedSpecular)

        val reduced = PlayerMaterials.resolve(
            PlayerMaterialKind.LIQUID_GLASS, 80,
            MaterialConditions(reducedMotion = true),
        )
        assertFalse(reduced.animatedSpecular)
        assertTrue(reduced.fallbackReason!!.contains("mouvement réduit"))

        val normal = PlayerMaterials.resolve(PlayerMaterialKind.LIQUID_GLASS, 80)
        assertTrue(normal.animatedSpecular)
        assertNull(normal.fallbackReason)
    }

    @Test
    fun unknownMaterialIdFallsBackToLiquidGlass() {
        assertEquals(PlayerMaterialKind.LIQUID_GLASS, PlayerMaterialKind.of("inconnu"))
        assertEquals(PlayerMaterialKind.NEON, PlayerMaterialKind.of("neon"))
    }

    // ---- Répliques ----

    private val cues = listOf(
        SubtitleCue(1_000, 3_000, "Bonjour le monde"),
        SubtitleCue(4_000, 6_500, "Où est la gare ?"),
        SubtitleCue(8_000, 9_000, "Là-bas, à côté du café"),
    )

    @Test
    fun cueNavigationTargets() {
        assertEquals("Où est la gare ?", CueTools.cueAt(cues, 5_000)?.text)
        assertNull(CueTools.cueAt(cues, 3_500))
        // Bien avancé dans la réplique : précédent = la rejouer.
        assertEquals(4_000L, CueTools.previousTargetMs(cues, 6_000))
        // Au début : précédente réplique.
        assertEquals(1_000L, CueTools.previousTargetMs(cues, 4_500))
        assertEquals(8_000L, CueTools.nextTargetMs(cues, 5_000))
        assertNull(CueTools.nextTargetMs(cues, 8_500))
        assertEquals(4_000L, CueTools.replayTargetMs(cues, 5_000))
        assertNull(CueTools.previousTargetMs(emptyList(), 0))
    }

    @Test
    fun cueSearchIgnoresAccentsAndCase() {
        assertEquals(1, CueTools.search(cues, "GARE").size)
        assertEquals(1, CueTools.search(cues, "cafe").size)
        assertEquals(1, CueTools.search(cues, "où").size)
        assertTrue(CueTools.search(cues, "x").isEmpty())
        assertTrue(CueTools.search(cues, "introuvable").isEmpty())
    }

    @Test
    fun cueLoopAndDialoguePause() {
        val range = CueTools.loopRange(cues, 5_000)!!
        assertEquals(4_000L..6_500L, range)
        assertFalse(CueTools.shouldLoopBack(6_400, range))
        assertTrue(CueTools.shouldLoopBack(6_800, range))
        // Seek volontaire loin devant : on lâche la boucle.
        assertFalse(CueTools.shouldLoopBack(60_000, range))

        val pauseCue = CueTools.dialoguePauseCue(cues, 6_600, null)
        assertEquals(4_000L, pauseCue?.startMs)
        // Déjà pausée : pas de re-pause immédiate à la reprise.
        assertNull(CueTools.dialoguePauseCue(cues, 6_600, 4_000L))
        assertNull(CueTools.dialoguePauseCue(cues, 5_000, null))
    }

    @Test
    fun cueShiftAndQuality() {
        val shifted = CueTools.shifted(cues, 500)
        assertEquals(1_500L, shifted.first().startMs)
        val quality = CueTools.quality(cues)
        assertEquals(3, quality.cueCount)
        assertEquals("lisible", quality.verdict)
        assertEquals("vide", CueTools.quality(emptyList()).verdict)
        val dense = CueTools.quality(
            listOf(SubtitleCue(0, 500, "Une réplique beaucoup trop longue pour une demi-seconde")),
        )
        assertEquals(1, dense.tooFastCount)
    }

    // ---- Confort ----

    @Test
    fun resumeRewindIsOptInAndBounded() {
        assertNull(ComfortPolicy.resumeRewindTargetMs(300_000, 1_800_000, 60_000, false))
        assertNull(ComfortPolicy.resumeRewindTargetMs(300_000, 1_800_000, 10_000, true))
        assertNull(ComfortPolicy.resumeRewindTargetMs(10_000, 1_800_000, 60_000, true))
        assertNull(ComfortPolicy.resumeRewindTargetMs(1_780_000, 1_800_000, 60_000, true))
        assertEquals(
            295_000L,
            ComfortPolicy.resumeRewindTargetMs(300_000, 1_800_000, 60_000, true),
        )
        assertEquals(
            285_000L,
            ComfortPolicy.resumeRewindTargetMs(300_000, 1_800_000, 3_600_000, true),
        )
    }

    @Test
    fun sleepFadeCurve() {
        assertNull(ComfortPolicy.sleepFadeVolume(10_000, false))
        assertNull(ComfortPolicy.sleepFadeVolume(60_000, true))
        assertNull(ComfortPolicy.sleepFadeVolume(0, true))
        val mid = ComfortPolicy.sleepFadeVolume(15_000, true)!!
        assertTrue(mid in 0.2f..0.3f)
        val nearEnd = ComfortPolicy.sleepFadeVolume(1_000, true)!!
        assertTrue(nearEnd < 0.01f)
    }

    @Test
    fun bufferHealthAndDataSaver() {
        assertEquals(
            ComfortPolicy.BufferHealth.CRITICAL,
            ComfortPolicy.bufferHealth(1_000, playing = true),
        )
        assertEquals(
            ComfortPolicy.BufferHealth.LOW,
            ComfortPolicy.bufferHealth(1_000, playing = false),
        )
        assertEquals(
            ComfortPolicy.BufferHealth.GENEROUS,
            ComfortPolicy.bufferHealth(90_000, playing = true),
        )
        assertEquals(0, ComfortPolicy.sanitizeDataSaverCapBps(123))
        assertEquals(1_500_000, ComfortPolicy.sanitizeDataSaverCapBps(1_400_000))
        assertEquals("Aucun plafond", ComfortPolicy.dataSaverLabel(0))
    }
}
