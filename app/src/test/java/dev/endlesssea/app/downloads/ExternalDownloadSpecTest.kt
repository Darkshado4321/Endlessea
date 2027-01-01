package dev.endlesssea.app.downloads

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §tranche14-H — spécification pure du téléchargement extérieur :
 * éligibilité par flux, noms de fichiers, en-têtes, anti-doublon.
 * Aucun appareil, aucun réseau.
 */
class ExternalDownloadSpecTest {

    private fun spec(
        url: String,
        type: String? = null,
        headers: Map<String, String> = emptyMap(),
        name: String = "Épisode 1",
        subtitles: Int = 0,
        customFolder: Boolean = false,
    ) = ExternalDownloadSpec.spec(url, type, headers, name, subtitles, customFolder)

    @Test
    fun `direct file eligible everywhere`() {
        val s = spec("https://cdn.example/video.mp4?token=abc", "DIRECT_FILE")
        assertThat(s.kind).isEqualTo(ExternalStreamKind.DIRECT)
        assertThat(s.isEligible(ExternalDownloadMethod.INTERNAL)).isTrue()
        assertThat(s.isEligible(ExternalDownloadMethod.SYSTEM)).isTrue()
        assertThat(s.isEligible(ExternalDownloadMethod.OTHER_APP)).isTrue()
        assertThat(s.mimeType).isEqualTo("video/mp4")
    }

    @Test
    fun `hls and dash refused by system manager with reason`() {
        val hls = spec("https://cdn.example/master.m3u8", "HLS")
        assertThat(hls.kind).isEqualTo(ExternalStreamKind.HLS)
        assertThat(hls.isEligible(ExternalDownloadMethod.SYSTEM)).isFalse()
        assertThat(
            hls.eligibility(ExternalDownloadMethod.SYSTEM).reason,
        ).contains("playlist")
        // Autre application possible mais avertie, interne recommandé.
        assertThat(hls.isEligible(ExternalDownloadMethod.OTHER_APP)).isTrue()
        assertThat(
            hls.eligibility(ExternalDownloadMethod.OTHER_APP).warning,
        ).isNotNull()
        assertThat(hls.isEligible(ExternalDownloadMethod.INTERNAL)).isTrue()

        val dash = spec("https://cdn.example/manifest.mpd", "DASH")
        assertThat(dash.isEligible(ExternalDownloadMethod.SYSTEM)).isFalse()
        assertThat(
            dash.eligibility(ExternalDownloadMethod.SYSTEM).reason,
        ).contains("manifeste")
    }

    @Test
    fun `declared direct contradicted by playlist path is hls`() {
        val s = spec("https://cdn.example/stream.m3u8?file=video.mp4", "DIRECT_FILE")
        assertThat(s.kind).isEqualTo(ExternalStreamKind.HLS)
        assertThat(s.isEligible(ExternalDownloadMethod.SYSTEM)).isFalse()
    }

    @Test
    fun `embed never presented as download`() {
        val s = spec("https://host.example/embed/abc", "EMBED")
        assertThat(s.kind).isEqualTo(ExternalStreamKind.EMBED)
        assertThat(s.isEligible(ExternalDownloadMethod.SYSTEM)).isFalse()
        assertThat(
            s.eligibility(ExternalDownloadMethod.OTHER_APP).warning,
        ).contains("ouverte")
        // Même avec une URL en .mp4, un embed déclaré reste une page.
        val disguised = spec("https://host.example/watch.mp4", "EMBED")
        assertThat(disguised.kind).isEqualTo(ExternalStreamKind.EMBED)
    }

    @Test
    fun `magnet and torrent file go to chooser only`() {
        val magnet = spec("magnet:?xt=urn:btih:abc", "TORRENT")
        assertThat(magnet.kind).isEqualTo(ExternalStreamKind.MAGNET)
        assertThat(magnet.isEligible(ExternalDownloadMethod.SYSTEM)).isFalse()
        assertThat(magnet.isEligible(ExternalDownloadMethod.OTHER_APP)).isTrue()

        val torrent = spec("https://example/file.torrent")
        assertThat(torrent.kind).isEqualTo(ExternalStreamKind.TORRENT_FILE)
        assertThat(torrent.isEligible(ExternalDownloadMethod.SYSTEM)).isFalse()
        assertThat(torrent.fileName).endsWith(".torrent")
    }

    @Test
    fun `local and unsupported refused for download`() {
        val local = spec("file:///storage/video.mp4")
        assertThat(local.kind).isEqualTo(ExternalStreamKind.LOCAL)
        assertThat(local.isEligible(ExternalDownloadMethod.SYSTEM)).isFalse()
        assertThat(local.isEligible(ExternalDownloadMethod.INTERNAL)).isFalse()
        assertThat(local.isEligible(ExternalDownloadMethod.OTHER_APP)).isTrue()

        val unknown = spec("ftp://example/video.mp4")
        assertThat(unknown.kind).isEqualTo(ExternalStreamKind.UNSUPPORTED)
        assertThat(unknown.methods.none { it.eligible }).isTrue()
    }

