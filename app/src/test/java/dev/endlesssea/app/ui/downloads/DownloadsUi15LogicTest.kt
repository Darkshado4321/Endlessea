package dev.endlesssea.app.ui.downloads

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §tranche15-B — logique pure interface téléchargements (non exécutée ici). */
class DownloadsUi15LogicTest {

    private fun row(
        id: String = "1",
        title: String = "Épisode 12",
        status: String = "COMPLETED",
        bytes: Long = 100,
        subtitles: Boolean = false,
    ) = DownloadRowUi(
        id = id,
        title = title,
        detail = "",
        status = status,
        fraction = if (status == "COMPLETED") 1f else 0.5f,
        progressLabel = "",
        error = null,
        totalBytes = bytes,
        seriesTitle = "Série Été",
        hasLocalSubtitles = subtitles,
    )

    @Test
    fun `local search ignores accents and word order`() {
        assertThat(DownloadsUi15Logic.matchesQuery(row(), "episode ete")).isTrue()
        assertThat(DownloadsUi15Logic.matchesQuery(row(), "ete episode")).isTrue()
        assertThat(DownloadsUi15Logic.matchesQuery(row(), "hiver")).isFalse()
        assertThat(DownloadsUi15Logic.matchesQuery(row(), "  ")).isTrue()
    }

    @Test
    fun `tap never plays unfinished file`() {
        assertThat(DownloadsUi15Logic.cardTap("COMPLETED", false))
            .isEqualTo(DownloadsUi15Logic.CardTap.PLAY)
        assertThat(DownloadsUi15Logic.cardTap("DOWNLOADING", false))
            .isEqualTo(DownloadsUi15Logic.CardTap.DETAILS)
        assertThat(DownloadsUi15Logic.cardTap("FAILED", false))
            .isEqualTo(DownloadsUi15Logic.CardTap.DETAILS)
        assertThat(DownloadsUi15Logic.cardTap("COMPLETED", true))
            .isEqualTo(DownloadsUi15Logic.CardTap.TOGGLE_SELECTION)
    }

    @Test
    fun `cancel label and offline badge are honest`() {
        assertThat(DownloadsUi15Logic.cancelLabel("COMPLETED")).contains("Supprimer")
        assertThat(DownloadsUi15Logic.cancelLabel("DOWNLOADING")).contains("Annuler")
        assertThat(DownloadsUi15Logic.offlineBadge(row())).isEqualTo("Prêt hors ligne")
        assertThat(DownloadsUi15Logic.offlineBadge(row(subtitles = true)))
            .contains("sous-titres")
        assertThat(DownloadsUi15Logic.offlineBadge(row(status = "PAUSED"))).isNull()
    }

    @Test
    fun `selection summary counts releasable completed only`() {
        val rows = listOf(
            row("a", status = "COMPLETED", bytes = 300),
            row("b", status = "DOWNLOADING", bytes = 200),
            row("c", status = "PAUSED", bytes = 100),
            row("d", status = "COMPLETED", bytes = 999),
        )
        val summary = DownloadsUi15Logic.selectionSummary(rows, setOf("a", "b", "c"))
        assertThat(summary.count).isEqualTo(3)
        assertThat(summary.totalBytes).isEqualTo(600)
        assertThat(summary.releasableBytes).isEqualTo(300)
        assertThat(summary.pausable).isEqualTo(1)
        assertThat(summary.resumable).isEqualTo(1)
        assertThat(DownloadsUi15Logic.toggle(setOf("a"), "a")).isEmpty()
        assertThat(DownloadsUi15Logic.toggle(setOf("a"), "b")).containsExactly("a", "b")
    }

    @Test
    fun `queue and offline sections partition rows`() {
        val rows = listOf(row("a"), row("b", status = "QUEUED"), row("c", status = "FAILED"))
        assertThat(DownloadsUi15Logic.queueRows(rows).map { it.id }).containsExactly("b", "c")
        assertThat(DownloadsUi15Logic.offlineRows(rows).map { it.id }).containsExactly("a")
        assertThat(DownloadsUi15Logic.readyCount(rows)).isEqualTo(1)
    }

    @Test
    fun `destination label distinguishes chosen folder and public`() {
        assertThat(DownloadsUi15Logic.destinationLabel(null)).contains("Movies/EndlessSea")
        assertThat(
            DownloadsUi15Logic.destinationLabel("content://tree/primary%3ADownloads"),
        ).contains("Dossier choisi")
    }

    @Test
    fun `magnet validation`() {
        assertThat(DownloadsUi15Logic.magnetState("")).isEqualTo(DownloadsUi15Logic.MagnetState.EMPTY)
        assertThat(DownloadsUi15Logic.magnetState("magnet:?xt=urn:btih:abc"))
            .isEqualTo(DownloadsUi15Logic.MagnetState.VALID)
        assertThat(DownloadsUi15Logic.magnetState("magnet:?dn=x"))
            .isEqualTo(DownloadsUi15Logic.MagnetState.INVALID)
        assertThat(DownloadsUi15Logic.magnetHint("http://x")).contains("pas un magnet")
    }

    @Test
    fun `iptv downloadable only direct files`() {
        assertThat(DownloadsUi15Logic.iptvDownloadable("https://h/v.mp4?x=1")).isTrue()
        assertThat(DownloadsUi15Logic.iptvDownloadable("https://h/live.m3u8")).isFalse()
        assertThat(DownloadsUi15Logic.iptvDownloadable("udp://239.0.0.1:1234")).isFalse()
        assertThat(DownloadsUi15Logic.iptvDownloadRefusal("https://h/live.m3u8"))
            .contains("pas de fichier")
        assertThat(DownloadsUi15Logic.iptvDownloadRefusal("https://h/v.mkv")).isNull()
    }

    @Test
    fun `channel key is stable hash without url`() {
        val key = DownloadsUi15Logic.channelKey("https://h/live?password=secret")
        assertThat(key).hasLength(32)
        assertThat(key).doesNotContain("secret")
        assertThat(DownloadsUi15Logic.channelKey("https://h/live?password=secret"))
            .isEqualTo(key)
        assertThat(DownloadsUi15Logic.channelGroups(listOf(" Sport ", "", "Sport", "Info")))
            .containsExactly("Info", "Sport").inOrder()
    }

    @Test
    fun `notification state`() {
        assertThat(DownloadsUi15Logic.notificationState(34, true, true))
            .isEqualTo(DownloadsUi15Logic.NotificationState.ALLOWED)
        assertThat(DownloadsUi15Logic.notificationState(34, false, true))
            .isEqualTo(DownloadsUi15Logic.NotificationState.BLOCKED)
        assertThat(DownloadsUi15Logic.notificationState(30, false, true))
            .isEqualTo(DownloadsUi15Logic.NotificationState.NOT_REQUIRED)
        assertThat(DownloadsUi15Logic.notificationState(30, true, false))
            .isEqualTo(DownloadsUi15Logic.NotificationState.BLOCKED)
    }

    @Test
    fun `new variants resolve and unknown falls back`() {
        assertThat(DownloadsLayout.resolve("poster_grid")).isEqualTo("poster_grid")
        assertThat(DownloadsLayout.resolve("queue_offline")).isEqualTo("queue_offline")
        assertThat(DownloadsLayout.resolve("nimporte")).isEqualTo("cards")
    }
}
