package dev.endlesssea.app.extensions

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §chantier-E — santé/priorité, versions, adresses de dépôt. */
class ChantierEHealthTest {

    @Test
    fun `issue neutre ne remet pas les echecs a zero`() {
        var stats: SourcePriority.Stats? = null
        repeat(4) { i ->
            stats = SourcePriority.record(stats, success = false, latencyMs = 500, nowMs = i.toLong())
        }
        val afterNeutral = SourcePriority.recordNeutral(stats, latencyMs = 800, nowMs = 10)
        assertThat(afterNeutral.consecutiveFailures).isEqualTo(4)
        assertThat(afterNeutral.okCount).isEqualTo(0)
        assertThat(afterNeutral.failCount).isEqualTo(4)
    }

    @Test
    fun `latence de timeout bornee dans l'EMA`() {
        val stats = SourcePriority.record(null, success = true, latencyMs = 1000, nowMs = 0)
        val after = SourcePriority.record(stats, success = false, latencyMs = 600_000, nowMs = 1)
        assertThat(after.latencyEmaMs).isAtMost(30_000L)
    }

    @Test
    fun `ordre de recherche - circuit en dernier, rang manuel ensuite`() {
        val paused = SourcePriority.Stats(
            failCount = 5, consecutiveFailures = 5, lastFailAtMs = 1000,
        )
        val ordered = SourcePriority.orderForSearch(
            sources = listOf("pause", "b", "a"),
            manualOrder = listOf("a", "b", "pause"),
            idOf = { it },
            nameOf = { it },
            statsOf = { if (it == "pause") paused else null },
            monitorStatusOf = { null },
            nowMs = 2000,
        )
        assertThat(ordered).containsExactly("a", "b", "pause").inOrder()
    }

    @Test
    fun `diagnostic sans URL ni saut de ligne injecte`() {
        val line = SourcePriority.diagnosticLine(
            name = "Source https://adulte.example/titre\nInjecte",
            status = SourceHealthStatus.DEGRADED,
            stats = SourcePriority.Stats(okCount = 1, failCount = 2),
            nowMs = 0,
        )
        assertThat(line).doesNotContain("adulte.example")
        assertThat(line).doesNotContain("\n")
    }

    @Test
    fun `versions - pas de ping-pong entre depots`() {
        // Meme version entiere, nom different a semver egal : pas plus recent.
        assertThat(
            ExtensionVersions.isNewer(1, "1.0.0", 1, "1.0.0-beta"),
        ).isFalse()
        assertThat(
            ExtensionVersions.isNewer(1, "1.0.0-beta", 1, "1.0.0"),
        ).isFalse()
        // Le numero entier fait foi, meme si le nom recule.
        assertThat(ExtensionVersions.isNewer(1, "2.0.0", 2, "1.0.0")).isTrue()
        assertThat(ExtensionVersions.isNewer(2, "1.0.0", 1, "9.0.0")).isFalse()
        // Republication meme version, empreinte differente.
        assertThat(
            ExtensionVersions.isNewer(1, "1.0.0", 1, "1.0.0", "a".repeat(64), "b".repeat(64)),
        ).isTrue()
        assertThat(ExtensionVersions.isNewer(1, "v1.0.0", 1, "v1.0.1")).isTrue()
    }

    @Test
    fun `adresses de depot - https, sans identifiants, sans schema accepte`() {
        assertThat(ExtensionAddress.indexCandidates("http://example.org/index.json"))
            .isEmpty()
        assertThat(
            ExtensionAddress.indexCandidates("https://user:pass@example.org/index.json"),
        ).isEmpty()
        assertThat(ExtensionAddress.indexCandidates("github.com/acme/plugins"))
            .contains("https://raw.githubusercontent.com/acme/plugins/main/index.json")
        assertThat(ExtensionAddress.indexCandidates("https://example.org/depot"))
            .contains("https://example.org/depot/index.json")
    }

    @Test
    fun `origine affichee sans query`() {
        val label = ExtensionOrigin.label(
            "https://example.org/index.json?token=secret",
            "Auteur",
        )
        assertThat(label).doesNotContain("secret")
    }
}
