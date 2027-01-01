package dev.endlesssea.core.catalogues

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** §chantier-I — tests purs des idées catalogues (écrits, non lancés ici). */
class CataloguesLogicTest {

    private fun item(
        id: String,
        kind: MixedHomeFeedPlanner.Kind,
        rating: Double? = null,
        year: Int? = null,
        genres: List<String> = emptyList(),
        completed: Boolean = false,
        lastSeenAtMs: Long = 0L,
    ) = MixedHomeFeedPlanner.Item(
        id = id, title = "Titre $id", kind = kind, year = year,
        genres = genres, rating = rating, completed = completed,
        lastSeenAtMs = lastSeenAtMs,
    )

    // ── Accueil mixte (Animetail) ────────────────────────────────────────

    @Test fun heroMixesKindsWithCapAndIsDeterministic() {
        val trending = (1..10).map { item("a$it", MixedHomeFeedPlanner.Kind.ANIME, 9.0) } +
            item("f1", MixedHomeFeedPlanner.Kind.FILM, 7.0) +
            item("s1", MixedHomeFeedPlanner.Kind.SERIE, 7.0)
        val config = MixedHomeFeedPlanner.Config(heroSize = 7, rotationSeed = 42L)
        val first = MixedHomeFeedPlanner.hero(trending, emptyList(), config)
        val second = MixedHomeFeedPlanner.hero(trending, emptyList(), config)
        assertEquals(first, second) // pas de shuffled() : stable
        assertEquals(7, first.size)
        assertTrue(first.any { it.kind == MixedHomeFeedPlanner.Kind.FILM })
        assertTrue(first.any { it.kind == MixedHomeFeedPlanner.Kind.SERIE })
        assertTrue(first.count { it.kind == MixedHomeFeedPlanner.Kind.ANIME } <= 5)
    }

    @Test fun heroFallsBackToLibraryWhenNoTrending() {
        val library = listOf(item("l1", MixedHomeFeedPlanner.Kind.ANIME))
        val hero = MixedHomeFeedPlanner.hero(emptyList(), library, MixedHomeFeedPlanner.Config())
        assertEquals(listOf("l1"), hero.map { it.id })
    }

    @Test fun crossReferenceUsesYearToAvoidHomonyms() {
        val library = listOf(
            MixedHomeFeedPlanner.Item("old", "Remake", MixedHomeFeedPlanner.Kind.ANIME, year = 1990),
        )
        val trending = listOf(
            MixedHomeFeedPlanner.Item("new", "Remake", MixedHomeFeedPlanner.Kind.ANIME, year = 2024),
            MixedHomeFeedPlanner.Item("x", "Remake", MixedHomeFeedPlanner.Kind.ANIME, year = 1990),
        )
        val crossed = MixedHomeFeedPlanner.crossReference(trending, library)
        assertFalse(crossed[0].inLibrary)
        assertTrue(crossed[1].inLibrary)
        assertEquals("old", crossed[1].id)
    }

    @Test fun becauseYouWatchedExplainsSharedGenres() {
        val history = listOf(
            item("seen", MixedHomeFeedPlanner.Kind.ANIME, genres = listOf("Action", "Drame"), lastSeenAtMs = 10),
        )
        val candidates = listOf(
            item("c1", MixedHomeFeedPlanner.Kind.ANIME, genres = listOf("action")),
            item("c2", MixedHomeFeedPlanner.Kind.FILM, genres = listOf("Comédie")),
            item("seen", MixedHomeFeedPlanner.Kind.ANIME, genres = listOf("Action")),
        )
        val result = MixedHomeFeedPlanner.becauseYouWatched(
            history, candidates, MixedHomeFeedPlanner.Config(),
        )
        assertEquals(listOf("c1"), result?.items?.map { it.id })
        assertEquals(listOf("action"), result?.sharedGenres)
        assertNull(
            MixedHomeFeedPlanner.becauseYouWatched(emptyList(), candidates, MixedHomeFeedPlanner.Config()),
        )
    }

    // ── Collections locales (Tatakai / Venera) ───────────────────────────

    @Test fun tierBoardMoveKeepsUniquenessAndDensePositions() {
        var board = LocalCollections.TierBoard("Mes animés")
        board = board.move("a", LocalCollections.Tier.S)
        board = board.move("b", LocalCollections.Tier.S)
        board = board.move("a", LocalCollections.Tier.A) // déplace, ne duplique pas
        assertEquals(listOf("b"), board.byTier(LocalCollections.Tier.S).map { it.mediaId })
        assertEquals(listOf("a"), board.byTier(LocalCollections.Tier.A).map { it.mediaId })
        assertEquals(0, board.byTier(LocalCollections.Tier.A).first().position)
    }

