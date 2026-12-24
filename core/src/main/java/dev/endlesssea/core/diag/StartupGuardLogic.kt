package dev.endlesssea.core.diag

/**
 * Mode sans échec après plantages répétés (ES-169).
 *
 * Logique pure (aucune dépendance Android) : la persistance vit côté
 * application (`StartupGuard`), les décisions vivent ici et sont testées.
 *
 * Règle : [CRASH_THRESHOLD] plantages dans une fenêtre glissante de
 * [WINDOW_MS] ⇒ le lancement suivant est « dégradé » (initialisations de
 * fond non essentielles sautées : synchronisation des dépôts d'extensions,
 * santé des sources, alertes, sauvegarde périodique, reprise des
 * téléchargements…). L'interface, elle, démarre normalement pour laisser
 * l'utilisateur consulter les diagnostics et sortir du mode.
 *
 * Guérison automatique : une session qui reste en vie [STABLE_AFTER_MS]
 * efface l'historique — un plantage isolé après des heures d'usage ne
 * déclenche donc jamais le mode sans échec, et une session dégradée stable
 * rend le lancement suivant normal.
 */
object StartupGuardLogic {

    /** Nombre de plantages rapprochés déclenchant le démarrage dégradé. */
    const val CRASH_THRESHOLD = 2

    /** Fenêtre glissante d'observation des plantages (30 minutes). */
    const val WINDOW_MS = 30L * 60L * 1000L

    /** Durée de vie sans plantage au bout de laquelle la session est « stable ». */
    const val STABLE_AFTER_MS = 60L * 1000L

    /** Plafond d'historique conservé (borne le stockage, rien de plus). */
    const val MAX_HISTORY = 10

    data class State(
        val crashTimestamps: List<Long> = emptyList(),
    )

    data class LaunchDecision(
        /** Vrai si ce lancement doit sauter les initialisations non essentielles. */
        val safeMode: Boolean,
        /** Plantages récents ayant motivé la décision (diagnostic). */
        val recentCrashes: Int,
        /** État élagué à persister. */
        val state: State,
    )

    /** Décision au lancement : élagage de la fenêtre puis seuil. */
    fun onLaunch(state: State, nowMs: Long): LaunchDecision {
        val pruned = prune(state.crashTimestamps, nowMs)
        return LaunchDecision(
            safeMode = pruned.size >= CRASH_THRESHOLD,
            recentCrashes = pruned.size,
            state = State(pruned),
        )
    }

    /** Enregistre un plantage (appelé depuis le gestionnaire de crash, avant la mort du processus). */
    fun onCrash(state: State, nowMs: Long): State =
        State((prune(state.crashTimestamps, nowMs) + nowMs).takeLast(MAX_HISTORY))

    /** Session stable atteinte : l'historique ne doit plus peser sur les lancements suivants. */
    fun onStable(): State = State()

    /** Sortie manuelle du mode sans échec (diagnostics). */
    fun onManualClear(): State = State()

    private fun prune(timestamps: List<Long>, nowMs: Long): List<Long> =
        timestamps.filter { ts ->
            // Horloge reculée/avancée : un horodatage futur lointain est
            // suspect, on l'ignore plutôt que de bloquer en mode dégradé.
            ts in (nowMs - WINDOW_MS)..(nowMs + WINDOW_MS)
        }.sorted().takeLast(MAX_HISTORY)
}
