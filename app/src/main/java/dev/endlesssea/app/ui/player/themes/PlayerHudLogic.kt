package dev.endlesssea.app.ui.player.themes

import dev.endlesssea.core.util.Formats

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Chantier H (interface du lecteur) — logique pure du HUD, extraite des
 * composables pour être testable sans Android (`ReliabilityH*Test`).
 *
 * Aucune de ces fonctions ne lit ni n'écrit de préférence : les réglages
 * existants (opacité, épaisseurs, thèmes, boutons masqués) sont honorés,
 * seuls des planchers de lisibilité/accessibilité s'appliquent au rendu.
 */
object PlayerHudMetrics {
    /** Cible tactile minimale (Material / WCAG) pour tout contrôle du lecteur. */
    const val MIN_TOUCH_DP: Int = 48

    /** Hauteur tactile de la seekbar : la piste reste fine, le doigt a 48 dp. */
    const val SEEK_TOUCH_HEIGHT_DP: Int = 48
}

/** Fraction lue 0..1, robuste aux durées/positions transitoires (live, NaN). */
fun seekFraction(positionMs: Long, durationMs: Long): Float {
    if (durationMs <= 0L) return 0f
    return (positionMs.toFloat() / durationMs.toFloat())
        .let { if (it.isFinite()) it else 0f }
        .coerceIn(0f, 1f)
}

/** Fraction tamponnée 0..1, jamais derrière la position lue affichée. */
fun bufferedFraction(bufferedMs: Long, durationMs: Long): Float =
    seekFraction(bufferedMs, durationMs)

// Tranche 15-D : chapitre courant = SeekPreviewLogic (module
// player), doublon local retiré.

/**
 * Zone de saut (intro/outro…) en fractions 0..1 pour la dessiner sur la
 * piste, ou null si elle est hors durée / vide / inversée.
 */
fun skipZoneFractions(startMs: Long, endMs: Long, durationMs: Long): Pair<Float, Float>? {
    if (durationMs <= 0L || endMs <= startMs) return null
    val from = seekFraction(startMs, durationMs)
    val to = seekFraction(endMs, durationMs)
    if (to <= from) return null
    return from to to
}

/** « +1:23 » / « −0:45 » / « ±0:00 » : écart signé pendant un glisser de seek. */
fun seekDeltaLabel(fromMs: Long, toMs: Long): String {
    val delta = toMs - fromMs
    val sign = when {
        delta > 0L -> "+"
        delta < 0L -> "−"
        else -> "±"
    }
    return sign + fmtTime(abs(delta))
}

/**
 * Vitesse affichée, une seule implémentation pour tous les thèmes et
 * overlays (avant : quatre copies). NaN/infini retombent sur 1, jamais
 * « NaN× » à l'écran.
 */
fun formatPlayerSpeed(speed: Float): String {
    val safe = if (speed.isFinite()) speed.coerceIn(0.1f, 16f) else 1f
    return Formats.decimal(safe, 2, "").trimEnd('0').trimEnd('.')
}

/** Pourcentage borné d'un geste (volume/luminosité), NaN = 0. */
fun clampedPercent(fraction: Float?): Int {
    val f = fraction ?: return 0
    if (!f.isFinite()) return 0
    return (f.coerceIn(0f, 1f) * 100f).roundToInt().coerceIn(0, 100)
}

/**
 * Alpha du voile de lisibilité. Le réglage d'opacité de l'utilisateur
 * continue de piloter le rendu, mais avec un plancher : à opacité
 * minimale, le texte blanc restait illisible sur une vidéo claire
 * (alpha effectif ≈ 0,14 en haut). Le plancher ne réécrit aucun réglage.
 */
fun hudScrimAlpha(hudOpacity: Float, top: Boolean): Float {
    val a = (if (hudOpacity.isFinite()) hudOpacity else 0.85f).coerceIn(0.25f, 1f)
    val scaled = if (top) 0.56f * a else 0.66f * a
    return scaled.coerceAtLeast(if (top) 0.34f else 0.40f)
}

