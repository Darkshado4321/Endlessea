package dev.endlesssea.app.ui.focus

import android.view.KeyEvent
import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.TvKeyboardLogic
import org.junit.Test

/** ES-160 / ES-233 : entrée directionnelle, mémoire de focus, clavier TV. */
class EsFocusLogicTest {

    @Test
    fun `touches directionnelles reconnues, autres non`() {
        listOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_TAB,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_BACK,
        ).forEach { assertThat(EsInputLogic.isDirectionalKey(it)).isTrue() }
        listOf(
            KeyEvent.KEYCODE_A,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_MEDIA_PLAY,
        ).forEach { assertThat(EsInputLogic.isDirectionalKey(it)).isFalse() }
    }

    @Test
    fun `mode directionnel selon appareil et dernier geste`() {
        // TV : toujours.
        assertThat(
            EsInputLogic.keyboardActive(
                isTelevision = true, hasTouchscreen = false,
                hasDirectionalInput = true, directionalKeySeen = false,
            ),
        ).isTrue()
        // Sans tactile avec D-pad : toujours.
        assertThat(
            EsInputLogic.keyboardActive(
                isTelevision = false, hasTouchscreen = false,
                hasDirectionalInput = true, directionalKeySeen = false,
            ),
        ).isTrue()
        // Téléphone tactile : seulement après une vraie touche (le toucher
        // réinitialise directionalKeySeen côté activité).
        assertThat(
            EsInputLogic.keyboardActive(
                isTelevision = false, hasTouchscreen = true,
                hasDirectionalInput = true, directionalKeySeen = false,
            ),
        ).isFalse()
        assertThat(
            EsInputLogic.keyboardActive(
                isTelevision = false, hasTouchscreen = true,
                hasDirectionalInput = false, directionalKeySeen = true,
            ),
        ).isTrue()
    }

    @Test
    fun `retour de focus consomme une seule fois`() {
        val store = EsFocusMemoryStore()
        store.recordFocus("home", "card-42")
        // Pas encore de restauration tant que la portée est composée.
        assertThat(store.consumeRestore("home", "card-42")).isFalse()
        store.onScopeDisposed("home")
        assertThat(store.pendingFor("home")).isEqualTo("card-42")
        // Un autre élément ne consomme pas.
        assertThat(store.consumeRestore("home", "card-7")).isFalse()
        assertThat(store.consumeRestore("home", "card-42")).isTrue()
        assertThat(store.consumeRestore("home", "card-42")).isFalse()
        assertThat(store.hasAnyPending()).isFalse()
    }

    @Test
    fun `portees independantes et expiration`() {
        val store = EsFocusMemoryStore()
        store.recordFocus("home", "a")
        store.recordFocus("library", "b")
        store.onScopeDisposed("home")
        store.onScopeDisposed("library")
        store.clearPending("home")
        assertThat(store.pendingFor("home")).isNull()
        assertThat(store.pendingFor("library")).isEqualTo("b")
        assertThat(store.lastFocusedFor("home")).isEqualTo("a")
    }

    @Test
    fun `memoire bornee et cles vides ignorees`() {
        val store = EsFocusMemoryStore(capacity = 3)
        store.recordFocus("", "x")
        store.recordFocus("s", "")
        assertThat(store.lastFocusedFor("")).isNull()
        repeat(6) { i ->
            store.recordFocus("scope-$i", "item-$i")
            store.onScopeDisposed("scope-$i")
        }
        // Les plus anciennes portées sont évincées.
        assertThat(store.pendingFor("scope-0")).isNull()
        assertThat(store.pendingFor("scope-5")).isEqualTo("item-5")
    }

    @Test
    fun `clavier tv edition bornee`() {
        assertThat(TvKeyboardLogic.append("one", " ")).isEqualTo("one ")
        assertThat(TvKeyboardLogic.appendSpace("")).isEqualTo("")
        assertThat(TvKeyboardLogic.appendSpace("one ")).isEqualTo("one ")
        assertThat(TvKeyboardLogic.appendSpace("one")).isEqualTo("one ")
        assertThat(TvKeyboardLogic.backspace("")).isEqualTo("")
        assertThat(TvKeyboardLogic.backspace("ab")).isEqualTo("a")
        // Paire de substitution (emoji) retirée en entier.
        assertThat(TvKeyboardLogic.backspace("a\uD83D\uDE00")).isEqualTo("a")
        val long = "x".repeat(TvKeyboardLogic.MAX_QUERY_LENGTH)
        assertThat(TvKeyboardLogic.append(long, "y")).hasLength(TvKeyboardLogic.MAX_QUERY_LENGTH)
        // AZERTY : a/z/e/r/t/y en première rangée de lettres.
        assertThat(TvKeyboardLogic.ROWS[1].take(6))
            .containsExactly("a", "z", "e", "r", "t", "y").inOrder()
    }
}
