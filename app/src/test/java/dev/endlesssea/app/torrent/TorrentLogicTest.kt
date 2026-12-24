package dev.endlesssea.app.torrent

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Logique pure torrent (chantier C) : aucun réseau. */
class TorrentLogicTest {

    @Test
    fun `picker un echec tardif ne devalide pas une piece recue`() {
        val picker = PiecePicker(3)
        val first = picker.next()!!
        picker.done(first)
        picker.fail(first) // échec d'un autre pair arrivé après coup
        assertThat(picker.isDone(first)).isTrue()
        assertThat(picker.donePieces()).isEqualTo(1)
        val second = picker.next()!!
        picker.fail(second)
        // La pièce échouée redevient disponible.
        assertThat(picker.next()).isEqualTo(second)
        assertThat(picker.complete()).isFalse()
    }

    @Test
    fun `assembleur de blocs fragments non alignes et recouvrants`() {
        val assembler = BlockAssembler(10)
        assertThat(assembler.accept(0, byteArrayOf(1, 2, 3, 4))).isEqualTo(4)
        // Recouvrement partiel : seuls les octets nouveaux comptent.
        assertThat(assembler.accept(2, byteArrayOf(3, 4, 5, 6))).isEqualTo(2)
        assertThat(assembler.filledBytes).isEqualTo(6)
        assertThat(assembler.complete).isFalse()
        // Doublon intégral et fragment invalide : rien de faux compté.
        assertThat(assembler.accept(0, byteArrayOf(1, 2))).isEqualTo(0)
        assertThat(assembler.accept(9, byteArrayOf(1, 2))).isEqualTo(-1)
        assertThat(assembler.accept(-1, byteArrayOf(1))).isEqualTo(-1)
        assertThat(assembler.accept(6, byteArrayOf(7, 8, 9, 10))).isEqualTo(4)
        assertThat(assembler.complete).isTrue()
    }

    @Test
    fun `pairs loopback lien-local et multicast refuses LAN accepte`() {
        assertThat(isUsablePeerAddress("127.0.0.1", 6881)).isFalse()
        assertThat(isUsablePeerAddress("169.254.169.254", 80)).isFalse()
        assertThat(isUsablePeerAddress("224.0.0.1", 6881)).isFalse()
        assertThat(isUsablePeerAddress("0.0.0.0", 6881)).isFalse()
        assertThat(isUsablePeerAddress("8.8.8.8", 0)).isFalse()
        assertThat(isUsablePeerAddress("192.168.1.20", 6881)).isTrue()
        assertThat(isUsablePeerAddress("203.0.113.7", 6881)).isTrue()
    }

    @Test
    fun `annonce tracker passkey preservee et left reel`() {
        val url = trackerAnnounceUrl(
            tracker = "https://tracker.example/announce?passkey=SECRET&left=999",
            infoHash = ByteArray(20) { 0xAB.toByte() },
            peerId = ByteArray(20) { 0x01 },
            leftBytes = 1234,
        )
        assertThat(url).contains("passkey=SECRET")
        assertThat(url).contains("left=1234")
        assertThat(url).doesNotContain("left=999")
        assertThat(url).contains("info_hash=%AB%AB")
    }

    @Test
    fun `magnet v2 seul explique et trackers bornes`() {
        val v2 = runCatching { parseMagnet("magnet:?xt=urn:btmh:1220abcdef") }.exceptionOrNull()
        assertThat(v2?.message).contains("v2")
        val many = buildString {
            append("magnet:?xt=urn:btih:")
            append("0123456789abcdef0123456789abcdef01234567")
            repeat(40) { append("&tr=udp://tracker$it.example:6969/announce") }
        }
        assertThat(parseMagnet(many).trackers).hasSize(TorrentLimits.MAX_TRACKERS)
    }

    @Test
    fun `bencode debordements en erreur lisible`() {
        val hugeInt = runCatching { bdecode("i99999999999999999999999e".toByteArray()) }.exceptionOrNull()
        assertThat(hugeInt).isInstanceOf(IllegalStateException::class.java)
        val hugeString = runCatching { bdecode("999999999999:x".toByteArray()) }.exceptionOrNull()
        assertThat(hugeString).isInstanceOf(IllegalStateException::class.java)
    }

    @Test
    fun `marqueur de reprise prouve les donnees meme hors echantillon`() {
        val dir = Files.createTempDirectory("es-resume").toFile()
        try {
            // Fichier préalloué plein de zéros : aucun octet utile échantillonné.
            File(dir, "film.mkv").writeBytes(ByteArray(1024 * 1024))
            assertThat(hasResumableData(dir)).isFalse()
            writeResumeMarker(dir, ByteArray(20) { 0x0A })
            assertThat(hasResumableData(dir)).isTrue()
            assertThat(resumeMarkerInfoHash(dir)).isEqualTo("0a".repeat(20))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `dossier torrent par empreinte ancien dossier seulement si marqueur correspond`() {
        val root = Files.createTempDirectory("es-dirs").toFile()
        try {
            val meta = TorrentMeta(
                name = "Episode",
                pieceLength = 16384,
                pieces = ByteArray(20),
                files = listOf(TorrentFile(listOf("Episode.mkv"), 100)),
                trackers = emptyList(),
                webSeeds = emptyList(),
                infoHash = ByteArray(20) { 0x0B },
                totalLength = 100,
            )
            // Ancien dossier sans marqueur : laissé intact, nouveau dossier hashé.
            File(root, "Episode").mkdirs()
            assertThat(torrentDirFor(root, meta).name).isEqualTo("Episode-0b0b0b0b")
            // Ancien dossier avec marqueur de CE torrent : réutilisé (reprise).
            writeResumeMarker(File(root, "Episode"), meta.infoHash)
            assertThat(torrentDirFor(root, meta).name).isEqualTo("Episode")
        } finally {
            root.deleteRecursively()
        }
    }
}
