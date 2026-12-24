package dev.endlesssea.app.inedit

/**
 * §chantier J (inédit EndlessSea) — Mode focus séance.
 *
 * Distinct de la minuterie de veille existante (arrêt après N minutes ou en
 * fin d'épisode, `ui/player/PlayerViewModel.scheduleSleep`) : ici
 * l'utilisateur **pré-engage** une séance (« 3 épisodes, pause après 2 »)
 * et l'app tient ce cadre en douceur — point d'arrêt toujours en fin
 * d'épisode, jamais au milieu d'une scène ; prolongation unique et
 * explicite ; bilan factuel à la fin. Machine à états pure : l'appelant
 * branche notifications/lecture, ce code ne fait que décider. Opt-in,
 * local, aucun blocage dur : sortir reste toujours possible.
 */
data class FocusSessionPlan(
    /** Nombre d'épisodes/films visés (≥ 1). */
    val targetItems: Int,
    /** Pause proposée après N éléments, 0 = pas de pause programmée. */
    val breakEveryItems: Int = 0,
    /** Durée de pause proposée (minutes). */
    val breakMinutes: Int = 5,
    /** Masquer les bandeaux non essentiels pendant la séance (décision UI). */
    val quietUi: Boolean = true,
)

enum class FocusPhase { IDLE, WATCHING, BREAK_SUGGESTED, CHECK_IN, DONE, LEFT_EARLY }

data class FocusSessionState(
    val plan: FocusSessionPlan? = null,
    val phase: FocusPhase = FocusPhase.IDLE,
    val completedItems: Int = 0,
    val extensionsUsed: Int = 0,
    val breaksTaken: Int = 0,
)

enum class FocusDecision {
    /** Continuer normalement (enchaîner si l'utilisateur l'a réglé ainsi). */
    CONTINUE,
    /** Proposer la pause prévue, sans l'imposer. */
    SUGGEST_BREAK,
    /** Séance accomplie : proposer d'arrêter là, en fin d'élément. */
    SESSION_COMPLETE,
    /** Point d'étape doux : « encore un, ou on s'arrête là ? » */
    CHECK_IN,
}

object FocusSession {

    fun start(plan: FocusSessionPlan): FocusSessionState = FocusSessionState(
        plan = plan.copy(
            targetItems = plan.targetItems.coerceAtLeast(1),
            breakEveryItems = plan.breakEveryItems.coerceAtLeast(0),
            breakMinutes = plan.breakMinutes.coerceIn(1, 60),
        ),
        phase = FocusPhase.WATCHING,
    )

    /** À appeler **en fin d'élément** uniquement : jamais d'arrêt au milieu. */
    fun onItemCompleted(state: FocusSessionState): Pair<FocusSessionState, FocusDecision> {
        val plan = state.plan ?: return state to FocusDecision.CONTINUE
        if (state.phase != FocusPhase.WATCHING) return state to FocusDecision.CONTINUE
        val done = state.completedItems + 1
        val next = state.copy(completedItems = done)
        return when {
            done >= plan.targetItems ->
                next.copy(phase = FocusPhase.DONE) to FocusDecision.SESSION_COMPLETE
            plan.breakEveryItems > 0 && done % plan.breakEveryItems == 0 ->
                next.copy(phase = FocusPhase.BREAK_SUGGESTED) to FocusDecision.SUGGEST_BREAK
            else -> next to FocusDecision.CONTINUE
        }
    }

    /** L'utilisateur accepte la pause proposée, puis reprend. */
    fun acceptBreak(state: FocusSessionState): FocusSessionState =
        if (state.phase == FocusPhase.BREAK_SUGGESTED) {
            state.copy(phase = FocusPhase.WATCHING, breaksTaken = state.breaksTaken + 1)
        } else {
            state
        }

    /** L'utilisateur décline la pause : on continue, sans insister. */
    fun declineBreak(state: FocusSessionState): FocusSessionState =
        if (state.phase == FocusPhase.BREAK_SUGGESTED) state.copy(phase = FocusPhase.WATCHING) else state

    /**
     * Prolongation **unique** d'un élément après l'accomplissement :
     * au-delà, il faut relancer une séance — c'est le cadre choisi.
     */
    fun extendOnce(state: FocusSessionState): FocusSessionState {
        val plan = state.plan ?: return state
        if (state.phase != FocusPhase.DONE || state.extensionsUsed >= 1) return state
        return state.copy(
            plan = plan.copy(targetItems = plan.targetItems + 1),
            phase = FocusPhase.WATCHING,
            extensionsUsed = state.extensionsUsed + 1,
        )
    }

    /** Sortie libre à tout moment, sans pénalité ni message culpabilisant. */
    fun leave(state: FocusSessionState): FocusSessionState =
        if (state.phase == FocusPhase.WATCHING || state.phase == FocusPhase.BREAK_SUGGESTED) {
            state.copy(phase = FocusPhase.LEFT_EARLY)
        } else {
            state
        }

    /** Bilan factuel de fin de séance (aucun jugement, aucun score). */
    fun summaryFr(state: FocusSessionState): String {
        val plan = state.plan ?: return "Aucune séance en cours."
        val items = "${state.completedItems} élément(s) sur ${plan.targetItems} prévu(s)"
        val breaks = if (state.breaksTaken > 0) ", ${state.breaksTaken} pause(s) prise(s)" else ""
        return when (state.phase) {
            FocusPhase.DONE -> "Séance terminée : $items$breaks."
            FocusPhase.LEFT_EARLY -> "Séance interrompue librement : $items$breaks."
            else -> "Séance en cours : $items$breaks."
        }
    }
}
