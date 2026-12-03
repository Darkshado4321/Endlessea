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
    fun registryRegistersAllElevenTrackerServices() {
        val ctx = mock(Context::class.java)
        `when`(ctx.applicationContext).thenReturn(ctx)
        val services = TrackerRegistry.all(OkHttpClient(), ctx).map { it.id }.toSet()
        val expected = setOf(
            "LOCAL", "ANILIST", "MAL", "KITSU", "SHIKIMORI",
            "SIMKL", "TRAKT", "BANGUMI", "MANGAUPDATES", "MANGABAKA", "TMDB",
        )
        assertEquals(expected, services)
        assertEquals(11, TrackerRegistry.LABELS.size)
        assertTrue(TrackerRegistry.TOKEN_PAGES["LOCAL"].orEmpty().isBlank())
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
