package dev.endlesssea.app.player

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import org.junit.After
import org.junit.Before
import org.junit.Test

class NextEpisodePreloadCacheTest {

    @Before
    fun setUp() {
        NextEpisodePreloadCache.clear()
    }

    @After
    fun tearDown() {
        NextEpisodePreloadCache.clear()
    }

    @Test
    fun cacheAndNextMapping_trackPreloadedNextEpisodeAndExpireAfterTtl() {
        val ep2Links = listOf(VideoLink("https://cdn.example/ep2.m3u8", StreamType.HLS, Quality.Q1080, "Main"))
        NextEpisodePreloadCache.recordNextRef("ep1", "ep2", "S1 E2")

        assertThat(NextEpisodePreloadCache.isNextPreloaded("ep1")).isFalse()

        val t0 = 1_000_000L
        NextEpisodePreloadCache.put("ext:media1", "ep2", ep2Links, nowMs = t0)
        assertThat(NextEpisodePreloadCache.isNextPreloaded("ep1", nowMs = t0 + 1_000L)).isTrue()
        assertThat(NextEpisodePreloadCache.preloadedEpisodeIds.value).contains("ep2")
        assertThat(NextEpisodePreloadCache.nextMappings.value["ep1"]?.nextEpisodeLabel).isEqualTo("S1 E2")

        // Expired after >45 min TTL
        assertThat(NextEpisodePreloadCache.isNextPreloaded("ep1", nowMs = t0 + 50L * 60_000L)).isFalse()
        assertThat(NextEpisodePreloadCache.get("ep2", nowMs = t0 + 50L * 60_000L)).isNull()
    }
}
