package dev.endlesssea.app.update

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class UpdateIntegrityTest {
    private val hash = "a".repeat(64)

    @Test fun `reads GNU sha256 sums with text or binary marker`() {
        assertThat(AppUpdateInstaller.expectedSha256FromSums("$hash  endless-sea-2.0.30.apk", "endless-sea-2.0.30.apk"))
            .isEqualTo(hash)
        assertThat(AppUpdateInstaller.expectedSha256FromSums("$hash *endless-sea-2.0.30.apk", "endless-sea-2.0.30.apk"))
            .isEqualTo(hash)
    }

    @Test fun `does not accept another asset or malformed hash`() {
        assertThat(AppUpdateInstaller.expectedSha256FromSums("$hash  other.apk", "endless-sea-2.0.30.apk"))
            .isNull()
        assertThat(AppUpdateInstaller.expectedSha256FromSums("not-a-hash  endless-sea-2.0.30.apk", "endless-sea-2.0.30.apk"))
            .isNull()
    }
}
