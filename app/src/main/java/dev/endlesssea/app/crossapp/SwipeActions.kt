package dev.endlesssea.app.crossapp

/**
 * §chantier K — actions de balayage configurables par écran.
 * Vérifié dans la référence (`ui/swipeactions/`: une action par direction
 * et par liste, préférence par tag d'écran, actions file/favori/
 * téléchargement/suppression…) et la référence
 * (`SwipeActionPreference.kt`: gauche/droite réglables, défaut
 * « basculer lu ») et la référence (`SwipeAsRead`: seulement depuis le bord,
 * toujours, jamais).
 *
 * Transposé : historique, bibliothèque, nouveautés, téléchargements,
 * file d'attente. Chaque action destructive est annulable (voir
 * [UndoJournal]) ; aucune action par défaut ne supprime.
 * Logique pure, non branchée.
 */

enum class SwipeActionKind(val labelFr: String, val destructive: Boolean = false) {
    NONE("Aucune"),
    TOGGLE_WATCHED("Marquer vu / non vu"),
    TOGGLE_FAVORITE("Favori"),
    ADD_TO_QUEUE("Ajouter à la file"),
    PLAY_NEXT("Lire ensuite"),
    DOWNLOAD("Télécharger"),
    REMOVE_FROM_LIST("Retirer de la liste", destructive = true),
    DELETE_DOWNLOAD("Supprimer le téléchargement", destructive = true),
    SNOOZE("Reporter"),
    ARCHIVE("Archiver", destructive = true),
    SHARE("Partager"),
}

/** Surfaces où un balayage a du sens dans EndlessSea. */
enum class SwipeSurface(val labelFr: String) {
    HISTORY("Historique"),
    LIBRARY("Bibliothèque"),
    INBOX("Nouveautés"),
    DOWNLOADS("Téléchargements"),
    QUEUE("File d'attente"),
    SEARCH_RESULTS("Résultats de recherche"),
}

/** Quand le geste se déclenche (idée de référence `SwipeAsRead`). */
enum class SwipeTrigger { FROM_EDGE_ONLY, ANYWHERE, NEVER }

data class SwipeConfig(
    val surface: SwipeSurface,
    val startToEnd: SwipeActionKind,
    val endToStart: SwipeActionKind,
    val trigger: SwipeTrigger = SwipeTrigger.ANYWHERE,
    /** Fraction de largeur à franchir pour valider (0.2..0.8). */
    val thresholdFraction: Float = 0.35f,
) {
    init {
        require(thresholdFraction in 0.15f..0.85f)
    }

    companion object {
        /** Défauts prudents : rien de destructif sans choix explicite. */
        fun defaults(surface: SwipeSurface): SwipeConfig = when (surface) {
            SwipeSurface.HISTORY -> SwipeConfig(
                surface, SwipeActionKind.TOGGLE_WATCHED, SwipeActionKind.PLAY_NEXT,
            )
            SwipeSurface.LIBRARY -> SwipeConfig(
                surface, SwipeActionKind.PLAY_NEXT, SwipeActionKind.TOGGLE_FAVORITE,
            )
            SwipeSurface.INBOX -> SwipeConfig(
                surface, SwipeActionKind.TOGGLE_WATCHED, SwipeActionKind.SNOOZE,
            )
            SwipeSurface.DOWNLOADS -> SwipeConfig(
                surface, SwipeActionKind.ADD_TO_QUEUE, SwipeActionKind.NONE,
            )
            SwipeSurface.QUEUE -> SwipeConfig(
                surface, SwipeActionKind.NONE, SwipeActionKind.REMOVE_FROM_LIST,
            )
            SwipeSurface.SEARCH_RESULTS -> SwipeConfig(
                surface, SwipeActionKind.ADD_TO_QUEUE, SwipeActionKind.TOGGLE_FAVORITE,
            )
        }
    }
}

