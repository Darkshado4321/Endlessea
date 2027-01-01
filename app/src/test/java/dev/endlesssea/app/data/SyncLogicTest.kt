package dev.endlesssea.app.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §p6-sync : décisions de conflit, empreinte canonique, URL WebDAV. */
class SyncLogicTest {

    @Test
    fun `decisions cover push pull conflict and first sync`() {
        assertThat(SyncLogic.decide("a", null, null))
            .isEqualTo(SyncLogic.Decision.FIRST_PUSH)
        assertThat(SyncLogic.decide("a", "b", null))
            .isEqualTo(SyncLogic.Decision.FIRST_PULL_CHOICE)
        assertThat(SyncLogic.decide("a", "a", "a"))
            .isEqualTo(SyncLogic.Decision.UP_TO_DATE)
        assertThat(SyncLogic.decide("b", "a", "a"))
            .isEqualTo(SyncLogic.Decision.PUSH)
        assertThat(SyncLogic.decide("a", "b", "a"))
            .isEqualTo(SyncLogic.Decision.PULL)
        assertThat(SyncLogic.decide("b", "c", "a"))
            .isEqualTo(SyncLogic.Decision.CONFLICT)
        // Les deux côtés ont convergé vers le même contenu : pas un conflit.
        assertThat(SyncLogic.decide("b", "b", "a"))
            .isEqualTo(SyncLogic.Decision.UP_TO_DATE)
    }

    @Test
    fun `fingerprint ignores volatile fields and key order`() {
        val first = """{"exportedAtMs":1,"library":[{"mediaId":"m","addedAt":5}],"version":3}"""
        val second = """{"version":3,"library":[{"addedAt":5,"mediaId":"m"}],"exportedAtMs":999}"""
        assertThat(SyncLogic.fingerprint(first)).isEqualTo(SyncLogic.fingerprint(second))
        val changed = """{"version":3,"library":[{"addedAt":6,"mediaId":"m"}]}"""
        assertThat(SyncLogic.fingerprint(changed))
            .isNotEqualTo(SyncLogic.fingerprint(first))
    }

    @Test
    fun `webdav url requires https and no embedded credentials`() {
        assertThat(
            SyncLogic.validateWebDavUrl("https://cloud.example.invalid/dav/sync.json")
                .isSuccess,
        ).isTrue()
        assertThat(
            SyncLogic.validateWebDavUrl("http://cloud.example.invalid/dav/sync.json")
                .isFailure,
        ).isTrue()
        assertThat(
            SyncLogic.validateWebDavUrl("http://localhost:8080/sync.json").isSuccess,
        ).isTrue()
        assertThat(
            SyncLogic.validateWebDavUrl("https://user:secret@cloud.example.invalid/x")
                .isFailure,
        ).isTrue()
        assertThat(SyncLogic.validateWebDavUrl("pas une url").isFailure).isTrue()
    }
}
