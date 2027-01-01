package dev.endlesssea.app.appwidget

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §p6-widgets : instantané borné, PIN respecté (aucun titre sérialisé). */
class WidgetSnapshotTest {

    @Test
    fun `protected profile serializes no titles`() {
        val snapshot = WidgetSnapshot.Snapshot(
            profileId = "p1",
            profileName = "Enfants",
            protectedProfile = true,
            resume = listOf(
                WidgetSnapshot.ResumeItem("m1", "Titre Secret", "10 min", 50),
            ),
            newEpisodes = listOf(
                WidgetSnapshot.NewEpisodeItem("m1", "Titre Secret", 3),
            ),
            updatedAtMs = 1L,
        )
        val encoded = WidgetSnapshot.encode(snapshot)
        assertThat(encoded).doesNotContain("Titre Secret")
        val decoded = WidgetSnapshot.decode(encoded)
        assertThat(decoded?.protectedProfile).isTrue()
        assertThat(decoded?.visibleResume()).isEmpty()
        assertThat(decoded?.visibleNewEpisodes()).isEmpty()
    }

    @Test
    fun `open profile round trips bounded items`() {
        val snapshot = WidgetSnapshot.Snapshot(
            profileId = "default",
            profileName = "Moi",
            protectedProfile = false,
            resume = (1..10).map {
                WidgetSnapshot.ResumeItem("m$it", "Titre $it", "", it * 10)
            },
            newEpisodes = listOf(
                WidgetSnapshot.NewEpisodeItem("m1", "Titre 1", 2),
            ),
            updatedAtMs = 2L,
        )
        val decoded = WidgetSnapshot.decode(WidgetSnapshot.encode(snapshot))
        assertThat(decoded?.visibleResume()).hasSize(WidgetSnapshot.MAX_ITEMS)
        assertThat(decoded?.visibleNewEpisodes()?.single()?.unseenCount).isEqualTo(2)
        assertThat(WidgetSnapshot.decode("pas du json")).isNull()
    }
}
