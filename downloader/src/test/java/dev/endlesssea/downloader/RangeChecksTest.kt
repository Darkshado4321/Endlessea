package dev.endlesssea.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RangeChecksTest {
    @Test fun matchingRangeIsAccepted() {
        assertFalse(contentRangeConflicts("bytes 100-200/5000", requestStart = 100, expectedTotal = 5000))
        assertFalse(contentRangeConflicts(null, 0, 5000))
        assertFalse(contentRangeConflicts("bytes 0-10/*", 0, 5000))
    }

    @Test fun startOrTotalMismatchIsRejected() {
        assertTrue(contentRangeConflicts("bytes 0-200/5000", requestStart = 100, expectedTotal = 5000))
        assertTrue(contentRangeConflicts("bytes 100-200/4000", requestStart = 100, expectedTotal = 5000))
    }

    @Test fun missingPartialCannotResumeClaimedBytes() {
        assertTrue(directPartCanResume(exists = false, length = 0, claimedEnd = 0))
        assertFalse(directPartCanResume(exists = false, length = 0, claimedEnd = 4096))
        assertFalse(directPartCanResume(exists = true, length = 100, claimedEnd = 4096))
        assertTrue(directPartCanResume(exists = true, length = 4096, claimedEnd = 4096))
    }

    @Test fun claimedEndIgnoresUntouchedSegments() {
        assertEquals(0L, claimedDownloadEnd(listOf(0L, 1000L), listOf(0L, 0L)))
        assertEquals(1500L, claimedDownloadEnd(listOf(0L, 1000L), listOf(200L, 500L)))
    }
}
