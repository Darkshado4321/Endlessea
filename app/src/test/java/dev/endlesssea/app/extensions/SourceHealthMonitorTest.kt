package dev.endlesssea.app.extensions

import android.content.Context
import android.content.SharedPreferences
import com.google.common.truth.Truth.assertThat
import dev.endlesssea.data.db.ExtensionDao
import dev.endlesssea.data.db.ExtensionEntity
import dev.endlesssea.extensions.api.EsExtension
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.ExtensionInfo
import dev.endlesssea.extensions.api.model.FilterSet
import dev.endlesssea.extensions.api.model.LinkRequest
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.MediaType
import dev.endlesssea.extensions.api.model.PagedResult
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.SearchItem
import dev.endlesssea.extensions.api.model.Season
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.extensions.loader.ExtensionRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock

class SourceHealthMonitorTest {

    private fun memoryPrefs(): SharedPreferences {
        val data = mutableMapOf<String, Any?>()
        val editor = mock(SharedPreferences.Editor::class.java)
        `when`(editor.putString(anyString(), anyString())).thenAnswer { inv ->
            data[inv.getArgument(0)] = inv.getArgument(1)
            editor
        }
        `when`(editor.putLong(anyString(), org.mockito.ArgumentMatchers.anyLong())).thenAnswer { inv ->
            data[inv.getArgument(0)] = inv.getArgument(1)
            editor
        }
        `when`(editor.apply()).then {}

        return mock(SharedPreferences::class.java).apply {
            `when`(getString(anyString(), org.mockito.ArgumentMatchers.nullable(String::class.java))).thenAnswer { inv ->
                (data[inv.getArgument(0)] as? String) ?: inv.getArgument(1)
            }
            `when`(getLong(anyString(), org.mockito.ArgumentMatchers.anyLong())).thenAnswer { inv ->
                (data[inv.getArgument(0)] as? Long) ?: inv.getArgument(1)
            }
            `when`(edit()).thenReturn(editor)
        }
    }

    private fun stubExt(
        id: String,
        name: String,
        searchItems: List<SearchItem>,
        links: List<VideoLink>,
    ): EsExtension = object : EsExtension {
        override val info = ExtensionInfo(id, name, 1, 1, listOf("fr"), setOf(MediaType.ANIME), emptySet())
        override suspend fun search(query: String, page: Int, filters: FilterSet) = PagedResult(searchItems, page, false)
        override suspend fun load(url: String) = MediaDetails(
            id = "$id:$url",
            url = url,
            title = "Titre Test",
            type = MediaType.ANIME,
            seasons = listOf(Season(number = 1, episodes = listOf(Episode("ep1", 1f, data = "ep1-data")))),
        )
        override suspend fun loadLinks(data: LinkRequest) = links
    }

    @Test
    fun checkAllEnabled_probesSearchDetailsAndLinksAndClassifiesStatus(): Unit = runBlocking {
        val prefs = memoryPrefs()
        val context = mock(Context::class.java).apply {
            `when`(getSharedPreferences(anyString(), anyInt())).thenReturn(prefs)
        }
        val dao = mock(ExtensionDao::class.java)
        `when`(dao.enabled()).thenReturn(
            listOf(
                ExtensionEntity("src.ok", "Source OK", 1, "1.0", 1),
                ExtensionEntity("src.nolinks", "Source Sans Liens", 1, "1.0", 1),
                ExtensionEntity("src.empty", "Source Sans Résultat", 1, "1.0", 1),
            ),
        )

        val item = SearchItem(id = "id1", title = "Anime One", url = "https://src.example/anime-1", type = MediaType.ANIME)
        val link = VideoLink("https://cdn.example/master.m3u8", StreamType.HLS, Quality.Q1080, "CDN")

        val registry = mock(ExtensionRegistry::class.java)
        `when`(registry.instance("src.ok")).thenReturn(stubExt("src.ok", "Source OK", listOf(item), listOf(link)))
        `when`(registry.instance("src.nolinks")).thenReturn(stubExt("src.nolinks", "Source Sans Liens", listOf(item), emptyList()))
        `when`(registry.instance("src.empty")).thenReturn(stubExt("src.empty", "Source Sans Résultat", emptyList(), emptyList()))

        val monitor = SourceHealthMonitor(dao, registry, context)
        monitor.checkAllEnabled()

        val reports = monitor.reports.value
        assertThat(reports["src.ok"]?.status).isEqualTo(SourceHealthStatus.HEALTHY)
        assertThat(reports["src.ok"]?.searchOk).isTrue()
        assertThat(reports["src.ok"]?.linksCount).isEqualTo(1)

        assertThat(reports["src.nolinks"]?.status).isEqualTo(SourceHealthStatus.DEGRADED)
        assertThat(reports["src.nolinks"]?.searchOk).isTrue()
        assertThat(reports["src.nolinks"]?.linksCount).isEqualTo(0)

        // Une source joignable mais vide pour la requête synthétique ne doit
        // pas être déclarée en panne ni ouvrir son circuit.
        assertThat(reports["src.empty"]?.status).isEqualTo(SourceHealthStatus.DEGRADED)
        assertThat(reports["src.empty"]?.searchOk).isFalse()
        assertThat(monitor.statsFor("src.empty")?.failCount).isEqualTo(0)

        // Verify persisted reports are reloaded on new instance
        val reloaded = SourceHealthMonitor(dao, registry, context)
        assertThat(reloaded.reports.value["src.ok"]?.status).isEqualTo(SourceHealthStatus.HEALTHY)
        assertThat(reloaded.reports.value["src.empty"]?.status).isEqualTo(SourceHealthStatus.DEGRADED)
    }

