package dev.endlesssea.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier E : decisions pures du helper image (sans Android). */
class ReliabilityEHelperTest {

    @Test
    fun anime4k4kOverridesLowerUpscaleTarget() {
        assertEquals(
            2160,
            PlayerVideoSettingsHelper.effectiveTargetHeight(720, anime4k4k = true, videoScale = 1f),
        )
        assertEquals(
            720,
            PlayerVideoSettingsHelper.effectiveTargetHeight(720, anime4k4k = false, videoScale = 1f),
        )
    }

    @Test
    fun videoScaleDerivesTargetOnlyWithoutExplicitTarget() {
        assertEquals(
            1080,
            PlayerVideoSettingsHelper.effectiveTargetHeight(0, anime4k4k = false, videoScale = 1.5f),
        )
        assertEquals(
            2160,
            PlayerVideoSettingsHelper.effectiveTargetHeight(0, anime4k4k = false, videoScale = 2f),
        )
        assertEquals(
            0,
            PlayerVideoSettingsHelper.effectiveTargetHeight(0, anime4k4k = false, videoScale = Float.NaN),
        )
    }

    @Test
    fun videoSharpenActsBelowFormerFloorWithTarget() {
        assertEquals(0.2f, PlayerVideoSettingsHelper.videoSharpenContribution(0.2f, 1080))
        assertEquals(0f, PlayerVideoSettingsHelper.videoSharpenContribution(0f, 1080))
    }

    @Test
    fun videoSharpenDefaultIsNeutralWithoutTarget() {
        assertEquals(0f, PlayerVideoSettingsHelper.videoSharpenContribution(0.6f, 0))
        assertTrue(PlayerVideoSettingsHelper.videoSharpenContribution(1.6f, 0) > 0.9f)
        assertEquals(0f, PlayerVideoSettingsHelper.videoSharpenContribution(Float.NaN, 1080))
    }

    @Test
    fun anime4kBlockedOnlyByEmbedNotGpuNext() {
        assertTrue(PlayerVideoSettingsHelper.anime4kAllowed(mediacodecEmbed = false))
        assertFalse(PlayerVideoSettingsHelper.anime4kAllowed(mediacodecEmbed = true))
    }
}
