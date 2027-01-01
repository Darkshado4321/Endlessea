package dev.endlesssea.core.diag

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DiagnosticRedactorTest {

    @Test
    fun `authorization and cookie headers are fully redacted`() {
        val out = DiagnosticRedactor.redact(
            "Authorization: Bearer abc.def.ghi\nCookie: session=xyz; theme=dark",
        )
        assertThat(out).doesNotContain("abc.def.ghi")
        assertThat(out).doesNotContain("session=xyz")
        assertThat(out).contains("Authorization: ${DiagnosticRedactor.MARKER}")
    }

    @Test
    fun `key value and json pairs with sensitive keys are redacted`() {
        val out = DiagnosticRedactor.redact(
            """login failed password=hunter2 api_key="sk-live-123" {"access_token": "tok-999", "title": "Frieren"}""",
        )
        assertThat(out).doesNotContain("hunter2")
        assertThat(out).doesNotContain("sk-live-123")
        assertThat(out).doesNotContain("tok-999")
        // Le reste du message reste diagnostiquable.
        assertThat(out).contains("login failed")
        assertThat(out).contains("Frieren")
    }

    @Test
    fun `urls keep only scheme and host`() {
        val out = DiagnosticRedactor.redact(
            "GET https://user:pass@cdn.example.com/video/ep12.m3u8?token=abc&exp=999 failed",
        )
        assertThat(out).contains("https://cdn.example.com/…")
        assertThat(out).doesNotContain("user:pass")
        assertThat(out).doesNotContain("ep12")
        assertThat(out).doesNotContain("token=abc")
    }

    @Test
    fun `magnet content uris jwt email and home paths are redacted`() {
        val out = DiagnosticRedactor.redact(
            "magnet:?xt=urn:btih:0123456789abcdef " +
                "content://com.android.providers.media.documents/document/video%3A42 " +
                "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.signaturepart " +
                "lea@example.com /home/lea/videos/secret.mkv",
        )
        assertThat(out).doesNotContain("btih")
        assertThat(out).doesNotContain("video%3A42")
        assertThat(out).doesNotContain("eyJhbGci")
        assertThat(out).doesNotContain("lea@example.com")
        assertThat(out).doesNotContain("/home/lea/")
    }

    @Test
    fun `stack traces and plain diagnostics survive untouched`() {
        val trace = "java.lang.IllegalStateException: boom\n" +
            "\tat dev.endlesssea.app.MainActivity.onCreate(MainActivity.kt:42)\n" +
            "codec=h264 seg=4 version=2.0.29"
        assertThat(DiagnosticRedactor.redact(trace)).isEqualTo(trace)
        assertThat(DiagnosticRedactor.redact("")).isEmpty()
    }

    // --- Surfaces IPTV/torrent/sniffing (ex-DiagRedact du chantier C,
    // fusionné dans ce moteur unique à l'intégration tranches 5-6).

    @Test
    fun `surface message reduces xtream url to host without credentials`() {
        val raw = "Échec https://user:s3cret@serveur.example:8080/player_api.php?username=bob&password=hunter2&action=get_live_streams"
        val out = DiagnosticRedactor.redactMessage(raw)
        assertThat(out).contains("https://serveur.example:8080/…")
        assertThat(out).doesNotContain("s3cret")
        assertThat(out).doesNotContain("bob")
        assertThat(out).doesNotContain("player_api")
    }

    @Test
    fun `surface message keeps only a magnet hash prefix`() {
        val out = DiagnosticRedactor.redactMessage(
            "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&dn=Film&tr=udp://tracker.example/announce?passkey=SECRET",
        )
        assertThat(out).isEqualTo("magnet:?xt=urn:btih:01234567…")
        // L'export strict, lui, ne garde même pas le préfixe.
        assertThat(DiagnosticRedactor.redact(out)).doesNotContain("01234567")
    }

    @Test
    fun `surface message masks secret pairs bearer and long tokens`() {
        val out = DiagnosticRedactor.redactMessage(
            "HTTP 401 password=hunter2 Bearer abc.def.ghi token=xyz " +
                "opaque=abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGH",
        )
        assertThat(out).contains("HTTP 401")
        assertThat(out).doesNotContain("hunter2")
        assertThat(out).doesNotContain("abc.def.ghi")
        assertThat(out).doesNotContain("xyz")
        assertThat(out).doesNotContain("abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGH")
        assertThat(DiagnosticRedactor.redactMessage(null)).isEmpty()
        assertThat(DiagnosticRedactor.redactMessage("  ")).isEmpty()
        assertThat(DiagnosticRedactor.redactMessage("message neutre ".repeat(50), 100)).hasLength(100)
    }

    @Test
    fun `url secret detection and url reduction`() {
        assertThat(
            DiagnosticRedactor.urlCarriesSecret("http://h/xmltv.php?username=a&password=b"),
        ).isTrue()
        assertThat(DiagnosticRedactor.urlCarriesSecret("http://user:pass@h/liste.m3u")).isTrue()
        assertThat(DiagnosticRedactor.urlCarriesSecret("http://h/liste.m3u?type=m3u")).isFalse()
        assertThat(
            DiagnosticRedactor.redactUrl("http://h:8080/get.php?username=a&password=b"),
        ).isEqualTo("http://h:8080/…")
    }
}
