package dev.endlesssea.app.ui.components

import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test

/** ES-050/165 : le spec parsé est mis en cache, pas re-parsé par carte. */
class UiTuningCardSpecCacheTest {

    @After
    fun restore() {
        UiTuning.updateCardSpecJson("")
    }

    @Test
    fun `same json returns the same parsed instance`() {
        UiTuning.updateCardSpecJson("""{"preset":"exotic","titleLines":1}""")
        val first = UiTuning.cardSpecFor("exotic")
        val second = UiTuning.cardSpecFor("exotic")
        assertThat(second).isSameInstanceAs(first)
        assertThat(first.titleLines).isEqualTo(1)
    }

    @Test
    fun `changing the json invalidates the cache`() {
        UiTuning.updateCardSpecJson("""{"preset":"exotic","titleLines":1}""")
        val first = UiTuning.cardSpecFor("exotic")
        UiTuning.updateCardSpecJson("""{"preset":"exotic","titleLines":3}""")
        val second = UiTuning.cardSpecFor("exotic")
        assertThat(second).isNotSameInstanceAs(first)
        assertThat(second.titleLines).isEqualTo(3)
    }

    @Test
    fun `fine tuning for another style does not leak`() {
        UiTuning.updateCardSpecJson("""{"preset":"list","width":560}""")
        assertThat(UiTuning.cardSpecFor("portrait"))
            .isEqualTo(CardStyleSpec.forPreset("portrait"))
    }

    @Test
    fun `blank json returns the preset`() {
        UiTuning.updateCardSpecJson("")
        assertThat(UiTuning.cardSpecFor("modern"))
            .isEqualTo(CardStyleSpec.forPreset("modern"))
    }
}
