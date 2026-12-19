package dev.endlesssea.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dev.endlesssea.data.backup.BackupExportOptions
import dev.endlesssea.data.backup.BackupPasswordRequiredException
import dev.endlesssea.data.backup.CrossSourceBackupMerger
import dev.endlesssea.data.backup.DataBackupRepository
import dev.endlesssea.data.backup.PortableBackupCrypto
import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.data.db.EsDatabase
import dev.endlesssea.data.db.LibraryEntity
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.data.db.RepoEntity
import dev.endlesssea.data.db.SkipButtonEntity
import dev.endlesssea.data.db.TrackerLinkEntity
import dev.endlesssea.data.db.WatchHistoryEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataV2EncryptionAndMergeTest {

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
    fun encryptedJsonV2_roundTripAndPasswordValidation(): Unit = runBlocking {
        db.mediaDao().upsertAll(
            listOf(
                MediaEntity(
                    id = "ext.fr:dandadan",
                    extensionId = "ext.fr",
                    type = "ANIME",
                    title = "DanDaDan",
                    titleKey = "dandadan",
                    year = 2024,
                ),
            ),
        )
        db.libraryDao().upsert(LibraryEntity("ext.fr:dandadan", category = "ANIME", favorite = true, status = "WATCHING"))
        db.repoDao().upsert(RepoEntity("https://repo.example/index.json", "Main", enabled = true))
        db.skipDao().upsertButtons(listOf(SkipButtonEntity(label = "+85s", seconds = 85, position = 0, enabled = true)))

        val encrypted = backupRepo.exportJson(
            portablePrefs = mapOf("theme_mode" to 2),
            options = BackupExportOptions(
                includeRepos = false,
                includeExtensions = true,
                includeSkipButtons = false,
                includePreferences = true,
                extensionSettings = mapOf("ext.fr" to mapOf("mirror" to "cdn2")),
            ),
            password = "MyStrongPassword!2026",
        )

        assertThat(PortableBackupCrypto.isEncryptedEnvelope(encrypted)).isTrue()

        val noPassRes = backupRepo.inspectBackup(encrypted)
        assertThat(noPassRes.isFailure).isTrue()
        assertThat(noPassRes.exceptionOrNull()).isInstanceOf(BackupPasswordRequiredException::class.java)

        val wrongPassRes = backupRepo.inspectBackup(encrypted, password = "wrong-password")
        assertThat(wrongPassRes.isFailure).isTrue()

        val preview = backupRepo.inspectBackup(encrypted, password = "MyStrongPassword!2026").getOrThrow()
        assertThat(preview.encrypted).isTrue()
        assertThat(preview.version).isEqualTo(DataBackupRepository.CURRENT_VERSION)
        assertThat(preview.repoCount).isEqualTo(0) // includeRepos = false
        assertThat(preview.skipButtonCount).isEqualTo(0) // includeSkipButtons = false
        assertThat(preview.extensionSettingsCount).isEqualTo(1)

        var restoredExtSettings: Map<String, Map<String, String>> = emptyMap()
        db.libraryDao().deleteEverywhere()
        backupRepo.restore(
            rawInput = encrypted,
            merge = false,
            password = "MyStrongPassword!2026",
            onRestoreExtensionSettings = { map, _ -> restoredExtSettings = map },
        ).getOrThrow()

        assertThat(db.libraryDao().contains("default", "ext.fr:dandadan")).isTrue()
        assertThat(restoredExtSettings["ext.fr"]?.get("mirror")).isEqualTo("cdn2")
    }

    @Test
    fun crossSourceMerger_deduplicatesSameTitleAcrossExtensionsAndMergesHistoryAndLibrary(): Unit = runBlocking {
        val localId = "ext.alpha:frieren"
        val remoteId = "ext.beta:sousou-frieren"

        db.mediaDao().upsertAll(
            listOf(
                MediaEntity(
                    id = localId,
                    extensionId = "ext.alpha",
                    type = "ANIME",
                    title = "Frieren",
                    titleKey = "frieren",
                    year = 2023,
                ),
            ),
        )
        db.libraryDao().upsert(LibraryEntity(localId, category = "ANIME", favorite = false, status = "PLANNING"))
        db.trackerDao().upsertLinks(
            listOf(TrackerLinkEntity(localId, service = "ANILIST", remoteId = "154587", progress = 4, totalEpisodes = 28)),
        )

        val plan = CrossSourceBackupMerger.plan(
            existingMedia = db.mediaDao().all(),
            existingLibrary = db.libraryDao().allEverywhere(),
            existingHistory = emptyList(),
            existingLinks = db.trackerDao().allLinks(),
            incomingMedia = listOf(
                MediaEntity(
                    id = remoteId,
                    extensionId = "ext.beta",
                    type = "ANIME",
                    title = "Frieren!",
                    titleKey = "frieren",
                    year = 2023,
                    synopsis = "Voyage après le Roi Démon",
                ),
            ),
            incomingEpisodes = listOf(
                EpisodeEntity("$remoteId:S1:E10", remoteId, season = 1, number = 10f, title = "Aura", data = "{}"),
            ),
            incomingLibrary = listOf(
                LibraryEntity(remoteId, category = "ANIME", favorite = true, status = "WATCHING"),
            ),
            incomingHistory = listOf(
                WatchHistoryEntity("$remoteId:S1:E10", remoteId, positionMs = 1_200_000L, durationMs = 1_400_000L, watched = true),
            ),
            incomingLinks = listOf(
                TrackerLinkEntity(remoteId, service = "ANILIST", remoteId = "154587", progress = 10, totalEpisodes = 28),
            ),
        )

        assertThat(plan.mediaIdMap[remoteId]).isEqualTo(localId)
        assertThat(plan.mergedMedia.single().id).isEqualTo(localId)
        assertThat(plan.mergedMedia.single().synopsis).isEqualTo("Voyage après le Roi Démon")
        assertThat(plan.mergedEpisodes.single().mediaId).isEqualTo(localId)
        assertThat(plan.mergedLibrary.single().mediaId).isEqualTo(localId)
        assertThat(plan.mergedLibrary.single().favorite).isTrue()
        assertThat(plan.mergedLibrary.single().status).isEqualTo("WATCHING")
        assertThat(plan.mergedHistory.single().mediaId).isEqualTo(localId)
        assertThat(plan.mergedTrackerLinks.single().mediaId).isEqualTo(localId)
        assertThat(plan.mergedTrackerLinks.single().progress).isEqualTo(10)
    }
}