    @Test fun playlistMoveAndDedup() {
        val playlist = LocalCollections.Playlist("Week-end", listOf("a", "b", "a", "c"))
            .normalized()
        assertEquals(listOf("a", "b", "c"), playlist.mediaIds)
        assertEquals(listOf("b", "c", "a"), playlist.move(0, 2).mediaIds)
        assertEquals(playlist.mediaIds, playlist.move(9, 0).mediaIds)
    }

    @Test fun collectionExportImportRoundTrip() {
        val board = LocalCollections.TierBoard("Top\t2026")
            .move("m1", LocalCollections.Tier.S)
            .move("m2", LocalCollections.Tier.B)
        val imported = LocalCollections.importCollection(
            LocalCollections.exportTierBoard(board),
        )
        assertTrue(imported is LocalCollections.ImportResult.TierImported)
        val back = (imported as LocalCollections.ImportResult.TierImported).board
        assertEquals("Top\t2026", back.name)
        assertEquals(board.normalized().entries, back.entries)

        val playlist = LocalCollections.Playlist("À voir", listOf("x", "y"), "desc")
        val importedPlaylist = LocalCollections.importCollection(
            LocalCollections.exportPlaylist(playlist),
        )
        assertTrue(importedPlaylist is LocalCollections.ImportResult.PlaylistImported)
        assertEquals(
            listOf("x", "y"),
            (importedPlaylist as LocalCollections.ImportResult.PlaylistImported).playlist.mediaIds,
        )
        assertTrue(
            LocalCollections.importCollection("n'importe quoi")
                is LocalCollections.ImportResult.Rejected,
        )
    }

    @Test fun followChecksRespectMinInterval() {
        val now = 10L * 24 * 3600 * 1000
        val checks = mapOf(
            "fresh" to LocalCollections.FollowCheck("fresh", lastCheckedAtMs = now - 1000),
            "stale" to LocalCollections.FollowCheck("stale", lastCheckedAtMs = now - 2L * 24 * 3600 * 1000),
        )
        val plan = LocalCollections.planFollowChecks(listOf("fresh", "stale", "new"), checks, now)
        assertEquals(listOf("stale", "new"), plan.toCheck.map { it.mediaId })
        assertEquals(1, plan.skippedFresh)
        assertEquals(3, LocalCollections.newEpisodesSince(
            LocalCollections.FollowCheck("x", lastKnownEpisodeCount = 5), 8,
        ))
        assertEquals(0, LocalCollections.newEpisodesSince(
            LocalCollections.FollowCheck("x", lastKnownEpisodeCount = 5), 3,
        ))
    }

    // ── Politiques de lecture (SmartTube) ────────────────────────────────

    @Test fun segmentPolicyPerCategory() {
        val intro = PlaybackPolicy.Segment(PlaybackPolicy.SegmentCategory.INTRO, 10_000, 100_000)
        val policy = PlaybackPolicy.Policy(
            actions = mapOf(
                PlaybackPolicy.SegmentCategory.INTRO to PlaybackPolicy.SegmentAction.SKIP_WITH_NOTICE,
            ),
        )
        val decision = PlaybackPolicy.decide(20_000, listOf(intro), policy)
        assertTrue(decision is PlaybackPolicy.Decision.AutoSkip)
        assertTrue((decision as PlaybackPolicy.Decision.AutoSkip).withNotice)
        // Déjà sauté + dontSkipAgain → bouton, pas de re-saut forcé.
        val again = PlaybackPolicy.decide(
            20_000, listOf(intro), policy,
            alreadySkipped = setOf(PlaybackPolicy.skipKey(intro)),
        )
        assertTrue(again is PlaybackPolicy.Decision.OfferButton)
        // Segment trop court : jamais de saut automatique.
        val short = PlaybackPolicy.Segment(PlaybackPolicy.SegmentCategory.INTRO, 0, 1_000)
        assertTrue(
            PlaybackPolicy.decide(500, listOf(short), policy)
                is PlaybackPolicy.Decision.OfferButton,
        )
        // Catégorie ignorée par défaut (aperçu).
        val preview = PlaybackPolicy.Segment(PlaybackPolicy.SegmentCategory.PREVIEW, 0, 30_000)
        assertEquals(
            PlaybackPolicy.Decision.None,
            PlaybackPolicy.decide(5_000, listOf(preview)),
        )
    }

