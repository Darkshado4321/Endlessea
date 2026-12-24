package dev.endlesssea.app.ui.player.themes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tranche 14-J : états de boutons (pressé/sélectionné/chargement/focus),
 * dock compact anti-doublon et plancher de verre — logique pure.
 */
class PlayerButtonDockStateTest {

    @Test
    fun pressedShrinksAndShowsAccentBackground() {
        val idle = PlayerButtonVisualState()
        val pressed = PlayerButtonVisualState(pressed = true)
        assertEquals(1f, idle.scale, 0.001f)
        assertTrue(pressed.scale < 1f)
        assertTrue(pressed.accentBackgroundAlpha > idle.accentBackgroundAlpha)
        assertTrue(pressed.actionable)
    }

    @Test
    fun selectedKeepsAccentAndRingFocusWins() {
        val selected = PlayerButtonVisualState(selected = true)
        assertTrue(selected.accentBackgroundAlpha >= 0.30f)
        assertEquals(1, selected.ringWidthDp)
        val focusedSelected = PlayerButtonVisualState(selected = true, focused = true)
        assertEquals(3, focusedSelected.ringWidthDp)
    }

    @Test
    fun disabledAndLoadingAreNotActionable() {
        val disabled = PlayerButtonVisualState(pressed = true, enabled = false)
        assertFalse(disabled.actionable)
        assertEquals(1f, disabled.scale, 0.001f)
        assertTrue(disabled.contentAlpha < 0.5f)
        val loading = PlayerButtonVisualState(loading = true)
        assertFalse(loading.actionable)
        assertTrue(loading.contentAlpha < 1f)
    }

    private val fullOrder = listOf(
        "quality", "subtitles", "subtitle_style", "audio", "speed",
        "sleep_shortcut", "more_settings", "playlist", "framing", "filters",
        "orientation", "cast",
    )

    @Test
    fun compactDockKeepsOnlyImmediateToolsPlusHubDoor() {
        val visible = PlayerDockLogic.visibleDockTools(
            fullOrder, hiddenButtons = emptySet(), compact = true,
        )
        assertEquals(
            listOf("quality", "subtitles", "audio", "speed", "more_settings"),
            visible,
        )
    }

    @Test
    fun compactDockRespectsUserOrderAndHiddenButtons() {
        val reordered = listOf("speed", "quality", "subtitles", "audio", "more_settings")
        val visible = PlayerDockLogic.visibleDockTools(
            reordered, hiddenButtons = setOf("audio"), compact = true,
        )
        assertEquals(listOf("speed", "quality", "subtitles", "more_settings"), visible)
    }

    @Test
    fun compactDockKeepsActiveStateToolsVisible() {
        val visible = PlayerDockLogic.visibleDockTools(
            fullOrder, hiddenButtons = emptySet(), compact = true,
            activeToolIds = setOf("sleep_shortcut", "cast"),
        )
        assertTrue("sleep_shortcut" in visible)
        assertTrue("cast" in visible)
        assertEquals("more_settings", visible.last())
    }

    @Test
    fun noCompactionWhenHubDoorIsHidden() {
        val visible = PlayerDockLogic.visibleDockTools(
            fullOrder, hiddenButtons = setOf("more_settings"), compact = true,
        )
        // Sans ⋯, compacter rendrait des outils inaccessibles : on garde tout.
        assertEquals(fullOrder - "more_settings", visible)
    }

    @Test
    fun fullDockUnchangedWhenCompactOff() {
        val visible = PlayerDockLogic.visibleDockTools(
            fullOrder, hiddenButtons = setOf("cast"), compact = false,
        )
        assertEquals(fullOrder - "cast", visible)
    }

    @Test
    fun activeToolIdsReflectState() {
        val state = PlayerControlsState(
            sleepTimerActive = true,
            isCasting = true,
            speed = 1.5f,
            zoomMode = 1,
        )
        val active = PlayerDockLogic.activeToolIds(state)
        assertTrue("sleep_shortcut" in active)
        assertTrue("cast" in active)
        assertTrue("speed" in active)
        assertTrue("framing" in active)
        assertFalse("ab_loop" in active)
    }

    @Test
    fun glassFloorNeverDropsBelowReadableAlpha() {
        assertTrue(playerGlassFloorAlpha(0f, 0f) >= 0.62f)
        assertTrue(playerGlassFloorAlpha(Float.NaN, Float.NaN) >= 0.62f)
        assertTrue(playerGlassFloorAlpha(1f, 1f) <= 0.94f)
        assertTrue(playerGlassFloorAlpha(0.85f, 0.72f) >= 0.72f)
    }

    @Test
    fun everyThemeHasPreviewSpec() {
        val specs = PlayerThemePreviews.all()
        assertEquals(ThemeProvider.all.size, specs.size)
        assertEquals(ThemeProvider.all.keys.toList(), specs.map { it.themeId })
        specs.forEach { spec ->
            assertTrue(spec.label.isNotBlank())
            assertTrue(spec.description.isNotBlank())
            assertTrue(spec.playSizeDp >= PlayerHudMetrics.MIN_TOUCH_DP)
        }
    }
}