/** État d'affordance d'un contrôle affiché : jamais de bouton mort muet. */
enum class ToolAffordance {
    /** Visible et actionnable. */
    ACTIONABLE,

    /** Visible mais désactivé, avec une raison annoncée (TalkBack/visuel). */
    DISABLED_EXPLAINED,

    /** Non rendu : masqué par l'utilisateur ou sans objet dans l'état. */
    HIDDEN,
}

fun toolAffordance(hidden: Boolean, applicable: Boolean, enabled: Boolean): ToolAffordance = when {
    hidden || !applicable -> ToolAffordance.HIDDEN
    !enabled -> ToolAffordance.DISABLED_EXPLAINED
    else -> ToolAffordance.ACTIONABLE
}

/**
 * La pastille mégaskip ne s'affiche que si elle saute vraiment quelque
 * chose : à 0 s (ou négatif), c'était un bouton mort étiqueté « 0s ».
 */
fun megaSkipVisible(hiddenButtons: Set<String>, megaSkipSeconds: Int): Boolean =
    "megaskip" !in hiddenButtons && megaSkipSeconds > 0

/** Description TalkBack de la seekbar : position, durée, chapitre, tampon. */
fun seekContentDescription(
    positionMs: Long,
    durationMs: Long,
    chapterTitle: String?,
    bufferedMs: Long,
): String {
    if (durationMs <= 0L) return "Barre de progression, durée inconnue"
    val parts = mutableListOf(
        "Barre de progression",
        "${fmtTime(positionMs)} sur ${fmtTime(durationMs)}",
    )
    if (!chapterTitle.isNullOrBlank()) parts += "chapitre $chapterTitle"
    if (bufferedMs in 1 until durationMs) {
        parts += "tampon jusqu'à ${fmtTime(bufferedMs)}"
    }
    return parts.joinToString(", ")
}

/** Libellé de la pastille de saut actif, compte à rebours inclus s'il existe. */
fun skipPillLabel(typeLabel: String, countdownSeconds: Int?): String {
    val base = "Passer $typeLabel"
    val cd = countdownSeconds?.takeIf { it > 0 } ?: return base
    return "$base · ${cd}s"
}

/**
 * Spécification déclarative d'un mini-rendu de thème lecteur : ce que
 * [PlayerThemePreview] dessine et ce que les réglages peuvent afficher
 * avant/après sans instancier le vrai HUD. Dérivée de l'identifiant du
 * thème, avec repli générique pour tout thème futur.
 */
data class PlayerThemePreviewSpec(
    val themeId: String,
    val label: String,
    val description: String,
    /** Style de dock : "capsule" (cinema), "nu", "libellé", "verre", "tv". */
    val dockStyle: String,
    val playSizeDp: Int,
    val showDockLabels: Boolean,
    val glassDock: Boolean,
    val tvFocusRing: Boolean,
    /** Alpha du voile bas, pour montrer le contraste sur image claire. */
    val scrimAlpha: Float,
)

