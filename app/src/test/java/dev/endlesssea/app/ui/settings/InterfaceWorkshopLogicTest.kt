package dev.endlesssea.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Logique pure de l'atelier d'interface (ES-023/024/040) : bornes du fond
 * personnalisé, nommage stable, contraste, rapport d'import, cadres.
 */
class InterfaceWorkshopLogicTest {

    // --- Fond personnalisé : bornes ---

    @Test
    fun boundedDimensionsNeverUpscales() {
        assertEquals(800 to 600, CustomBackgroundLogic.boundedDimensions(800, 600))
        assertEquals(1920 to 1080, CustomBackgroundLogic.boundedDimensions(1920, 1080))
    }

    @Test
    fun boundedDimensionsCapsLongestSideKeepingRatio() {
        assertEquals(1920 to 960, CustomBackgroundLogic.boundedDimensions(4000, 2000))
        assertEquals(960 to 1920, CustomBackgroundLogic.boundedDimensions(2000, 4000))
        assertEquals(1920 to 1920, CustomBackgroundLogic.boundedDimensions(3000, 3000))
    }

    @Test
    fun boundedDimensionsHandlesDegenerateInput() {
        val (w, h) = CustomBackgroundLogic.boundedDimensions(10000, 1)
        assertEquals(1920, w)
        assertTrue(h >= 1)
        assertEquals(1 to 1, CustomBackgroundLogic.boundedDimensions(0, 0))
    }

    @Test
    fun sampleSizeIsPowerOfTwoAndBounded() {
        assertEquals(1, CustomBackgroundLogic.sampleSizeFor(1600, 900))
        assertEquals(2, CustomBackgroundLogic.sampleSizeFor(3840, 2160))
        assertEquals(4, CustomBackgroundLogic.sampleSizeFor(8000, 4000))
        val huge = CustomBackgroundLogic.sampleSizeFor(100000, 100000)
        assertTrue(huge in 1..64)
        assertEquals(0, huge and (huge - 1))
    }

    // --- Fond personnalisé : nommage ---

    @Test
    fun fileNameIsStablePerProfile() {
        assertEquals("bg_default.jpg", CustomBackgroundLogic.fileNameFor("default", false))
        assertEquals("bg_default.png", CustomBackgroundLogic.fileNameFor("default", true))
        assertEquals(
            CustomBackgroundLogic.fileNameFor("profil-1", false),
            CustomBackgroundLogic.fileNameFor("profil-1", false),
        )
    }

    @Test
    fun fileNameSanitizesProfileId() {
        assertEquals("bg_global.jpg", CustomBackgroundLogic.fileNameFor(null, false))
        assertEquals("bg_global.jpg", CustomBackgroundLogic.fileNameFor("  ", false))
        // Aucun séparateur de chemin ne survit au nettoyage.
        val name = CustomBackgroundLogic.fileNameFor("../../etc/passwd", false)
        assertFalse(name.contains("/"))
        assertFalse(name.contains(".."))
        assertTrue(CustomBackgroundLogic.sanitizeProfileId("a".repeat(200)).length <= 48)
    }

    @Test
    fun localCopyUriDetection() {
        assertTrue(
            CustomBackgroundLogic.isLocalCopyUri(
                "file:///data/user/0/dev.endlesssea/files/custom_backgrounds/bg_default.jpg",
            ),
        )
        assertFalse(CustomBackgroundLogic.isLocalCopyUri("content://media/external/images/1"))
        assertFalse(CustomBackgroundLogic.isLocalCopyUri(null))
        assertFalse(CustomBackgroundLogic.isLocalCopyUri(""))
    }

    // --- Contraste ---

    @Test
    fun contrastBlackOnWhiteIsMaximal() {
        val ratio = WorkshopContrast.ratio(0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        assertEquals(21.0, ratio, 0.1)
        assertFalse(WorkshopContrast.isLow(0xFF000000.toInt(), 0xFFFFFFFF.toInt()))
    }

    @Test
    fun contrastSameColorIsOneAndLow() {
        val grey = 0xFF808080.toInt()
        assertEquals(1.0, WorkshopContrast.ratio(grey, grey), 0.001)
        assertTrue(WorkshopContrast.isLow(grey, grey))
    }

    @Test
    fun contrastIsSymmetricAndFormattedInFrench() {
        val a = WorkshopContrast.ratio(0xFF102030.toInt(), 0xFFF0E0D0.toInt())
        val b = WorkshopContrast.ratio(0xFFF0E0D0.toInt(), 0xFF102030.toInt())
        assertEquals(a, b, 0.001)
        assertEquals("4,5:1", WorkshopContrast.formatRatio(4.5))
        assertEquals("21,0:1", WorkshopContrast.formatRatio(21.0))
    }

    // --- Rapport d'import ---

    @Test
    fun reportFormattingOmitsEmptySections() {
        val lines = formatUiProfileImportReport(
            UiProfileImportReport(
                applied = listOf("Cartes : Portrait net"),
                fallbacks = listOf("inconnu → Barre : Pilule flottante"),
            ),
        )
        assertEquals(
            listOf(
                "Appliqués (1) :",
                "• Cartes : Portrait net",
                "Inconnus, repli sur le défaut (1) :",
                "• inconnu → Barre : Pilule flottante",
            ),
            lines,
        )
    }

    @Test
    fun emptyReportHasExplicitLine() {
        assertEquals(
            listOf("Aucun axe à appliquer."),
            formatUiProfileImportReport(UiProfileImportReport()),
        )
    }

    // --- Familles et cadres ---

    @Test
    fun familyLabelsCoverKnownAndFutureFamilies() {
        assertEquals("Barre de navigation", workshopFamilyLabel("navbar"))
        assertEquals("Accueil", workshopFamilyLabel("home"))
        assertEquals("Téléchargements", workshopFamilyLabel("downloads"))
        // Famille future inconnue : repli sur l'identifiant, jamais vide.
        assertEquals("future_family", workshopFamilyLabel("future_family"))
    }

    @Test
    fun previewFramesAreOrderedAndBoundedByAvailableWidth() {
        val widths = WORKSHOP_PREVIEW_FRAMES.map { it.widthDp }
        assertEquals(widths.sorted(), widths)
        val tv = WORKSHOP_PREVIEW_FRAMES.last()
        assertEquals(400, workshopPreviewWidthDp(tv, 400))
        assertEquals(tv.widthDp, workshopPreviewWidthDp(tv, 2000))
        assertEquals(0, workshopPreviewWidthDp(tv, -10))
    }

    @Test
    fun previewKindCoversAllFifteenRegistryFamilies() {
        // §chantier H : chaque famille du registre a un aperçu dédié,
        // distinct des autres ; seule une famille future retombe sur surface.
        val families = dev.endlesssea.app.ui.styles.StyleFamilies.all
        assertEquals(15, families.size)
        val kinds = families.map { workshopPreviewKind(it.familyId) }
        assertEquals(kinds.distinct().size, kinds.size)
        families.forEach { family ->
            assertEquals(family.familyId, workshopPreviewKind(family.familyId))
        }
        assertEquals("surface", workshopPreviewKind("future_family"))
    }
}
