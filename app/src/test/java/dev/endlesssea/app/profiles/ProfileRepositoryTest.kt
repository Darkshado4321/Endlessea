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
        repo = ProfileRepository(db.profileDao(), prefs)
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
