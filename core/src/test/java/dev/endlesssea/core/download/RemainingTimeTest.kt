package dev.endlesssea.core.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemainingTimeTest {
    @Test fun unknownUntilAWindowHasProgress() {
        assertEquals(-1, segmentEtaSeconds(elapsedMs = 10_000, completedInWindow = 0, remaining = 4))
        assertEquals(-1, segmentEtaSeconds(elapsedMs = 100, completedInWindow = 2, remaining = 4))
        assertEquals(-1, segmentEtaSeconds(elapsedMs = 2_000, completedInWindow = 2, remaining = 0))
    }

    @Test fun estimatesFromTheMeasuredWindowOnly() {
        assertEquals(8, segmentEtaSeconds(elapsedMs = 4_000, completedInWindow = 2, remaining = 4))
    }

    @Test fun hidesUnknownAndFormatsKnownTime() {
        assertNull(formatRemaining(-1))
        assertEquals("moins d'une min", formatRemaining(20))
        assertEquals("2 min", formatRemaining(90))
        assertEquals("1 h", formatRemaining(3600))
        assertEquals("1 h 5 min", formatRemaining(3900))
    }
}