object PlayerThemePreviews {
    fun specFor(theme: PlayerTheme): PlayerThemePreviewSpec = when (theme.id) {
        "cinema" -> PlayerThemePreviewSpec(
            theme.id, theme.label, theme.description,
            dockStyle = "capsule", playSizeDp = 76,
            showDockLabels = false, glassDock = true, tvFocusRing = false,
            scrimAlpha = hudScrimAlpha(0.85f, top = false),
        )
        "epure" -> PlayerThemePreviewSpec(
            theme.id, theme.label, theme.description,
            dockStyle = "nu", playSizeDp = theme.playSize,
            showDockLabels = false, glassDock = false, tvFocusRing = false,
            scrimAlpha = hudScrimAlpha(0.85f, top = false) * 0.7f,
        )
        "minimal_gestes" -> PlayerThemePreviewSpec(
            theme.id, theme.label, theme.description,
            dockStyle = "nu", playSizeDp = theme.playSize,
            showDockLabels = false, glassDock = false, tvFocusRing = false,
            scrimAlpha = hudScrimAlpha(0.85f, top = false) * 0.6f,
        )
        "pro" -> PlayerThemePreviewSpec(
            theme.id, theme.label, theme.description,
            dockStyle = "libellé", playSizeDp = 72,
            showDockLabels = true, glassDock = true, tvFocusRing = false,
            scrimAlpha = hudScrimAlpha(0.85f, top = false),
        )
        "liquide_verre" -> PlayerThemePreviewSpec(
            theme.id, theme.label, theme.description,
            dockStyle = "verre", playSizeDp = 76,
            showDockLabels = false, glassDock = true, tvFocusRing = false,
            scrimAlpha = hudScrimAlpha(0.85f, top = false) * 0.8f,
        )
        "tv_focus" -> PlayerThemePreviewSpec(
            theme.id, theme.label, theme.description,
            dockStyle = "tv", playSizeDp = theme.playSize,
            showDockLabels = true, glassDock = true, tvFocusRing = true,
            scrimAlpha = hudScrimAlpha(0.85f, top = false),
        )
        "cinematique" -> PlayerThemePreviewSpec(
            theme.id, theme.label, theme.description,
            dockStyle = "capsule", playSizeDp = theme.playSize,
            showDockLabels = false, glassDock = true, tvFocusRing = false,
            scrimAlpha = hudScrimAlpha(0.85f, top = false),
        )
        "minimal" -> PlayerThemePreviewSpec(
            theme.id, theme.label, theme.description,
            dockStyle = "nu", playSizeDp = theme.playSize,
            showDockLabels = false, glassDock = false, tvFocusRing = false,
            scrimAlpha = hudScrimAlpha(0.85f, top = false) * 0.65f,
        )
        "gestes" -> PlayerThemePreviewSpec(
            theme.id, theme.label, theme.description,
            dockStyle = "nu", playSizeDp = theme.playSize,
            showDockLabels = false, glassDock = false, tvFocusRing = false,
            scrimAlpha = hudScrimAlpha(0.85f, top = false) * 0.55f,
        )
        else -> PlayerThemePreviewSpec(
            theme.id, theme.label, theme.description,
            dockStyle = "nu", playSizeDp = theme.playSize,
            showDockLabels = false, glassDock = false, tvFocusRing = false,
            scrimAlpha = hudScrimAlpha(0.85f, top = false),
        )
    }

    /** Un aperçu par thème maintenu, dans l'ordre du registre. */
    fun all(): List<PlayerThemePreviewSpec> =
        ThemeProvider.all.values.map { specFor(it) }
}

/**
 * Tranche 14-J — états visuels d'un contrôle du lecteur, en logique pure.
 *
 * Avant : pressé/sélectionné/chargement étaient réinventés (ou absents)
 * par thème ; un appui ne donnait souvent aucun retour visible. Ici un
 * seul calcul décide de l'échelle, des alphas et de l'anneau, et tous
 * les atomes (icône, chip, lecture, outil générique) le consomment.
 */
data class PlayerButtonVisualState(
    val pressed: Boolean = false,
    val selected: Boolean = false,
    val focused: Boolean = false,
    val enabled: Boolean = true,
    val loading: Boolean = false,
) {
    /** Échelle au pressé (retour tactile visuel), 1 au repos. */
    val scale: Float get() = if (pressed && enabled && !loading) 0.92f else 1f

    /** Alpha du contenu (icône/libellé). */
    val contentAlpha: Float
        get() = when {
            !enabled -> 0.38f
            loading -> 0.55f
            pressed -> 0.85f
            else -> 1f
        }

    /** Alpha du fond accent (sélectionné/pressé), 0 = fond verre/nu. */
    val accentBackgroundAlpha: Float
        get() = when {
            !enabled -> 0f
            selected && pressed -> 0.42f
            selected -> 0.30f
            pressed -> 0.18f
            else -> 0f
        }

    /** Épaisseur d'anneau (focus D-pad > sélectionné > aucun), en dp. */
    val ringWidthDp: Int
        get() = when {
            focused && enabled -> 3
            selected -> 1
            else -> 0
        }

    /** Le contrôle accepte-t-il un appui maintenant ? */
    val actionable: Boolean get() = enabled && !loading
}

