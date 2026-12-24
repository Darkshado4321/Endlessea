package dev.endlesssea.app.ui.player

import dev.endlesssea.app.ui.player.session.ReliabilityBSessionLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReliabilityBSessionLogicTest {

    @Test fun resumeMidEpisodeKeepsPosition() {
        assertEquals(600_000L, ReliabilityBSessionLogic.resumePositionMs(600_000L, 1_440_000L, false, 90))
    }

    @Test fun resumeNearEndRestartsInsteadOfAutoAdvancing() {
        // À 5 s de la fin, reprendre déclenchait ENDED + épisode suivant.
        assertEquals(0L, ReliabilityBSessionLogic.resumePositionMs(1_435_000L, 1_440_000L, false, 90))
        assertEquals(0L, ReliabilityBSessionLogic.resumePositionMs(1_440_000L, 1_440_000L, false, 90))
        assertEquals(0L, ReliabilityBSessionLogic.resumePositionMs(2_000_000L, 1_440_000L, false, 90))
    }

    @Test fun watchedEpisodeRestartsButRewatchInProgressResumes() {
        assertEquals(0L, ReliabilityBSessionLogic.resumePositionMs(1_350_000L, 1_440_000L, true, 90))
        assertEquals(300_000L, ReliabilityBSessionLogic.resumePositionMs(300_000L, 1_440_000L, true, 90))
    }

    @Test fun resumeWithUnknownDurationKeepsPosition() {
        assertEquals(123_000L, ReliabilityBSessionLogic.resumePositionMs(123_000L, 0L, false, 90))
        assertEquals(0L, ReliabilityBSessionLogic.resumePositionMs(-5L, 0L, false, 90))
    }

    @Test fun clampResumeBeyondKnownDurationRestarts() {
        assertEquals(0L, ReliabilityBSessionLogic.clampResumeMs(1_500_000L, 1_440_000L))
        assertEquals(700_000L, ReliabilityBSessionLogic.clampResumeMs(700_000L, 1_440_000L))
        assertEquals(700_000L, ReliabilityBSessionLogic.clampResumeMs(700_000L, 0L))
    }

    @Test fun seekFractionWithoutDurationDoesNotSeek() {
        // Durée inconnue : l'ancien calcul seekait vers 0 (redémarrage).
        assertNull(ReliabilityBSessionLogic.seekFractionTargetMs(0.5f, 0L))
        assertNull(ReliabilityBSessionLogic.seekFractionTargetMs(Float.NaN, 1_000L))
        assertEquals(500L, ReliabilityBSessionLogic.seekFractionTargetMs(0.5f, 1_000L))
        assertEquals(1_000L, ReliabilityBSessionLogic.seekFractionTargetMs(1.4f, 1_000L))
        assertEquals(0L, ReliabilityBSessionLogic.seekFractionTargetMs(-0.2f, 1_000L))
    }

    @Test fun clampSeekTargetBounds() {
        assertEquals(1_000L, ReliabilityBSessionLogic.clampSeekTargetMs(5_000L, 1_000L))
        assertEquals(0L, ReliabilityBSessionLogic.clampSeekTargetMs(-5L, 1_000L))
        assertEquals(5_000L, ReliabilityBSessionLogic.clampSeekTargetMs(5_000L, 0L))
    }

    @Test fun persistablePositionEndedUsesDuration() {
        assertEquals(1_440_000L, ReliabilityBSessionLogic.persistablePositionMs(0L, 1_440_000L, true))
        assertEquals(1_440_000L, ReliabilityBSessionLogic.persistablePositionMs(9_999_999L, 1_440_000L, false))
        assertEquals(0L, ReliabilityBSessionLogic.persistablePositionMs(-1L, 0L, false))
    }

    @Test fun watchedIsStickyAndDurationNeverRegressesToZero() {
        assertTrue(ReliabilityBSessionLogic.mergeWatched(true, false))
        assertTrue(ReliabilityBSessionLogic.mergeWatched(false, true))
        assertFalse(ReliabilityBSessionLogic.mergeWatched(false, false))
        assertEquals(1_440_000L, ReliabilityBSessionLogic.mergeDurationMs(1_440_000L, 0L))
        assertEquals(1_500_000L, ReliabilityBSessionLogic.mergeDurationMs(1_440_000L, 1_500_000L))
    }

    @Test fun shouldPersistDedupesPausedAndEndedRepeats() {
        val base = ReliabilityBSessionLogic.PersistSnapshot("e1", 600_000L, 1_440_000L, false, false)
        assertTrue(ReliabilityBSessionLogic.shouldPersist(null, base))
        assertFalse(ReliabilityBSessionLogic.shouldPersist(base, base.copy()))
        assertFalse(ReliabilityBSessionLogic.shouldPersist(base, base.copy(positionMs = 600_500L)))
        assertTrue(ReliabilityBSessionLogic.shouldPersist(base, base.copy(positionMs = 605_000L)))
        assertTrue(ReliabilityBSessionLogic.shouldPersist(base, base.copy(watched = true)))
        assertTrue(ReliabilityBSessionLogic.shouldPersist(base, base.copy(episodeId = "e2")))
        val ended = base.copy(positionMs = 1_440_000L, watched = true, ended = true)
        assertFalse(ReliabilityBSessionLogic.shouldPersist(ended, ended.copy()))
    }

    @Test fun trackerNotifiedOncePerEpisode() {
        assertTrue(ReliabilityBSessionLogic.shouldNotifyTracker(emptySet(), "e1", true))
        assertFalse(ReliabilityBSessionLogic.shouldNotifyTracker(setOf("e1"), "e1", true))
        assertFalse(ReliabilityBSessionLogic.shouldNotifyTracker(emptySet(), "e1", false))
        assertFalse(ReliabilityBSessionLogic.shouldNotifyTracker(emptySet(), "", true))
    }
}
