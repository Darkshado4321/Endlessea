package dev.endlesssea.app.ui.plus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tranche 14-O — tests purs (non exécutés sans compilation). */
class PlusLogicTest {

    @Test
    fun episodeStatusCycleAndKey() {
        assertEquals(
            EpisodePersonalStatus.TO_WATCH,
            EpisodePersonalStatus.next(EpisodePersonalStatus.NONE),
        )
        assertEquals(
            EpisodePersonalStatus.NONE,
            EpisodePersonalStatus.next(EpisodePersonalStatus.SKIPPED),
        )
        assertEquals("media::ep1", episodeStatusKey(" media ", " ep1 "))
        assertEquals("ep:ep1", episodeStatusKey(null, "ep1"))
        assertEquals(EpisodePersonalStatus.NONE, EpisodePersonalStatus.of("inconnu"))
    }

    @Test
    fun episodePagination() {
        assertEquals(0, episodePageCount(0, 25))
        assertEquals(4, episodePageCount(100, 25))
        assertEquals(5, episodePageCount(101, 25))
        assertEquals(2, episodePageOf(50, 25))
        assertEquals(0, episodePageOf(-3, 25))
    }

    @Test
    fun availabilityPriorityIsHonest() {
        assertEquals(
            AvailabilityState.OFFLINE,
            availabilityOf(true, true, 0.5f, 3, true),
        )
        assertEquals(
            AvailabilityState.IN_PROGRESS,
            availabilityOf(false, true, 0.5f, 3, true),
        )
        assertEquals(
            AvailabilityState.UNSEEN,
            availabilityOf(false, true, 0f, 3, true),
        )
        assertEquals(
            AvailabilityState.UNKNOWN,
            availabilityOf(false, false, null, null, null),
        )
        assertEquals(
            AvailabilityState.SOURCE_DOWN,
            availabilityOf(false, false, null, null, false),
        )
    }

    @Test
    fun rowOptionsRoundTripAndPinnedOrder() {
        val options = RowDisplayOptions(pinned = true, maxItems = 999, compact = true)
        assertEquals(60, options.sanitized().maxItems)
        assertEquals(options.sanitized(), RowDisplayOptions.decode(options.encode()))
        assertEquals(RowDisplayOptions(), RowDisplayOptions.decode("garbage"))
        val rows = listOf("a", "b", "c")
        val pinned = applyRowOptions(rows) {
            if (it == "c") RowDisplayOptions(pinned = true) else RowDisplayOptions()
        }
        assertEquals(listOf("c", "a", "b"), pinned)
        assertEquals(10, effectiveRowLimit(10, 20))
        assertEquals(20, effectiveRowLimit(0, 20))
        assertEquals(10, effectiveRowLimit(10, 0))
    }

    @Test
    fun discoveryDefaultsStayCalmButKeepEveryOption() {
        assertEquals(5, DiscoverySlider.DEFAULTS.size)
        assertEquals(2, DiscoverySlider.DEFAULTS.count { it.enabled })
        assertEquals(
            setOf("genre", "rating"),
            DiscoverySlider.DEFAULTS.filter { it.enabled }.map { it.id }.toSet(),
        )
    }

    @Test
    fun discoverySlidersRoundTripAndMatch() {
        val sliders = DiscoverySlider.DEFAULTS.map {
            if (it.id == "genre") it.copy(value = "Action") else it
        }
        assertEquals(sliders, DiscoverySlider.decode(DiscoverySlider.encode(sliders)))
        // Un slider absent du stockage réapparaît.
        val partial = DiscoverySlider.decode("genre|Action|1")
        assertEquals(DiscoverySlider.DEFAULTS.size, partial.size)
        val genre = DiscoverySlider("genre", "Par genre", "action")
        assertTrue(discoveryMatches(genre, listOf("Action"), null, null, null))
        assertTrue(!discoveryMatches(genre, listOf("Drame"), null, null, null))
        val rating = DiscoverySlider("rating", "Mieux notés", "8")
        assertTrue(discoveryMatches(rating, emptyList(), null, null, 8.5))
        assertTrue(!discoveryMatches(rating, emptyList(), null, null, null))
    }

    @Test
    fun globalSearchRanking() {
        assertEquals(100, globalSearchScore("one piece", "One Piece"))
        assertTrue(globalSearchScore("piece", "One Piece") > 0)
        assertEquals(0, globalSearchScore("naruto", "One Piece"))
        val hits = rankGlobalHits(
            "thème",
            listOf(
                GlobalHit(GlobalHitKind.SETTING, "Thème sombre", "", "setting:theme"),
                GlobalHit(GlobalHitKind.TITLE, "Autre titre", "", "media:1"),
                GlobalHit(GlobalHitKind.ACTION, "Changer le thème", "", "action:theme"),
            ),
        )
        assertEquals(2, hits.size)
        assertEquals(GlobalHitKind.SETTING, hits.first().kind)
        assertTrue(rankGlobalHits("", hits).isEmpty())
    }

