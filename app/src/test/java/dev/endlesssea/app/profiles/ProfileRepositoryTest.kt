package dev.endlesssea.app.profiles

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.data.db.EsDatabase
import dev.endlesssea.data.db.ProfileEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** §profils — étape 2 : gestion des profils et résolution du profil actif. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileRepositoryTest {

    private lateinit var db: EsDatabase
    private lateinit var repo: ProfileRepository
    private lateinit var prefs: AppPrefs

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, EsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = AppPrefs(ctx)
        repo = ProfileRepository(
            db.profileDao(), prefs, db.libraryDao(), db.watchHistoryDao(),
            db.searchHistoryDao(), db.skipDao(), ctx,
        )
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun freshInstallGetsADefaultProfile(): Unit = runBlocking {
        repo.ensureSeeded()
        repo.ensureSeeded() // idempotent : pas de doublon au second lancement
        assertEquals(1, repo.profiles().size)
        assertEquals(ProfileEntity.DEFAULT_ID, repo.profiles().first().id)
    }

    @Test
    fun createdProfilesAreListedAndActivatable(): Unit = runBlocking {
        repo.ensureSeeded()
        val kids = repo.create("Enfants")

        assertEquals(listOf("Moi", "Enfants"), repo.profiles().map { it.name })
        assertEquals(ProfileEntity.DEFAULT_ID, repo.observeActiveProfileId().first())

        repo.setActive(kids.id)
        assertEquals(kids.id, repo.observeActiveProfileId().first())
        assertEquals("Enfants", repo.observeActiveProfile().first()?.name)
    }

    @Test
    fun deletingTheActiveProfileFallsBackToTheDefaultOne(): Unit = runBlocking {
        repo.ensureSeeded()
        val guest = repo.create("Invité")
        repo.setActive(guest.id)

        repo.delete(guest.id)

        assertNull(repo.profile(guest.id))
        assertEquals(ProfileEntity.DEFAULT_ID, repo.observeActiveProfileId().first())
    }

    @Test
    fun theDefaultProfileSurvivesADeleteAttempt(): Unit = runBlocking {
        repo.ensureSeeded()
        repo.delete(ProfileEntity.DEFAULT_ID)
        assertNotNull(repo.profile(ProfileEntity.DEFAULT_ID))
    }

    @Test
    fun aDanglingActiveIdResolvesToTheDefaultProfile(): Unit = runBlocking {
        repo.ensureSeeded()
        prefs.setActiveProfileId("profil-supprime-par-une-restauration")
        assertEquals(ProfileEntity.DEFAULT_ID, repo.observeActiveProfile().first()?.id)
    }

    @Test
    fun pinIsStoredHashedCheckedAndRemovable(): Unit = runBlocking {
        repo.ensureSeeded()
        val kids = repo.create("Enfants")

        assertFalse(repo.hasPin(kids.id))
        assertFalse(repo.setPin(kids.id, "12")) // trop court : refusé
        assertFalse(repo.hasPin(kids.id))

        assertTrue(repo.setPin(kids.id, "4821"))
        assertTrue(repo.hasPin(kids.id))
        assertNull(repo.profile(kids.id)?.pinHash?.takeIf { it.contains("4821") })
        assertTrue(repo.checkPin(kids.id, "4821"))
        assertFalse(repo.checkPin(kids.id, "1111"))

        repo.clearPin(kids.id)
        assertFalse(repo.hasPin(kids.id))
        assertFalse(repo.checkPin(kids.id, "4821"))
    }

    @Test
    fun deleteCascadesWithoutOrphans(): Unit = runBlocking {
        repo.ensureSeeded()
        val guest = repo.create("Invité")
        db.libraryDao().upsert(
            dev.endlesssea.data.db.LibraryEntity(
                mediaId = "ext:m", category = "ANIME", profileId = guest.id,
            ),
        )
        db.watchHistoryDao().upsert(
            dev.endlesssea.data.db.WatchHistoryEntity(
                episodeId = "ext:m:E1", mediaId = "ext:m",
                positionMs = 10, durationMs = 100, profileId = guest.id,
            ),
        )
        db.searchHistoryDao().upsert(
            dev.endlesssea.data.db.SearchHistoryEntity(
                query = "test", profileId = guest.id,
            ),
        )
        // Données du profil par défaut : intactes après la cascade.
        db.libraryDao().upsert(
            dev.endlesssea.data.db.LibraryEntity(
                mediaId = "ext:m", category = "ANIME",
                profileId = ProfileEntity.DEFAULT_ID,
            ),
        )
        val preview = repo.deletionPreview(guest.id)
        assertEquals(1, preview.libraryCount)
        assertEquals(1, preview.historyCount)
        assertEquals(1, preview.searchCount)

        val report = repo.delete(guest.id)
        assertEquals(3, report?.total)
        assertNull(repo.profile(guest.id))
        assertTrue(db.libraryDao().all(guest.id).isEmpty())
        assertTrue(db.watchHistoryDao().all(guest.id).isEmpty())
        assertTrue(db.searchHistoryDao().all(guest.id).isEmpty())
        assertEquals(1, db.libraryDao().all(ProfileEntity.DEFAULT_ID).size)
    }

    @Test
    fun profileCapAndChildRestrictions(): Unit = runBlocking {
        repo.ensureSeeded()
        val child = repo.createOrNull("Enfants", child = true)
        assertNotNull(child)
        assertTrue(repo.extras(child!!.id).child)
        assertEquals(
            DownloadsVisibility.HIDDEN,
            repo.extras(child.id).downloadsVisibility,
        )
        // NSFW refusé pour un enfant, même demandé explicitement.
        repo.setNsfwAllowed(child.id, true)
        assertFalse(repo.profile(child.id)?.nsfwAllowed ?: true)
        assertFalse(repo.effectiveNsfwAllowed(child.id))

        repeat(ProfilePolicy.MAX_PROFILES - 2) { repo.create("Profil $it") }
        assertEquals(ProfilePolicy.MAX_PROFILES, repo.profiles().size)
        assertNull(repo.createOrNull("Un de trop"))
    }

    @Test
    fun renameAndFlagsArePersisted(): Unit = runBlocking {
        repo.ensureSeeded()
        val p = repo.create("Temp")
        repo.rename(p.id, "  Salon  ")
        repo.setNsfwAllowed(p.id, true)
        repo.setAccentColor(p.id, 0xFF73B7FF)

        val reloaded = repo.profile(p.id)
        assertEquals("Salon", reloaded?.name)
        assertTrue(reloaded?.nsfwAllowed == true)
        assertTrue(reloaded?.accentColor == 0xFF73B7FF)
    }
}
