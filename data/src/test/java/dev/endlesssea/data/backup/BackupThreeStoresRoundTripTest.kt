package dev.endlesssea.data.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dev.endlesssea.data.db.EsDatabase
import dev.endlesssea.data.db.LibraryEntity
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.data.db.ProfileEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * §backup-3-magasins (ES-010/011/012) — aller-retour complet :
 * SharedPreferences + DataStore thème (via options/callback) +
 * entités profils, exclusion des secrets en clair, rejet sans effet
 * d'un type invalide, import d'une ancienne sauvegarde v2.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupThreeStoresRoundTripTest {

    private lateinit var db: EsDatabase
    private lateinit var repo: DataBackupRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            EsDatabase::class.java,
        ).allowMainThreadQueries().build()
        repo = DataBackupRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seed() {
        db.profileDao().upsert(ProfileEntity(id = "default", name = "Moi", position = 0))
        db.profileDao().upsert(
            ProfileEntity(
                id = "enfant", name = "Enfant", pinHash = "hash", pinSalt = "sel",
                nsfwAllowed = false, createdAt = 7L, position = 1,
            ),
        )
        db.mediaDao().upsertAll(
            listOf(
                MediaEntity(
                    id = "ext.fr:frieren", extensionId = "ext.fr", type = "ANIME",
                    title = "Frieren", titleKey = "frieren",
                ),
            ),
        )
        db.libraryDao().upsert(
            LibraryEntity(mediaId = "ext.fr:frieren", category = "ANIME", profileId = "enfant"),
        )
    }

    @Test
    fun plainExport_excludesSecretsAndPin_includesProfilesAndTheme(): Unit = runBlocking {
        seed()
        val json = repo.exportJson(
            portablePrefs = mapOf(
                "theme_mode" to 2,
                "active_profile_id" to "enfant",
                "tracker_client_anilist" to "secret-id",
                "jimaku_key" to "secret-key",
            ),
            options = BackupExportOptions(
                themeEntries = mapOf(
                    "theme_mode" to 3,
                    "accent_key" to "palette",
                    "custom_themes_json" to "[]",
                ),
            ),
        )
        assertThat(json).doesNotContain("secret-id")
        assertThat(json).doesNotContain("secret-key")
        assertThat(json).doesNotContain("\"hash\"")

        val preview = repo.inspectBackup(json).getOrThrow()
        assertThat(preview.version).isEqualTo(DataBackupRepository.CURRENT_VERSION)
        assertThat(preview.profileCount).isEqualTo(2)
        assertThat(preview.themeEntryCount).isEqualTo(3)
        assertThat(preview.secretsExcluded)
            .containsAtLeast("jimaku_key", "tracker_client_anilist", "profiles/pin")

        // Restauration sur base neuve : profils (sans PIN), thème, prefs.
        val db2 = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            EsDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            var restoredPrefs: Map<String, Any?> = emptyMap()
            var allowSecrets = true
            var restoredTheme: Map<String, Any?> = emptyMap()
            DataBackupRepository(db2).restore(
                rawInput = json,
                merge = false,
                onRestorePrefs = { values, _, secrets ->
                    restoredPrefs = values
                    allowSecrets = secrets
                },
                onRestoreThemeEntries = { entries, _ -> restoredTheme = entries },
            ).getOrThrow()

            val profiles = db2.profileDao().all()
            assertThat(profiles.map { it.id }).containsExactly("default", "enfant").inOrder()
            assertThat(profiles.first { it.id == "enfant" }.pinHash).isNull()
            assertThat(db2.libraryDao().allEverywhere().single().profileId).isEqualTo("enfant")
            assertThat(restoredPrefs["active_profile_id"]).isEqualTo("enfant")
            assertThat(restoredPrefs).doesNotContainKey("tracker_client_anilist")
            assertThat(allowSecrets).isFalse()
            assertThat(restoredTheme["accent_key"]).isEqualTo("palette")
            assertThat(restoredTheme["theme_mode"]).isEqualTo(3)
        } finally {
            db2.close()
        }
    }

    @Test
    fun encryptedExport_keepsSecretsAndPin(): Unit = runBlocking {
        seed()
        val encrypted = repo.exportJson(
            portablePrefs = mapOf("tracker_client_anilist" to "secret-id"),
            password = "mot-de-passe-test",
        )
        var allowSecrets = false
        var restoredPrefs: Map<String, Any?> = emptyMap()
        repo.restore(
            rawInput = encrypted,
            merge = true,
            password = "mot-de-passe-test",
            onRestorePrefs = { values, _, secrets ->
                restoredPrefs = values
                allowSecrets = secrets
            },
        ).getOrThrow()
        assertThat(allowSecrets).isTrue()
        assertThat(restoredPrefs["tracker_client_anilist"]).isEqualTo("secret-id")
        assertThat(db.profileDao().byId("enfant")?.pinHash).isEqualTo("hash")
    }

    @Test
    fun invalidPrefType_rejectedWithoutAnyEffect(): Unit = runBlocking {
        seed()
        val bad = """
            {
              "format": "endless_sea_backup",
              "version": 3,
              "media": [],
              "library": [],
              "profiles": [{"id": "pirate", "name": "Pirate"}],
              "preferences": {"theme_mode": {"t": "str", "v": "sombre"}}
            }
        """.trimIndent()
        assertThat(repo.inspectBackup(bad).isFailure).isTrue()
        var prefsCalled = false
        val result = repo.restore(
            rawInput = bad,
            merge = false,
            onRestorePrefs = { _, _, _ -> prefsCalled = true },
        )
        assertThat(result.isFailure).isTrue()
        assertThat(prefsCalled).isFalse()
        // Rien n'a bougé : ni profils, ni bibliothèque.
        assertThat(db.profileDao().all().map { it.id }).containsExactly("default", "enfant")
        assertThat(db.libraryDao().allEverywhere()).hasSize(1)
    }

    @Test
    fun oldV2Backup_stillImports_profilesUntouched(): Unit = runBlocking {
        seed()
        val v2 = """
            {
              "format": "endless_sea_backup",
              "version": 2,
              "media": [],
              "episodes": [],
              "library": [],
              "watchHistory": [],
              "genres": [],
              "repos": [{"url": "https://repo.example/index.json", "name": "Repo", "enabled": true}],
              "extensions": [],
              "trackerLinks": [],
              "searchHistory": [],
              "skipButtons": [],
              "preferences": {"theme_mode": {"t": "int", "v": 2}, "active_profile_id": {"t": "str", "v": "enfant"}}
            }
        """.trimIndent()
        var restoredPrefs: Map<String, Any?> = emptyMap()
        val preview = repo.restore(
            rawInput = v2,
            merge = true,
            onRestorePrefs = { values, _, _ -> restoredPrefs = values },
        ).getOrThrow()
        assertThat(preview.version).isEqualTo(2)
        assertThat(preview.profileCount).isEqualTo(0)
        assertThat(db.repoDao().all().map { it.url }).containsExactly("https://repo.example/index.json")
        assertThat(db.profileDao().all().map { it.id }).containsExactly("default", "enfant")
        assertThat(restoredPrefs["active_profile_id"]).isEqualTo("enfant")
    }

    @Test
    fun unknownActiveProfile_fallsBackToDefault(): Unit = runBlocking {
        seed()
        val json = """
            {
              "format": "endless_sea_backup",
              "version": 3,
              "profiles": [{"id": "default", "name": "Moi"}],
              "preferences": {"active_profile_id": {"t": "str", "v": "disparu"}}
            }
        """.trimIndent()
        var restoredPrefs: Map<String, Any?> = emptyMap()
        repo.restore(
            rawInput = json,
            merge = false,
            onRestorePrefs = { values, _, _ -> restoredPrefs = values },
        ).getOrThrow()
        assertThat(restoredPrefs["active_profile_id"]).isEqualTo("default")
        // Remplacement : le profil absent de la sauvegarde est retiré.
        assertThat(db.profileDao().all().map { it.id }).containsExactly("default")
    }
}
