package dev.endlesssea.app.mediaserver

/**
 * Chantier H — politique pure des segments média (intro, récap, crédits,
 * aperçu, pub…), inspirée des segments média du serveur personnel
 * et des segments communautaires de référence, sans copier leur code et
 * SANS aucun service tiers : les segments viennent des sources déjà
 * présentes (skip existant, serveur personnel de l'utilisateur,
 * chapitres du fichier) — jamais d'un nouvel endpoint imposé.
 *
 * Règles reprises de l'observation de ces apps :
 *  - action configurable par catégorie : rien / proposer / passer ;
 *  - un segment trop court (< 1 s) n'est jamais passé automatiquement ;
 *  - « proposer » seulement si le segment dure au moins 3 s (anti-clignotement) ;
 *  - on ne passe automatiquement que si la lecture traverse le début du
 *    segment, pas si l'utilisateur a cherché (seek) dedans volontairement ;
 *  - option « une seule fois » : un segment déjà passé/proposé ne revient
 *    pas dans la même session (idée AUTOMATIC_ONCE de la référence).
 *
 * Hook : le lecteur appelle [decide] à chaque tick de position (ou sur
 * changement de segment) avec les segments connus ; l'UI affiche le
 * bouton « Passer » pour ASK, ou seek vers [Segment.endMs] pour SKIP.
 * Complète le skip anime existant, ne le remplace pas.
 */
object MediaSegmentPolicy {

    enum class Category { INTRO, RECAP, CREDITS, PREVIEW, COMMERCIAL, OTHER }

    enum class Action { NOTHING, ASK_TO_SKIP, SKIP }

    data class Segment(
        val id: String,
        val category: Category,
        val startMs: Long,
        val endMs: Long,
    ) {
        val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
        fun contains(positionMs: Long): Boolean = positionMs in startMs until endMs
    }

    data class Decision(
        val action: Action,
        val segment: Segment?,
        /** Cible du seek si action == SKIP, sinon null. */
        val seekToMs: Long?,
    )

    /** Normalise un libellé externe (« Opening », « Outro », « sponsor »…). */
    fun categoryOf(raw: String?): Category {
        val s = raw?.trim()?.lowercase().orEmpty()
        return when {
            s in setOf("intro", "opening", "op", "theme") -> Category.INTRO
            s in setOf("recap", "previously") -> Category.RECAP
            s in setOf("credits", "outro", "ending", "ed") -> Category.CREDITS
            s in setOf("preview", "next", "teaser") -> Category.PREVIEW
            s in setOf("commercial", "sponsor", "ad", "ads", "selfpromo", "interaction") ->
                Category.COMMERCIAL
            else -> Category.OTHER
        }
    }

    /** Segments valides, triés, chevauchements fusionnés par catégorie. */
    fun sanitize(segments: List<Segment>, durationMs: Long): List<Segment> {
        val valid = segments
            .filter { it.endMs > it.startMs && it.startMs >= 0L }
            .map { seg ->
                if (durationMs > 0L) seg.copy(endMs = seg.endMs.coerceAtMost(durationMs)) else seg
            }
            .filter { it.endMs > it.startMs }
            .sortedWith(compareBy<Segment>({ it.startMs }, { it.endMs }))
        val merged = mutableListOf<Segment>()
        for (seg in valid) {
            val last = merged.lastOrNull()
            if (last != null && last.category == seg.category && seg.startMs <= last.endMs) {
                merged[merged.lastIndex] = last.copy(endMs = maxOf(last.endMs, seg.endMs))
            } else {
                merged += seg
            }
        }
        return merged
    }

    /**
     * Décision à une position donnée.
     *
     * @param previousPositionMs position au tick précédent ; si elle est
     *   avant le début du segment et la position actuelle dedans, la
     *   lecture a « traversé » le début. Un grand saut (seek) dans le
     *   segment ne déclenche pas de skip automatique.
     * @param alreadyHandledIds segments déjà passés/proposés (mode une fois).
     */
    fun decide(
        positionMs: Long,
        previousPositionMs: Long,
        segments: List<Segment>,
        actionByCategory: Map<Category, Action>,
        alreadyHandledIds: Set<String> = emptySet(),
        onlyOnce: Boolean = true,
    ): Decision {
        val segment = segments.firstOrNull { it.contains(positionMs) }
            ?: return Decision(Action.NOTHING, null, null)
        if (onlyOnce && segment.id in alreadyHandledIds) {
            return Decision(Action.NOTHING, segment, null)
        }
        val wanted = actionByCategory[segment.category] ?: Action.NOTHING
        if (wanted == Action.NOTHING) return Decision(Action.NOTHING, segment, null)
        if (segment.durationMs < 1_000L) return Decision(Action.NOTHING, segment, null)
        val crossedStart = previousPositionMs < segment.startMs &&
            positionMs - previousPositionMs <= 5_000L
        return when (wanted) {
            Action.SKIP ->
                if (crossedStart) Decision(Action.SKIP, segment, segment.endMs)
                else Decision(Action.ASK_TO_SKIP, segment, null)
            Action.ASK_TO_SKIP ->
                if (segment.durationMs >= 3_000L) Decision(Action.ASK_TO_SKIP, segment, null)
                else Decision(Action.NOTHING, segment, null)
            Action.NOTHING -> Decision(Action.NOTHING, segment, null)
        }
    }

    /** Marqueurs de segments pour la barre de progression (fractions 0..1). */
    fun markerFractions(segments: List<Segment>, durationMs: Long): List<Pair<Float, Float>> {
        if (durationMs <= 0L) return emptyList()
        return segments.map { seg ->
            val start = (seg.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val end = (seg.endMs.toFloat() / durationMs.toFloat()).coerceIn(start, 1f)
            start to end
        }
    }
}
