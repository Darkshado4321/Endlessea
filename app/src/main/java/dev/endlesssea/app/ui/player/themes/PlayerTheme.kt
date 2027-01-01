package dev.endlesssea.app.ui.player.themes

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.endlesssea.app.skip.CustomSkipButton
import dev.endlesssea.app.skip.SkipSegment

/**
 * Contract for the maintained Essentiel player layout. It keeps the control
 * groups independently composable while obsolete skins stay out of the registry.
 * Shared controls use [TopControls], [CenterControls], and [BottomControls].
 */
data class PlayerControlsState(
    val title: String = "",
    /** Épisode ou source affiché sous le titre (thèmes qui le montrent). */
    val subtitle: String = "",
    val playing: Boolean = false,
    val locked: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    /** Position de glissement en cours (0..1) ou null si l'utilisateur ne glisse pas. */
    val dragFraction: Float? = null,
    val speed: Float = 1f,
    /** 0 = contenir · 1 = recadrer · 2 = étirer · 3 = fond flou sans rognage. */
    val zoomMode: Int = 0,
    /** Un zoom/pan manuel est actif en plus du mode de cadrage choisi. */
    val manualZoom: Boolean = false,
    val hasPrev: Boolean = false,
    val hasNext: Boolean = false,
    /** Des liens qualité/serveurs sont disponibles. */
    val hasLinks: Boolean = false,
    val filterActive: Boolean = false,
    val statsVisible: Boolean = false,
    val skipLoading: Boolean = false,
    val megaSkipSeconds: Int = 85,
    val skipSeconds: Int = 10,
    /** La pastille mégaskip et le bouton de saut actif vivent-ils à gauche ? */
    val megaSkipLeft: Boolean = false,
    val activeSkip: SkipSegment? = null,
    val skipCountdown: Int? = null,
    val customSkips: List<CustomSkipButton> = emptyList(),
    val progressThickness: Int = 4,
    val progressRounded: Boolean = true,
    val thumbSize: Int = 12,
    val bufferThickness: Int = 3,
    val autoHideThumb: Boolean = false,
    val chapters: List<dev.endlesssea.player.Media3ChapterSegment> = emptyList(),
    val activeEngineLabel: String = "Moteur intégré",
    val effectiveDecoderLabel: String = "Auto",
    val hudOpacity: Float = 0.85f,
    val hudCompactMode: Boolean = false,
    val persistentHud: Boolean = false,
    val hiddenButtons: Set<String> = emptySet(),
    val abLoop: Pair<Long?, Long?> = null to null,
    val bookmarks: List<Pair<Long, String>> = emptyList(),
    val mirrorH: Boolean = false,
    val flipV: Boolean = false,
    val danmakuEnabled: Boolean = false,
    val ambientEnabled: Boolean = false,
    val flowActiveFps: Int = 0,
    val thermalLabel: String = "normal",
    val isCasting: Boolean = false,
    val castDeviceName: String? = null,
    val abrEnabled: Boolean = true,
    val batterySaverActive: Boolean = false,
    val upscaleLabel: String = "",
    val sleepTimerActive: Boolean = false,
    val sleepTimerLabel: String = "",
    val audioBoostPercent: Int = 100,
    val eqEnabled: Boolean = false,
    val syncBarVisible: Boolean = false,
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    /** §es-004 : positions fantômes enfin branchées (haut = true). */
    val seekbarAtTop: Boolean = false,
    val toolsAtTop: Boolean = false,
    /** §es-097 : mini-lecteur déplaçable actif. */
    val miniPlayerActive: Boolean = false,
    /**
     * Chantier H : PiP réellement supporté par l'appareil
     * (`FEATURE_PICTURE_IN_PICTURE`). Défaut `true` = comportement
     * historique ; PlayerActivity doit le renseigner pour que le bouton
     * PiP disparaisse là où il serait mort (certaines TV/tablettes).
     */
    val pipSupported: Boolean = true,
    /**
     * Tranche 14-J : dock compact (5 outils directs + hub unique).
     * Défaut activé ; le lecteur le renseigne depuis les préférences.
     */
    val dockCompact: Boolean = true,
    /** Tranche 14-J : un chargement (tampon/source) est en cours. */
    val buffering: Boolean = false,
)

