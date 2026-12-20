package dev.endlesssea.player

import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test

/**
 * §image : les réglages d'image ne doivent pas se dire actifs à tort.
 */
class MpvRuntimeStatusTest {

    @Before
    fun setUp() = MpvRuntimeStatus.resetForTests()

    @Test
    fun `nothing is active by default`() {
        // Etat actuel de l'application : le pont n'est jamais initialise.
        assertThat(MpvRuntimeStatus.isActive).isFalse()
        assertThat(MpvRuntimeStatus.reason).isEqualTo(MpvRuntimeStatus.Reason.NATIVES_MISSING)
    }

    @Test
    fun `natives alone are not enough`() {
        // Les .so presents mais le moteur jamais initialise : c'est
        // exactement le cas qui faisait croire les reglages operants.
        MpvRuntimeStatus.markNativesPresent(true)
        assertThat(MpvRuntimeStatus.isActive).isFalse()
        assertThat(MpvRuntimeStatus.reason).isEqualTo(MpvRuntimeStatus.Reason.NOT_INITIALIZED)
    }

    @Test
    fun `initialisation alone is not enough either`() {
        MpvRuntimeStatus.markInitialized(true)
        assertThat(MpvRuntimeStatus.isActive).isFalse()
    }

    @Test
    fun `both conditions make it active`() {
        MpvRuntimeStatus.markNativesPresent(true)
        MpvRuntimeStatus.markInitialized(true)
        assertThat(MpvRuntimeStatus.isActive).isTrue()
        assertThat(MpvRuntimeStatus.reason).isEqualTo(MpvRuntimeStatus.Reason.ACTIVE)
    }

    @Test
    fun `losing the natives deactivates the engine`() {
        MpvRuntimeStatus.markNativesPresent(true)
        MpvRuntimeStatus.markInitialized(true)
        MpvRuntimeStatus.markNativesPresent(false)
        assertThat(MpvRuntimeStatus.isActive).isFalse()
        assertThat(MpvRuntimeStatus.reason).isEqualTo(MpvRuntimeStatus.Reason.NATIVES_MISSING)
    }

    @Test
    fun `every inactive reason is explained to the user`() {
        for (reason in MpvRuntimeStatus.Reason.entries) {
            val text = MpvRuntimeStatus.explanation(reason)
            if (reason == MpvRuntimeStatus.Reason.ACTIVE) {
                assertThat(text).isEmpty()
            } else {
                assertThat(text).isNotEmpty()
                assertThat(text).contains("mpv")
            }
        }
    }
}
