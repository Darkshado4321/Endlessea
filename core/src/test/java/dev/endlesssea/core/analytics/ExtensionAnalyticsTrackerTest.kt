package dev.endlesssea.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

private class RecordingSink : ExternalAnalyticsSink {
    val consents = mutableListOf<Boolean>()
    val installs = mutableListOf<ExtensionInstallEvent>()
    val usages = mutableListOf<ExtensionUsageEvent>()
    var resets = 0

    override fun setConsent(enabled: Boolean) { consents += enabled }
    override fun onInstallEvent(event: ExtensionInstallEvent) { installs += event }
    override fun onUsageEvent(event: ExtensionUsageEvent) { usages += event }
    override fun onReset() { resets++ }
}

class ExtensionAnalyticsTrackerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `analytics is strictly opt-out by default and drops events until opted in`() {
        var now = 1_000L
        val sink = RecordingSink()
        val tracker = ExtensionAnalyticsTracker(
            storage = InMemoryAnalyticsStorage(),
            clockMs = { now },
            externalSink = sink,
        )

        assertFalse(tracker.isOptInEnabled())
        assertEquals(listOf(false), sink.consents)
        tracker.recordInstall(
            extensionId = "dev.ext.alpha",
            source = ExtensionInstallSource.REPOSITORY,
            success = true,
            durationMs = 250L,
        )
        tracker.recordUsage(
            extensionId = "dev.ext.alpha",
            action = ExtensionUsageAction.SEARCH,
            success = true,
            durationMs = 180L,
            resultCount = 12,
        )
        assertEquals(0, tracker.summary.value.totalAttempts)
        assertEquals(0, tracker.summary.value.usageStats.totalUsageCalls)
        assertTrue(tracker.summary.value.recentEvents.isEmpty())
        assertTrue(sink.installs.isEmpty())
        assertTrue(sink.usages.isEmpty())

        tracker.setOptIn(true)
        assertTrue(tracker.isOptInEnabled())
        assertEquals(listOf(false, true), sink.consents)

        now = 2_000L
        tracker.recordInstall(
            extensionId = "dev.ext.alpha",
            source = ExtensionInstallSource.REPOSITORY,
            success = true,
            durationMs = 300L,
        )
        now = 3_000L
        tracker.recordInstall(
            extensionId = "dev.ext.beta",
            source = ExtensionInstallSource.REPOSITORY,
            success = false,
            rawErrorReason = "checksum mismatch",
            durationMs = 500L,
        )

