package dev.endlesssea.app.ui.home

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.SearchItemUi
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeCatalogCacheTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun clearCache() {
        context.cacheDir.resolve("home_rows.json").delete()
    }

    @Test
    fun `empty rows remove the previous catalog snapshot`() {
        val row = HomeRowUi(
            title = "Nouveautés",
            items = listOf(SearchItemUi(id = "source:item", title = "Titre")),
            sourcePkg = "source",
            sourceName = "Source",
        )
        HomeCatalogCache.write(context, listOf(row))
        assertThat(HomeCatalogCache.read(context)).hasSize(1)

        HomeCatalogCache.write(context, emptyList())

        assertThat(HomeCatalogCache.read(context)).isEmpty()
        assertThat(context.cacheDir.resolve("home_rows.json").exists()).isFalse()
    }

    @Test
    fun `snapshot exposes rows and their save time`() {
        val before = System.currentTimeMillis() - 1_000L
        HomeCatalogCache.write(
            context,
            listOf(HomeRowUi("Catalogue", emptyList(), sourcePkg = "source")),
        )

        val snapshot = HomeCatalogCache.readSnapshot(context)

        assertThat(snapshot.rows).hasSize(1)
        assertThat(snapshot.savedAtMs).isAtLeast(before)
    }
}
