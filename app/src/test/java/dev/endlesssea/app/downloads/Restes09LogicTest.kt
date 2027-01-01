package dev.endlesssea.app.downloads

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.appwidget.WidgetSnapshot
import dev.endlesssea.app.appwidget.downloadWidgetLines
import dev.endlesssea.app.navigation.NavigationBranches
import org.junit.Test

/** Restes 09 (chantier D) : widget téléchargements, deep links ES-044, bornes découverte. */
class Restes09LogicTest {

    private fun downloadsSnapshot(protectedProfile: Boolean) =
        WidgetSnapshot.DownloadsSnapshot(
            profileId = "p1",
            profileName = "Moi",
            protectedProfile = protectedProfile,
            activeCount = 1,
            queuedCount = 2,
            pausedCount = 0,
            completedCount = 3,
            items = listOf(
                WidgetSnapshot.DownloadItem("m1", "Titre Secret", "DOWNLOADING", 42),
                WidgetSnapshot.DownloadItem("m2", "Autre", "QUEUED", 0),
            ),
            updatedAtMs = 1L,
        )

    @Test
    fun `downloads widget protected profile serializes nothing`() {
        val encoded = WidgetSnapshot.encodeDownloads(downloadsSnapshot(true))
        assertThat(encoded).doesNotContain("Titre Secret")
        val decoded = WidgetSnapshot.decodeDownloads(encoded)
        assertThat(decoded?.visibleItems()).isEmpty()
        assertThat(decoded?.activeCount).isEqualTo(0)
        assertThat(downloadWidgetLines(decoded)).isEmpty()
    }

    @Test
    fun `downloads widget lines counters then items`() {
        val decoded = WidgetSnapshot.decodeDownloads(
            WidgetSnapshot.encodeDownloads(downloadsSnapshot(false)),
        )
        val lines = downloadWidgetLines(decoded)
        assertThat(lines.first()).contains("1 en cours")
        assertThat(lines.first()).contains("2 en file")
        assertThat(lines[1]).contains("42 %")
        assertThat(lines[2]).contains("en file")
        assertThat(downloadWidgetLines(null)).isEmpty()
    }

    @Test
    fun `deep link hosts map to tabs and malformed is inert`() {
        assertThat(NavigationBranches.tabForDeepLinkHost("downloads"))
            .isEqualTo("downloads")
        assertThat(NavigationBranches.tabForDeepLinkHost("SEARCH")).isEqualTo("search")
        assertThat(NavigationBranches.tabForDeepLinkHost("library")).isEqualTo("library")
        assertThat(NavigationBranches.tabForDeepLinkHost("agenda")).isEqualTo("agenda")
        assertThat(NavigationBranches.tabForDeepLinkHost("home")).isEqualTo("home")
        assertThat(NavigationBranches.tabForDeepLinkHost("media")).isNull()
        assertThat(NavigationBranches.tabForDeepLinkHost("auth")).isNull()
        assertThat(NavigationBranches.tabForDeepLinkHost("")).isNull()
        assertThat(NavigationBranches.tabForDeepLinkHost(null)).isNull()
        assertThat(NavigationBranches.tabForDeepLinkHost("downloads/evil")).isNull()
    }

    @Test
    fun `discovery bounds stay bounded`() {
        assertThat(AutoDownloadRunner.MAX_SERIES_PER_PASS).isAtMost(20)
        assertThat(AutoDownloadRunner.MAX_EPISODE_PAGES).isAtMost(3)
        assertThat(AutoDownloadRunner.SERIES_TIMEOUT_MS).isAtMost(30_000L)
        assertThat(AutoDownloadWork.PERIOD_HOURS).isAtLeast(1L)
    }
}
