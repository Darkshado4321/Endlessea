package dev.endlesssea.app.tracking

import android.content.Context
import android.content.SharedPreferences
import dev.endlesssea.data.db.TrackerAccountEntity
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock

class TrackerRegistryAndLocalListTest {

    @Test
    fun registryRegistersTheNineAnimeFilmSeriesTrackerServices() {
        val ctx = mock(Context::class.java)
        `when`(ctx.applicationContext).thenReturn(ctx)
        val services = TrackerRegistry.all(OkHttpClient(), ctx).map { it.id }.toSet()
        // Périmètre anime/films/séries, sans lecture : les anciens services
        // de suivi de lecture ne sont ni instanciés ni proposés dans l'UI
        // (LABELS/HINTS/TOKEN_PAGES pilotent l'écran des comptes). Leurs
        // comptes déjà enregistrés restent en base mais sont ignorés.
        val expected = setOf(
            "LOCAL", "ANILIST", "MAL", "KITSU", "SHIKIMORI",
            "SIMKL", "TRAKT", "BANGUMI", "TMDB",
        )
        assertEquals(expected, services)
        assertEquals(9, TrackerRegistry.LABELS.size)
        assertEquals(expected, TrackerRegistry.LABELS.keys)
        assertEquals(expected, TrackerRegistry.HINTS.keys)
        assertEquals(expected, TrackerRegistry.TOKEN_PAGES.keys)
        assertTrue(TrackerRegistry.TOKEN_PAGES["LOCAL"].orEmpty().isBlank())
    }

    @Test
    fun remoteReadingFormatsProduceNoLabelButVideoFormatsStillDo() {
        // Donnée distante existante de lecture : aucun badge, pas de crash.
        assertEquals(null, mediaKindLabel("MANGA", "MANGA"))
        assertEquals(null, mediaKindLabel("NOVEL", null))
        assertEquals(null, mediaKindLabel("ONE_SHOT", null))
        assertEquals(null, mediaKindLabel(null, "MANGA"))
        assertEquals("Film", mediaKindLabel("MOVIE", "ANIME"))
        assertEquals("Série", mediaKindLabel("TV", "ANIME"))
        assertEquals("Anime", mediaKindLabel(null, "ANIME"))
        assertEquals(null, mediaKindLabel(null, null))
    }

    @Test
    fun localListConnectsAndStoresOfflineProgressWithoutNetwork() = runBlocking {
        val store = mutableMapOf<String, String>()
        val editor = mock(SharedPreferences.Editor::class.java)
        `when`(editor.putString(anyString(), anyString())).thenAnswer { inv ->
            store[inv.getArgument(0)] = inv.getArgument(1)
            editor
        }
        val prefs = mock(SharedPreferences::class.java)
        `when`(prefs.getString(anyString(), anyString())).thenAnswer { inv ->
            store[inv.getArgument(0)] ?: inv.getArgument(1)
        }
        `when`(prefs.edit()).thenReturn(editor)
        val ctx = mock(Context::class.java)
        `when`(ctx.getSharedPreferences(anyString(), anyInt())).thenReturn(prefs)

        val local = LocalListService(ctx, OkHttpClient())
        assertEquals("Liste locale (hors-ligne)", local.whoAmI(TrackerAccountEntity("LOCAL")))

        assertTrue(local.pushProgress(TrackerAccountEntity("LOCAL"), "local_1", 7, 12, "WATCHING"))
        val read = local.readProgress(TrackerAccountEntity("LOCAL"), "local_1")
        assertEquals(7, read?.progress)
        assertEquals("WATCHING", read?.status)
    }
}