/** Toutes les actions d'un thème — aucun thème ne touche directement au moteur. */
class PlayerControlsActions(
    val onBack: () -> Unit = {},
    val onTogglePlay: () -> Unit = {},
    val onPrev: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onDrag: (Float) -> Unit = {},
    val onDragFinished: (Float) -> Unit = {},
    /**
     * Geste de seek annulé par le système : l'appelant doit effacer sa
     * position d'aperçu SANS chercher. À câbler dans PlayerActivity
     * (`onDragCancelled = { slidingPos = null }`) ; sans câblage,
     * l'aperçu reste figé après annulation.
     */
    val onDragCancelled: () -> Unit = {},
    val onJumpRelative: (Int) -> Unit = {},
    val onOpenQuality: () -> Unit = {},
    val onOpenSubtitles: () -> Unit = {},
    val onOpenSubtitleStyle: () -> Unit = {},
    val onOpenAudio: () -> Unit = {},
    val onToggleLock: () -> Unit = {},
    val onToggleOrientation: () -> Unit = {},
    val onCycleZoom: () -> Unit = {},
    val onOpenFraming: () -> Unit = {},
    val onCycleSpeed: () -> Unit = {},
    val onOpenSpeed: () -> Unit = {},
    val onOpenCast: () -> Unit = {},
    val onOpenFilters: () -> Unit = {},
    val onOpenDecoder: () -> Unit = {},
    val onOpenChapters: () -> Unit = {},
    val onToggleStats: () -> Unit = {},
    val onRefreshSkip: () -> Unit = {},
    val onOpenMore: () -> Unit = {},
    val onOpenPlaylist: () -> Unit = {},
    val onMegaJump: () -> Unit = {},
    val onMegaHold: () -> Unit = {},
    val onOpenSkipEditor: () -> Unit = {},
    val onSkipSegment: () -> Unit = {},
    val onCustomSkip: (CustomSkipButton) -> Unit = {},
    val onCaptureScreenshot: () -> Unit = {},
    val onStepFrame: (Boolean) -> Unit = {},
    val onSetLoopA: () -> Unit = {},
    val onSetLoopB: () -> Unit = {},
    val onClearLoop: () -> Unit = {},
    val onAddBookmark: () -> Unit = {},
    val onToggleMirror: () -> Unit = {},
    val onToggleFlip: () -> Unit = {},
    val onToggleDanmaku: () -> Unit = {},
    val onOpenButtonCustomizer: () -> Unit = {},
    val onEnterPip: () -> Unit = {},
    val onToggleBatterySaver: () -> Unit = {},
    val onOpenSleepTimer: () -> Unit = {},
    val onToggleQuickFitCrop: () -> Unit = {},
    val onToggleSyncBar: () -> Unit = {},
    val onToggleMiniPlayer: () -> Unit = {},
    val onOpenAutoSync: () -> Unit = {},
)

/** Un habillage complet du lecteur. */
interface PlayerTheme {
    val id: String
    val label: String

    /** Couleur d'accent ; `null` = couleur du thème de l'application. */
    val accent: Color?
        get() = null

    /** Opacité du voile bas (0 = aucun voile). */
    val scrim: Float
        get() = 0.55f

    /** Épaisseur de la barre de progression, en dp. */
    val progressThickness: Int
        get() = 4

    /** Barre arrondie (pastille) ou à angles vifs. */
    val rounded: Boolean
        get() = true

    /** Taille du bouton lecture central, en dp. */
    val playSize: Int
        get() = 78

    /**
     * Outils que ce thème sait rendre. Défaut : tout le registre — un
     * thème ne peut exclure un outil qu'en le déclarant ici, et le test de
     * cohérence vérifie qu'aucun outil du dock n'est orphelin partout.
     */
    val supportedToolIds: Set<String>
        get() = PlayerToolRegistry.ALL.map { it.id }.toSet()

    /** Description affichée dans les réglages (chaîne FR, passée à t). */
    val description: String
        get() = ""

    @Composable
    fun TopControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier = Modifier)

    @Composable
    fun CenterControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier = Modifier)

    @Composable
    fun BottomControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier = Modifier)
}

/**
 * Habillages maintenus (§es-092 tranche 3 : minimal gestes, pro, liquide
 * verre borné, TV focus, en plus de cinema/épuré). Tous honorent la même
 * personnalisation : masqués, ordre, presets, seekbar, positions.
 * Les anciens identifiants restent migrés vers Essentiel.
 */
object ThemeProvider {
    val all: Map<String, PlayerTheme> = linkedMapOf(
        CinemaTheme.id to CinemaTheme,
        EpureTheme.id to EpureTheme,
        MinimalGestesTheme.id to MinimalGestesTheme,
        ProTheme.id to ProTheme,
        LiquideVerreTheme.id to LiquideVerreTheme,
        TvFocusTheme.id to TvFocusTheme,
        // Tranche 14-J : cinématique, minimal, gestes (ids neutres).
        CinematiqueTheme.id to CinematiqueTheme,
        MinimalTheme.id to MinimalTheme,
        GestesTheme.id to GestesTheme,
    )
    private val legacyCinemaIds = setOf(
        "default", "zen", "orbit", "compactbar", "neonframe", "split", "floating",
    )

    fun of(id: String?): PlayerTheme = all[id]
        ?: if (id != null && id in legacyCinemaIds) CinemaTheme else EpureTheme

    /** Compatibilité des anciens habillages ; tout autre repli est Épuré. */
    fun migrate(old: String?): String = all[old]?.id
        ?: if (old != null && old in legacyCinemaIds) CinemaTheme.id else EpureTheme.id
}
