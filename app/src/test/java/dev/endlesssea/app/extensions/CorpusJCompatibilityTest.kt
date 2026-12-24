package dev.endlesssea.app.extensions

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §corpus-J — apiVersion/minAppVersion enfin vérifiés avant téléchargement. */
class CorpusJCompatibilityTest {

    @Test
    fun `entree du corpus compatible`() {
        assertThat(
            ExtensionVersions.incompatibilityReason(
                entryApiVersion = 1,
                entryMinAppVersion = 1,
                appApiVersion = 1,
                appVersionCode = 129,
            ),
        ).isNull()
    }

    @Test
    fun `apiVersion et minAppVersion incompatibles expliques`() {
        assertThat(
            ExtensionVersions.incompatibilityReason(2, 1, 1, 129),
        ).contains("apiVersion")
        assertThat(
            ExtensionVersions.incompatibilityReason(1, 200, 1, 129),
        ).contains("minAppVersion")
    }
}