/**
 * Tranche 14-J — doublon dock/hub (rapport D-29) : en mode compact, le
 * dock ne garde que l'immédiat (Qualité, Sous-titres, Audio, Vitesse,
 * ⋯) et le hub devient l'unique surface complète. Rien n'est perdu :
 * ordre et masquages de l'utilisateur sont respectés, les outils retirés
 * du dock restent dans le hub, et le mode se désactive dans le hub.
 * Si ⋯ est masqué par l'utilisateur, on ne compacte pas (sinon les
 * outils retirés deviendraient inaccessibles).
 */
object PlayerDockLogic {

    /** Outils directs du dock compact, dans l'ordre de priorité. */
    val COMPACT_TOOL_IDS: List<String> =
        listOf("quality", "subtitles", "audio", "speed", "more_settings")

    /**
     * Outils à rendre dans le dock, dans l'ordre de l'utilisateur.
     * [activeToolIds]: outils dont l'état est actif (minuterie, boucle,
     * cast…) — ils restent visibles même en compact, sinon un état actif
     * deviendrait invisible.
     */
    fun visibleDockTools(
        orderedToolIds: List<String>,
        hiddenButtons: Set<String>,
        compact: Boolean,
        activeToolIds: Set<String> = emptySet(),
    ): List<String> {
        val visible = orderedToolIds.filter { it !in hiddenButtons }.distinct()
        if (!compact) return visible
        if ("more_settings" !in visible) return visible
        val kept = visible.filter { it in COMPACT_TOOL_IDS || it in activeToolIds }
        // Le ⋯ reste en dernier : c'est la porte du hub complet.
        return kept.filter { it != "more_settings" } + "more_settings"
    }

    /** Outils actifs déduits de l'état, pour ne pas masquer un état en cours. */
    fun activeToolIds(state: PlayerControlsState): Set<String> = buildSet {
        if (state.sleepTimerActive) add("sleep_shortcut")
        if (state.isCasting) add("cast")
        if (state.abLoop.first != null) add("ab_loop")
        if (state.mirrorH) add("mirror_h")
        if (state.flipV) add("flip_v")
        if (state.danmakuEnabled) add("danmaku")
        if (state.miniPlayerActive) add("mini_player")
        if (state.filterActive) add("filters")
        if (state.zoomMode != 0 || state.manualZoom) add("framing")
        if (state.eqEnabled || state.audioBoostPercent > 100) add("audio")
        if (abs(state.speed - 1f) > 0.02f) add("speed")
    }
}

/**
 * Plancher de lisibilité du verre du lecteur (tranche 14-J) : quelle que
 * soit l'opacité HUD ou l'intensité du matériau, le fond sous un contrôle
 * garde au moins cet alpha de base sombre — lisible sur vidéo claire
 * comme sombre. Le réglage de l'utilisateur n'est pas réécrit.
 */
fun playerGlassFloorAlpha(hudOpacity: Float, materialAlpha: Float): Float {
    val hud = if (hudOpacity.isFinite()) hudOpacity.coerceIn(0f, 1f) else 0.85f
    val material = if (materialAlpha.isFinite()) materialAlpha.coerceIn(0f, 1f) else 0.72f
    return maxOf(0.62f, hud * 0.72f, material).coerceIn(0.62f, 0.94f)
}
