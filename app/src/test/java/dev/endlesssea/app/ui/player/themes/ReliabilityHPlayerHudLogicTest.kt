package dev.endlesssea.app.ui.player.themes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier H — logique pure de l'interface du lecteur. */
class ReliabilityHPlayerHudLogicTest {

    @Test
    fun `cibles tactiles minimales 48dp`() {
        assertEquals(48, PlayerHudMetrics.MIN_TOUCH_DP)
        assertEquals(48, PlayerHudMetrics.SEEK_TOUCH_HEIGHT_DP)
    }

    @Test
    fun `fractions seek et tampon bornees`() {
        assertEquals(0.5f, seekFraction(30_000, 60_000), 0.001f)
        assertEquals(0f, seekFraction(10_000, 0), 0.001f)
        assertEquals(0f, seekFraction(-5_000, 60_000), 0.001f)
        assertEquals(1f, seekFraction(90_000, 60_000), 0.001f)
        assertEquals(0.75f, bufferedFraction(45_000, 60_000), 0.001f)
        assertEquals(0f, bufferedFraction(45_000, -1), 0.001f)
    }

    @Test
    fun `chapitre actif et zone de saut`() {
        val chapters = listOf(
            dev.endlesssea.player.SeekPreviewLogic.ChapterMark(0, "Intro"),
            dev.endlesssea.player.SeekPreviewLogic.ChapterMark(90_000, "Partie 1"),
            dev.endlesssea.player.SeekPreviewLogic.ChapterMark(600_000, "Partie 2"),
        )
        assertEquals("Intro", dev.endlesssea.player.SeekPreviewLogic.chapterAt(chapters, 0)?.name)
        assertEquals("Partie 1", dev.endlesssea.player.SeekPreviewLogic.chapterAt(chapters, 120_000)?.name)
        assertNull(dev.endlesssea.player.SeekPreviewLogic.chapterAt(emptyList(), 120_000))
        assertNull(dev.endlesssea.player.SeekPreviewLogic.chapterAt(listOf(dev.endlesssea.player.SeekPreviewLogic.ChapterMark(60_000, "Tard")), 30_000))

        val zone = skipZoneFractions(0, 90_000, 1_800_000)
        assertEquals(0f, zone!!.first, 0.001f)
        assertEquals(0.05f, zone.second, 0.001f)
        assertNull(skipZoneFractions(90_000, 0, 1_800_000))
        assertNull(skipZoneFractions(0, 90_000, 0))
        assertNull(skipZoneFractions(2_000_000, 2_100_000, 1_800_000))
    }

    @Test
    fun `ecart de seek signe et vitesse jamais NaN`() {
        assertEquals("+1:23", seekDeltaLabel(60_000, 143_000))
        assertEquals("−0:45", seekDeltaLabel(60_000, 15_000))
        assertEquals("±0:00", seekDeltaLabel(60_000, 60_000))
        assertEquals("1", formatPlayerSpeed(Float.NaN))
        assertEquals("1", formatPlayerSpeed(Float.POSITIVE_INFINITY))
        assertEquals("1.5", formatPlayerSpeed(1.5f))
        assertEquals("0.75", formatPlayerSpeed(0.75f))
        assertEquals("2", formatPlayerSpeed(2f))
    }

    @Test
    fun `pourcentage geste borne`() {
        assertEquals(0, clampedPercent(null))
        assertEquals(0, clampedPercent(Float.NaN))
        assertEquals(50, clampedPercent(0.5f))
        assertEquals(100, clampedPercent(1.4f))
        assertEquals(0, clampedPercent(-0.2f))
    }

    @Test
    fun `voile de lisibilite plancher sans ecraser le reglage`() {
        // Opacité minimale : plancher tenu (lisible sur vidéo claire).
        assertTrue(hudScrimAlpha(0.25f, top = true) >= 0.34f)
        assertTrue(hudScrimAlpha(0.25f, top = false) >= 0.40f)
        // Opacité maximale : le réglage pilote toujours le rendu.
        assertTrue(hudScrimAlpha(1f, top = false) > hudScrimAlpha(0.25f, top = false))
        assertEquals(hudScrimAlpha(0.85f, top = true), hudScrimAlpha(Float.NaN, top = true), 0.001f)
    }

    @Test
    fun `aucun controle mort muet`() {
        assertEquals(ToolAffordance.ACTIONABLE, toolAffordance(false, true, true))
        assertEquals(ToolAffordance.DISABLED_EXPLAINED, toolAffordance(false, true, false))
        assertEquals(ToolAffordance.HIDDEN, toolAffordance(true, true, true))
        assertEquals(ToolAffordance.HIDDEN, toolAffordance(false, false, true))
        // Mégaskip à 0 s : masqué plutôt que bouton mort « 0s ».
        assertFalse(megaSkipVisible(emptySet(), 0))
        assertFalse(megaSkipVisible(emptySet(), -85))
        assertFalse(megaSkipVisible(setOf("megaskip"), 85))
        assertTrue(megaSkipVisible(emptySet(), 85))
    }

    @Test
    fun `descriptions talkback seek et pastille saut`() {
        val desc = seekContentDescription(754_000, 1_442_000, "Partie 2", 900_000)
        assertTrue(desc.contains("12:34"))
        assertTrue(desc.contains("24:02"))
        assertTrue(desc.contains("Partie 2"))
        assertTrue(desc.contains("tampon"))
        assertTrue(seekContentDescription(0, 0, null, 0).contains("inconnue"))
        assertEquals("Passer Intro · 5s", skipPillLabel("Intro", 5))
        assertEquals("Passer Intro", skipPillLabel("Intro", null))
        assertEquals("Passer Intro", skipPillLabel("Intro", 0))
    }

    @Test
    fun `aperçu declaratif pour chaque theme maintenu`() {
        val specs = PlayerThemePreviews.all()
        assertEquals(ThemeProvider.all.size, specs.size)
        assertEquals(ThemeProvider.all.keys, specs.map { it.themeId }.toSet())
        specs.forEach { spec ->
            assertTrue(spec.label.isNotBlank())
            assertTrue(spec.playSizeDp >= PlayerHudMetrics.MIN_TOUCH_DP)
            assertTrue(spec.scrimAlpha in 0.1f..0.8f)
        }
        val tv = specs.first { it.themeId == "tv_focus" }
        assertTrue(tv.tvFocusRing)
        assertTrue(tv.showDockLabels)
        val pro = specs.first { it.themeId == "pro" }
        assertTrue(pro.showDockLabels)
        assertFalse(specs.first { it.themeId == "epure" }.glassDock)
    }
}
