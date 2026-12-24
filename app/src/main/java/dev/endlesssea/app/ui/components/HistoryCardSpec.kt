package dev.endlesssea.app.ui.components

/**
 * §chantier H — variantes **déclarées** des cartes historique /
 * « continuer à regarder ».
 *
 * Avant : trois identifiants (`regular`/`frosted`/`bootiful`) interprétés
 * par des branches éparses dans l'accueil et l'écran historique, sans
 * aperçu dédié (l'atelier montrait une carte média générique). Ici chaque
 * variante du registre `history` est une **déclaration**: disposition,
 * forme de la progression, informations montrées (épisode/saison, temps
 * restant, pourcentage, date) et forme des actions reprendre/retirer.
 * La carte partagée (`HistoryResumeCard`) rend la déclaration telle
 * quelle sur l'accueil, l'écran historique et les aperçus — un seul
 * rendu, donc un aperçu qui ne ment pas.
 *
 * Défaut `bootiful` = rendu actuel (héros affiche, badge %, filet de
 * progression, actions texte) : aucun réglage existant ne change de
 * rendu. Identifiant inconnu (version future, réglage corrompu) =
 * spécification du défaut, jamais une carte vide.
 *
 * Logique pure, aucun import Android/Compose : testable en JVM simple.
 */
enum class HistoryCardLayout {
    /** Héros affiche pleine largeur au-dessus du texte (défaut actuel). */
    HERO,

    /** Vignette paysage 16:9 au-dessus du texte, bouton Reprendre. */
    LANDSCAPE,

    /** Affiche verticale à gauche, texte et progression à droite. */
    POSTER,

    /** Rangée : vignette paysage miniature à gauche, texte à droite. */
    LINE,

    /** Aucune image : texte seul. */
    TEXT,
}

enum class HistoryProgressStyle {
    /** Filet fin collé au bas de l'image. */
    OVERLAY_FILET,

    /** Barre épaisse arrondie sous le texte / l'image. */
    THICK_BAR,

    /** Barre fine sous le texte. */
    THIN_BAR,
}

enum class HistoryActionStyle {
    /** Boutons texte (« Ouvrir », « Supprimer ») — rendu historique actuel. */
    TEXT_BUTTONS,

    /** Bouton plein « Reprendre » + retirer en icône. */
    RESUME_BUTTON,

    /** Icônes seules (lecture / retirer), cibles 48 dp. */
    ICONS,
}

