package dev.endlesssea.app.ui.explore

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.MainPageRequest
import dev.endlesssea.extensions.api.model.PagedResult
import dev.endlesssea.extensions.api.model.SearchItem
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test

class CatalogPageCacheTest {

    @After
    fun clear() = runBlocking { CatalogPageCache.invalidate() }

    @Test
    fun `la même configuration réutilise la page`() = runBlocking {
        var fetches = 0
        val request = MainPageRequest(category = "main", page = 1)
        suspend fun fetch(): PagedResult<SearchItem> {
            fetches++
            return PagedResult(emptyList(), fetches, false)
        }

        val first = CatalogPageCache.get("ext.test", request, "config-a") { fetch() }
        val second = CatalogPageCache.get("ext.test", request, "config-a") { fetch() }

        assertThat(fetches).isEqualTo(1)
        assertThat(second).isSameInstanceAs(first)
    }

    @Test
    fun `changer de configuration ne ressert pas l'ancien catalogue`() = runBlocking {
        var fetches = 0
        val request = MainPageRequest(category = "main", page = 1)
        suspend fun fetch(): PagedResult<SearchItem> {
            fetches++
            return PagedResult(emptyList(), fetches, false)
        }

        val old = CatalogPageCache.get("ext.test", request, "config-a") { fetch() }
        val updated = CatalogPageCache.get("ext.test", request, "config-b") { fetch() }

        assertThat(fetches).isEqualTo(2)
        assertThat(old?.page).isEqualTo(1)
        assertThat(updated?.page).isEqualTo(2)
    }
}
