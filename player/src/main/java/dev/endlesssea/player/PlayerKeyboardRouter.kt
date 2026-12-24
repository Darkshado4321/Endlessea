package dev.endlesssea.player

import android.view.KeyEvent

enum class PlayerKeyAction {
    TOGGLE_PLAY_PAUSE,
    SEEK_BACK_SHORT,
    SEEK_FORWARD_SHORT,
    SEEK_BACK_FINE,
    SEEK_FORWARD_FINE,
    VOLUME_UP,
    VOLUME_DOWN,
    TOGGLE_FULLSCREEN_FIT,
    CYCLE_SUBTITLE,
    CYCLE_AUDIO,
    TOGGLE_VIDEO_PANEL,
    TOGGLE_MUTE,
    TOGGLE_AB_LOOP,
    TOGGLE_LIVE_SYNC_BAR,
    TOGGLE_CONTROLS,
    DISMISS_OR_BACK,
}

/**
 * Keyboard, D-Pad, and hardware media controller shortcut router for Endless Sea's video player.
 */
object PlayerKeyboardRouter {
    fun resolve(
        keyCode: Int,
        isShiftPressed: Boolean = false,
        isModalOpen: Boolean = false,
        // Répétitions système quand la touche reste enfoncée. Sans ce
        // garde, maintenir Espace/Entrée basculait lecture/pause en
        // rafale et maintenir M/S/A cyclait les pistes ; seuls les
        // sauts et le volume ont vocation à se répéter.
        // L'appelant doit passer nativeKeyEvent.repeatCount.
        repeatCount: Int = 0,
    ): PlayerKeyAction? {
        if (keyCode == KeyEvent.KEYCODE_ESCAPE || keyCode == KeyEvent.KEYCODE_BACK) {
            return if (repeatCount > 0) null else PlayerKeyAction.DISMISS_OR_BACK
        }
        if (isModalOpen) return null
        val action = when (keyCode) {
            KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_BUTTON_A,
            -> PlayerKeyAction.TOGGLE_PLAY_PAUSE

            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_MEDIA_REWIND,
            KeyEvent.KEYCODE_BUTTON_L1,
            -> if (isShiftPressed) PlayerKeyAction.SEEK_BACK_FINE else PlayerKeyAction.SEEK_BACK_SHORT

            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_BUTTON_R1,
            -> if (isShiftPressed) PlayerKeyAction.SEEK_FORWARD_FINE else PlayerKeyAction.SEEK_FORWARD_SHORT

            KeyEvent.KEYCODE_DPAD_UP -> PlayerKeyAction.VOLUME_UP
            KeyEvent.KEYCODE_DPAD_DOWN -> PlayerKeyAction.VOLUME_DOWN
            KeyEvent.KEYCODE_F -> PlayerKeyAction.TOGGLE_FULLSCREEN_FIT
            KeyEvent.KEYCODE_S -> PlayerKeyAction.CYCLE_SUBTITLE
            KeyEvent.KEYCODE_A -> PlayerKeyAction.CYCLE_AUDIO
            KeyEvent.KEYCODE_V -> PlayerKeyAction.TOGGLE_VIDEO_PANEL
            KeyEvent.KEYCODE_M -> PlayerKeyAction.TOGGLE_MUTE
            KeyEvent.KEYCODE_L -> PlayerKeyAction.TOGGLE_AB_LOOP
            KeyEvent.KEYCODE_Y, KeyEvent.KEYCODE_G -> PlayerKeyAction.TOGGLE_LIVE_SYNC_BAR
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> PlayerKeyAction.TOGGLE_CONTROLS
            else -> null
        }
        if (repeatCount > 0 && action !in REPEATABLE) return null
        return action
    }

    private val REPEATABLE = setOf(
        PlayerKeyAction.SEEK_BACK_SHORT,
        PlayerKeyAction.SEEK_FORWARD_SHORT,
        PlayerKeyAction.SEEK_BACK_FINE,
        PlayerKeyAction.SEEK_FORWARD_FINE,
        PlayerKeyAction.VOLUME_UP,
        PlayerKeyAction.VOLUME_DOWN,
    )
}
