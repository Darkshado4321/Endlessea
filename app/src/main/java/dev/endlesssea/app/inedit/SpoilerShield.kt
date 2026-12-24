package dev.endlesssea.app.inedit

/**
 * §chantier J (inédit EndlessSea) — Bouclier anti-spoiler **gradué**.
 *
 * L'existant est un booléen de carte (`ui/components/EsCardParams.kt`
 * `anti_spoiler` + `esSpoilerActive`) : voile tout ou rien, seulement pour
 * les items marqués spoiler par leur source. Le bouclier gradué décide
 * **champ par champ** (titre, affiche, synopsis, titre d'épisode, note,
 * personnages) selon le niveau choisi et l'avancement réel de
 * l'utilisateur : ce qui est déjà vu n'a pas à être masqué, ce qui est loin
 * devant peut l'être sans cacher toute la fiche. Local, opt-in, et la
 * révélation reste toujours un geste explicite de l'utilisateur.
 */
enum class SpoilerLevel(val labelFr: String) {
    OFF("Désactivé"),
    SOFT("Doux — voile les synopsis des épisodes non vus"),
    STRICT("Strict — voile aussi titres d'épisodes et affiches marquées"),
    FORTRESS("Forteresse — ne montre que ce que vous avez déjà vu"),
}

enum class SpoilerField { TITLE, POSTER, SYNOPSIS, EPISODE_TITLE, RATING, CHARACTERS }

enum class SpoilerDecision {
    /** Afficher normalement. */
    SHOW,
    /** Afficher voilé, révélation au toucher (geste explicite). */
    VEIL,
    /** Remplacer par un libellé neutre (« Épisode 7 »), sans révélation inline. */
    REPLACE_NEUTRAL,
}

data class SpoilerContext(
    /** L'item est-il marqué spoiler par sa source (champ existant) ? */
    val markedSpoiler: Boolean = false,
    /** Numéro de l'épisode concerné, null pour un film/une fiche série. */
    val episodeNumber: Int? = null,
    /** Dernier épisode vu par l'utilisateur, null si aucun/inconnu. */
    val lastWatchedEpisode: Int? = null,
    /** L'utilisateur a déjà révélé cet item dans cette session. */
    val revealedByUser: Boolean = false,
)

object SpoilerShield {

    fun decide(level: SpoilerLevel, field: SpoilerField, ctx: SpoilerContext): SpoilerDecision {
        if (level == SpoilerLevel.OFF || ctx.revealedByUser) return SpoilerDecision.SHOW
        val ep = ctx.episodeNumber
        val watched = ctx.lastWatchedEpisode
        val alreadySeen = ep != null && watched != null && ep <= watched
        if (alreadySeen) return SpoilerDecision.SHOW
        val ahead = ep != null && watched != null && ep > watched
        // Sans avancement connu, on ne devine pas : seuls les items marqués
        // par la source sont voilés (comportement actuel, en plus doux).
        return when (level) {
            SpoilerLevel.OFF -> SpoilerDecision.SHOW
            SpoilerLevel.SOFT -> when {
                field == SpoilerField.SYNOPSIS && (ahead || ctx.markedSpoiler) -> SpoilerDecision.VEIL
                else -> SpoilerDecision.SHOW
            }
            SpoilerLevel.STRICT -> when {
                field == SpoilerField.SYNOPSIS && (ahead || ctx.markedSpoiler) -> SpoilerDecision.VEIL
                field == SpoilerField.EPISODE_TITLE && ahead -> SpoilerDecision.REPLACE_NEUTRAL
                (field == SpoilerField.POSTER || field == SpoilerField.TITLE) && ctx.markedSpoiler ->
                    SpoilerDecision.VEIL
                else -> SpoilerDecision.SHOW
            }
            SpoilerLevel.FORTRESS -> when {
                // Le titre de la série elle-même reste visible : sinon la
                // bibliothèque devient inutilisable. Tout le reste d'un
                // épisode non vu est neutralisé.
                field == SpoilerField.TITLE && !ctx.markedSpoiler -> SpoilerDecision.SHOW
                field == SpoilerField.EPISODE_TITLE && (ahead || ep != null) ->
                    SpoilerDecision.REPLACE_NEUTRAL
                ahead || ctx.markedSpoiler || ep != null -> SpoilerDecision.VEIL
                else -> SpoilerDecision.SHOW
            }
        }
    }

    /** Libellé neutre de remplacement, sans aucune information d'intrigue. */
    fun neutralLabel(ctx: SpoilerContext): String =
        ctx.episodeNumber?.let { "Épisode $it" } ?: "Spoiler"
}
