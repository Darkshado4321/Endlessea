package dev.endlesssea.app.ui.settings

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §restes-t2 : encodages des éditeurs de params + contraste fond réel. */
class WorkshopParamsLogicTest {

    @Test
    fun `badges csv toggle keeps stable order`() {
        val all = listOf("score", "status", "language")
        assertThat(
            WorkshopParamsLogic.toggledBadgesCsv(
                listOf("score", "language"), all, "status", enabled = true,
            ),
        ).isEqualTo("score,status,language")
        assertThat(
            WorkshopParamsLogic.toggledBadgesCsv(
                listOf("score", "language"), all, "score", enabled = false,
            ),
        ).isEqualTo("language")
    }

    @Test
    fun `corner cycle wraps through none`() {
        assertThat(WorkshopParamsLogic.nextCorner("top_start"))
            .isEqualTo("top_end")
        assertThat(WorkshopParamsLogic.nextCorner("bottom_end"))
            .isEqualTo("none")
        assertThat(WorkshopParamsLogic.nextCorner("none"))
            .isEqualTo("top_start")
        assertThat(WorkshopParamsLogic.nextCorner("inconnu"))
            .isEqualTo("top_start")
    }

    @Test
    fun `view by category encode read remove`() {
        val raw = WorkshopParamsLogic.viewByCategoryWith(null, "FAV", "list")
        assertThat(raw).isEqualTo("FAV=list")
        val raw2 = WorkshopParamsLogic.viewByCategoryWith(raw, "LOCAL", "folders")
        assertThat(WorkshopParamsLogic.viewForCategory(raw2, "FAV"))
            .isEqualTo("list")
        assertThat(WorkshopParamsLogic.viewForCategory(raw2, "LOCAL"))
            .isEqualTo("folders")
        val cleared = WorkshopParamsLogic.viewByCategoryWith(raw2, "FAV", "global")
        assertThat(WorkshopParamsLogic.viewForCategory(cleared, "FAV"))
            .isEqualTo("global")
        assertThat(WorkshopParamsLogic.viewForCategory("nimporte", "FAV"))
            .isEqualTo("global")
    }

    @Test
    fun `details block order and hidden csv`() {
        assertThat(
            WorkshopParamsLogic.movedBlockOrderCsv(
                listOf("a", "b", "c"), "c", -1,
            ),
        ).isEqualTo("a,c,b")
        assertThat(
            WorkshopParamsLogic.movedBlockOrderCsv(
                listOf("a", "b"), "a", -1,
            ),
        ).isEqualTo("a,b")
        assertThat(
            WorkshopParamsLogic.toggledHiddenCsv(listOf("a"), "b", hide = true),
        ).isEqualTo("a,b")
        assertThat(
            WorkshopParamsLogic.toggledHiddenCsv(listOf("a", "b"), "a", hide = false),
        ).isEqualTo("b")
    }

    @Test
    fun `average and dimmed background contrast`() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        assertThat(WorkshopContrast.averageArgb(intArrayOf())).isNull()
        assertThat(WorkshopContrast.averageArgb(intArrayOf(white, white)))
            .isEqualTo(white)
        val grey = WorkshopContrast.averageArgb(intArrayOf(white, black))!!
        assertThat((grey shr 16) and 0xFF).isEqualTo(127)
        // Assombrissement maximal : nettement plus sombre que l'original.
        val dimmed = WorkshopContrast.dimmedArgb(white, 90)
        assertThat(WorkshopContrast.relativeLuminance(dimmed))
            .isLessThan(WorkshopContrast.relativeLuminance(white) * 0.2)
        assertThat(WorkshopContrast.dimmedArgb(white, 0)).isEqualTo(white)
        // Texte blanc sur fond blanc assombri à 90 % : contraste AA atteint.
        assertThat(WorkshopContrast.ratio(white, dimmed))
            .isAtLeast(WorkshopContrast.AA_NORMAL_TEXT)
    }
}