        val summary = tracker.summary.value
        assertEquals(2, summary.totalAttempts)
        assertEquals(1, summary.successCount)
        assertEquals(1, summary.failureCount)
        assertEquals(50f, summary.successRatePercent, 0.01f)
        assertEquals(400L, summary.averageDurationMs)
        assertEquals(1, summary.errorCounts[ExtensionErrorCategory.CHECKSUM_MISMATCH])
        assertEquals(2, sink.installs.size)
    }

    @Test
    fun `runtime usage statistics track search catalog and extraction while forwarding anonymized events`() {
        var now = 10_000L
        val sink = RecordingSink()
        val tracker = ExtensionAnalyticsTracker(
            storage = InMemoryAnalyticsStorage(),
            clockMs = { now },
            externalSink = sink,
        )
        tracker.setOptIn(true)

        tracker.recordUsage(
            extensionId = "https://mirror.example.org/ext/voiranime.esx?secret=123",
            action = ExtensionUsageAction.SEARCH,
            success = true,
            durationMs = 150L,
            resultCount = 24,
        )
        now += 100L
        tracker.recordUsage(
            extensionId = "voiranime",
            action = ExtensionUsageAction.CATALOG,
            success = true,
            durationMs = 250L,
            resultCount = 20,
        )
        now += 100L
        tracker.recordUsage(
            extensionId = "voiranime",
            action = ExtensionUsageAction.EXTRACTION,
            success = false,
            rawErrorReason = "HTTP 503 timeout",
            durationMs = 500L,
            resultCount = 0,
        )

        val usage = tracker.summary.value.usageStats
        assertEquals(3, usage.totalUsageCalls)
        assertEquals(1, usage.searchCalls)
        assertEquals(1, usage.catalogCalls)
        assertEquals(1, usage.extractionCalls)
        assertEquals(300L, usage.averageUsageDurationMs)
        assertEquals(1, usage.topUsedExtensions.size)
        assertEquals("voiranime", usage.topUsedExtensions.first().extensionKey)
        assertEquals(3, sink.usages.size)
        assertEquals("voiranime", sink.usages.first().extensionKey)
        assertFalse(sink.usages.first().extensionKey.contains("http"))

        tracker.purgeData(keepOptInChoice = false)
        assertEquals(0, tracker.summary.value.usageStats.totalUsageCalls)
        assertEquals(1, sink.resets)
    }

    @Test
    fun `error classifier maps common install failures and strips URLs for privacy`() {
        assertEquals(
            ExtensionErrorCategory.CHECKSUM_MISMATCH,
            ExtensionErrorClassifier.classify("checksum mismatch"),
        )
        assertEquals(
            ExtensionErrorCategory.SIGNATURE_OR_CERT,
            ExtensionErrorClassifier.classify("signer changed (reinstall intentionally)"),
        )
        assertEquals(
            ExtensionErrorCategory.API_VERSION_INCOMPATIBLE,
            ExtensionErrorClassifier.classify("apiVersion 2 != 1"),
        )
        assertEquals(
            ExtensionErrorCategory.NETWORK_OR_HTTP,
            ExtensionErrorClassifier.classify("téléchargement impossible après plusieurs essais"),
        )
        assertEquals(
            ExtensionErrorCategory.IO_OR_STORAGE,
            ExtensionErrorClassifier.classify("copie impossible", IOException("disk full")),
        )
        assertEquals(
            "my_source",
            ExtensionErrorClassifier.sanitizeExtensionKey("https://secret.example.com/path/my_source.esx?token=abc"),
        )
    }

    @Test
    fun `file storage persists across reloads, recovers from corruption, and purges cleanly`() {
        val file = File(tempFolder.root, "analytics/ext.json")
        val tracker = ExtensionAnalyticsTracker(FileAnalyticsStorage(file))
        tracker.setOptIn(true)
        tracker.recordInstall("ext.one", ExtensionInstallSource.LOCAL_FILE, success = true, durationMs = 120L)
        tracker.recordInstall("ext.two", ExtensionInstallSource.AUTO_UPDATE, success = false, rawErrorReason = "HTTP 503", durationMs = 80L)
        tracker.recordUsage("ext.one", ExtensionUsageAction.SEARCH, success = true, durationMs = 95L, resultCount = 8)

        val reloaded = ExtensionAnalyticsTracker(FileAnalyticsStorage(file))
        assertTrue(reloaded.isOptInEnabled())
        assertEquals(2, reloaded.summary.value.totalAttempts)
        assertEquals(1, reloaded.summary.value.usageStats.searchCalls)
        assertEquals(1, reloaded.summary.value.errorCounts[ExtensionErrorCategory.NETWORK_OR_HTTP])

        val exported = reloaded.exportAnonymizedJson()
        assertTrue(exported.contains("local_opt_in_only_no_pii"))

        reloaded.purgeData(keepOptInChoice = false)
        assertFalse(file.exists())
        assertEquals(0, reloaded.summary.value.totalAttempts)
        assertEquals(0, reloaded.summary.value.usageStats.totalUsageCalls)

        // Corrupted file fallback
        file.parentFile?.mkdirs()
        file.writeText("{not valid json")
        val safeAfterCorruption = ExtensionAnalyticsTracker(FileAnalyticsStorage(file))
        assertFalse(safeAfterCorruption.isOptInEnabled())
        assertEquals(0, safeAfterCorruption.summary.value.totalAttempts)
    }
}