    @Test
    fun smartShelvesOnlyFromLibrary() {
        val items = listOf(
            ShelfCandidate("1", "A", genres = listOf("Action"), progress = 0.5f),
            ShelfCandidate("2", "B", genres = listOf("Action"), unseenCount = 4),
            ShelfCandidate("3", "C", genres = listOf("Action"), offline = true, rating = 9.0),
            ShelfCandidate("4", "D", genres = listOf("Drame")),
        )
        val shelves = smartShelves(items)
        assertTrue(shelves.any { it.id == "continue" && it.itemIds == listOf("1") })
        assertTrue(shelves.any { it.id == "unseen" && it.itemIds == listOf("2") })
        assertTrue(shelves.any { it.id == "offline" && it.itemIds == listOf("3") })
        assertTrue(shelves.any { it.id == "genre:action" && it.itemIds.size == 3 })
        assertTrue(smartShelves(emptyList()).isEmpty())
    }

    @Test
    fun swipeThresholds() {
        assertEquals(SwipeDirection.NONE, swipeDirection(10f, 400f))
        assertEquals(SwipeDirection.RIGHT, swipeDirection(150f, 400f))
        assertEquals(SwipeDirection.LEFT, swipeDirection(-150f, 400f))
        assertEquals(SwipeDirection.NONE, swipeDirection(500f, 0f))
    }

    @Test
    fun themeEditorMath() {
        val spec = ThemeEditorSpec(hueDeg = 370f, chroma = 2f, contrast = 5f).sanitized()
        assertEquals(10f, spec.hueDeg, 0.01f)
        assertEquals(1f, spec.chroma, 0.01f)
        assertEquals(1f, spec.contrast, 0.01f)
        assertEquals(spec, ThemeEditorSpec.decode(spec.encode()))
        val blue = ThemeEditorSpec(hueDeg = 210f, chroma = 0.8f)
        assertTrue(blue.contrastRatio(dark = true) > 3.0)
        assertTrue(blue.contrastRatio(dark = false) > 3.0)
        val grey = ThemeEditorSpec(chroma = 0f)
        val argb = grey.accentArgb(dark = true)
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        assertEquals(r, g)
        assertEquals(g, b)
        val fromBlue = ThemeEditorSpec.fromArgb(0xFF2196F3)
        assertTrue(fromBlue.hueDeg in 190f..220f)
    }

    @Test
    fun rotatingPosterVisitsAll() {
        assertEquals(-1, rotatingPosterIndex(0, 0L, 30_000L))
        assertEquals(0, rotatingPosterIndex(1, 999_999L, 30_000L))
        val seen = (0 until 6).map { slot ->
            rotatingPosterIndex(6, slot * 30_000L, 30_000L)
        }
        assertEquals((0 until 6).toSet(), seen.toSet())
    }

    @Test
    fun screensaverGate() {
        assertTrue(screensaverDue(true, true, 200_000L, 180_000L, true))
        assertTrue(!screensaverDue(false, true, 200_000L, 180_000L, true))
        assertTrue(!screensaverDue(true, false, 200_000L, 180_000L, true))
        assertTrue(!screensaverDue(true, true, 10_000L, 180_000L, true))
        assertTrue(!screensaverDue(true, true, 200_000L, 180_000L, false))
    }

    @Test
    fun subtitleProfileRoundTrip() {
        val profile = SubtitleSeriesProfile("français", -1500, 110, 100)
        assertEquals(profile, SubtitleSeriesProfile.decode(profile.encode()))
        assertTrue(SubtitleSeriesProfile().isDefault)
        assertEquals(
            125,
            SubtitleSeriesProfile(speedPercent = 999).sanitized().speedPercent,
        )
    }

    @Test
    fun subtitleResyncEstimateHonest() {
        val reference = (0 until 40).map { it * 4_000L + 1_000L }
        val target = reference.map { it - 2_500L }
        val estimate = estimateSubtitleOffset(reference, target)
        assertTrue(estimate != null)
        assertEquals(2_500L, estimate!!.offsetMs)
        assertTrue(estimate.confidence >= 0.35f)
        // Données insuffisantes ou incohérentes : null, pas d'invention.
        assertNull(estimateSubtitleOffset(listOf(1L, 2L), reference))
        val noise = (0 until 40).map { it * 7_919L % 100_000L }
        val noiseEstimate = estimateSubtitleOffset(reference, noise)
        assertTrue(noiseEstimate == null || noiseEstimate.confidence < 0.9f)
    }

    @Test
    fun extensionStoreLabels() {
        assertTrue(extensionPermissionLabel("INTERNET").contains("réseau"))
        assertTrue(extensionPermissionLabel("AUTRE").contains("AUTRE"))
        assertEquals(
            "Mise à jour disponible",
            extensionStoreStateLabel(installed = true, updateAvailable = true, enabled = true),
        )
        assertEquals(
            "Non installée",
            extensionStoreStateLabel(installed = false, updateAvailable = false, enabled = false),
        )
    }

    @Test
    fun unifyCalendarDedupes() {
        val entries = listOf(
            CalendarEntry("a", "Titre", "anime", 1_000_000L, episode = 3, fromLibrary = false),
            CalendarEntry("b", "titre", "anime", 1_000_600L, episode = 3, fromLibrary = true),
            CalendarEntry("c", "Film", "film", 900_000L, episode = 1),
            CalendarEntry("d", "", "anime", 800_000L, episode = 1),
        )
        val unified = unifyCalendar(entries)
        assertEquals(2, unified.size)
        assertEquals("Film", unified.first().title)
        assertTrue(unified.last().fromLibrary)
    }
}
