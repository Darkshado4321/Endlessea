package dev.endlesssea.app.captcha

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §captcha : jamais d'activité surgissante (modèle Kotatsu).
 */
class CaptchaPolicyTest {

    private fun ctx(
        userInitiated: Boolean = true,
        headlessAttempted: Boolean = false,
        sourceMuted: Boolean = false,
        autoOpenEnabled: Boolean = true,
    ) = CaptchaPolicy.Context(userInitiated, headlessAttempted, sourceMuted, autoOpenEnabled)

    @Test
    fun `the invisible attempt always comes first`() {
        // Y compris en tache de fond : c'est le seul chemin qui ne derange pas.
        assertThat(CaptchaPolicy.decide(ctx(userInitiated = true)))
            .isEqualTo(CaptchaPolicy.Action.HEADLESS)
        assertThat(CaptchaPolicy.decide(ctx(userInitiated = false)))
            .isEqualTo(CaptchaPolicy.Action.HEADLESS)
    }

    @Test
    fun `a background task never steals the foreground`() {
        // C'est le defaut corrige : une recherche de fond ouvrait une
        // activite plein ecran par-dessus ce que regardait l'utilisateur.
        val action = CaptchaPolicy.decide(ctx(userInitiated = false, headlessAttempted = true))
        assertThat(action).isEqualTo(CaptchaPolicy.Action.NOTIFY)
    }

    @Test
    fun `a user-initiated action may open the page once invisible failed`() {
        val action = CaptchaPolicy.decide(ctx(userInitiated = true, headlessAttempted = true))
        assertThat(action).isEqualTo(CaptchaPolicy.Action.FOREGROUND)
    }

    @Test
    fun `disabling auto-open downgrades to a notification`() {
        val action = CaptchaPolicy.decide(
            ctx(userInitiated = true, headlessAttempted = true, autoOpenEnabled = false),
        )
        assertThat(action).isEqualTo(CaptchaPolicy.Action.NOTIFY)
    }

    @Test
    fun `a muted source wins over everything`() {
        // Y compris sur une action lancee par l'utilisateur : c'est le sens
        // meme du reglage par source.
        for (userInitiated in listOf(true, false)) {
            for (attempted in listOf(true, false)) {
                val action = CaptchaPolicy.decide(
                    ctx(userInitiated = userInitiated, headlessAttempted = attempted, sourceMuted = true),
                )
                assertThat(action).isEqualTo(CaptchaPolicy.Action.IGNORE)
            }
        }
    }

    @Test
    fun `an adult source stays hidden on the lock screen`() {
        assertThat(CaptchaPolicy.lockScreenVisibility(true)).isEqualTo(CaptchaPolicy.VISIBILITY_SECRET)
        assertThat(CaptchaPolicy.lockScreenVisibility(false)).isEqualTo(CaptchaPolicy.VISIBILITY_PRIVATE)
    }

    @Test
    fun `the notification never names an adult site`() {
        val text = CaptchaPolicy.notificationText("exemple-adulte.test", sourceIsNsfw = true)
        assertThat(text).doesNotContain("exemple-adulte")
        assertThat(CaptchaPolicy.notificationText("exemple.test", sourceIsNsfw = false))
            .contains("exemple.test")
    }

    @Test
    fun `a missing host does not produce an empty label`() {
        for (host in listOf(null, "", "   ")) {
            assertThat(CaptchaPolicy.notificationText(host, sourceIsNsfw = false)).isNotEmpty()
        }
    }

    @Test
    fun `the invisible attempt is given a bounded time`() {
        // Sans borne, une source injoignable bloquerait l'appel indefiniment.
        assertThat(CaptchaPolicy.HEADLESS_TIMEOUT_MS).isGreaterThan(0L)
        assertThat(CaptchaPolicy.HEADLESS_TIMEOUT_MS).isAtMost(60_000L)
    }
}
