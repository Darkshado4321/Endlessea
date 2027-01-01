package dev.endlesssea.app.search

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.core.identity.CanonicalIdentity
import org.junit.Test

/** §es-133/203/230 : alternatives bornées, plan AutoFix, liste noire locale. */
class SearchAlternativesBlacklistTest {

    private fun candidate(
        pkg: String,
        title: String,
        year: Int? = 1999,
        healthy: Boolean = true,
        ids: Map<String, String> = emptyMap(),
    ) = SourceAlternatives.Candidate(
        sourcePkg = pkg,
        sourceName = pkg.uppercase(),
        itemId = "$pkg:$title",
        fingerprint = CanonicalIdentity.Fingerprint(
            title = title, year = year, type = "ANIME", externalIds = ids,
        ),
        sourceHealthy = healthy,
    )

    private val target = CanonicalIdentity.Fingerprint(
        title = "One Piece", year = 1999, type = "ANIME",
    )

    @Test
    fun `rank excludes origin and non matches, exact first`() {
        val ranked = SourceAlternatives.rank(
            target,
            originSourcePkg = "a",
            candidates = listOf(
                candidate("a", "One Piece"),
                candidate("b", "Naruto", year = 2002),
                candidate("c", "One Piece"),
                candidate("d", "One Piece", ids = mapOf("anilist" to "21")),
            ),
        )
        // d n'a pas d'id commun avec la cible (sans id) : fort, comme c.
        assertThat(ranked.map { it.candidate.sourcePkg }).containsExactly("c", "d").inOrder()
    }

    @Test
    fun `autofix does nothing when origin is healthy`() {
        val plan = SourceAlternatives.planAutoFix(
            target, "a", originHealthy = true,
            candidates = listOf(candidate("b", "One Piece")),
        )
        assertThat(plan).isEqualTo(SourceAlternatives.AutoFixPlan.NotBroken)
    }

    @Test
    fun `autofix ready only for a unique healthy replacement`() {
        val plan = SourceAlternatives.planAutoFix(
            target, "a", originHealthy = false,
            candidates = listOf(
                candidate("b", "One Piece"),
                candidate("c", "Naruto", year = 2002),
            ),
        )
        assertThat(plan).isInstanceOf(SourceAlternatives.AutoFixPlan.Ready::class.java)
        val ready = plan as SourceAlternatives.AutoFixPlan.Ready
        assertThat(ready.replacement.candidate.sourcePkg).isEqualTo("b")
    }

    @Test
    fun `autofix asks the user between rivals or unhealthy replacement`() {
        val rivals = SourceAlternatives.planAutoFix(
            target, "a", originHealthy = false,
            candidates = listOf(candidate("b", "One Piece"), candidate("c", "One Piece")),
        )
        assertThat(rivals).isInstanceOf(SourceAlternatives.AutoFixPlan.NeedsChoice::class.java)

        val unhealthy = SourceAlternatives.planAutoFix(
            target, "a", originHealthy = false,
            candidates = listOf(candidate("b", "One Piece", healthy = false)),
        )
        assertThat(unhealthy).isInstanceOf(SourceAlternatives.AutoFixPlan.NeedsChoice::class.java)
    }

    @Test
    fun `autofix without alternative says so`() {
        val plan = SourceAlternatives.planAutoFix(
            target, "a", originHealthy = false,
            candidates = listOf(candidate("b", "Naruto", year = 2002)),
        )
        assertThat(plan).isEqualTo(SourceAlternatives.AutoFixPlan.NoAlternative)
    }

    @Test
    fun `migration plan flags downloads instead of losing them silently`() {
        val ranked = SourceAlternatives.rank(
            target, "a", listOf(candidate("b", "One Piece")),
        ).single()
        val plan = SourceAlternatives.migrationPlan("a", ranked, existingDownloads = 3)
        assertThat(plan.toSourcePkg).isEqualTo("b")
        assertThat(plan.carryProgress).isTrue()
        assertThat(plan.requiresWarning).isTrue()
        assertThat(
            SourceAlternatives.migrationPlan("a", ranked, existingDownloads = 0)
                .requiresWarning,
        ).isFalse()
    }

    @Test
    fun `blacklist matches whole words ignoring accents and case`() {
        val keywords = listOf("cam", "Épisode spécial")
        assertThat(KeywordBlacklist.isBlocked("Film CAM 2024", keywords)).isTrue()
        assertThat(KeywordBlacklist.isBlocked("Cameron", keywords)).isFalse()
        assertThat(KeywordBlacklist.isBlocked("Serie episode special", keywords)).isTrue()
        assertThat(KeywordBlacklist.isBlocked("One Piece", emptyList())).isFalse()
    }

    @Test
    fun `blacklist partition counts hidden results`() {
        val (visible, hidden) = KeywordBlacklist.partition(
            listOf("One Piece", "Film CAM", "Naruto"), listOf("cam"),
        ) { it }
        assertThat(visible).containsExactly("One Piece", "Naruto").inOrder()
        assertThat(hidden).isEqualTo(1)
    }

    @Test
    fun `blacklist sanitize rejects duplicates and junk`() {
        assertThat(KeywordBlacklist.sanitize("  cam ", emptyList())).isEqualTo("cam")
        assertThat(KeywordBlacklist.sanitize("CAM", listOf("cam"))).isNull()
        assertThat(KeywordBlacklist.sanitize("x", emptyList())).isNull()
        assertThat(KeywordBlacklist.sanitize("   ", emptyList())).isNull()
    }
}
