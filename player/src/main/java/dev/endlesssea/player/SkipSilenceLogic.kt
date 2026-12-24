package dev.endlesssea.player

/**
 * Tranche 14-N — passer les silences, en opt-in et en honnête.
 *
 * Le raccourcissement réel est fait par le processeur de silence de
 * Media3 (`ExoPlayer.setSkipSilenceEnabled`) : son seuil interne n'est
 * pas réglable depuis l'API publique, donc aucun curseur de seuil en dB
 * n'est exposé ici — ce serait un réglage fantôme. Ce qui est réglable
 * et agit vraiment : quand armer le processeur.
 *
 *  - [SkipSilenceMode.OFF] : jamais (défaut) ;
 *  - [SkipSilenceMode.ALWAYS] : armé pendant toute la lecture ;
 *  - [SkipSilenceMode.CUE_GAPS] : armé seulement pendant les longs
 *    trous entre répliques de la piste de sous-titres active, désarmé
 *    dès qu'une réplique approche (délai de garde), et jamais sur une
 *    piste malentendante si l'option d'ignorance est active (les
 *    descriptions sonores y sont du contenu, pas du silence).
 */
enum class SkipSilenceMode(val id: String, val label: String) {
    OFF("off", "Désactivé"),
    CUE_GAPS("cue_gaps", "Trous entre répliques"),
    ALWAYS("always", "Toujours");

    companion object {
        fun of(id: String?): SkipSilenceMode =
            entries.firstOrNull { it.id == id } ?: OFF
    }
}

data class SkipSilenceConfig(
    val mode: SkipSilenceMode = SkipSilenceMode.OFF,
    /** Trou minimal entre répliques pour armer (mode trous). */
    val minGapMs: Long = 2_500L,
    /** Garde avant la prochaine réplique : désarmer ce délai avant. */
    val guardBeforeCueMs: Long = 600L,
    /** Ne jamais armer sur une piste malentendante (SDH). */
    val ignoreHearingImpaired: Boolean = true,
) {
    val sanitized: SkipSilenceConfig
        get() = copy(
            minGapMs = minGapMs.coerceIn(800L, 30_000L),
            guardBeforeCueMs = guardBeforeCueMs.coerceIn(0L, 5_000L),
        )

    val enabled: Boolean get() = mode != SkipSilenceMode.OFF
}

/** Une réplique bornée, forme pure pour la décision. */
data class CueWindow(val startMs: Long, val endMs: Long)

/**
 * Décision pure d'armement à une position donnée.
 *
 * [cues] = répliques de la piste active (peut être vide : en mode trous,
 * sans répliques connues on n'arme pas — on ne devine pas les silences
 * d'une piste embarquée non lue). [hearingImpairedTrack] dit si la piste
 * active est malentendante.
 */
fun skipSilenceArmed(
    config: SkipSilenceConfig,
    positionMs: Long,
    cues: List<CueWindow>,
    hearingImpairedTrack: Boolean,
    isPlaying: Boolean,
): Boolean {
    val cfg = config.sanitized
    if (!cfg.enabled || !isPlaying) return false
    if (cfg.ignoreHearingImpaired && hearingImpairedTrack) return false
    return when (cfg.mode) {
        SkipSilenceMode.OFF -> false
        SkipSilenceMode.ALWAYS -> true
        SkipSilenceMode.CUE_GAPS -> {
            if (cues.isEmpty()) return false
            val sorted = cues.filter { it.endMs >= it.startMs }.sortedBy { it.startMs }
            // Dans une réplique : jamais armé.
            if (sorted.any { positionMs in it.startMs..it.endMs }) return false
            val prevEnd = sorted.lastOrNull { it.endMs < positionMs }?.endMs
            val nextStart = sorted.firstOrNull { it.startMs > positionMs }?.startMs
            when {
                // Avant la première réplique : trou d'ouverture.
                prevEnd == null && nextStart != null ->
                    nextStart - positionMs >= cfg.minGapMs &&
                        nextStart - positionMs > cfg.guardBeforeCueMs
                // Après la dernière : générique, on peut armer.
                prevEnd != null && nextStart == null ->
                    positionMs - prevEnd >= cfg.minGapMs
                prevEnd != null && nextStart != null -> {
                    val gap = nextStart - prevEnd
                    gap >= cfg.minGapMs &&
                        positionMs - prevEnd >= cfg.minGapMs / 2 &&
                        nextStart - positionMs > cfg.guardBeforeCueMs
                }
                else -> false
            }
        }
    }
}

/** Explication affichée dans les réglages : ce qui agit, ce qui est fixe. */
fun skipSilenceExplanation(config: SkipSilenceConfig): String =
    when (config.mode) {
        SkipSilenceMode.OFF ->
            "Désactivé. Aucun silence n'est raccourci."
        SkipSilenceMode.ALWAYS ->
            "Le processeur de silence de Media3 raccourcit les blancs " +
                "pendant toute la lecture. Son seuil interne est fixe " +
                "(non réglable dans Media3) ; la musique très douce peut " +
                "être touchée."
        SkipSilenceMode.CUE_GAPS ->
            "Armé seulement pendant les trous d'au moins " +
                "${config.sanitized.minGapMs / 1000} s entre répliques de " +
                "la piste active, désarmé avant la réplique suivante. " +
                "Sans piste externe lisible, rien n'est armé."
    }

/** Piste malentendante d'après son libellé/langue, heuristique prudente. */
fun looksHearingImpaired(label: String?, language: String?): Boolean {
    val text = ((label ?: "") + " " + (language ?: "")).lowercase()
    return listOf(
        "sdh", "malentendant", "hearing impaired", "hearing-impaired",
        "forced narrative", "[cc]", "(cc)", "closed caption",
    ).any { text.contains(it) }
}
