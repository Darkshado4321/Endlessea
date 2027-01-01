package dev.endlesssea.app.settings

import dev.endlesssea.app.di.AppPrefPalettes
import dev.endlesssea.app.ui.components.HaloBlurLogic
import dev.endlesssea.app.ui.downloads.AutoExclusionLogic
import dev.endlesssea.app.ui.downloads.DownloadRowUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §chantier-C — logique pure des réglages fantômes branchés :
 * multiplicateur de flou (halos), teinte du verre (variante),
 * séries exclues de l'automatique. Écrits, non lancés (sans
 * compilation, consigne du chantier).
 */
class GhostSettingsChantierCTest {

    // ---------------------------------------------------------- flou
    @Test
    fun `flou au defaut 1 laisse le rendu inchange`() {
        assertEquals(1f, HaloBlurLogic.radiusScale(1f), 0.0001f)
        assertEquals(1f, HaloBlurLogic.alphaScale(1f), 0.0001f)
    }

    @Test
    fun `plus de flou elargit et dilue le halo`() {
        assertTrue(HaloBlurLogic.radiusScale(3f) > HaloBlurLogic.radiusScale(1f))
        assertTrue(HaloBlurLogic.alphaScale(3f) < HaloBlurLogic.alphaScale(1f))
    }

    @Test
    fun `moins de flou resserre et renforce le halo`() {
        assertTrue(HaloBlurLogic.radiusScale(0f) < 1f)
        assertTrue(HaloBlurLogic.alphaScale(0f) > 1f)
    }

    @Test
    fun `flou borne aux extremes et hors plage`() {
        assertEquals(
            HaloBlurLogic.radiusScale(5f),
            HaloBlurLogic.radiusScale(99f),
            0.0001f,
        )
        assertEquals(
            HaloBlurLogic.alphaScale(0f),
            HaloBlurLogic.alphaScale(-4f),
            0.0001f,
        )
        assertTrue(HaloBlurLogic.radiusScale(5f) <= 3.6f)
        assertTrue(HaloBlurLogic.alphaScale(5f) >= 0.3f)
    }

    // ------------------------------------------------- teinte du verre
    @Test
    fun `variante nommee gagne sur le lien accent`() {
        val tint = AppPrefPalettes.resolveGlassTint(
            variant = "ocean",
            accentLinkedToGlass = true,
            accentArgb = 0xFF112233L,
        )
        assertEquals(0xFF0E5D7EL, tint)
    }

    @Test
    fun `auto suit l'accent si le lien est actif`() {
        assertEquals(
            0xFF112233L,
            AppPrefPalettes.resolveGlassTint("auto", true, 0xFF112233L),
        )
    }

    @Test
    fun `auto sans lien laisse le verre neutre`() {
        assertNull(AppPrefPalettes.resolveGlassTint("auto", false, 0xFF112233L))
    }

    @Test
    fun `variante inconnue ou absente retombe sur la regle auto`() {
        assertEquals(
            0xFF112233L,
            AppPrefPalettes.resolveGlassTint("inconnue", true, 0xFF112233L),
        )
        assertNull(AppPrefPalettes.resolveGlassTint(null, false, 0xFF112233L))
        assertNull(AppPrefPalettes.resolveGlassTint("  ", false, 0xFF112233L))
    }

    @Test
    fun `variante insensible a la casse et aux espaces`() {
        assertEquals(
            0xFF0E5D7EL,
            AppPrefPalettes.resolveGlassTint(" Ocean ", false, 0L),
        )
    }

    // --------------------------------------------- exclusions automatiques
    private fun row(id: String, mediaId: String?, series: String) = DownloadRowUi(
        id = id,
        title = "Épisode $id",
        detail = "",
        status = "done",
        fraction = 1f,
        progressLabel = "",
        error = null,
        seriesTitle = series,
        mediaId = mediaId,
    )

    @Test
    fun `une entree par serie triee par titre`() {
        val series = AutoExclusionLogic.seriesFrom(
            listOf(
                row("1", "m2", "Zeta"),
                row("2", "m1", "alpha"),
                row("3", "m2", "Zeta"),
            ),
        )
        assertEquals(listOf("m1" to "alpha", "m2" to "Zeta"), series)
    }

    @Test
    fun `les lignes sans mediaId sont ignorees`() {
        val series = AutoExclusionLogic.seriesFrom(
            listOf(
                row("1", null, "Sans id"),
                row("2", " ", "Blanc"),
                row("3", "m1", "Valide"),
            ),
        )
        assertEquals(listOf("m1" to "Valide"), series)
    }
}
