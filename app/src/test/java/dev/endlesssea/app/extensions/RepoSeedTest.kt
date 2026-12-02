package dev.endlesssea.app.extensions

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RepoSeedTest {
    @Test
    fun `a fresh install receives the french repository`() {
        assertThat(RepoBootstrap.plan(emptyList(), emptyList()))
            .containsExactly(RepoBootstrap.PLUGINS_FR)
    }

    @Test
    fun `an emptied catalogue remembers the french repository again`() {
        assertThat(RepoBootstrap.plan(emptyList(), emptyList()))
            .containsExactly(RepoBootstrap.PLUGINS_FR)
    }

    @Test
    fun `a wiped database restores the saved url`() {
        val saved = listOf("https://example.com/index.json")
        assertThat(RepoBootstrap.plan(saved, emptyList())).containsExactlyElementsIn(saved)
    }
}