    @Test fun markersMergeOverlaps() {
        val segments = listOf(
            PlaybackPolicy.Segment(PlaybackPolicy.SegmentCategory.INTRO, 0, 90_000),
            PlaybackPolicy.Segment(PlaybackPolicy.SegmentCategory.INTRO, 80_000, 100_000),
            PlaybackPolicy.Segment(PlaybackPolicy.SegmentCategory.CREDITS, 1_300_000, 1_400_000),
        )
        val markers = PlaybackPolicy.markers(segments)
        assertEquals(2, markers.size)
        assertEquals(100_000L, markers.first().endMs)
    }

    @Test fun codecRankingPrefersHardwareAndOrder() {
        val tracks = listOf(
            PlaybackPolicy.TrackOption("av1-sw", PlaybackPolicy.VideoCodec.AV1, 1080, hardwareDecoded = false),
            PlaybackPolicy.TrackOption("avc-hw", PlaybackPolicy.VideoCodec.AVC, 1080, hardwareDecoded = true),
            PlaybackPolicy.TrackOption("vp9-hw", PlaybackPolicy.VideoCodec.VP9, 1080, hardwareDecoded = true),
        )
        val ranked = PlaybackPolicy.rankTracks(tracks)
        assertEquals("vp9-hw", ranked.first().id) // matériel d'abord, puis ordre codec
        assertEquals(PlaybackPolicy.VideoCodec.VP9, PlaybackPolicy.codecOf("vp09.00.10.08"))
        assertEquals(PlaybackPolicy.VideoCodec.AVC, PlaybackPolicy.codecOf("avc1.640028"))
        assertTrue(PlaybackPolicy.explainChoice(ranked.first()).contains("matériel"))
    }

    // ── Règles nouveautés (AniVu/PodAura) + capacités (Miru) ─────────────

    @Test fun ruleMatchingScopeAndPattern() {
        val release = FeedRules.Release(
            mediaId = "m1", title = "Mon Animé", episodeLabel = "Épisode 12",
            sourceId = "src1", groupIds = setOf("suivis"),
        )
        assertTrue(FeedRules.matches(FeedRules.Rule("Suivis", groupIds = setOf("suivis")), release))
        assertTrue(FeedRules.matches(FeedRules.Rule("Motif", pattern = "animé*12"), release))
        assertFalse(FeedRules.matches(FeedRules.Rule("Autre", mediaIds = setOf("m2")), release))
        // Règle sans critère : invalide, ne matche jamais tout.
        assertFalse(FeedRules.matches(FeedRules.Rule("Vide"), release))
        val evaluations = FeedRules.evaluate(
            listOf(FeedRules.Rule("Suivis", groupIds = setOf("suivis"))),
            listOf(release),
        )
        assertTrue(evaluations.single().shouldNotify)
        assertEquals(listOf("Suivis"), evaluations.single().matchedRules)
    }

    @Test fun autoDownloadDecisionExplainsWaits() {
        val rule = FeedRules.AutoDownloadRule(mediaId = "m1", maxPending = 2)
        val release = FeedRules.Release(mediaId = "m1", title = "Titre")
        val metered = FeedRules.DeviceState(
            unmeteredNetwork = false, charging = true, batteryLow = false,
        )
        val wait = FeedRules.autoDownloadDecision(rule, release, metered)
        assertTrue(wait is FeedRules.AutoDecision.Wait)
        assertTrue((wait as FeedRules.AutoDecision.Wait).reason.contains("Wi-Fi"))
        val ok = FeedRules.DeviceState(
            unmeteredNetwork = true, charging = true, batteryLow = false,
        )
        assertEquals(
            FeedRules.AutoDecision.Download,
            FeedRules.autoDownloadDecision(rule, release, ok),
        )
        val capped = ok.copy(pendingForMedia = 2)
        assertTrue(
            FeedRules.autoDownloadDecision(rule, release, capped)
                is FeedRules.AutoDecision.Wait,
        )
    }

    @Test fun sourceCapabilitiesAndBoundedLog() {
        val caps = FeedRules.SourceCapabilities(
            sourceId = "ext1",
            capabilities = setOf(FeedRules.Capability.SEARCH, FeedRules.Capability.STREAM_LINKS),
            mediaKinds = setOf("anime"),
        )
        assertTrue(caps.can(FeedRules.Capability.SEARCH))
        assertFalse(caps.can(FeedRules.Capability.LIVE_TV))
        assertEquals(
            listOf(FeedRules.Capability.SEARCH, FeedRules.Capability.STREAM_LINKS),
            caps.visibleActions(),
        )
        val log = FeedRules.BoundedSourceLog(capacity = 2)
        log.add("Authorization: Bearer secret123")
        log.add("ligne 2")
        log.add("ligne 3")
        assertEquals(2, log.snapshot().size)
        assertFalse(log.snapshot().joinToString().contains("secret123"))
    }
}
