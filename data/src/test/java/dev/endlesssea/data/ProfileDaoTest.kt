package dev.endlesssea.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.endlesssea.data.db.EsDatabase
import dev.endlesssea.data.db.ProfileEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** §profils — étape 1 : la table existe, se lit, s'ordonne et protège le profil par défaut. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileDaoTest {

    private lateinit var db: EsDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            EsDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun profilesRoundTripAndKeepTheirOrder(): Unit = runBlocking {
        val dao = db.profileDao()
        dao.upsert(ProfileEntity(id = ProfileEntity.DEFAULT_ID, name = "Moi", position = 0))
        dao.upsert(ProfileEntity(id = "enfants", name = "Enfants", position = 2, nsfwAllowed = false))
        dao.upsert(ProfileEntity(id = "invite", name = "Invité", position = 1))

        assertEquals(3, dao.count())
        assertEquals(listOf("Moi", "Invité", "Enfants"), dao.all().map { it.name })
        assertEquals("Enfants", dao.byId("enfants")?.name)
    }

    @Test
    fun defaultProfileCannotBeDeleted(): Unit = runBlocking {
        val dao = db.profileDao()
        dao.upsert(ProfileEntity(id = ProfileEntity.DEFAULT_ID, name = "Moi"))
        dao.upsert(ProfileEntity(id = "invite", name = "Invité"))

        dao.delete(ProfileEntity.DEFAULT_ID)
        dao.delete("invite")

        assertNotNull(dao.byId(ProfileEntity.DEFAULT_ID))
        assertNull(dao.byId("invite"))
    }

    @Test
    fun pinCanBeSetAndCleared(): Unit = runBlocking {
        val dao = db.profileDao()
        dao.upsert(ProfileEntity(id = "a", name = "A"))

        dao.setPin("a", hash = "empreinte", salt = "sel")
        assertEquals("empreinte", dao.byId("a")?.pinHash)
        assertEquals("sel", dao.byId("a")?.pinSalt)

        dao.setPin("a", hash = null, salt = null)
        assertNull(dao.byId("a")?.pinHash)
        assertNull(dao.byId("a")?.pinSalt)
    }
}
