package dev.endlesssea.app.max13h

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §chantier H — tests purs (nouvelles références transposées, idées
 * fermées réinterprétées, inédites transverses). Écrits, **non lancés**
 * dans ce chantier (consigne : sans compilation).
 */
class Max13hLogicTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    // ---- Objectif doux / constance ----

    @Test
    fun `gentle goal without history invents nothing`() {
        val plan = GentleGoal.plan(finishedLastWeek = 0, finishedThisWeek = 0)
        assertThat(plan.insufficientData).isTrue()
        assertThat(plan.targetEpisodes).isEqualTo(0)
    }

    @Test
    fun `gentle goal choices scale and cap`() {
        assertThat(
            GentleGoal.plan(10, 0, GentleGoalChoice.SOFTER).targetEpisodes,
        ).isEqualTo(7)
        assertThat(
            GentleGoal.plan(100, 0, GentleGoalChoice.MORE).targetEpisodes,
        ).isEqualTo(30)
        assertThat(GentleGoal.plan(8, 8).percent).isEqualTo(100)
        assertThat(GentleGoal.plan(8, 99).percent).isEqualTo(100)
    }

    @Test
    fun `constancy never resets to zero after one missed week`() {
        val steady = GentleGoal.constancyScore(listOf(4, 4, 4, 4))
        val oneMiss = GentleGoal.constancyScore(listOf(4, 4, 4, 0))
        assertThat(steady).isEqualTo(100)
        assertThat(oneMiss).isGreaterThan(0)
        assertThat(oneMiss).isLessThan(steady)
        assertThat(GentleGoal.constancyScore(emptyList())).isEqualTo(0)
    }

    // ---- Rythme saisonnier ----

    @Test
    fun `seasonal rhythm finds peak and handles empty`() {
        val rhythm = SeasonalRhythmEngine.analyse(
            listOf(1, 1, 2, 2, 2, 0, 0, 0, 6, 6, 6, 1),
        )
        assertThat(rhythm.peakSeasonFr).isEqualTo("Automne")
        assertThat(rhythm.total).isEqualTo(27)
        assertThat(
            SeasonalRhythmEngine.analyse(List(12) { 0 }).peakSeasonFr,
        ).isNull()
        // Liste courte : complétée par des zéros, pas de crash.
        assertThat(SeasonalRhythmEngine.analyse(listOf(3)).total).isEqualTo(3)
    }

    // ---- Équilibre de bibliothèque ----

    @Test
    fun `library balance bands`() {
        assertThat(LibraryBalanceEngine.analyse(0, 0).band)
            .isEqualTo(BalanceBand.EMPTY)
        assertThat(LibraryBalanceEngine.analyse(10, 9).band)
            .isEqualTo(BalanceBand.FINISHER)
        assertThat(LibraryBalanceEngine.analyse(40, 10).band)
            .isEqualTo(BalanceBand.OVERLOADED)
        val explorer = LibraryBalanceEngine.analyse(10, 2)
        assertThat(explorer.band).isEqualTo(BalanceBand.EXPLORER)
        assertThat(explorer.inProgress).isEqualTo(8)
    }

    // ---- Constellation de genres ----

    @Test
    fun `genre constellation counts co-occurrence once per title`() {
        val result = GenreConstellationEngine.analyse(
            listOf(
                listOf("Action", "Drame", "action"),
                listOf("drame", "Action"),
                listOf("Comédie"),
                emptyList(),
            ),
        )
        assertThat(result.pairs).hasSize(1)
        assertThat(result.pairs.single().titles).isEqualTo(2)
        assertThat(result.titlesAnalysed).isEqualTo(2)
    }

    // ---- Reprise espacée ----

    @Test
    fun `spaced resume grows with pause and stays bounded`() {
        val short = SpacedResume.suggest("A", 20 * 60_000L, now - day, now)
        assertThat(short.rewindMs).isEqualTo(0L)
        val long = SpacedResume.suggest("A", 20 * 60_000L, now - 90 * day, now)
        assertThat(long.rewindMs).isGreaterThan(60_000L)
        assertThat(long.rewindMs).isAtMost(10L * 60_000L)
        // Jamais plus que la position vue.
        val tiny = SpacedResume.suggest("A", 30_000L, now - 90 * day, now)
        assertThat(tiny.rewindMs).isAtMost(30_000L)
    }

    // ---- Prévision de stockage / santé ----

    @Test
    fun `storage forecast honest about insufficient data`() {
        assertThat(
            StorageForecastEngine.forecast(listOf(1L, 2L), 1_000L).confidence,
        ).isEqualTo(ForecastConfidence.INSUFFICIENT)
        val calm = StorageForecastEngine.forecast(List(7) { 0L }, 1_000_000L)
        assertThat(calm.daysUntilFull).isNull()
        val steady = StorageForecastEngine.forecast(
            List(14) { 100_000_000L }, 1_400_000_000L,
        )
        assertThat(steady.daysUntilFull).isEqualTo(14L)
        assertThat(steady.confidence).isEqualTo(ForecastConfidence.HIGH)
    }

    @Test
    fun `download health flags server concentration`() {
        val health = DownloadHealthEngine.analyse(95, listOf(90, 10))
        assertThat(health.topServerSharePct).isEqualTo(90)
        assertThat(health.summaryFr).contains("un serveur")
        assertThat(DownloadHealthEngine.analyse(95, emptyList()).topServerSharePct)
            .isNull()
    }

    @Test
    fun `episodes per gigabyte refuses invented ratios`() {
        assertThat(StorageForecastEngine.episodesPerGigabyte(0, 1_000L)).isNull()
        assertThat(StorageForecastEngine.episodesPerGigabyte(10, 0L)).isNull()
        assertThat(
            StorageForecastEngine.episodesPerGigabyte(10, 2_000_000_000L),
        ).isWithin(0.001).of(5.0)
    }

    // ---- Idées fermées réinterprétées ----

    @Test
    fun `resume shelf hide is reversible and keeps item`() {
        val item = ResumeShelfItem("1", "Titre", now)
        val hidden = ResumeShelfHygiene.toggleHidden(item)
        assertThat(ResumeShelfHygiene.shelf(listOf(hidden))).isEmpty()
        assertThat(ResumeShelfHygiene.toggleHidden(hidden).state)
            .isEqualTo(ResumeShelfState.VISIBLE)
        val pinned = ResumeShelfItem("2", "Vieux", now - 30 * day, ResumeShelfState.PINNED)
        assertThat(ResumeShelfHygiene.shelf(listOf(item, pinned)).first().id)
            .isEqualTo("2")
    }

    @Test
    fun `download expiry never deletes by itself`() {
        assertThat(
            DownloadExpiryPlanner.plan(now - 365 * day, now, retentionDays = 0).action,
        ).isEqualTo(DownloadExpiryAction.KEEP_QUIET)
        assertThat(
            DownloadExpiryPlanner.plan(now - 40 * day, now, retentionDays = 30).action,
        ).isEqualTo(DownloadExpiryAction.ASK_DECISION)
        assertThat(
            DownloadExpiryPlanner.plan(now - 25 * day, now, retentionDays = 30).action,
        ).isEqualTo(DownloadExpiryAction.WARN_SOON)
    }

    @Test
    fun `next up requires a reason and respects refusals`() {
        assertThat(
            NextUpExplained.propose(
                listOf(NextUpCandidate("1", "A", "", "action")),
            ).candidate,
        ).isNull()
        val proposal = NextUpExplained.propose(
            listOf(
                NextUpCandidate("1", "A", "même série", "action"),
                NextUpCandidate("2", "B", "genre proche", "drame"),
            ),
            refusedCategories = setOf("action"),
        )
        assertThat(proposal.candidate?.id).isEqualTo("2")
    }

    @Test
    fun `subtitle comfort scales by distance within bounds`() {
        val close = SubtitleComfortResolver.resolve(1.0, ViewingDistance.CLOSE)
        val far = SubtitleComfortResolver.resolve(1.0, ViewingDistance.FAR_TV)
        assertThat(far.scale).isGreaterThan(close.scale)
        assertThat(
            SubtitleComfortResolver.resolve(99.0, ViewingDistance.FAR_TV).scale,
        ).isAtMost(2.4)
    }

    @Test
    fun `age gate explains unknown ratings instead of silent block`() {
        assertThat(AgeGateFilter.decide(18, null))
            .isEqualTo(AgeGateDecision.ALLOWED)
        assertThat(AgeGateFilter.decide(null, 12))
            .isEqualTo(AgeGateDecision.BLOCKED_UNKNOWN_RATING)
        assertThat(AgeGateFilter.decide(16, 12))
            .isEqualTo(AgeGateDecision.BLOCKED_KNOWN_RATING)
        assertThat(AgeGateFilter.decide(7, 12))
            .isEqualTo(AgeGateDecision.ALLOWED)
    }
}
