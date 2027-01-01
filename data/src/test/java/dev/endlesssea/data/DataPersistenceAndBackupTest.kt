package dev.endlesssea.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dev.endlesssea.data.backup.DataBackupRepository
import dev.endlesssea.data.db.DownloadSegmentEntity
import dev.endlesssea.data.db.DownloadTaskEntity
import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.data.db.EsDatabase
import dev.endlesssea.data.db.ExtensionEntity
import dev.endlesssea.data.db.GenreEntity
import dev.endlesssea.data.db.LibraryEntity
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.data.db.RepoEntity
import dev.endlesssea.data.db.SearchHistoryEntity
import dev.endlesssea.data.db.SkipButtonEntity
import dev.endlesssea.data.db.SkipCacheEntity
import dev.endlesssea.data.db.TrackerLinkEntity
import dev.endlesssea.data.db.WatchHistoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataPersistenceAndBackupTest {

    private lateinit var db: EsDatabase
    private lateinit var backupRepo: DataBackupRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            EsDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
        backupRepo = DataBackupRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun mediaAndEpisodes_roundTripAndTitleKeyLookup(): Unit = runBlocking {
        val mediaId = "ext.animesama:https://anime.example/hunting-wives"
        val media = MediaEntity(
            id = mediaId,
            extensionId = "ext.animesama",
            type = "SERIES",
            title = "The Hunting Wives",
            titleKey = "the hunting wives",
            synopsis = "Mystère au Texas.",
            posterUrl = "https://cdn.example/poster.jpg",
            year = 2025,
            episodeCount = 8,
        )
        val ep1 = EpisodeEntity(
            id = "$mediaId:S1:E1",
            mediaId = mediaId,
            season = 1,
            number = 1f,
            title = "Pilote",
            data = """{"url":"https://anime.example/ep1"}""",
        )
        val ep2 = EpisodeEntity(
            id = "$mediaId:S1:E2",
            mediaId = mediaId,
            season = 1,
            number = 2f,
            title = "Suite",
            data = """{"url":"https://anime.example/ep2"}""",
        )

        db.mediaDao().upsertAll(listOf(media))
        db.episodeDao().upsertAll(listOf(ep2, ep1))

        val loaded = db.mediaDao().byId(mediaId)
        assertThat(loaded).isNotNull()
        assertThat(loaded!!.title).isEqualTo("The Hunting Wives")
        assertThat(db.mediaDao().byIds(listOf(mediaId))).hasSize(1)

        val searched = db.mediaDao().searchLocal("hunting").first()
        assertThat(searched.map { it.id }).containsExactly(mediaId)

        val episodes = db.episodeDao().ofMedia(mediaId).first()
        assertThat(episodes.map { it.number }).containsExactly(1f, 2f).inOrder()
    }

    @Test
    fun libraryAndWatchHistory_statsAndResumeConsistency(): Unit = runBlocking {
        val mediaId = "ext.demo:solo"
        db.mediaDao().upsertAll(
            listOf(
                MediaEntity(
                    id = mediaId,
                    extensionId = "ext.demo",
                    type = "ANIME",
                    title = "Solo Leveling",
                    titleKey = "solo leveling",
                ),
            ),
        )
        db.libraryDao().upsert(
            LibraryEntity(
                mediaId = mediaId,
                category = "ANIME",
                favorite = true,
                status = "WATCHING",
            ),
        )
        assertThat(db.libraryDao().contains("default", mediaId)).isTrue()
        assertThat(db.mediaDao().observeLibraryMedia("default").first().map { it.id }).containsExactly(mediaId)

        db.watchHistoryDao().upsertAll(
            listOf(
                WatchHistoryEntity(
                    episodeId = "$mediaId:S1:E1",
                    mediaId = mediaId,
                    positionMs = 1_200_000L,
                    durationMs = 1_300_000L,
                    watched = true,
                    updatedAt = 1000L,
                ),
                WatchHistoryEntity(
                    episodeId = "$mediaId:S1:E2",
                    mediaId = mediaId,
                    positionMs = 420_000L,
                    durationMs = 1_300_000L,
                    watched = false,
                    updatedAt = 2000L,
                ),
            ),
        )

        val stats = db.watchHistoryDao().statsAll("default")
        assertThat(stats).hasSize(1)
        assertThat(stats.single().watchedCount).isEqualTo(1)
        assertThat(stats.single().total).isEqualTo(2)
        assertThat(db.watchHistoryDao().watchedCount("default", mediaId)).isEqualTo(1)

        val resume = db.watchHistoryDao().resumeForMedia("default", mediaId)
        assertThat(resume?.episodeId).isEqualTo("$mediaId:S1:E2")
        assertThat(resume?.positionMs).isEqualTo(420_000L)

        val continueList = db.watchHistoryDao().observeContinueWatching("default").first()
        assertThat(continueList.map { it.episodeId }).containsExactly("$mediaId:S1:E2")
    }

    @Test
    fun backupExportInspectAndRestore_replaceAndMergeRoundTrip(): Unit = runBlocking {
        val mediaId = "ext.fr:frieren"
        db.mediaDao().upsertAll(
            listOf(
                MediaEntity(
                    id = mediaId,
                    extensionId = "ext.fr",
                    type = "ANIME",
                    title = "Frieren",
                    titleKey = "frieren",
                    customTitle = "Sousou no Frieren",
                ),
            ),
        )
        db.episodeDao().upsertAll(
            listOf(
                EpisodeEntity(
                    id = "$mediaId:S1:E1",
                    mediaId = mediaId,
                    season = 1,
                    number = 1f,
                    title = "La fin du voyage",
                    data = "ep-1",
                ),
                EpisodeEntity(
                    id = "$mediaId:S1:E2",
                    mediaId = mediaId,
                    season = 1,
                    number = 2f,
                    title = "Magie",
                    data = "ep-2",
                ),
            ),
        )
        db.libraryDao().upsert(LibraryEntity(mediaId = mediaId, category = "ANIME", favorite = true, status = "WATCHING"))
        db.watchHistoryDao().upsertAll(
            listOf(
                WatchHistoryEntity("$mediaId:S1:E1", mediaId, positionMs = 300_000L, durationMs = 1_400_000L, watched = false, updatedAt = 5000L),
                WatchHistoryEntity("$mediaId:S1:E2", mediaId, positionMs = 900_000L, durationMs = 1_400_000L, watched = true, updatedAt = 8000L),
            ),
        )
        db.genreDao().upsert(GenreEntity(name = "Action", visible = true, position = 0, builtin = true))
        db.repoDao().upsert(RepoEntity(url = "https://repo.example/index.json", name = "Main Repo", enabled = true))
        db.extensionDao().upsert(
            ExtensionEntity(
                pkg = "ext.fr",
                name = "FR Source",
                version = 3,
                versionName = "3.0.0",
                apiVersion = 1,
                packageSha256 = "abc123",
            ),
        )
        db.trackerDao().upsertLinks(
            listOf(TrackerLinkEntity(mediaId = mediaId, service = "ANILIST", remoteId = "154587", title = "Frieren", progress = 2)),
        )
        db.searchHistoryDao().upsert(SearchHistoryEntity(query = "frieren", timestamp = 9000L))
        db.skipDao().upsertButtons(listOf(SkipButtonEntity(label = "+85s", seconds = 85, position = 0, enabled = true)))

        val json = backupRepo.exportJson(
            mapOf(
                "theme_mode" to 2,
                "sub_font_size" to 22,
                "player_auto_skip" to true,
            ),
        )
        val preview = backupRepo.inspectBackup(json).getOrThrow()
        assertThat(preview.mediaCount).isEqualTo(1)
        assertThat(preview.episodeCount).isEqualTo(2)
        assertThat(preview.libraryCount).isEqualTo(1)
        assertThat(preview.historyCount).isEqualTo(2)
        assertThat(preview.genreCount).isEqualTo(1)
        assertThat(preview.repoCount).isEqualTo(1)
        assertThat(preview.extensionCount).isEqualTo(1)
        assertThat(preview.trackerLinkCount).isEqualTo(1)
        assertThat(preview.searchHistoryCount).isEqualTo(1)
        assertThat(preview.skipButtonCount).isEqualTo(1)
        assertThat(preview.prefsCount).isEqualTo(3)

        // Wipe everything then replace-restore
        db.episodeDao().deleteAll()
        db.mediaDao().deleteAll()
        db.libraryDao().deleteEverywhere()
        db.watchHistoryDao().deleteEverywhere()
        db.genreDao().deleteAll()
        db.repoDao().deleteAll()
        db.extensionDao().deleteAll()
        db.trackerDao().deleteAllLinks()
        db.searchHistoryDao().clearEverywhere()
        db.skipDao().deleteAllButtons()

        var restoredPrefs: Map<String, Any?> = emptyMap()
        var restoredMergeFlag = true
        backupRepo.restore(
            json,
            merge = false,
            onRestorePrefs = { prefsMap, mergeFlag, _ ->
                restoredPrefs = prefsMap
                restoredMergeFlag = mergeFlag
            },
        ).getOrThrow()

        assertThat(restoredMergeFlag).isFalse()
        assertThat(restoredPrefs["theme_mode"]).isEqualTo(2)
        assertThat(db.mediaDao().byId(mediaId)?.customTitle).isEqualTo("Sousou no Frieren")
        assertThat(db.episodeDao().all()).hasSize(2)
        assertThat(db.trackerDao().allLinks().single().remoteId).isEqualTo("154587")
        assertThat(db.skipDao().allButtons().single().seconds).isEqualTo(85)

        // Modify local state and verify MERGE behavior:
        // E1 is newer locally (updatedAt=9999, watched=true) -> must keep local E1!
        // E2 is older locally (updatedAt=100, watched=false) -> backup E2 (updatedAt=8000, watched=true) must win!
        // Genre "action" (different case) already exists -> must NOT duplicate!
        db.watchHistoryDao().upsert(
            WatchHistoryEntity("$mediaId:S1:E1", mediaId, positionMs = 1_400_000L, durationMs = 1_400_000L, watched = true, updatedAt = 9999L),
        )
        db.watchHistoryDao().upsert(
            WatchHistoryEntity("$mediaId:S1:E2", mediaId, positionMs = 10_000L, durationMs = 1_400_000L, watched = false, updatedAt = 100L),
        )
        db.repoDao().upsert(RepoEntity(url = "https://extra.repo/index.json", name = "Extra"))

        backupRepo.restore(json, merge = true).getOrThrow()

        val e1After = db.watchHistoryDao().byEpisode("default", "$mediaId:S1:E1")!!
        assertThat(e1After.watched).isTrue()
        assertThat(e1After.updatedAt).isEqualTo(9999L)

        val e2After = db.watchHistoryDao().byEpisode("default", "$mediaId:S1:E2")!!
        assertThat(e2After.watched).isTrue()
        assertThat(e2After.updatedAt).isEqualTo(8000L)

        assertThat(db.genreDao().all()).hasSize(1)
        assertThat(db.repoDao().all()).hasSize(2)
    }

    @Test
    fun backupInspectAndRestore_plainUrlListAndValidation(): Unit = runBlocking {
        val rawUrls = """
            # Commentaire ignoré
            https://repo1.example/index.json
            https://repo2.example/index.json
        """.trimIndent()

        val preview = backupRepo.inspectBackup(rawUrls).getOrThrow()
        assertThat(preview.sourceLinesOnly).isEqualTo(2)
        assertThat(preview.repoCount).isEqualTo(2)

        backupRepo.restore(rawUrls, merge = false).getOrThrow()
        assertThat(db.repoDao().all().map { it.url }).containsExactly(
            "https://repo1.example/index.json",
            "https://repo2.example/index.json",
        )

        assertThat(backupRepo.inspectBackup("   ").isFailure).isTrue()
        assertThat(backupRepo.inspectBackup("{ invalid json").isFailure).isTrue()

        val oversized = "{ \"padding\": \"" + "a".repeat((DataBackupRepository.MAX_BACKUP_BYTES + 64).toInt()) + "\" }"
        assertThat(backupRepo.inspectBackup(oversized).isFailure).isTrue()
    }

    @Test
    fun downloadsAndSkipAndCatalogDaos_roundTripAndQueries(): Unit = runBlocking {
        val task = DownloadTaskEntity(
            id = "dl_1",
            mediaId = "m1",
            episodeId = "m1:S1:E1",
            url = "https://cdn.example/ep1.mp4",
            streamType = "DIRECT_FILE",
            targetUri = "file:///tmp/ep1.mp4",
            fileName = "ep1.mp4",
            totalBytes = 1000L,
            status = "DOWNLOADING",
        )
        db.downloadsDao().upsert(task)
        db.downloadsDao().upsertSegments(
            listOf(
                DownloadSegmentEntity("dl_1", 0, 0L, 499L, downloadedBytes = 500L, done = true),
                DownloadSegmentEntity("dl_1", 1, 500L, 999L, downloadedBytes = 100L, done = false),
            ),
        )

        val snap = db.downloadsDao().observeSegmentSnapshots().first().single()
        assertThat(snap.bytes).isEqualTo(600L)
        assertThat(snap.doneCount).isEqualTo(1L)
        assertThat(snap.totalCount).isEqualTo(2L)

        db.downloadsDao().updateStatus("dl_1", "COMPLETED")
        assertThat(db.downloadsDao().completedMediaIds()).containsExactly("m1")
        db.downloadsDao().delete("dl_1")
        assertThat(db.downloadsDao().segments("dl_1")).isEmpty()

        db.skipDao().put(
            SkipCacheEntity(
                cacheKey = "aniskip|m1|S1E1",
                provider = "aniskip",
                mediaKey = "m1",
                season = 1,
                episode = 1,
                json = """[{"type":"OP","startMs":5000,"endMs":90000}]""",
                fetchedAt = 1000L,
            ),
        )
        assertThat(db.skipDao().cachedFor("m1", 1, 1)).hasSize(1)
        db.skipDao().purgeOlderThan(2000L)
        assertThat(db.skipDao().cachedFor("m1", 1, 1)).isEmpty()

        db.repoDao().upsert(RepoEntity(url = "https://r1.example/index.json", name = "R1", enabled = true))
        db.repoDao().setEnabled("https://r1.example/index.json", false)
        assertThat(db.repoDao().enabled()).isEmpty()

        db.extensionDao().upsert(ExtensionEntity(pkg = "p1", name = "P1", version = 1, versionName = "1.0", apiVersion = 1, status = "ENABLED"))
        db.extensionDao().logError("p1", "timeout")
        assertThat(db.extensionDao().enabled().single().lastError).isEqualTo("timeout")

        db.searchHistoryDao().upsert(SearchHistoryEntity("naruto", 10L))
        db.searchHistoryDao().upsert(SearchHistoryEntity("bleach", 20L))
        assertThat(db.searchHistoryDao().observeRecent("default", 10).first().map { it.query })
            .containsExactly("bleach", "naruto").inOrder()
        db.searchHistoryDao().deleteQuery("default", "naruto")
        assertThat(db.searchHistoryDao().all("default").map { it.query }).containsExactly("bleach")

        // §profils : un autre profil ne voit pas — et n'efface pas — l'historique du premier.
        db.searchHistoryDao().upsert(SearchHistoryEntity("bleach", 30L, profileId = "enfants"))
        db.searchHistoryDao().upsert(SearchHistoryEntity("pokemon", 31L, profileId = "enfants"))
        assertThat(db.searchHistoryDao().all("default").map { it.query }).containsExactly("bleach")
        assertThat(db.searchHistoryDao().all("enfants").map { it.query })
            .containsExactly("pokemon", "bleach").inOrder()
        db.searchHistoryDao().clearAll("enfants")
        assertThat(db.searchHistoryDao().all("enfants")).isEmpty()
        assertThat(db.searchHistoryDao().all("default").map { it.query }).containsExactly("bleach")

        // §profils : même média, deux profils — deux entrées de bibliothèque distinctes.
        db.libraryDao().upsert(LibraryEntity(mediaId = "ext:solo", category = "ANIME", status = "WATCHING"))
        db.libraryDao().upsert(
            LibraryEntity(mediaId = "ext:solo", category = "ANIME", status = "COMPLETED", profileId = "enfants"),
        )
        assertThat(db.libraryDao().all("default").map { it.status }).containsExactly("WATCHING")
        assertThat(db.libraryDao().all("enfants").map { it.status }).containsExactly("COMPLETED")
        assertThat(db.libraryDao().allEverywhere()).hasSize(2)
        assertThat(db.libraryDao().contains("enfants", "ext:solo")).isTrue()
        assertThat(db.libraryDao().contains("invite", "ext:solo")).isFalse()

        db.libraryDao().remove("enfants", "ext:solo")
        assertThat(db.libraryDao().contains("enfants", "ext:solo")).isFalse()
        assertThat(db.libraryDao().contains("default", "ext:solo")).isTrue()

        // §profils : la reprise d'un épisode est propre à chaque profil.
        db.watchHistoryDao().upsert(
            WatchHistoryEntity("ext:solo:S1:E1", "ext:solo", positionMs = 300L, durationMs = 1000L),
        )
        db.watchHistoryDao().upsert(
            WatchHistoryEntity(
                "ext:solo:S1:E1", "ext:solo", positionMs = 900L, durationMs = 1000L,
                watched = true, profileId = "enfants",
            ),
        )
        assertThat(db.watchHistoryDao().byEpisode("default", "ext:solo:S1:E1")?.positionMs).isEqualTo(300L)
        assertThat(db.watchHistoryDao().byEpisode("enfants", "ext:solo:S1:E1")?.positionMs).isEqualTo(900L)
        assertThat(db.watchHistoryDao().watchedCount("default", "ext:solo")).isEqualTo(0)
        assertThat(db.watchHistoryDao().watchedCount("enfants", "ext:solo")).isEqualTo(1)
        // Celui du profil « enfants » est terminé : il ne doit pas figurer dans sa reprise.
        assertThat(db.watchHistoryDao().observeContinueWatching("enfants").first()).isEmpty()
        assertThat(db.watchHistoryDao().observeContinueWatching("default").first().map { it.episodeId })
            .contains("ext:solo:S1:E1")

        assertThat(db.watchHistoryDao().deleteAll("enfants")).isEqualTo(1)
        assertThat(db.watchHistoryDao().byEpisode("default", "ext:solo:S1:E1")).isNotNull()

        // §profils : les boutons de saut personnalisés appartiennent à leur profil.
        db.skipDao().upsertButton(SkipButtonEntity(label = "Opening", seconds = 85, position = 0))
        db.skipDao().upsertButton(
            SkipButtonEntity(label = "Resume", seconds = 30, position = 0, profileId = "enfants"),
        )
        assertThat(db.skipDao().observeButtons("default").first().map { it.label }).containsExactly("Opening")
        assertThat(db.skipDao().observeButtons("enfants").first().map { it.label }).containsExactly("Resume")
        val kidButtonId = db.skipDao().observeButtons("enfants").first().single().id
        // Un identifiant deviné depuis un autre profil ne supprime rien.
        db.skipDao().deleteButton("default", kidButtonId)
        assertThat(db.skipDao().observeButtons("enfants").first()).hasSize(1)
        db.skipDao().deleteButton("enfants", kidButtonId)
        assertThat(db.skipDao().observeButtons("enfants").first()).isEmpty()
    }

    @Test
    fun backupRestore_corruptPayloadsFailSafelyWithoutWipingExistingData(): Unit = runBlocking {
        val existingId = "ext:keep_me"
        db.mediaDao().upsertAll(
            listOf(
                MediaEntity(
                    id = existingId,
                    extensionId = "ext",
                    type = "ANIME",
                    title = "Titre Conservé",
                    titleKey = "titre conserve",
                ),
            ),
        )
        db.libraryDao().upsert(LibraryEntity(mediaId = existingId, category = "ANIME", status = "WATCHING"))

        val corruptSamples = listOf(
            "{\"version\":1,\"library\":[{\"mediaId\":",
            "[]",
            "\u0000\u0001\u0002not-json",
            "just-random-plain-text",
        )
        for (bad in corruptSamples) {
            assertThat(backupRepo.inspectBackup(bad).isFailure).isTrue()
            val res = backupRepo.restore(bad, merge = false)
            assertThat(res.isFailure).isTrue()
        }

        // Existing rows MUST remain completely untouched when corrupt payloads fail
        assertThat(db.mediaDao().byId(existingId)?.title).isEqualTo("Titre Conservé")
        assertThat(db.libraryDao().contains("default", existingId)).isTrue()
        assertThat(db.libraryDao().allEverywhere()).hasSize(1)
    }

    @Test
    fun backupRestore_partialPayloadRestoresProvidedSectionsAndKeepsExistingTablesOnMerge(): Unit = runBlocking {
        val keepId = "ext:existing"
        db.mediaDao().upsertAll(
            listOf(
                MediaEntity(
                    id = keepId,
                    extensionId = "ext",
                    type = "ANIME",
                    title = "Série Existante",
                    titleKey = "serie existante",
                ),
            ),
        )
        db.libraryDao().upsert(LibraryEntity(mediaId = keepId, category = "ANIME", status = "COMPLETED"))
        db.repoDao().upsert(RepoEntity(url = "https://repo.existing/index.json", name = "Existant"))

        // Partial JSON containing only a new repo and a search query (no library/media/history keys)
        val partialJson = """
            {
              "version": 1,
              "repos": [
                { "url": "https://repo.new/index.json", "name": "Nouveau Dépôt", "enabled": true }
              ],
              "searchHistory": [
                { "query": "frieren", "timestamp": 2000 }
              ]
            }
        """.trimIndent()

        val preview = backupRepo.inspectBackup(partialJson).getOrThrow()
        assertThat(preview.repoCount).isEqualTo(1)
        assertThat(preview.libraryCount).isEqualTo(0)

        backupRepo.restore(partialJson, merge = true).getOrThrow()

        assertThat(db.repoDao().all().map { it.url }).containsExactly(
            "https://repo.existing/index.json",
            "https://repo.new/index.json",
        )
        assertThat(db.mediaDao().observeLibraryMedia("default").first().map { it.id }).containsExactly(keepId)
        assertThat(db.searchHistoryDao().allEverywhere().map { it.query }).containsExactly("frieren")
    }
}
