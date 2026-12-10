package dev.endlesssea.core.diag

import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test

class EsLogTest {

    @Before
    fun reset() {
        EsLog.clear()
    }

    @Test
    fun `e updates entriesFlow in reverse chronological order and respects clear`() {
        EsLog.e("Player", "ExoPlayer", "Playback warning", "codec=h264")
        EsLog.e("Download", "HlsEngine", "Segment retry", "seg=4", recoverable = false)

        val entries = EsLog.entriesFlow.value
        assertThat(entries).hasSize(2)
        assertThat(entries[0].category).isEqualTo("Download")
        assertThat(entries[0].recoverable).isFalse()
        assertThat(entries[1].component).isEqualTo("ExoPlayer")

        EsLog.clear()
        assertThat(EsLog.entriesFlow.value).isEmpty()
        assertThat(EsLog.entries()).isEmpty()
    }

    @Test
    fun `exportReport formats device info install diagnostics crash trace and logs`() {
        EsLog.e("Install", "ApkUpdater", "Verification signature ok")

        val report = EsLog.exportReport(
            appVersion = "2.0.3 (20300)",
            deviceSummary = "Modèle : realme RMX3611",
            crashTrace = "java.lang.IllegalStateException: boom",
            installDiagnostics = "Source : PackageInstaller",
        )

        assertThat(report).contains("2.0.3 (20300)")
        assertThat(report).contains("realme RMX3611")
        assertThat(report).contains("PackageInstaller")
        assertThat(report).contains("java.lang.IllegalStateException: boom")
        assertThat(report).contains("[Install/ApkUpdater] Verification signature ok")
    }
}