/** Résultat de classification d'un geste en cours / terminé. */
sealed interface SwipeOutcome {
    /** Pas encore au seuil : afficher l'icône de l'action visée, en fondu. */
    data class Preview(val action: SwipeActionKind, val progress: Float) : SwipeOutcome
    /** Seuil franchi au relâcher : exécuter (avec undo si destructif). */
    data class Commit(val action: SwipeActionKind) : SwipeOutcome
    data object Cancel : SwipeOutcome
}

object SwipeClassifier {
    /**
     * [dragPx] déplacement horizontal signé, [widthPx] largeur de la ligne,
     * [velocityPxPerSec] vitesse au relâcher, [startedAtEdge] geste parti
     * du bord (pour [SwipeTrigger.FROM_EDGE_ONLY], qui évite les conflits
     * avec la navigation par gestes système).
     * Un flick rapide valide même avant le seuil de distance, comme dans
     * les listes Android ; un geste lent qui revient annule.
     */
    fun classify(
        config: SwipeConfig,
        dragPx: Float,
        widthPx: Float,
        velocityPxPerSec: Float = 0f,
        startedAtEdge: Boolean = false,
        released: Boolean = false,
        isRtl: Boolean = false,
    ): SwipeOutcome {
        if (widthPx <= 0f || config.trigger == SwipeTrigger.NEVER) return SwipeOutcome.Cancel
        if (config.trigger == SwipeTrigger.FROM_EDGE_ONLY && !startedAtEdge) {
            return SwipeOutcome.Cancel
        }
        val fraction = dragPx / widthPx
        val towardEnd = if (isRtl) fraction < 0 else fraction > 0
        val action = if (towardEnd) config.startToEnd else config.endToStart
        if (action == SwipeActionKind.NONE) return SwipeOutcome.Cancel
        val progress = (kotlin.math.abs(fraction) / config.thresholdFraction).coerceIn(0f, 1f)
        if (!released) return SwipeOutcome.Preview(action, progress)
        val flick = kotlin.math.abs(velocityPxPerSec) >= 900f &&
            (velocityPxPerSec > 0) == (dragPx > 0) &&
            kotlin.math.abs(fraction) >= 0.08f
        return if (progress >= 1f || flick) SwipeOutcome.Commit(action) else SwipeOutcome.Cancel
    }

    /** Point de retour haptique : vrai une seule fois au franchissement. */
    fun crossedThreshold(previousProgress: Float, newProgress: Float): Boolean =
        previousProgress < 1f && newProgress >= 1f
}

/** Codec des réglages de balayage (une ligne par surface). */
object SwipeConfigCodec {
    fun encode(configs: Collection<SwipeConfig>): String =
        configs.joinToString("\n") {
            listOf(
                it.surface.name, it.startToEnd.name, it.endToStart.name,
                it.trigger.name, it.thresholdFraction.toString(),
            ).joinToString("|")
        }

    fun decode(text: String): Map<SwipeSurface, SwipeConfig> {
        val out = mutableMapOf<SwipeSurface, SwipeConfig>()
        for (line in text.lines()) {
            val f = line.split('|')
            if (f.size != 5) continue
            val surface = SwipeSurface.entries.firstOrNull { it.name == f[0] } ?: continue
            val start = SwipeActionKind.entries.firstOrNull { it.name == f[1] } ?: continue
            val end = SwipeActionKind.entries.firstOrNull { it.name == f[2] } ?: continue
            val trigger = SwipeTrigger.entries.firstOrNull { it.name == f[3] } ?: SwipeTrigger.ANYWHERE
            val threshold = f[4].toFloatOrNull()?.coerceIn(0.15f, 0.85f) ?: 0.35f
            out[surface] = SwipeConfig(surface, start, end, trigger, threshold)
        }
        return out
    }

    /** Config effective : réglage utilisateur ou défaut prudent. */
    fun effective(
        stored: Map<SwipeSurface, SwipeConfig>,
        surface: SwipeSurface,
    ): SwipeConfig = stored[surface] ?: SwipeConfig.defaults(surface)
}