    @Test
    fun checkRotationBatch_rotatesFiveSourcesDailyAndRunsLinksWeekly(): Unit = runBlocking {
        val prefs = memoryPrefs()
        val context = mock(Context::class.java).apply {
            `when`(getSharedPreferences(anyString(), anyInt())).thenReturn(prefs)
        }
        val dao = mock(ExtensionDao::class.java)
        val entities = (1..7).map { idx -> ExtensionEntity("src.$idx", "Source $idx", 1, "1.0", 1) }
        `when`(dao.enabled()).thenReturn(entities)

        val item = SearchItem(id = "id1", title = "Anime One", url = "https://src.example/anime-1", type = MediaType.ANIME)
        val link = VideoLink("https://cdn.example/master.m3u8", StreamType.HLS, Quality.Q1080, "CDN")
        val linkCalls = mutableMapOf<String, Int>()
        val registry = mock(ExtensionRegistry::class.java)
        entities.forEach { e ->
            `when`(registry.instance(e.pkg)).thenReturn(
                object : EsExtension {
                    override val info = ExtensionInfo(e.pkg, e.name, 1, 1, listOf("fr"), setOf(MediaType.ANIME), emptySet())
                    override suspend fun search(query: String, page: Int, filters: FilterSet) = PagedResult(listOf(item), page, false)
                    override suspend fun load(url: String) = MediaDetails(
                        id = "${e.pkg}:$url",
                        url = url,
                        title = "Titre Test",
                        type = MediaType.ANIME,
                        seasons = listOf(Season(number = 1, episodes = listOf(Episode("ep1", 1f, data = "ep1-data")))),
                    )
                    override suspend fun loadLinks(data: LinkRequest): List<VideoLink> {
                        linkCalls[e.pkg] = (linkCalls[e.pkg] ?: 0) + 1
                        return listOf(link)
                    }
                },
            )
        }

        val monitor = SourceHealthMonitor(dao, registry, context)
        val day1 = 1_700_000_000_000L
        monitor.checkRotationBatch(limit = 5, forceLinksProbe = false, nowMs = day1)
        // First 5 probed (with first-time loadLinks)
        assertThat(monitor.reports.value.keys).containsExactly("src.1", "src.2", "src.3", "src.4", "src.5")
        assertThat(linkCalls["src.1"]).isEqualTo(1)

        // Day 2: remaining 2 never-checked sources are probed first, then 3 oldest; none re-run loadLinks if already probed <7d ago
        val day2 = day1 + 24L * 3_600_000L
        monitor.checkRotationBatch(limit = 5, forceLinksProbe = false, nowMs = day2)
        assertThat(monitor.reports.value.keys).hasSize(7)
        assertThat(linkCalls["src.6"]).isEqualTo(1)
        assertThat(linkCalls["src.7"]).isEqualTo(1)
        assertThat(linkCalls["src.1"]).isEqualTo(1) // skipped weekly links on intermediate check

        // Day 9 (>= 7 days later): weekly links probe triggers again
        val day9 = day1 + 8L * 24L * 3_600_000L
        monitor.checkRotationBatch(limit = 7, forceLinksProbe = false, nowMs = day9)
        assertThat(linkCalls["src.1"]).isEqualTo(2)
    }
}
