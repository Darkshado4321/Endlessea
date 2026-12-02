package dev.endlesssea.app.extensions

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ExtensionAddressTest {
    @Test
    fun githubRepoWithoutReleaseStillHasAnIndexPath() {
        val candidates = ExtensionAddress.indexCandidates("https://github.com/acme/plugins")
        assertThat(candidates).contains("https://raw.githubusercontent.com/acme/plugins/main/index.json")
        assertThat(candidates.first()).contains("releases/latest/download/index.json")
    }

    @Test
    fun branchTreeUsesThatBranchInsteadOfOnlyARelease() {
        val candidates = ExtensionAddress.indexCandidates("https://github.com/acme/plugins/tree/dev")
        assertThat(candidates.first()).isEqualTo("https://raw.githubusercontent.com/acme/plugins/dev/index.json")
    }

    @Test
    fun blobBecomesRawAndPackageIsNotAnIndex() {
        assertThat(ExtensionAddress.indexCandidates("https://github.com/acme/plugins/blob/main/index.json"))
            .containsExactly("https://raw.githubusercontent.com/acme/plugins/main/index.json")
        assertThat(ExtensionAddress.isDirectPackage("https://example.com/source.esx?token=1")).isTrue()
        assertThat(ExtensionAddress.indexCandidates("https://example.com/source.esx")).isEmpty()
    }
}
