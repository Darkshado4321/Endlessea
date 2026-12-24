package dev.endlesssea.app.extensions

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RepoSeedTest {
    @Test
    fun `a fresh install receives the french repository`() {
        assertThat(RepoBootstrap.plan(emptyList(), emptyList(), seeded = false))
            .containsExactly(RepoBootstrap.PLUGINS_FR)
    }

    @Test
    fun `an emptied catalogue stays empty once seeded`() {
        // Retrait durable : l'utilisateur qui a vidé sa liste (drapeau
        // posé par l'amorçage initial et par chaque suppression) ne voit
        // pas le dépôt historique revenir.
        assertThat(RepoBootstrap.plan(emptyList(), emptyList(), seeded = true))
            .isEmpty()
    }

    @Test
    fun `a wiped database restores the saved url`() {
        val saved = listOf("https://example.com/index.json")
        assertThat(RepoBootstrap.plan(saved, emptyList(), seeded = true))
            .containsExactlyElementsIn(saved)
        assertThat(RepoBootstrap.plan(saved, emptyList(), seeded = false))
            .containsExactlyElementsIn(saved)
    }

    @Test
    fun `known repositories are kept and deduplicated`() {
        val url = "https://example.com/index.json"
        assertThat(RepoBootstrap.plan(listOf(url, " $url "), listOf(url), seeded = true))
            .containsExactly(url)
    }
}