data class HistoryCardSpec(
    val variantId: String,
    val layout: HistoryCardLayout,
    /** Conteneur verre commun (sinon surface pleine sobre). */
    val glass: Boolean,
    val progressStyle: HistoryProgressStyle,
    /** Pastille « S2 E5 » sur l'image quand l'épisode est identifiable. */
    val showEpisodePill: Boolean,
    /** Ligne épisode/saison sous le titre. */
    val showEpisodeLine: Boolean,
    /** Temps restant (« 23 min restantes ») quand il est connu. */
    val showRemaining: Boolean,
    /** Pourcentage d'avancement en badge / ligne méta. */
    val showPercent: Boolean,
    /** Date / ancienneté quand l'appelant la fournit. */
    val showTimeLabel: Boolean,
    val actionStyle: HistoryActionStyle,
    /** Densité resserrée (marges et vignette réduites). */
    val dense: Boolean = false,
    /**
     * Disposition sur l'accueil quand elle diffère de l'écran historique.
     * Les trois variantes historiques avaient déjà deux rendus (héros
     * pleine largeur dans l'historique, carte paysage 185 dp sur
     * l'accueil pour `bootiful`; affiche miniature / ligne 16:9 pour
     * `regular`/`frosted`) : la déclaration les nomme au lieu de les
     * changer en silence. Les variantes nouvelles sont identiques des
     * deux côtés.
     */
    val homeLayout: HistoryCardLayout = layout,
    val homeGlass: Boolean = glass,
    val homeActionStyle: HistoryActionStyle = actionStyle,
    /** Temps restant sur l'accueil (les variantes historiques l'y montrent déjà). */
    val homeShowRemaining: Boolean = showRemaining,
) {
    fun layoutFor(home: Boolean): HistoryCardLayout = if (home) homeLayout else layout
    fun glassFor(home: Boolean): Boolean = if (home) homeGlass else glass
    fun actionStyleFor(home: Boolean): HistoryActionStyle =
        if (home) homeActionStyle else actionStyle

    /** Vrai si la carte se présente en rangée pleine largeur (pas en carte de rangée horizontale). */
    fun isRowLayout(home: Boolean): Boolean =
        layoutFor(home) == HistoryCardLayout.LINE ||
            layoutFor(home) == HistoryCardLayout.TEXT

    companion object {
        /** Variante par défaut du registre = rendu actuel, migration sans effet. */
        const val DEFAULT_VARIANT = "bootiful"

        private val SPECS: Map<String, HistoryCardSpec> = listOf(
            // Défaut actuel, écran historique : héros 148 dp, badge %,
            // filet bas d'image, position/durée, actions texte.
            HistoryCardSpec(
                variantId = "bootiful",
                layout = HistoryCardLayout.HERO,
                glass = true,
                progressStyle = HistoryProgressStyle.OVERLAY_FILET,
                showEpisodePill = false,
                showEpisodeLine = true,
                showRemaining = false,
                showPercent = true,
                showTimeLabel = true,
                actionStyle = HistoryActionStyle.TEXT_BUTTONS,
                homeLayout = HistoryCardLayout.LANDSCAPE,
                homeActionStyle = HistoryActionStyle.ICONS,
                homeShowRemaining = true,
            ),
            // Classique actuel : surface pleine, affiche miniature,
            // barre fine sous la méta, actions texte.
            HistoryCardSpec(
                variantId = "regular",
                layout = HistoryCardLayout.POSTER,
                glass = false,
                progressStyle = HistoryProgressStyle.THIN_BAR,
                showEpisodePill = false,
                showEpisodeLine = true,
                showRemaining = false,
                showPercent = true,
                showTimeLabel = true,
                actionStyle = HistoryActionStyle.TEXT_BUTTONS,
                homeLayout = HistoryCardLayout.LINE,
                homeActionStyle = HistoryActionStyle.ICONS,
                homeShowRemaining = true,
            ),
            // Verre dépoli actuel : même disposition que Classique,
            // conteneur verre.
            HistoryCardSpec(
                variantId = "frosted",
                layout = HistoryCardLayout.POSTER,
                glass = true,
                progressStyle = HistoryProgressStyle.THIN_BAR,
                showEpisodePill = false,
                showEpisodeLine = true,
                showRemaining = false,
                showPercent = true,
                showTimeLabel = true,
                actionStyle = HistoryActionStyle.TEXT_BUTTONS,
                homeLayout = HistoryCardLayout.LINE,
                homeActionStyle = HistoryActionStyle.ICONS,
                homeShowRemaining = true,
            ),
            // Reprise riche : le « continuer » des références vérifiées
            // (vignette paysage, pastille S/E, restant, reprise directe).
            HistoryCardSpec(
                variantId = "resume_rich",
                layout = HistoryCardLayout.LANDSCAPE,
                glass = true,
                progressStyle = HistoryProgressStyle.THICK_BAR,
                showEpisodePill = true,
                showEpisodeLine = true,
                showRemaining = true,
                showPercent = true,
                showTimeLabel = false,
                actionStyle = HistoryActionStyle.RESUME_BUTTON,
            ),
            HistoryCardSpec(
                variantId = "compact_line",
                layout = HistoryCardLayout.LINE,
                glass = false,
                progressStyle = HistoryProgressStyle.THIN_BAR,
                showEpisodePill = false,
                showEpisodeLine = true,
                showRemaining = true,
                showPercent = false,
                showTimeLabel = false,
                actionStyle = HistoryActionStyle.ICONS,
                dense = true,
            ),
            HistoryCardSpec(
                variantId = "poster_progress",
                layout = HistoryCardLayout.POSTER,
                glass = true,
                progressStyle = HistoryProgressStyle.THICK_BAR,
                showEpisodePill = true,
                showEpisodeLine = true,
                showRemaining = true,
                showPercent = true,
                showTimeLabel = false,
                actionStyle = HistoryActionStyle.RESUME_BUTTON,
            ),
            HistoryCardSpec(
                variantId = "minimal_text",
                layout = HistoryCardLayout.TEXT,
                glass = false,
                progressStyle = HistoryProgressStyle.THIN_BAR,
                showEpisodePill = false,
                showEpisodeLine = true,
                showRemaining = true,
                showPercent = true,
                showTimeLabel = true,
                actionStyle = HistoryActionStyle.TEXT_BUTTONS,
                dense = true,
            ),
        ).associateBy { it.variantId }

        /** Toutes les variantes déclarées, dans l'ordre du registre. */
        val declaredVariantIds: List<String> get() = SPECS.keys.toList()

        /** Spécification d'une variante ; inconnu/null = défaut (rendu actuel). */
        fun forVariant(variantId: String?): HistoryCardSpec =
            SPECS[variantId?.trim()?.lowercase()] ?: SPECS.getValue(DEFAULT_VARIANT)
    }
}

/** Pourcentage d'avancement borné 0..100, 0 si la durée est inconnue. */
internal fun historyProgressPercent(positionMs: Long, durationMs: Long): Int =
    if (durationMs <= 0L) {
        0
    } else {
        ((positionMs.coerceAtLeast(0L) * 100L) / durationMs).toInt().coerceIn(0, 100)
    }

/** Minutes restantes entières, `null` si durée inconnue ou déjà terminé. */
internal fun historyRemainingMinutes(positionMs: Long, durationMs: Long): Long? {
    if (durationMs <= 0L) return null
    val remainingMs = durationMs - positionMs.coerceAtLeast(0L)
    if (remainingMs <= 0L) return null
    // Arrondi supérieur : « 1 min restante » plutôt que « 0 » à 40 s de la fin.
    return (remainingMs + 59_999L) / 60_000L
}

private val SEASON_REGEX = Regex("""(?i)\bS(\d{1,3})\b""")
private val EPISODE_REGEX = Regex("""(?i)(?:épisode|episode|\bE)\s*(\d{1,4})\b""")

/**
 * Pastille « S2 E5 » extraite d'un libellé d'épisode libre (« Saison 2 ·
 * Épisode 5 », « S02E05 », identifiant technique…). Vide si rien n'est
 * identifiable : on n'invente ni saison ni épisode.
 */
internal fun historyEpisodePill(label: String): String {
    val normalized = label.lowercase()
    val compact = Regex("""\bs(\d{1,3})\s*e(\d{1,4})\b""").find(normalized)
    if (compact != null) {
        return "S${compact.groupValues[1].toInt()} E${compact.groupValues[2].toInt()}"
    }
    val season = Regex("""\bs(\d{1,3})\b""").find(normalized)
        ?.groupValues?.get(1)?.toIntOrNull()
        ?: Regex("""saison\s*(\d{1,3})""").find(normalized)
            ?.groupValues?.get(1)?.toIntOrNull()
    val episode = Regex("""(?:épisode|episode|\be)\s*(\d{1,4})\b""")
        .find(normalized)?.groupValues?.get(1)?.toIntOrNull()
    return when {
        season != null && episode != null -> "S$season E$episode"
        episode != null -> "E$episode"
        else -> ""
    }
}
