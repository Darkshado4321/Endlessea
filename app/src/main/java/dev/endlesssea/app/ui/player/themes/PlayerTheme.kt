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
)

/** Toutes les actions d'un thème — aucun thème ne touche directement au moteur. */
class PlayerControlsActions(
    val onBack: () -> Unit = {},
    val onTogglePlay: () -> Unit = {},
    val onPrev: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onDrag: (Float) -> Unit = {},
    val onDragFinished: (Float) -> Unit = {},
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
)

/** Un habillage complet du lecteur. */
interface PlayerTheme {
    val id: String
    val label: String

    /** Couleur d'accent ; `null` = couleur du thème de l'application. */
    val accent: Color?
        get() = null

    /** Opacité du voile bas (0 = aucun voile, façon YouTube). */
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

    @Composable
    fun TopControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier = Modifier)

    @Composable
    fun CenterControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier = Modifier)

    @Composable
    fun BottomControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier = Modifier)
}

/** Seul habillage maintenu : les anciens identifiants sont migrés vers Essentiel. */
object ThemeProvider {
    val all: Map<String, PlayerTheme> = linkedMapOf(
        ModernStreamingTheme.id to ModernStreamingTheme,
        CinemaTheme.id to CinemaTheme,
        EpureTheme.id to EpureTheme,
    )
    fun of(id: String?): PlayerTheme = all[id] ?: ModernStreamingTheme

    /** Un identifiant devenu inconnu retombe sur le lecteur moderne. */
    fun migrate(old: String?): String = all[old]?.id ?: ModernStreamingTheme.id
}
