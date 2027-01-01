package dev.endlesssea.app.ui.downloads

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §es-063 : groupements titre/saison, jauge et espace libérable. */
class DownloadsGroupingTest {

    private fun row(
        id: String,
        seriesKey: String,
        seriesTitle: String,
        status: String = "COMPLETED",
        bytes: Long = 0L,
        season: Int? = null,
        title: String = id,
    ) = DownloadRowUi(
        id = id,
        title = title,
        detail = "",
        status = status,
        fraction = if (status == "COMPLETED") 1f else 0.5f,
        progressLabel = "",
        error = null,
        totalBytes = bytes,
        seriesKey = seriesKey,
        seriesTitle = seriesTitle,
        season = season,
    )

    @Test
    fun `variant defaults to cards`() {
        assertThat(DownloadsLayout.resolve(null)).isEqualTo("cards")
        assertThat(DownloadsLayout.resolve("dense_list")).isEqualTo("dense_list")
        assertThat(DownloadsLayout.resolve("grouped_season")).isEqualTo("grouped_season")
        assertThat(DownloadsLayout.resolve("licorne")).isEqualTo("cards")
    }

    @Test
    fun `grouped title computes storage share and releasable`() {
        val rows = listOf(
            row("1", "s1", "Série Un", bytes = 300),
            row("2", "s1", "Série Un", status = "DOWNLOADING", bytes = 500),
            row("3", "s2", "Film", bytes = 100),
        )
        val groups = DownloadsGrouping.group(rows, "grouped_title")
        assertThat(groups.map { it.title })
            .containsExactly("Série Un", "Film").inOrder()
        val first = groups[0]
        assertThat(first.count).isEqualTo(2)
        assertThat(first.totalBytes).isEqualTo(800L)
        // Seul le terminé est libérable, jamais le téléchargement en cours.
        assertThat(first.releasableBytes).isEqualTo(300L)
        assertThat(first.storageShare).isWithin(0.001f).of(0.75f)
        assertThat(groups[1].storageShare).isWithin(0.001f).of(0.25f)
        assertThat(DownloadsGrouping.releasableBytes(rows)).isEqualTo(400L)
    }

    @Test
    fun `grouped season orders seasons and unknown last`() {
        val rows = listOf(
            row("1", "s1", "Série", season = 2),
            row("2", "s1", "Série", season = 1),
            row("3", "s1", "Série", title = "episode-special"),
            row("4", "s1", "Série", title = "Serie S02E07"),
        )
        val groups = DownloadsGrouping.group(rows, "grouped_season")
        assertThat(groups.map { it.title }).containsExactly(
            "Série · Saison 1",
            "Série · Saison 2",
            "Série",
        ).inOrder()
        assertThat(groups[1].count).isEqualTo(2)
    }

    @Test
    fun `season falls back to title patterns`() {
        assertThat(DownloadsGrouping.seasonOf(row("1", "s", "S", title = "Show S03E01")))
            .isEqualTo(3)
        assertThat(DownloadsGrouping.seasonOf(row("2", "s", "S", title = "Show Saison 4")))
            .isEqualTo(4)
        assertThat(DownloadsGrouping.seasonOf(row("3", "s", "S", season = 5, title = "S01E01")))
            .isEqualTo(5)
        assertThat(DownloadsGrouping.seasonOf(row("4", "s", "S", title = "Film")))
            .isNull()
    }

    @Test
    fun `empty and zero bytes do not divide by zero`() {
        assertThat(DownloadsGrouping.group(emptyList(), "grouped_title")).isEmpty()
        val groups = DownloadsGrouping.group(
            listOf(row("1", "s", "S", bytes = 0)),
            "grouped_title",
        )
        assertThat(groups[0].storageShare).isEqualTo(0f)
    }
}
