package dev.endlesssea.app.ui.diagnostics

import android.app.ApplicationExitInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplicationExitReasonTest {

    @Test
    fun importantSystemExitReasonsAreHumanReadable() {
        assertEquals(
            "mémoire insuffisante",
            applicationExitReasonLabel(ApplicationExitInfo.REASON_LOW_MEMORY),
        )
        assertEquals(
            "ANR (interface bloquée)",
            applicationExitReasonLabel(ApplicationExitInfo.REASON_ANR),
        )
        assertEquals(
            "plantage Java/Kotlin",
            applicationExitReasonLabel(ApplicationExitInfo.REASON_CRASH),
        )
    }

    @Test
    fun futureReasonStillProducesUsefulText() {
        assertTrue(applicationExitReasonLabel(9_999).contains("9999"))
    }
}