    @Test
    fun `file name preserves accents brackets and extension`() {
        assertThat(
            ExternalDownloadSpec.safeFileName(
                "L'été à Séoul [1080p][VF].mkv",
                ExternalStreamKind.DIRECT,
            ),
        ).isEqualTo("L'été à Séoul [1080p][VF].mkv")
        // Point dans le titre : l'extension est quand même ajoutée.
        assertThat(
            ExternalDownloadSpec.safeFileName("Épisode 12.5", ExternalStreamKind.DIRECT),
        ).isEqualTo("Épisode 12.5.mp4")
        // Nom blanc : jamais "   .mp4".
        assertThat(
            ExternalDownloadSpec.safeFileName("   ", ExternalStreamKind.DIRECT),
        ).isEqualTo("video.mp4")
        // Playlist renommée en contenu réel.
        assertThat(
            ExternalDownloadSpec.safeFileName("Épisode 3.m3u8", ExternalStreamKind.HLS),
        ).isEqualTo("Épisode 3.ts")
        // Caractères interdits remplacés, accents gardés.
        assertThat(
            ExternalDownloadSpec.safeFileName("a/b:c?d é.mp4", ExternalStreamKind.DIRECT),
        ).isEqualTo("a_b_c_d é.mp4")
    }

    @Test
    fun `file name truncation preserves extension`() {
        val long = "É".repeat(200) + ".mkv"
        val result = ExternalDownloadSpec.safeFileName(long, ExternalStreamKind.DIRECT)
        assertThat(result.length).isAtMost(ExternalDownloadSpec.MAX_FILE_NAME_CHARS)
        assertThat(result).endsWith(".mkv")
    }

    @Test
    fun `headers sanitized bounded and warned without values`() {
        val s = spec(
            url = "https://cdn.example/video.mp4",
            type = "DIRECT_FILE",
            headers = mapOf(
                "Referer" to "https://host.example/",
                "Cookie" to "session=secret-value",
                "Host" to "cdn.example",
                "Bad Name" to "x",
                "X-Inject" to "a\r\nInjected: 1",
                "user-agent" to "Agent/1.0",
            ),
        )
        assertThat(s.requiresHeaders).isTrue()
        assertThat(s.headers.map { it.first })
            .containsExactly("user-agent", "Referer", "Cookie").inOrder()
        assertThat(s.headersDropped).isTrue()
        // Avertissement cookies/proxy présent, aucune valeur exposée.
        assertThat(s.warnings.joinToString(" ")).contains("cookies de session")
        assertThat(s.warnings.joinToString(" ")).doesNotContain("secret-value")
    }

    @Test
    fun `custom folder and subtitles warnings`() {
        val s = spec(
            url = "https://cdn.example/video.mp4",
            type = "DIRECT_FILE",
            subtitles = 2,
            customFolder = true,
        )
        val all = s.warnings.joinToString(" ")
        assertThat(all).contains("Downloads/EndlessSea")
        assertThat(all).contains("2 sous-titre(s)")
    }

    @Test
    fun `dedupe key stable method scoped and header free`() {
        val a = ExternalDownloadSpec.dedupeKey(
            mediaId = "m1",
            episodeId = "e1",
            quality = "1080p",
            language = "VF",
            method = ExternalDownloadMethod.SYSTEM,
            url = "https://cdn.example/video.mp4",
        )
        val b = ExternalDownloadSpec.dedupeKey(
            mediaId = "m1",
            episodeId = "e1",
            quality = "1080P",
            language = "vf",
            method = ExternalDownloadMethod.SYSTEM,
            url = "https://cdn.example/video.mp4",
        )
        val otherMethod = ExternalDownloadSpec.dedupeKey(
            mediaId = "m1",
            episodeId = "e1",
            quality = "1080p",
            language = "VF",
            method = ExternalDownloadMethod.OTHER_APP,
            url = "https://cdn.example/video.mp4",
        )
        assertThat(a).isEqualTo(b)
        assertThat(a).isNotEqualTo(otherMethod)
        assertThat(a).doesNotContain("cdn.example")
    }

    @Test
    fun `duplicate decision crosses internal state`() {
        assertThat(
            ExternalDownloadSpec.duplicateDecision("DOWNLOADING", null),
        ).isEqualTo(ExternalDownloadSpec.DuplicateDecision.INTERNAL_ACTIVE)
        assertThat(
            ExternalDownloadSpec.duplicateDecision("COMPLETED", null),
        ).isEqualTo(ExternalDownloadSpec.DuplicateDecision.INTERNAL_DONE)
        assertThat(
            ExternalDownloadSpec.duplicateDecision("FAILED", null),
        ).isEqualTo(ExternalDownloadSpec.DuplicateDecision.NONE)
        assertThat(
            ExternalDownloadSpec.duplicateDecision(null, 123L),
        ).isEqualTo(ExternalDownloadSpec.DuplicateDecision.ALREADY_SENT)
    }

    @Test
    fun `batch counts direct only`() {
        val counts = ExternalDownloadSpec.batchCounts(
            selectedEpisodeIds = listOf("e1", "e2", "e3"),
            kindsByEpisode = mapOf(
                "e1" to listOf(ExternalStreamKind.HLS, ExternalStreamKind.DIRECT),
                "e2" to listOf(ExternalStreamKind.HLS),
                // e3 : aucun lien connu, ignoré.
            ),
        )
        assertThat(counts.eligible).isEqualTo(1)
        assertThat(counts.ignored).isEqualTo(2)
    }

    @Test
    fun `method preference decode defaults to ask`() {
        assertThat(DownloadMethodPreference.decode(null))
            .isEqualTo(DownloadMethodPreference.ASK)
        assertThat(DownloadMethodPreference.decode("licorne"))
            .isEqualTo(DownloadMethodPreference.ASK)
        assertThat(DownloadMethodPreference.decode("system").methodOrNull)
            .isEqualTo(ExternalDownloadMethod.SYSTEM)
        assertThat(
            DownloadMethodPreference.of(ExternalDownloadMethod.OTHER_APP),
        ).isEqualTo(DownloadMethodPreference.OTHER_APP)
    }
}
