package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier H — tests purs (écrits, non lancés dans ce chantier). */
class MediaAppsHTest {

    // SeekPreviewLogic -------------------------------------------------

    @Test
    fun `chapter at position, fractions and preview time`() {
        val chapters = listOf(
            SeekPreviewLogic.ChapterMark(0L, "Intro"),
            SeekPreviewLogic.ChapterMark(90_000L, "Partie 1"),
        )
        assertEquals("Partie 1", SeekPreviewLogic.chapterAt(chapters, 100_000L)?.name)
        assertEquals(
            listOf(0.25f),
            SeekPreviewLogic.chapterFractions(chapters, 360_000L),
        )
        assertEquals("1:02:03", SeekPreviewLogic.formatPreviewTime(3_723_000L))
        assertEquals("12:34", SeekPreviewLogic.formatPreviewTime(754_000L))
    }

    // PlaybackQueuePolicy ----------------------------------------------

    @Test
    fun `repeat one replays, repeat all wraps, off stops`() {
        val base = PlaybackQueuePolicy.QueueState(size = 3, currentIndex = 2)
        assertEquals(
            PlaybackQueuePolicy.NextAction.Stop,
            PlaybackQueuePolicy.onTrackEnded(base),
        )
        assertEquals(
            PlaybackQueuePolicy.NextAction.Play(0),
            PlaybackQueuePolicy.onTrackEnded(
                base.copy(repeatMode = PlaybackQueuePolicy.RepeatMode.ALL),
            ),
        )
        assertEquals(
            PlaybackQueuePolicy.NextAction.ReplayCurrent,
            PlaybackQueuePolicy.onTrackEnded(
                base.copy(repeatMode = PlaybackQueuePolicy.RepeatMode.ONE),
            ),
        )
    }

    @Test
    fun `shuffle is a permutation starting at current and deterministic`() {
        val order = PlaybackQueuePolicy.shuffledOrder(size = 10, currentIndex = 4, seed = 42L)
        assertEquals(4, order.first())
        assertEquals((0 until 10).toSet(), order.toSet())
        assertEquals(order, PlaybackQueuePolicy.shuffledOrder(10, 4, 42L))
    }

    @Test
    fun `previous restarts track after threshold`() {
        val state = PlaybackQueuePolicy.QueueState(size = 5, currentIndex = 2)
        assertEquals(
            PlaybackQueuePolicy.NextAction.ReplayCurrent,
            PlaybackQueuePolicy.previous(state, positionMs = 30_000L),
        )
        assertEquals(
            PlaybackQueuePolicy.NextAction.Play(1),
            PlaybackQueuePolicy.previous(state, positionMs = 1_000L),
        )
    }

    @Test
    fun `autoplay countdown respects cancellation`() {
        assertEquals(
            PlaybackQueuePolicy.AutoplayDecision.SHOW_COUNTDOWN,
            PlaybackQueuePolicy.autoplayDecision(
                autoplayEnabled = true, hasNext = true,
                cancelledForCurrent = false, remainingMs = 8_000L,
            ),
        )
        assertEquals(
            PlaybackQueuePolicy.AutoplayDecision.DO_NOTHING,
            PlaybackQueuePolicy.autoplayDecision(
                autoplayEnabled = true, hasNext = true,
                cancelledForCurrent = true, remainingMs = 8_000L,
            ),
        )
        assertEquals(8, PlaybackQueuePolicy.countdownSeconds(7_200L))
    }

    // AudioFocusPolicy --------------------------------------------------

    @Test
    fun `becoming noisy pauses without auto resume`() {
        val playing = AudioFocusPolicy.State(isPlaying = true, userPaused = false)
        val decision = AudioFocusPolicy.onEvent(playing, AudioFocusPolicy.Event.BECOMING_NOISY)
        assertTrue(decision.pause)
        val gain = AudioFocusPolicy.onEvent(decision.nextState, AudioFocusPolicy.Event.FOCUS_GAIN)
        assertFalse(gain.resume)
    }

    @Test
    fun `transient loss resumes only if it was playing and not user paused`() {
        val playing = AudioFocusPolicy.State(isPlaying = true, userPaused = false)
        val lost = AudioFocusPolicy.onEvent(playing, AudioFocusPolicy.Event.FOCUS_LOSS_TRANSIENT)
        assertTrue(lost.pause)
        assertTrue(
            AudioFocusPolicy.onEvent(lost.nextState, AudioFocusPolicy.Event.FOCUS_GAIN).resume,
        )
        val userPausedDuring = AudioFocusPolicy.onUserPlayPause(lost.nextState, playing = false)
        assertFalse(
            AudioFocusPolicy.onEvent(userPausedDuring, AudioFocusPolicy.Event.FOCUS_GAIN).resume,
        )
    }

    @Test
    fun `duck lowers volume without pausing when preferred`() {
        val playing = AudioFocusPolicy.State(isPlaying = true, userPaused = false)
        val decision = AudioFocusPolicy.onEvent(
            playing, AudioFocusPolicy.Event.FOCUS_LOSS_TRANSIENT_CAN_DUCK,
        )
        assertFalse(decision.pause)
        assertEquals(AudioFocusPolicy.DUCK_FACTOR, decision.volumeFactor, 0.001f)
    }

    // TrackSelectionPolicy ----------------------------------------------

    @Test
    fun `audio prefers language and avoids commentary`() {
        val tracks = listOf(
            TrackSelectionPolicy.Track("en", "eng", isDefault = true, channels = 6),
            TrackSelectionPolicy.Track("fr", "fre", channels = 2),
            TrackSelectionPolicy.Track("fr-com", "fr", isCommentary = true, channels = 2),
        )
        assertEquals(
            "fr",
            TrackSelectionPolicy.chooseAudio(tracks, listOf("fr", "en"))?.id,
        )
        assertEquals(
            "en",
            TrackSelectionPolicy.chooseAudio(tracks, listOf("fr"), rememberedId = "en")?.id,
        )
    }

    @Test
    fun `forced subtitles only when audio is understood`() {
        val tracks = listOf(
            TrackSelectionPolicy.Track("fr-full", "fr"),
            TrackSelectionPolicy.Track("fr-forced", "fr", isForced = true),
        )
        assertEquals(
            "fr-forced",
            TrackSelectionPolicy.chooseSubtitles(
                tracks, listOf("fr"),
                TrackSelectionPolicy.SubtitleMode.FORCED_ONLY, audioLanguage = "fr",
            )?.id,
        )
        assertEquals(
            "fr-full",
            TrackSelectionPolicy.chooseSubtitles(
                tracks, listOf("fr"),
                TrackSelectionPolicy.SubtitleMode.FORCED_ONLY, audioLanguage = "ja",
            )?.id,
        )
        assertNull(
            TrackSelectionPolicy.chooseSubtitles(
                tracks, listOf("fr"),
                TrackSelectionPolicy.SubtitleMode.OFF, audioLanguage = "ja",
            ),
        )
    }
}
