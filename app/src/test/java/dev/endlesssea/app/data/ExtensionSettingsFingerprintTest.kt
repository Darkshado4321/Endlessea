package dev.endlesssea.app.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ExtensionSettingsFingerprintTest {

    @Test
    fun `l'ordre d'insertion ne change pas l'empreinte`() {
        val first = linkedMapOf("lang" to "vf", "site_url" to "https://site.example")
        val second = linkedMapOf("site_url" to "https://site.example", "lang" to "vf")

        assertThat(ExtensionSettingsFingerprint.of(first))
            .isEqualTo(ExtensionSettingsFingerprint.of(second))
    }

    @Test
    fun `modifier une valeur change l'empreinte`() {
        val old = mapOf("site_url" to "https://ancien.example")
        val updated = mapOf("site_url" to "https://nouveau.example")

        assertThat(ExtensionSettingsFingerprint.of(old))
            .isNotEqualTo(ExtensionSettingsFingerprint.of(updated))
    }

    @Test
    fun `les découpages ambigus restent distincts`() {
        assertThat(ExtensionSettingsFingerprint.of(mapOf("a" to "bc")))
            .isNotEqualTo(ExtensionSettingsFingerprint.of(mapOf("ab" to "c")))
    }

    @Test
    fun `une configuration vide a une valeur lisible et stable`() {
        assertThat(ExtensionSettingsFingerprint.of(emptyMap())).isEqualTo("default")
    }
}
