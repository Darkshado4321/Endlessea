package dev.endlesssea.app.ui.components

import org.json.JSONObject

/**
 * §personnalisation — description **paramétrique** d'une carte média.
 *
 * Transposition du `CardStyle` de la référence, qui décrit une carte par une
 * quinzaine de champs réglables plutôt que par un nom de style figé.
 *
 * Jusqu'ici, le rendu d'une carte était déterminé par une cascade de `when
 * (style)` dans [MediaCard]: largeur, hauteur d'affiche, hauteur du bandeau,
 * nombre de lignes du titre, arrondi. Chacune de ces valeurs était un nombre
 * en dur, donc non réglable, et ajouter un style demandait de toucher à cinq
 * endroits.
 *
 * Ici, un **préréglage** ([forPreset]) produit les mêmes valeurs qu'avant —
 * c'est une exigence de non-régression, verrouillée par les tests — et
 * l'utilisateur peut ensuite en dévier champ par champ.
 *
 * Toutes les valeurs sont bornées à la lecture : un réglage corrompu, ou
 * recopié d'une version ultérieure, ne peut pas produire une carte de
 * hauteur nulle ou de 4 000 dp.
 */
data class CardStyleSpec(
    /** Préréglage d'origine, conservé pour pouvoir y revenir. */
    val preset: String = "portrait",
    /** Largeur de référence, en dp, à l'échelle 1. */
    val width: Float = 140f,
    /** Hauteur de l'affiche, en dp, à l'échelle 1. */
    val posterHeight: Float = 162f,
    /** Hauteur du bandeau sous l'affiche, en dp. 0 = pas de bandeau. */
    val captionHeight: Float = 64f,
    /** Multiplicateur d'arrondi appliqué aux 18 dp de référence. */
    val roundness: Float = 1f,
    /** Nombre de lignes du titre. */
    val titleLines: Int = 2,
    /** Afficher le sous-titre (année, type). */
    val showSubtitle: Boolean = true,
    /** Afficher la note. */
    val showScore: Boolean = true,
    /** Coin où placer la note. */
    val scoreCorner: Corner = Corner.BOTTOM_END,
    /** Forme de la barre de progression. */
    val progress: Progress = Progress.BAR,
    /** Pastille de nouveauté / épisodes non vus. */
    val showBadge: Boolean = true,
    /** Densité réduite : marges et textes resserrés. */
    val compact: Boolean = false,
) {
    enum class Corner { TOP_START, TOP_END, BOTTOM_START, BOTTOM_END, NONE }

    enum class Progress { NONE, BAR, PILL, OUTSIDE }

    /** Proportion de l'affiche, pratique pour les aperçus. */
    val posterAspect: Float get() = if (posterHeight <= 0f) 1f else width / posterHeight

    /** Hauteur totale de la carte, à l'échelle 1. */
    val totalHeight: Float get() = posterHeight + captionHeight

    /**
     * Ramène chaque champ dans ses bornes. Appelée à la lecture, jamais à
     * l'écriture : une préférence déjà enregistrée hors bornes doit pouvoir
     * être corrigée par une mise à jour.
     */
    fun sanitized(): CardStyleSpec = copy(
        preset = preset.ifBlank { "portrait" },
        width = width.coerceIn(MIN_WIDTH, MAX_WIDTH),
        posterHeight = posterHeight.coerceIn(MIN_POSTER, MAX_POSTER),
        captionHeight = captionHeight.coerceIn(0f, MAX_CAPTION),
        roundness = roundness.coerceIn(0f, 5f),
        titleLines = titleLines.coerceIn(1, 3),
    )

    fun toJson(): String = JSONObject().apply {
        put("preset", preset)
        put("width", width.toDouble())
        put("posterHeight", posterHeight.toDouble())
        put("captionHeight", captionHeight.toDouble())
        put("roundness", roundness.toDouble())
        put("titleLines", titleLines)
        put("showSubtitle", showSubtitle)
        put("showScore", showScore)
        put("scoreCorner", scoreCorner.name)
        put("progress", progress.name)
        put("showBadge", showBadge)
        put("compact", compact)
    }.toString()

    companion object {
        const val MIN_WIDTH = 72f
        const val MAX_WIDTH = 640f
        const val MIN_POSTER = 48f
        const val MAX_POSTER = 520f
        const val MAX_CAPTION = 160f

        /**
         * Valeurs d'origine de chaque style, reprises **telles quelles** de
         * [MediaCard] et de [CardMetrics]. Ce sont elles qui garantissent
         * qu'activer la carte paramétrique ne change rien à l'affichage tant
         * que l'utilisateur n'y touche pas.
         */
        fun forPreset(preset: String): CardStyleSpec = when (preset) {
            "list" -> CardStyleSpec(
                preset = "list",
                width = 560f,
                posterHeight = 120f * 1.5f,
                captionHeight = 0f,
                titleLines = 2,
                progress = Progress.BAR,
            )
            "exotic" -> CardStyleSpec(
                preset = "exotic",
                width = 125f,
                posterHeight = 125f * 1.5f,
                captionHeight = 68f,
                titleLines = 1,
            )
            "minimal_exotic" -> CardStyleSpec(
                preset = "minimal_exotic",
                width = 120f,
                posterHeight = 120f * 1.5f,
                captionHeight = 38f,
                titleLines = 1,
                showSubtitle = false,
            )
            "modern" -> CardStyleSpec(
                preset = "modern",
                width = 120f,
                posterHeight = 120f * 1.5f,
                captionHeight = 0f,
                titleLines = 2,
            )
            "cover" -> CardStyleSpec(
                preset = "cover",
                width = 120f,
                posterHeight = 120f * 1.5f,
                captionHeight = 0f,
                titleLines = 1,
                showSubtitle = false,
                showScore = false,
                scoreCorner = Corner.NONE,
                progress = Progress.NONE,
                showBadge = false,
            )
            else -> CardStyleSpec(
                preset = "portrait",
                width = 140f,
                posterHeight = 162f,
                captionHeight = 64f,
                titleLines = 2,
            )
        }

        /**
         * Lit un réglage enregistré. Les champs absents reprennent ceux du
         * préréglage, et non ceux de la classe : un JSON ne contenant que
         * `{"preset":"cover"}` doit donner la carte « Affiches seules »
         * complète, pas un portrait avec une étiquette.
         */
        fun fromJson(json: String?): CardStyleSpec {
            if (json.isNullOrBlank()) return forPreset("portrait")
            val o = runCatching { JSONObject(json) }.getOrNull() ?: return forPreset("portrait")
            val base = forPreset(o.optString("preset", "portrait"))
            return base.copy(
                width = o.optDouble("width", base.width.toDouble()).toFloat(),
                posterHeight = o.optDouble("posterHeight", base.posterHeight.toDouble()).toFloat(),
                captionHeight = o.optDouble("captionHeight", base.captionHeight.toDouble()).toFloat(),
                roundness = o.optDouble("roundness", base.roundness.toDouble()).toFloat(),
                titleLines = o.optInt("titleLines", base.titleLines),
                showSubtitle = o.optBoolean("showSubtitle", base.showSubtitle),
                showScore = o.optBoolean("showScore", base.showScore),
                scoreCorner = enumOrDefault(o.optString("scoreCorner"), base.scoreCorner),
                progress = enumOrDefault(o.optString("progress"), base.progress),
                showBadge = o.optBoolean("showBadge", base.showBadge),
                compact = o.optBoolean("compact", base.compact),
            ).sanitized()
        }

        private inline fun <reified E : Enum<E>> enumOrDefault(raw: String?, fallback: E): E =
            enumValues<E>().firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: fallback
    }
}
