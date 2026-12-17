package dev.endlesssea.app.analytics

import dev.endlesssea.core.analytics.ExtensionAnalyticsTracker
import dev.endlesssea.core.analytics.ExtensionErrorCategory
import dev.endlesssea.core.analytics.ExtensionInstallSource
import dev.endlesssea.core.analytics.ExtensionUsageAction
import dev.endlesssea.core.analytics.InMemoryAnalyticsStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAnalyticsZeroTelemetryTest {

    @Test
    fun `tracker stays strictly local and strips PII keys on export`() {
        val tracker = ExtensionAnalyticsTracker(storage = InMemoryAnalyticsStorage(), externalSink = null)
        assertFalse(tracker.isOptInEnabled())

        tracker.recordInstall(
            extensionId = "https://private.host/repos/alpha_source.esx?auth=secret_token",
            source = ExtensionInstallSource.DIRECT_URL,
            success = false,
            rawErrorReason = "HTTP 503",
        )
        assertEquals(0, tracker.summary.value.totalAttempts)

        tracker.setOptIn(true)
        tracker.recordInstall(
            extensionId = "https://private.host/repos/alpha_source.esx?auth=secret_token",
            source = ExtensionInstallSource.DIRECT_URL,
            success = false,
            rawErrorReason = "HTTP 503",
        )
        tracker.recordUsage(
            extensionId = "/data/user/0/dev.endlesssea.app/files/my_ext.json",
            action = ExtensionUsageAction.SEARCH,
            success = true,
            durationMs = 120L,
            resultCount = 12,
        )

        val exported = tracker.exportAnonymizedJson()
        assertTrue(exported.contains("\"totalAttempts\": 1"))
        assertFalse(exported.contains("secret_token"))
        assertFalse(exported.contains("private.host"))
        assertEquals(1, tracker.summary.value.errorCounts[ExtensionErrorCategory.NETWORK_OR_HTTP])
    }
}
