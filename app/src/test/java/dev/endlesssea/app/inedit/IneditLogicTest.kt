package dev.endlesssea.app.inedit

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §chantier J — tests purs des fonctions inédites. Écrits, **non lancés**
 * dans ce chantier (consigne : sans compilation) ; à exécuter par le parent
 * avec la suite unitaire de l'app.
 */
class IneditLogicTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    // ---- Boussole de reprise ----

    @Test
    fun `compass favours almost done and recent over stale`() {
        val suggestions = ResumeCompass.suggest(
            listOf(
                CompassCandidate("stale", "Vieux", 10 * 60_000L, 24 * 60_000L, now - 60 * day),
                CompassCandidate("fresh", "Frais", 20 * 60_000L, 24 * 60_000L, now - day),
            ),
            nowMs = now,
        )
        assertThat(suggestions.first().candidate.id).isEqualTo("fresh")
        assertThat(suggestions.first().reasons).contains(CompassReason.ALMOST_DONE)
    }

    @Test
    fun `compass drops finished and unstarted`() {
        val suggestions = ResumeCompass.suggest(
            listOf(
                CompassCandidate("done", "Fini", 99 * 60_000L, 100 * 60_000L, now),
                CompassCandidate("new", "Neuf", 0L, 100 * 60_000L, now),
            ),
            nowMs = now,
        )
        assertThat(suggestions).isEmpty()
    }

    @Test
    fun `compass fits time reason`() {
        val suggestions = ResumeCompass.suggest(
            listOf(CompassCandidate("a", "A", 10 * 60_000L, 40 * 60_000L, now)),
            nowMs = now,
            availableMinutes = 40,
        )
        assertThat(suggestions.single().reasons).contains(CompassReason.FITS_TIME)
    }

    // ---- Budget temps ----

    @Test
    fun `time budget never exceeds the slot`() {
        val plan = TimeBudgetPlanner.plan(
            listOf(
                TimeBudgetItem("a", "A", 24 * 60_000L),
                TimeBudgetItem("b", "B", 24 * 60_000L),
                TimeBudgetItem("c", "C", 12 * 60_000L),
            ),
            budgetMinutes = 40,
        )
        assertThat(plan.plannedMs).isAtMost(40 * 60_000L)
        assertThat(plan.items.map { it.id }).containsExactly("a", "c")
        assertThat(plan.firstOverflow?.id).isEqualTo("b")
    }

    @Test
    fun `time budget accounts speed skips buffer and unknown durations`() {
        val plan = TimeBudgetPlanner.plan(
            listOf(
                TimeBudgetItem("a", "A", 60 * 60_000L, skippableMs = 10 * 60_000L),
                TimeBudgetItem("u", "Inconnu", 0L),
            ),
            budgetMinutes = 40,
            speed = 1.25f,
            skipEnabled = true,
            bufferMinutes = 0,
        )
        // (60-10)/1.25 = 40 min exactement.
        assertThat(plan.items.map { it.id }).containsExactly("a")
        assertThat(plan.unknownDuration.map { it.id }).containsExactly("u")
    }

    // ---- Bouclier anti-spoiler gradué ----

    @Test
    fun `spoiler shield is graduated and respects watched episodes`() {
        val ahead = SpoilerContext(episodeNumber = 8, lastWatchedEpisode = 5)
        assertThat(SpoilerShield.decide(SpoilerLevel.OFF, SpoilerField.SYNOPSIS, ahead))
            .isEqualTo(SpoilerDecision.SHOW)
        assertThat(SpoilerShield.decide(SpoilerLevel.SOFT, SpoilerField.SYNOPSIS, ahead))
            .isEqualTo(SpoilerDecision.VEIL)
        assertThat(SpoilerShield.decide(SpoilerLevel.SOFT, SpoilerField.EPISODE_TITLE, ahead))
            .isEqualTo(SpoilerDecision.SHOW)
        assertThat(SpoilerShield.decide(SpoilerLevel.STRICT, SpoilerField.EPISODE_TITLE, ahead))
            .isEqualTo(SpoilerDecision.REPLACE_NEUTRAL)
        val seen = SpoilerContext(episodeNumber = 5, lastWatchedEpisode = 5)
        assertThat(SpoilerShield.decide(SpoilerLevel.FORTRESS, SpoilerField.SYNOPSIS, seen))
            .isEqualTo(SpoilerDecision.SHOW)
        assertThat(SpoilerShield.neutralLabel(ahead)).isEqualTo("Épisode 8")
    }

    @Test
    fun `spoiler shield reveal always wins`() {
        val revealed = SpoilerContext(markedSpoiler = true, revealedByUser = true)
        assertThat(SpoilerShield.decide(SpoilerLevel.FORTRESS, SpoilerField.POSTER, revealed))
            .isEqualTo(SpoilerDecision.SHOW)
    }

    // ---- Confiance expliquée ----

    @Test
    fun `trust unknown without local history`() {
        val trust = ExplainedTrustEngine.evaluate(successes = 1, failures = 0)
        assertThat(trust.band).isEqualTo(TrustBand.UNKNOWN)
    }

    @Test
    fun `trust explains solid and fragile with factors`() {
        val solid = ExplainedTrustEngine.evaluate(
            successes = 19, failures = 1, medianLatencyMs = 500L, lastSuccessAgeDays = 0.5,
        )
        assertThat(solid.band).isEqualTo(TrustBand.SOLID)
        assertThat(solid.factors).isNotEmpty()
        val fragile = ExplainedTrustEngine.evaluate(
            successes = 2, failures = 18, medianLatencyMs = 9_000L, lastSuccessAgeDays = 90.0,
        )
        assertThat(fragile.band).isEqualTo(TrustBand.FRAGILE)
    }

    // ---- Carte ADN ----

    @Test
    fun `dna is deterministic allowlisted and well formed`() {
        val a = InterfaceDna.card(mapOf("theme" to "nuit", "cards" to "affiche", "history" to "hero"))
        val b = InterfaceDna.card(
            mapOf("cards" to "affiche", "theme" to "nuit", "history" to "hero", "profile_name" to "secret"),
        )
        assertThat(a.code).isEqualTo(b.code) // clé hors liste blanche ignorée
        assertThat(InterfaceDna.isWellFormed(a.code)).isTrue()
        assertThat(InterfaceDna.isWellFormed("ES-IO01-XXXX")).isFalse()
        assertThat(a.bars).hasSize(12)
        assertThat(InterfaceDna.shareText(a)).doesNotContain("secret")
    }

    // ---- Où j'en étais ----

    @Test
    fun `where was i uses only local facts and user notes`() {
        val recap = WhereWasI.recap(
            WhereWasIFacts(
                title = "Série X",
                lastEpisodeLabel = "S2 · Épisode 5",
                episodeProgress = 0.5f,
                lastWatchedAtMs = now - 45 * day,
                nextEpisodeLabel = "S2 · Épisode 6",
                userNotes = listOf("le héros hésite"),
            ),
            nowMs = now,
        )
        assertThat(recap.longBreak).isTrue()
        assertThat(recap.linesFr.joinToString()).contains("le héros hésite")
        assertThat(recap.linesFr.joinToString()).contains("S2 · Épisode 6")
    }

    // ---- Budget téléchargements ----

    @Test
    fun `download budget respects storage reserve and network`() {
        val gb = 1_000_000_000L
        val plan = DownloadBudgetPlanner.plan(
            listOf(
                BudgetDownloadCandidate("a", "A", 800_000_000L, priority = 2),
                BudgetDownloadCandidate("b", "B", 800_000_000L, priority = 1),
                BudgetDownloadCandidate("u", "Inconnu", 0L),
            ),
            freeBytes = 3 * gb,
            reserveBytes = gb / 2,
            networkBudgetBytes = gb,
        )
        assertThat(plan.selected.map { it.id }).containsExactly("a")
        assertThat(plan.deferred["b"]).isEqualTo(BudgetDeferReason.NETWORK_BUDGET)
        assertThat(plan.deferred["u"]).isEqualTo(BudgetDeferReason.UNKNOWN_SIZE)
        assertThat(plan.plannedBytes).isAtMost(plan.storageBudgetBytes)
    }

    @Test
    fun `download budget estimates only when allowed and marked`() {
        val candidate = BudgetDownloadCandidate("a", "A", 0L, estimatedBytes = 100L)
        val refused = DownloadBudgetPlanner.plan(listOf(candidate), freeBytes = 1_000L)
        assertThat(refused.selected).isEmpty()
        val allowed = DownloadBudgetPlanner.plan(
            listOf(candidate), freeBytes = 1_000L, allowEstimates = true,
        )
        assertThat(allowed.selected).hasSize(1)
        assertThat(allowed.estimatedBytes).isEqualTo(100L)
    }

    // ---- Mode focus séance ----

    @Test
    fun `focus session breaks completion single extension and free exit`() {
        var state = FocusSession.start(FocusSessionPlan(targetItems = 3, breakEveryItems = 2))
        var decision: FocusDecision = FocusDecision.CONTINUE
        state = FocusSession.onItemCompleted(state).also { decision = it.second }.first
        assertThat(decision).isEqualTo(FocusDecision.CONTINUE)
        state = FocusSession.onItemCompleted(state).also { decision = it.second }.first
        assertThat(decision).isEqualTo(FocusDecision.SUGGEST_BREAK)
        state = FocusSession.acceptBreak(state)
        assertThat(state.breaksTaken).isEqualTo(1)
        state = FocusSession.onItemCompleted(state).also { decision = it.second }.first
        assertThat(decision).isEqualTo(FocusDecision.SESSION_COMPLETE)
        assertThat(state.phase).isEqualTo(FocusPhase.DONE)
        state = FocusSession.extendOnce(state)
        assertThat(state.phase).isEqualTo(FocusPhase.WATCHING)
        state = FocusSession.onItemCompleted(state).first
        val again = FocusSession.extendOnce(state)
        assertThat(again.phase).isEqualTo(FocusPhase.DONE) // une seule prolongation
        val left = FocusSession.leave(FocusSession.start(FocusSessionPlan(targetItems = 5)))
        assertThat(left.phase).isEqualTo(FocusPhase.LEFT_EARLY)
    }
}
