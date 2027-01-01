@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.endlesssea.app.ui.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon as AndroidIcon
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Rational
import android.view.LayoutInflater
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.OptIn as AndroidOptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import dagger.hilt.android.AndroidEntryPoint
import dev.endlesssea.app.R
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.scene.SceneAnchor
import dev.endlesssea.app.skip.communitySkipVisible
import dev.endlesssea.app.ui.components.EsLoadingIndicator
import dev.endlesssea.app.ui.details.OpenKind
import dev.endlesssea.app.ui.details.openKind
import dev.endlesssea.app.ui.details.viewExternal
import dev.endlesssea.app.ui.player.themes.*
import dev.endlesssea.app.ui.player.themes.fmtTime as formatTime
import dev.endlesssea.app.ui.theme.EndlessSeaTheme
import dev.endlesssea.app.ui.theme.PosterPaletteScope
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.player.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

data class SubtitleLayout(
    val scale: Float = 1f,
    val bottom: Float = 0.10f,
    val bgAlpha: Int = 50,
    val textColor: Int = DEFAULT_SUBTITLE_TEXT_COLOR,
)
val LocalSubtitleLayout = staticCompositionLocalOf { SubtitleLayout() }

private val SPEED_STEPS = USER_PLAYBACK_SPEED_PRESETS

/**
 * §collectes-lecteur (intégration tranches 5-6) : les 187
 * `collectAsState` du lecteur (cette activité, PlayerSheets,
 * sous-titres, égaliseur…) ne sont **pas** convertis en
 * `collectAsStateWithLifecycle`, contrairement au reste de l'app.
 * Raison analysée : son `minActiveState` par défaut est STARTED, or
 * une activité en PiP est PAUSED (visible mais plus STARTED) — les
 * collectes s'arrêteraient dans la fenêtre flottante et l'interface
 * PiP/mini-lecteur gèlerait (progression, état lecture) alors que la
 * vidéo continue. `minActiveState = CREATED` préserverait le PiP mais
 * collecterait aussi activité arrêtée en arrière-plan : aucun gain
 * sur `collectAsState`, juste 187 sites de churn. À reconsidérer
 * seulement avec une validation appareil du PiP, ou un seuil
 * « visible en PiP » dédié.
 */
@AndroidEntryPoint
class PlayerActivity : ComponentActivity() {
    private val viewModel: PlayerViewModel by viewModels()
    @Inject lateinit var prefs: AppPrefs
    @Inject lateinit var themeManager: dev.endlesssea.app.ui.theme.ThemeManager
    private var mediaSession: androidx.media3.session.MediaSession? = null
    private var isInPipMode by mutableStateOf(false)

    private var pipPlaying: Boolean = false
    private var pipWidth: Int = 16
    private var pipHeight: Int = 9
    private var pipAutoEnabled: Boolean = true
    private var pipHasError: Boolean = false
    private var pipSkipSec: Int = 10
    private var pipSourceRect: Rect? = null
    private var pipReceiverRegistered: Boolean = false

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = PipRemoteActionType.fromWire(intent?.getStringExtra(EXTRA_PIP_ACTION)) ?: return
            when (action) {
                PipRemoteActionType.SKIP_BACK -> {
                    val skip = viewModel.uiState.value.skipSeconds.coerceAtLeast(1)
                    viewModel.jumpBy(-skip)
                }
                PipRemoteActionType.PLAY_PAUSE -> {
                    val willPlay = !viewModel.engine.playbackRequested.value
                    viewModel.togglePlayback()
                    pipPlaying = willPlay
                }
                PipRemoteActionType.SKIP_FORWARD -> {
                    val skip = viewModel.uiState.value.skipSeconds.coerceAtLeast(1)
                    viewModel.jumpBy(skip)
                }
                // Tranche 14-N : actions PiP fines.
                PipRemoteActionType.CYCLE_SPEED -> {
                    val next = dev.endlesssea.player.nextPipSpeed(
                        viewModel.uiState.value.speed,
                    )
                    viewModel.setSpeed(next)
                    viewModel.showBriefToast(
                        "Vitesse ×" +
                            dev.endlesssea.player.LongPressSpeedController
                                .trimSpeed(next),
                        1_200L,
                    )
                }
                PipRemoteActionType.NEXT_EPISODE -> {
                    val state = viewModel.uiState.value
                    val target = state.playlistIndex + 1
                    if (target in state.playlist.indices) {
                        viewModel.playPlaylistIndex(target)
                    }
                }
            }
            updatePipParamsIfSupported()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideSystemBars()
        if (Build.VERSION.SDK_INT >= 26) {
            ContextCompat.registerReceiver(
                this,
                pipActionReceiver,
                IntentFilter(PIP_ACTION_INTENT),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            pipReceiverRegistered = true
        }
        mediaSession = runCatching {
            androidx.media3.session.MediaSession.Builder(this, viewModel.engine.player).build()
        }.getOrNull()
        requestedOrientation = orientationToActivityInfo(
            resolvePlayerOrientationMode(
                preference = prefs.playerOrientation.value,
                sourceAspect = viewModel.engine.sourceAspect.value,
            ),
        )
        PlayerUiPrefs.init(this)
        dev.endlesssea.app.max13c.Max13cPrefs.init(this)
        viewModel.attachSession()
        setContent {
            val motionEnabled by prefs.enableAnimation.collectAsState()
            val appToolOrder by viewModel.playerToolOrder.collectAsState()
            val dedicatedToolOrder by PlayerUiPrefs.toolOrderRaw.collectAsState()
            val toolOrder = dedicatedToolOrder ?: appToolOrder
            val themeConfig by themeManager.themeConfig.collectAsState()
            // Tranche 14-J : couleur d'affiche du lecteur (intensité et
            // activation dédiées, restreintes par l'option globale).
            val followCover by prefs.followCoverTheme.collectAsState()
            val posterColorEnabled by PlayerUiPrefs.posterColorEnabled.collectAsState()
            val posterIntensity by PlayerUiPrefs.posterColorIntensity.collectAsState()
            val subScale by prefs.subScale.collectAsState()
            val subBg by prefs.subBgAlpha.collectAsState()
            val subBottom by prefs.subBottom.collectAsState()
            val subTextColor by prefs.subTextColor.collectAsState()

            remember(subScale, subBg, subTextColor) {
                viewModel.setSubtitleStyle(
                    buildSubtitleStyle(
                        textScale = subScale,
                        foregroundColor = subTextColor,
                        backgroundAlphaPercent = subBg,
                    ),
                )
            }
            // §max13c : matériau lecteur (liquide/verre/néon…) résolu avec
            // replis mouvement réduit / contraste / économie d'énergie.
            val materialKind by dev.endlesssea.app.max13c.Max13cPrefs.materialKind.collectAsState()
            val materialIntensity by dev.endlesssea.app.max13c.Max13cPrefs.materialIntensity.collectAsState()
            val materialSpec = remember(materialKind, materialIntensity, motionEnabled) {
                val am = getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                val highContrast = runCatching {
                    Settings.Secure.getInt(contentResolver, "high_text_contrast_enabled", 0) == 1
                }.getOrDefault(false)
                dev.endlesssea.app.max13c.PlayerMaterials.resolve(
                    kind = materialKind,
                    intensity = materialIntensity,
                    conditions = dev.endlesssea.app.max13c.MaterialConditions(
                        reducedMotion = !motionEnabled,
                        highContrast = highContrast,
                        lowPower = am?.isLowRamDevice == true || pm?.isPowerSaveMode == true,
                    ),
                )
            }
            CompositionLocalProvider(
                LocalPlayerToolOrder provides PlayerToolOrder.parse(toolOrder),
                LocalSubtitleLayout provides SubtitleLayout(subScale, subBottom / 100f, subBg, subTextColor),
                dev.endlesssea.app.max13c.LocalPlayerMaterial provides materialSpec,
            ) {
                EndlessSeaTheme(
                    themeConfig = themeConfig.copy(
                        posterColorIntensity = posterIntensity,
                    ),
                    animationsEnabled = motionEnabled,
                ) {
                    // Affiche transmise au lancement si disponible, sinon
                    // miniature de la file, sinon héritage de la fiche.
                    // Capturé une fois : le lancement en attente est
                    // consommé par le ViewModel, relire ensuite perdrait
                    // l'affiche et ferait retomber la palette.
                    val launchArtwork = remember {
                        PlayerLaunchStore.pending.let {
                            it.backdropUrl ?: it.posterUrl
                        } ?: PlayerLaunchStore.queue
                            .getOrNull(PlayerLaunchStore.queueIndex)?.thumbnailUrl
                    }
                    PosterPaletteScope(
                        ownerId = "player",
                        imageUrl = launchArtwork,
                        enabled = followCover && posterColorEnabled,
                        intensity = posterIntensity,
                        dark = true,
                        amoled = themeConfig.themeMode ==
                            dev.endlesssea.app.di.AppPrefs.THEME_AMOLED,
                        animationsEnabled = motionEnabled,
                    ) {
                        PlayerScreen(
                            viewModel = viewModel,
                            isInPipMode = isInPipMode,
                            onBack = {
                                requestedOrientation =
                                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                finish()
                            },
                        )
                    }
                }
            }
        }
    }

    fun syncPipState(
        playing: Boolean,
        width: Int,
        height: Int,
        autoEnabled: Boolean,
        hasError: Boolean,
        skipSeconds: Int,
        sourceRect: Rect?,
    ) {
        pipPlaying = playing
        if (width > 0 && height > 0) {
            pipWidth = width
            pipHeight = height
        }
        pipAutoEnabled = autoEnabled
        pipHasError = hasError
        pipSkipSec = skipSeconds.coerceAtLeast(1)
        pipSourceRect = sourceRect
        updatePipParamsIfSupported()
    }

    private fun updatePipParamsIfSupported() {
        if (Build.VERSION.SDK_INT < 26 || isFinishing || isDestroyed) return
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching { setPictureInPictureParams(buildPipParams()) }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(): PictureInPictureParams {
        val (rw, rh) = computePipAspectRatio(pipWidth, pipHeight)
        val actions = buildList {
            add(createPipRemoteAction(
                requestCode = 1,
                action = PipRemoteActionType.SKIP_BACK,
                iconRes = android.R.drawable.ic_media_rew,
                title = "Reculer de $pipSkipSec s",
            ))
            add(createPipRemoteAction(
                requestCode = 2,
                action = PipRemoteActionType.PLAY_PAUSE,
                iconRes = if (pipPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                title = if (pipPlaying) "Pause" else "Lecture",
            ))
            add(createPipRemoteAction(
                requestCode = 3,
                action = PipRemoteActionType.SKIP_FORWARD,
                iconRes = android.R.drawable.ic_media_ff,
                title = "Avancer de $pipSkipSec s",
            ))
            // Tranche 14-N : actions optionnelles, seulement si activées.
            if (PlayerUiPrefs.pipSpeedAction.value) {
                add(createPipRemoteAction(
                    requestCode = 4,
                    action = PipRemoteActionType.CYCLE_SPEED,
                    iconRes = android.R.drawable.ic_media_ff,
                    title = "Vitesse suivante",
                ))
            }
            if (PlayerUiPrefs.pipNextAction.value) {
                add(createPipRemoteAction(
                    requestCode = 5,
                    action = PipRemoteActionType.NEXT_EPISODE,
                    iconRes = android.R.drawable.ic_media_next,
                    title = "Épisode suivant",
                ))
            }
        }
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(rw, rh))
            .setActions(actions)
        pipSourceRect?.takeIf { !it.isEmpty && it.width() > 0 && it.height() > 0 }?.let {
            builder.setSourceRectHint(it)
        }
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setAutoEnterEnabled(
                dev.endlesssea.player.shouldAutoEnterPipFor(
                    trigger = dev.endlesssea.player.PipAutoTrigger.HOME,
                    pipEnabled = pipAutoEnabled,
                    autoOnHome = PlayerUiPrefs.pipAutoHome.value,
                    autoOnBack = PlayerUiPrefs.pipAutoBack.value,
                    isPlaying = pipPlaying,
                    hasError = pipHasError,
                ),
            )
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createPipRemoteAction(
        requestCode: Int,
        action: PipRemoteActionType,
        iconRes: Int,
        title: String,
    ): RemoteAction {
        val intent = Intent(PIP_ACTION_INTENT)
            .setPackage(packageName)
            .putExtra(EXTRA_PIP_ACTION, action.wireValue)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return RemoteAction(
            AndroidIcon.createWithResource(this, iconRes),
            title,
            title,
            pendingIntent,
        )
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= 26 && !isInPictureInPictureMode) {
            enterPip(force = false)
        }
    }

    fun enterPip(force: Boolean = true) {
        if (Build.VERSION.SDK_INT < 26 || isInPictureInPictureMode || isFinishing || isDestroyed) return
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        pipPlaying = viewModel.engine.playbackRequested.value
        pipAutoEnabled = prefs.pipEnabled.value
        pipHasError = viewModel.uiState.value.error != null
        pipSkipSec = viewModel.uiState.value.skipSeconds.coerceAtLeast(1)
        val size = viewModel.engine.player.videoSize
        if (size.width > 0 && size.height > 0) {
            pipWidth = size.width
            pipHeight = size.height
        }
        if (!force && !dev.endlesssea.player.shouldAutoEnterPipFor(
                trigger = dev.endlesssea.player.PipAutoTrigger.HOME,
                pipEnabled = pipAutoEnabled,
                autoOnHome = PlayerUiPrefs.pipAutoHome.value,
                autoOnBack = PlayerUiPrefs.pipAutoBack.value,
                isPlaying = pipPlaying,
                hasError = pipHasError,
            )
        ) return
        runCatching { enterPictureInPictureMode(buildPipParams()) }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        viewModel.showControls(!isInPictureInPictureMode)
        if (!isInPictureInPictureMode) hideSystemBars()
    }

    /**
     * `singleTask`: un second lancement (autre épisode depuis la fiche,
     * l'historique ou les téléchargés pendant que le lecteur vit en
     * arrière-plan/PiP) arrive ici, pas dans onCreate. Sans ceci il était
     * ignoré et l'ancien épisode continuait.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.onNewLaunchIntent()
    }

    override fun onPause() {
        super.onPause()
        if (Build.VERSION.SDK_INT >= 26 && (isInPictureInPictureMode || isInPipMode)) return
        viewModel.engine.pause()
        // Instantané synchrone + écriture IO indépendante : lifecycleScope
        // est annulé à la destruction et perdait l'écriture finale.
        viewModel.persistPositionAsync()
    }

    override fun onStop() {
        super.onStop()
        val activePip = Build.VERSION.SDK_INT >= 26 && (isInPictureInPictureMode || isInPipMode)
        if (shouldPausePlaybackOnStop(activePip, isChangingConfigurations)) {
            viewModel.engine.pause()
            viewModel.persistPositionAsync()
        }
    }

    override fun onDestroy() {
        if (pipReceiverRegistered) {
            runCatching { unregisterReceiver(pipActionReceiver) }
            pipReceiverRegistered = false
        }
        mediaSession?.release()
        mediaSession = null
        if (isFinishing) {
            viewModel.persistPositionAsync()
            viewModel.clearRecoverySession()
        }
        super.onDestroy()
    }

    override fun onResume() { super.onResume(); hideSystemBars() }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !isInPipMode) hideSystemBars()
    }

    internal fun reapplyImmersiveBars() = hideSystemBars()

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
    }
}

@AndroidOptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    isInPipMode: Boolean = false,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val playerScope = rememberCoroutineScope()
    val extra = viewModel.extra
    val state by viewModel.uiState.collectAsState()
    val currentLink = state.links.getOrNull(state.currentLinkIndex)
    val renderMode by viewModel.videoRender.collectAsState()
    val isPlaying by viewModel.engine.isPlaying.collectAsState()
    val playbackRequested by viewModel.engine.playbackRequested.collectAsState()
    val resolvedBackend by viewModel.resolvedBackend.collectAsState()
    val engineStats by viewModel.engineStats.collectAsState()
    val abLoop by viewModel.abLoop.collectAsState()
    val mirrorH by viewModel.mirrorHorizontal.collectAsState()
    val flipV by viewModel.flipVertical.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val danmakuComments by viewModel.danmakuComments.collectAsState()
    val selectedLyrics by viewModel.selectedLyrics.collectAsState()
    val secondarySubText by viewModel.secondarySubtitleText.collectAsState()

    val hudOpacity by extra.hudOpacity.collectAsState()
    val hudAutoHideSec by extra.hudAutoHideSec.collectAsState()
    val hudCompactMode by extra.hudCompactMode.collectAsState()
    val persistentHud by extra.persistentHud.collectAsState()
    val hiddenButtons by extra.hiddenPlayerButtons.collectAsState()
    val danmakuOn by extra.danmakuEnabled.collectAsState()
    val danmakuOpacity by extra.danmakuOpacity.collectAsState()
    val ambientOn by extra.ambientEnabled.collectAsState()
    val a4kMode by extra.anime4kMode.collectAsState()
    val flowOn by extra.flowEnabled.collectAsState()
    val flowFps by extra.flowTargetFps.collectAsState()
    val visStyleId by extra.audioVisualizerStyle.collectAsState()
    val showLyrics by extra.showLyricsOverlay.collectAsState()
    val lowBatteryWarningPct by viewModel.lowBatteryWarningPercent.collectAsState()
    val isCasting by viewModel.isCasting.collectAsState()
    val activeCastDeviceName by viewModel.activeCastDeviceName.collectAsState()
    val abrEnabled by viewModel.adaptiveBitrateEnabled.collectAsState()
    val batterySaverState by viewModel.batterySaverState.collectAsState()
    val megaSide by viewModel.megaSkipSide.collectAsState()
    val sleepTimerState by viewModel.sleepTimerState.collectAsState()
    val audioConfig by viewModel.audioProcessingConfig.collectAsState()
    val audioDelayMs by viewModel.audioDelayMs.collectAsState()
    val subtitleDelayMs by viewModel.subtitleDelayMs.collectAsState()

    var moreSheetTab by remember { mutableStateOf<Int?>(null) }
    var showCcSheet by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showChaptersDialog by remember { mutableStateOf(false) }
    var showFramingDialog by remember { mutableStateOf(false) }
    var showSkipDialog by remember { mutableStateOf(false) }
    var showMegaPicker by remember { mutableStateOf(false) }
    var showButtonCustomizer by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showCastDialog by remember { mutableStateOf(false) }
    var showAudioEqDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showSubtitleStyleDialog by remember { mutableStateOf(false) }
    var showLiveSyncBar by remember { mutableStateOf(false) }
    // §es-097 : mini-lecteur déplaçable dans le lecteur (le PiP système,
    // inchangé, reste la voie pour quitter l'application). L'architecture
    // actuelle (moteur porté par le ViewModel de PlayerActivity) ne permet
    // pas de survivre à la navigation interne sans déplacer le moteur
    // dans un service : voir rapport 09-parts/B.
    var miniMode by rememberSaveable { mutableStateOf(false) }
    var miniOffsetX by remember { mutableFloatStateOf(0f) }
    var miniOffsetY by remember { mutableFloatStateOf(0f) }
    // §es-210 : « Vous regardez toujours ? » après N épisodes enchaînés.
    val stillWatchingThreshold by PlayerUiPrefs.stillWatchingEpisodes.collectAsState()
    var stillWatchingPromptAt by remember { mutableStateOf<Long?>(null) }
    // Le compteur vient du ViewModel : seuls les enchaînements automatiques
    // comptent (avant, un appui manuel sur « suivant » comptait aussi).
    LaunchedEffect(state.autoAdvancedEpisodes) {
        if (state.autoAdvancedEpisodes > 0 &&
            dev.endlesssea.player.StillWatching.shouldPrompt(
                state.autoAdvancedEpisodes, stillWatchingThreshold,
            ) && stillWatchingPromptAt == null
        ) {
            stillWatchingPromptAt = SystemClock.elapsedRealtime()
            viewModel.engine.pause()
        }
    }
    // §es-107 : retour du lecteur externe (position rapportée ou estimée).
    // rememberSaveable : une recréation d'activité pendant la lecture
    // externe ne doit pas perdre le point de départ.
    var externalDeparturePos by rememberSaveable { mutableStateOf<Long?>(null) }
    var externalDepartureDur by rememberSaveable { mutableStateOf(0L) }
    var externalDepartureAt by rememberSaveable { mutableStateOf(0L) }
    val externalPlayerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val departurePos = externalDeparturePos
        val departure = departurePos?.let {
            Triple(it, externalDepartureDur, externalDepartureAt)
        }
        externalDeparturePos = null
        if (departure != null) {
            val extras = mutableMapOf<String, Long>()
            result.data?.extras?.let { bundle ->
                for (key in bundle.keySet()) {
                    @Suppress("DEPRECATION")
                    val value = bundle.get(key)
                    val asLong = when (value) {
                        is Number -> value.toLong()
                        is String -> value.toLongOrNull()
                        else -> null
                    }
                    if (asLong != null) extras[key] = asLong
                }
            }
            val outcome = dev.endlesssea.player.ExternalPlaybackReturn.interpret(
                extras = extras,
                startPositionMs = departure.first,
                knownDurationMs = departure.second,
                elapsedMs = SystemClock.elapsedRealtime() - departure.third,
            )
            viewModel.applyExternalReturn(outcome)
            viewModel.showBriefToast(
                when (outcome) {
                    is dev.endlesssea.player.ExternalPlaybackReturn.Outcome.Reported ->
                        "Position reprise du lecteur externe : " +
                            formatTime(outcome.positionMs)
                    is dev.endlesssea.player.ExternalPlaybackReturn.Outcome.Estimated ->
                        "Position estimée (lecteur externe sans retour) : " +
                            formatTime(outcome.positionMs)
                    is dev.endlesssea.player.ExternalPlaybackReturn.Outcome.Unknown ->
                        "Lecteur externe sans retour de position : reprise inchangée"
                },
                2_500L,
            )
        }
    }
    var interactionVersion by remember { mutableIntStateOf(0) }
    var slidingPos by remember { mutableStateOf<Float?>(null) }
    val configuration = LocalConfiguration.current
    val isCurrentlyLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val orientationPref by viewModel.appPrefs.playerOrientation.collectAsState()
    var sessionOrientationOverride by rememberSaveable { mutableStateOf<String?>(null) }
    var videoSurfaceRef by remember { mutableStateOf<View?>(null) }

    val zoomMode by viewModel.playerFramingMode.collectAsState()
    var videoRotation by remember { mutableIntStateOf(0) }
    var pinchScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var viewport by remember { mutableStateOf(IntSize(1, 1)) }
    val sourceAspect by viewModel.engine.sourceAspect.collectAsState()
    val hostActivity = context as? Activity
    LaunchedEffect(orientationPref, sourceAspect, sessionOrientationOverride) {
        hostActivity?.requestedOrientation = orientationToActivityInfo(
            resolvePlayerOrientationMode(
                preference = orientationPref,
                sourceAspect = sourceAspect,
                sessionOverride = sessionOrientationOverride,
            ),
        )
    }
    val displayScale = videoDisplayScaleWithRotation(
        viewport.width.toFloat().coerceAtLeast(1f),
        viewport.height.toFloat().coerceAtLeast(1f),
        sourceAspect,
        zoomMode,
        videoRotation,
    )
    val panLimits = videoPanLimits(viewport.width.toFloat(), viewport.height.toFloat(), sourceAspect, zoomMode, pinchScale * state.videoScale)
    val currentPanLimits by rememberUpdatedState(panLimits)

    var pendingSubtitleExport by remember { mutableStateOf<Pair<SubtitleTrack, Map<String, String>>?>(null) }
    val subtitleSavePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { dest ->
        val pending = pendingSubtitleExport
        pendingSubtitleExport = null
        if (dest != null && pending != null) {
            playerScope.launch {
                val res = exportSidecarSubtitle(context, pending.first, pending.second, dest)
                val msg = res.fold({ "Sous-titre enregistré." }, { "Export impossible : ${it.message}" })
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(state.playlistIndex) { pinchScale = 1f; panX = 0f; panY = 0f; videoRotation = 0 }
    LaunchedEffect(panLimits) { panX = panX.coerceIn(-panLimits.width, panLimits.width); panY = panY.coerceIn(-panLimits.height, panLimits.height) }

    val screenBrightness by viewModel.screenBrightness.collectAsState()
    var sessionBrightnessOverride by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(screenBrightness) {
        if (sessionBrightnessOverride == null) {
            (context as? Activity)?.window?.let { w ->
                w.attributes = w.attributes.apply { this.screenBrightness = screenBrightness / 100f }
            }
        }
    }

    val pipAutoEnabled by viewModel.appPrefs.pipEnabled.collectAsState()
    LaunchedEffect(isPlaying, playbackRequested, engineStats.width, engineStats.height, pipAutoEnabled, state.error, state.skipSeconds, videoSurfaceRef) {
        val hostPip = context as? PlayerActivity
        val sourceRect = videoSurfaceRef?.let { v ->
            Rect().also { r -> v.getGlobalVisibleRect(r) }.takeIf { !it.isEmpty }
        }
        val vw = engineStats.width.takeIf { it > 0 } ?: viewModel.engine.player.videoSize.width
        val vh = engineStats.height.takeIf { it > 0 } ?: viewModel.engine.player.videoSize.height
        hostPip?.syncPipState(
            playing = isPlaying || playbackRequested,
            width = vw,
            height = vh,
            autoEnabled = pipAutoEnabled,
            hasError = state.error != null,
            skipSeconds = state.skipSeconds,
            sourceRect = sourceRect,
        )
    }

    LaunchedEffect(interactionVersion) {
        // Interaction explicite : le compteur d'enchaînement repart.
        // (Pas pendant l'invite elle-même, sinon elle se refermerait seule.)
        if (stillWatchingPromptAt == null && interactionVersion > 0) {
            viewModel.resetAutoAdvanceCount()
        }
    }
    val anyModalOpen = moreSheetTab != null || showCcSheet || showPlaylist || showQualityDialog ||
        showChaptersDialog || showFramingDialog || showSkipDialog || showMegaPicker ||
        showButtonCustomizer || showSpeedDialog || showCastDialog || showAudioEqDialog ||
        showSleepDialog || showSubtitleStyleDialog
    LaunchedEffect(anyModalOpen, isInPipMode) {
        if (!anyModalOpen && !isInPipMode) {
            (context as? PlayerActivity)?.reapplyImmersiveBars()
        }
    }
    // §max13c : confort branché sur Media3 (opt-in, défauts historiques).
    val max13cRepeatOne by dev.endlesssea.app.max13c.Max13cPrefs.repeatOne.collectAsState()
    val max13cDataSaver by dev.endlesssea.app.max13c.Max13cPrefs.dataSaverCapBps.collectAsState()
    val max13cSleepFade by dev.endlesssea.app.max13c.Max13cPrefs.sleepFade.collectAsState()
    val max13cDialoguePause by dev.endlesssea.app.max13c.Max13cPrefs.dialoguePause.collectAsState()
    LaunchedEffect(max13cRepeatOne) { viewModel.engine.setRepeatOne(max13cRepeatOne) }
    LaunchedEffect(max13cDataSaver) { viewModel.engine.setDataSaverCapBps(max13cDataSaver) }
    LaunchedEffect(sleepTimerState.remainingMs, sleepTimerState.active, max13cSleepFade) {
        viewModel.engine.applySleepFadeVolume(
            if (sleepTimerState.active) {
                dev.endlesssea.app.max13c.ComfortPolicy.sleepFadeVolume(
                    remainingMs = sleepTimerState.remainingMs,
                    enabled = max13cSleepFade,
                )
            } else {
                null
            },
        )
    }
    val max13cLoadedCues by dev.endlesssea.app.max13c.Max13cCueSession.loaded.collectAsState()
    val max13cLoopRange by dev.endlesssea.app.max13c.Max13cCueSession.loopRange.collectAsState()
    val max13cActiveSub by viewModel.activeSubtitle.collectAsState()
    var max13cLastDialoguePause by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(state.positionMs, max13cLoopRange, max13cDialoguePause, isPlaying) {
        val range = max13cLoopRange
        if (range != null && isPlaying &&
            dev.endlesssea.app.max13c.CueTools.shouldLoopBack(state.positionMs, range)
        ) {
            viewModel.seekToMs(range.first)
            return@LaunchedEffect
        }
        if (max13cDialoguePause && isPlaying) {
            val track = max13cActiveSub
            val loaded = max13cLoadedCues
            if (track != null && loaded != null &&
                loaded.trackKey == dev.endlesssea.app.max13c.Max13cCueSession
                    .trackKey(track.url, track.label)
            ) {
                val shifted = dev.endlesssea.app.max13c.CueTools
                    .shifted(loaded.cues, subtitleDelayMs)
                // Rejouer une réplique réarme sa pause.
                max13cLastDialoguePause?.let { last ->
                    if (state.positionMs < last) max13cLastDialoguePause = null
                }
                val cue = dev.endlesssea.app.max13c.CueTools.dialoguePauseCue(
                    cues = shifted,
                    positionMs = state.positionMs,
                    lastPausedCueStartMs = max13cLastDialoguePause,
                )
                if (cue != null) {
                    max13cLastDialoguePause = cue.startMs
                    viewModel.engine.pause()
                }
            }
        }
    }
    BackHandler(enabled = showLiveSyncBar || showSpeedDialog) {
        when {
            showSpeedDialog -> showSpeedDialog = false
            showLiveSyncBar -> showLiveSyncBar = false
        }
    }
    LaunchedEffect(state.controlsVisible, isPlaying, state.locked, persistentHud, hudAutoHideSec, anyModalOpen, slidingPos, interactionVersion, showLiveSyncBar) {
        if (!persistentHud && state.controlsVisible && isPlaying && !state.locked && !anyModalOpen && !showLiveSyncBar && slidingPos == null) {
            delay(hudAutoHideSec.coerceIn(1, 15) * 1000L)
            viewModel.showControls(false)
        }
    }

    val autoFrameRate by viewModel.autoFrameRate.collectAsState()
    val matchRefreshRate by PlayerUiPrefs.matchRefreshRate.collectAsState()
    val flowActiveFps = if (flowOn) PlayerFlowConfig(true, flowFps).effectiveTargetFps(engineStats.displayRefreshHz) else 0
    LaunchedEffect(engineStats.frameRate, autoFrameRate, matchRefreshRate, flowActiveFps, videoSurfaceRef) {
        val act = context as? Activity ?: return@LaunchedEffect
        @Suppress("DEPRECATION")
        val display = if (Build.VERSION.SDK_INT >= 30) act.display else act.windowManager?.defaultDisplay
        val refreshHz = display?.refreshRate ?: 60f
        viewModel.engine.reportDisplayRefreshHz(refreshHz)
        // Tranche 14-N : correspondance cadence vidéo/écran dite.
        // Choisit un mode réellement proposé par l'appareil, ou rien.
        if (matchRefreshRate && engineStats.frameRate > 1f && display != null) {
            val modes = runCatching {
                display.supportedModes.map {
                    dev.endlesssea.player.SupportedDisplayMode(it.modeId, it.refreshRate)
                }
            }.getOrDefault(emptyList())
            val choice = dev.endlesssea.player.chooseDisplayMode(
                engineStats.frameRate, modes,
            )
            runCatching {
                act.window.attributes = act.window.attributes.apply {
                    preferredDisplayModeId = choice?.modeId ?: 0
                }
            }
            viewModel.engine.reportDisplayModeLabel(
                choice?.explanation
                    ?: "Aucun mode accordé à ${engineStats.frameRate} i/s sur cet écran",
            )
        } else if (!matchRefreshRate) {
            runCatching {
                act.window.attributes = act.window.attributes.apply {
                    preferredDisplayModeId = 0
                }
            }
            viewModel.engine.reportDisplayModeLabel("")
        }
        val sv = videoSurfaceRef as? android.view.SurfaceView
        if (sv != null && sv.holder.surface.isValid) {
            val targetFps = when {
                flowActiveFps > 0 -> flowActiveFps.toFloat()
                (autoFrameRate || matchRefreshRate) && engineStats.frameRate > 1f ->
                    engineStats.frameRate
                else -> 0f
            }
            if (targetFps > 0f) viewModel.engine.applyDisplayRefreshRate(sv.holder.surface, targetFps)
        }
    }

    val pinchZoomOn by viewModel.pinchZoomEnabled.collectAsState()
    val swapVB by viewModel.swapVolumeBrightness.collectAsState()
    val dtLeft by viewModel.doubleTapLeft.collectAsState()
    val dtCenter by viewModel.doubleTapCenter.collectAsState()
    val dtRight by viewModel.doubleTapRight.collectAsState()
    val holdPref by viewModel.longPressAction.collectAsState()
    // Tranche 14-N : sensibilités et gestes fins depuis les préférences.
    val seekSens by PlayerUiPrefs.seekSensitivity.collectAsState()
    val volumeSens by PlayerUiPrefs.volumeSensitivity.collectAsState()
    val brightnessSens by PlayerUiPrefs.brightnessSensitivity.collectAsState()
    val cancelSeekPref by PlayerUiPrefs.cancelSeekOnRelease.collectAsState()
    val preciseSeekPref by PlayerUiPrefs.preciseDoubleTapSeek.collectAsState()
    val gestures = GestureConfig(
        skipSeconds = state.skipSeconds,
        brightnessOnLeft = !swapVB,
        pinchZoomEnabled = pinchZoomOn,
        doubleTapLeft = TapAction.of(dtLeft, TapAction.SEEK),
        doubleTapCenter = TapAction.of(dtCenter, TapAction.PLAY_PAUSE),
        doubleTapRight = TapAction.of(dtRight, TapAction.SEEK),
        holdAction = HoldAction.of(holdPref, HoldAction.SPEED),
        sensitivities = dev.endlesssea.player.GestureSensitivities(
            seek = seekSens, volume = volumeSens, brightness = brightnessSens,
        ),
        cancelSeekOnRelease = cancelSeekPref,
        preciseDoubleTapSeek = preciseSeekPref,
    ).sanitized
    var currentCueText by remember { mutableStateOf<String?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .consumeWindowInsets(WindowInsets.systemBars)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val action = PlayerKeyboardRouter.resolve(
                    keyCode = keyEvent.nativeKeyEvent.keyCode,
                    isShiftPressed = keyEvent.isShiftPressed,
                    isModalOpen = anyModalOpen,
                    repeatCount = keyEvent.nativeKeyEvent.repeatCount,
                ) ?: return@onPreviewKeyEvent false
                interactionVersion++
                when (action) {
                    PlayerKeyAction.TOGGLE_PLAY_PAUSE -> viewModel.togglePlayPause()
                    PlayerKeyAction.SEEK_BACK_SHORT -> viewModel.jumpBy(-state.skipSeconds.coerceAtLeast(5))
                    PlayerKeyAction.SEEK_FORWARD_SHORT -> viewModel.jumpBy(state.skipSeconds.coerceAtLeast(5))
                    PlayerKeyAction.SEEK_BACK_FINE -> viewModel.jumpBy(-2)
                    PlayerKeyAction.SEEK_FORWARD_FINE -> viewModel.jumpBy(2)
                    PlayerKeyAction.VOLUME_UP -> {
                        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    }
                    PlayerKeyAction.VOLUME_DOWN -> {
                        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    }
                    PlayerKeyAction.TOGGLE_FULLSCREEN_FIT -> {
                        val next = if (zoomMode == 1) 0 else 1
                        viewModel.setPlayerFramingMode(next)
                        pinchScale = 1f; panX = 0f; panY = 0f
                        viewModel.showBriefToast(if (next == 1) "Recadrer plein écran" else "Ajuster à l'écran")
                    }
                    PlayerKeyAction.CYCLE_SUBTITLE -> viewModel.cycleSubtitleTrack()
                    PlayerKeyAction.CYCLE_AUDIO -> viewModel.cycleAudioTrack()
                    PlayerKeyAction.TOGGLE_VIDEO_PANEL -> moreSheetTab = if (moreSheetTab == null) 1 else null
                    PlayerKeyAction.TOGGLE_MUTE -> viewModel.toggleMute()
                    PlayerKeyAction.TOGGLE_AB_LOOP -> {
                        val (a, b) = abLoop
                        when {
                            a == null -> { viewModel.engine.setLoopA(); viewModel.showBriefToast("Point A défini") }
                            b == null -> { viewModel.engine.setLoopB(); viewModel.showBriefToast("Boucle A–B active") }
                            else -> { viewModel.engine.clearAbLoop(); viewModel.showBriefToast("Boucle A–B arrêtée") }
                        }
                    }
                    PlayerKeyAction.TOGGLE_LIVE_SYNC_BAR -> showLiveSyncBar = !showLiveSyncBar
                    PlayerKeyAction.TOGGLE_CONTROLS -> viewModel.toggleControls()
                    PlayerKeyAction.DISMISS_OR_BACK -> when {
                        showLiveSyncBar -> showLiveSyncBar = false
                        showSpeedDialog -> showSpeedDialog = false
                        anyModalOpen -> {
                            moreSheetTab = null; showCcSheet = false; showPlaylist = false
                            showQualityDialog = false; showChaptersDialog = false; showFramingDialog = false
                            showSkipDialog = false; showMegaPicker = false; showButtonCustomizer = false
                            showCastDialog = false; showAudioEqDialog = false; showSleepDialog = false
                            showSubtitleStyleDialog = false
                        }
                        else -> onBack()
                    }
                }
                true
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed }) interactionVersion++
                    }
                }
            },
    ) {
        Box(
            Modifier.fillMaxSize().onSizeChanged { viewport = it }.clipToBounds()
                .then(
                    if (miniMode) {
                        Modifier.graphicsLayer(
                            scaleX = 0.42f, scaleY = 0.42f,
                            translationX = viewport.width * 0.27f + miniOffsetX,
                            translationY = viewport.height * 0.27f + miniOffsetY,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (ambientOn) {
                ActiveAmbientBackdrop(
                    viewModel = viewModel,
                    isPlaying = isPlaying,
                    positionMs = state.positionMs,
                )
            } else if (zoomMode == 3) {
                VideoFramingBackdrop(state.playlist.getOrNull(state.playlistIndex)?.thumbnailUrl, Modifier.fillMaxSize())
            }
            key(renderMode) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(
                            if (renderMode == "surface") R.layout.player_video_surface else R.layout.player_video_texture,
                            null, false,
                        ) as PlayerView).apply {
                            player = viewModel.engine.player
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            subtitleView?.visibility = View.GONE
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            videoSurfaceRef = videoSurfaceView
                            // §mpv-rendu-réel : donner la Surface au pont mpv.
                            // SurfaceView uniquement (TextureView : mpv ne s'y
                            // attache pas, le rendu Media3 reste — pas de régression).
                            viewModel.engine.setVideoSurface(
                                (videoSurfaceView as? android.view.SurfaceView)
                                    ?.holder?.surface?.takeIf { it.isValid }
                            )
                        }
                    },
                    update = { v ->
                        if (v.player !== viewModel.engine.player) v.player = viewModel.engine.player
                        videoSurfaceRef = v.videoSurfaceView
                        viewModel.engine.setVideoSurface(
                            (v.videoSurfaceView as? android.view.SurfaceView)
                                ?.holder?.surface?.takeIf { it.isValid }
                        )
                    },
                    onRelease = {
                        it.player = null
                        videoSurfaceRef = null
                        viewModel.engine.setVideoSurface(null)
                    },
                    modifier = Modifier.fillMaxSize().graphicsLayer(
                        scaleX = displayScale.scaleX * pinchScale * state.videoScale * (if (mirrorH) -1f else 1f),
                        scaleY = displayScale.scaleY * pinchScale * state.videoScale * (if (flipV) -1f else 1f),
                        rotationZ = videoRotation.toFloat(),
                        translationX = panX.coerceIn(-panLimits.width, panLimits.width),
                        translationY = panY.coerceIn(-panLimits.height, panLimits.height),
                    ),
                )
            }
        }

        // Gesture layer (tap, double tap, long press, 1-finger seek/bright/vol swipe, 2-finger pinch zoom)
        val playerActivity = context as? Activity
        val exo = viewModel.engine.player
        var activeGesture by remember { mutableStateOf<dev.endlesssea.player.DragGestureUpdate?>(null) }
        var speedBoostText by remember { mutableStateOf<String?>(null) }
        var speedBoost by remember { mutableStateOf(false) }
        var speedBeforeBoost by remember { mutableFloatStateOf(1f) }
        // Tranche 14-N : glisser pendant l'appui long + verrou de vitesse.
        var longPressController by remember {
            mutableStateOf<dev.endlesssea.player.LongPressSpeedController?>(null)
        }
        var lockedSpeed by remember { mutableStateOf<Float?>(null) }
        val currentGestures by rememberUpdatedState(gestures)
        val currentPinchZoomOn by rememberUpdatedState(pinchZoomOn)
        val currentLocked by rememberUpdatedState(state.locked)
        val currentDurationMs by rememberUpdatedState(state.durationMs)
        Box(
            Modifier.fillMaxSize().pointerInput(state.skipSeconds, state.locked) {
                coroutineScope {
                    val taps = SeekTapSequence(viewConfiguration.doubleTapTimeoutMillis, gestures.doubleTapWindowMs)
                    var singleTap: kotlinx.coroutines.Job? = null
                    try {
                        detectTapGestures(
                            onTap = { offset ->
                                if (!state.locked) {
                                    val frac = offset.x / size.width.toFloat()
                                    // §es-096 : grille de zones configurable.
                                    val side = PlayerUiPrefs.gestureZones().sideFor(frac)
                                    val burst = taps.tap(SystemClock.uptimeMillis(), side)
                                    singleTap?.cancel()
                                    if (burst) {
                                        when (
                                            when (side) {
                                                -1 -> currentGestures.doubleTapLeft
                                                1 -> currentGestures.doubleTapRight
                                                else -> currentGestures.doubleTapCenter
                                            }
                                        ) {
                                            TapAction.NONE -> {}
                                            // Au centre un saut n'a pas de direction : on n'invente rien.
                                            TapAction.SEEK -> if (side != 0) {
                                                // Tranche 14-N : double-appui chapitre
                                                // (repli saut) ou pas précis.
                                                val chapterTarget =
                                                    if (PlayerUiPrefs.doubleTapChapter.value) {
                                                        dev.endlesssea.player.chapterDoubleTapTarget(
                                                            viewModel.media3Chapters().map { it.startMs },
                                                            viewModel.uiState.value.positionMs,
                                                            side,
                                                        )
                                                    } else {
                                                        null
                                                    }
                                                if (chapterTarget != null) {
                                                    viewModel.seekToMs(chapterTarget)
                                                } else {
                                                    viewModel.jumpBy(
                                                        side * dev.endlesssea.player.preciseSeekSeconds(
                                                            state.skipSeconds,
                                                            currentGestures.preciseDoubleTapSeek,
                                                        ),
                                                    )
                                                }
                                            }
                                            TapAction.PLAY_PAUSE -> viewModel.togglePlayPause()
                                            TapAction.EPISODE -> {
                                                val target = state.playlistIndex + (if (side == -1) -1 else 1)
                                                if (target in state.playlist.indices) viewModel.playPlaylistIndex(target)
                                            }
                                            TapAction.SCREENSHOT -> viewModel.captureScreenshot(videoSurfaceRef, currentCueText)
                                        }
                                    } else singleTap = launch {
                                        delay(viewConfiguration.doubleTapTimeoutMillis); taps.reset(); viewModel.toggleControls()
                                    }
                                }
                            },
                            onLongPress = {
                                singleTap?.cancel(); taps.reset()
                                if (!state.locked) {
                                    when (currentGestures.holdAction) {
                                        HoldAction.NONE -> {}
                                        HoldAction.SCREENSHOT -> viewModel.captureScreenshot(videoSurfaceRef, currentCueText)
                                        HoldAction.SPEED -> {
                                            if (lockedSpeed != null) {
                                                // Nouvel appui long = déverrouiller.
                                                lockedSpeed = null
                                                viewModel.engine.setTemporarySpeed(
                                                    viewModel.uiState.value.speed,
                                                )
                                                speedBoostText = null
                                                viewModel.showBriefToast(
                                                    "Vitesse déverrouillée", 1_200L,
                                                )
                                            } else {
                                                speedBeforeBoost =
                                                    viewModel.uiState.value.speed
                                                longPressController =
                                                    if (PlayerUiPrefs.longPressSlideSpeed.value) {
                                                        dev.endlesssea.player.LongPressSpeedController(
                                                            baseSpeed = speedBeforeBoost,
                                                            initialSpeed = gestures.longPressSpeed,
                                                        )
                                                    } else {
                                                        null
                                                    }
                                                viewModel.engine.setTemporarySpeed(gestures.longPressSpeed)
                                                speedBoost = true
                                                speedBoostText = longPressController?.label()
                                                    ?: "Vitesse ×%.0f".format(gestures.longPressSpeed)
                                            }
                                        }
                                    }
                                }
                            },
                            onPress = {
                                try { tryAwaitRelease() } finally {
                                    if (speedBoost) {
                                        val controller = longPressController
                                        val release = controller?.releaseSpeed()
                                            ?: speedBeforeBoost
                                        viewModel.engine.setTemporarySpeed(release)
                                        if (controller?.locked == true) {
                                            lockedSpeed = release
                                            viewModel.showBriefToast(
                                                "Vitesse ×" +
                                                    dev.endlesssea.player.LongPressSpeedController
                                                        .trimSpeed(release) +
                                                    " verrouillée — appui long pour déverrouiller",
                                                1_800L,
                                            )
                                        }
                                        longPressController = null
                                        speedBoost = false
                                        speedBoostText = null
                                    }
                                }
                            },
                        )
                    } finally {
                        singleTap?.cancel()
                        if (speedBoost) {
                            viewModel.engine.setTemporarySpeed(
                                longPressController?.releaseSpeed() ?: speedBeforeBoost,
                            )
                            longPressController = null
                            speedBoost = false
                            speedBoostText = null
                        }
                    }
                }
            }.pointerInput(Unit) {
                val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val fourFingerTracker = dev.endlesssea.player.FourFingerTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    var dragStarted = false
                    var pinchStarted = false
                    var latestBrightness: Float? = null
                    val controller = dev.endlesssea.player.VolumeBrightnessGestureController(currentGestures)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (currentLocked) continue

                            // Tranche 14-N : quatre doigts (optionnel) ouvre
                            // la feuille « plus », une fois par geste.
                            if (PlayerUiPrefs.fourFingerMore.value &&
                                fourFingerTracker.onPointerCount(pressed.size)
                            ) {
                                moreSheetTab = 3
                            }
                            if (pressed.size >= 4 && PlayerUiPrefs.fourFingerMore.value) {
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            // Tranche 14-N : pendant l'appui long vitesse, le
                            // glisser vertical ajuste/verrouille la vitesse
                            // au lieu de luminosité/volume.
                            val slideController = longPressController
                            if (speedBoost && slideController != null &&
                                pressed.size == 1
                            ) {
                                val change = pressed.first()
                                val delta = change.positionChange()
                                if (delta.y != 0f) {
                                    val next = slideController.onSlide(
                                        delta.y,
                                        change.position.y / size.height.toFloat(),
                                    )
                                    if (next != null) {
                                        viewModel.engine.setTemporarySpeed(next)
                                    }
                                    speedBoostText = slideController.label()
                                }
                                change.consume()
                                continue
                            }

                            if (pressed.size >= 2 && currentPinchZoomOn) {
                                if (dragStarted) {
                                    controller.reset()
                                    dragStarted = false
                                    activeGesture = null
                                }
                                pinchStarted = true
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                pinchScale = (pinchScale * zoom).coerceIn(1f, currentGestures.maxPinchZoom)
                                if (pinchScale <= 1.01f) {
                                    panX = 0f; panY = 0f
                                } else {
                                    panX = (panX + pan.x).coerceIn(-currentPanLimits.width, currentPanLimits.width)
                                    panY = (panY + pan.y).coerceIn(-currentPanLimits.height, currentPanLimits.height)
                                }
                                event.changes.forEach { it.consume() }
                            } else if (pressed.size == 1 && !pinchStarted) {
                                val change = pressed.first()
                                val delta = change.positionChange()
                                if (!dragStarted) {
                                    val moved = (change.position - downPos).getDistance()
                                    // §es-096 : bandes de bord protégées.
                                    val inEdgeBand = PlayerUiPrefs.gestureZones()
                                        .inEdgeBand(downPos.y / size.height.toFloat())
                                    if (!inEdgeBand && moved > viewConfiguration.touchSlop) {
                                        dragStarted = true
                                        val initBrightness = resolveInitialBrightness(
                                            activity = playerActivity,
                                            sessionOverride = sessionBrightnessOverride,
                                            fallbackPercent = screenBrightness,
                                        )
                                        controller.startDrag(
                                            startX = downPos.x,
                                            surfaceWidth = size.width.toFloat(),
                                            surfaceHeight = size.height.toFloat(),
                                            currentPositionMs = viewModel.uiState.value.positionMs,
                                            durationMs = currentDurationMs,
                                            currentBrightness = initBrightness,
                                            currentVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC),
                                            maxVolume = maxVol,
                                        )
                                        val firstDelta = change.position - downPos
                                        val update = controller.onDrag(firstDelta.x, firstDelta.y, ::formatTime)
                                        update.brightness?.let { b ->
                                            latestBrightness = b
                                            sessionBrightnessOverride = b
                                            playerActivity?.window?.let { w ->
                                                w.attributes = w.attributes.apply { this.screenBrightness = b }
                                            }
                                        }
                                        update.volume?.let { v ->
                                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                                        }
                                        if (update.overlayText != null) activeGesture = update
                                        change.consume()
                                    }
                                } else if (delta.x != 0f || delta.y != 0f) {
                                    val update = controller.onDrag(delta.x, delta.y, ::formatTime)
                                    update.brightness?.let { b ->
                                        latestBrightness = b
                                        sessionBrightnessOverride = b
                                        playerActivity?.window?.let { w ->
                                            w.attributes = w.attributes.apply { this.screenBrightness = b }
                                        }
                                    }
                                    update.volume?.let { v ->
                                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                                    }
                                    if (update.overlayText != null) activeGesture = update
                                    change.consume()
                                }
                            }
                        }
                    } finally {
                        if (dragStarted) {
                            controller.endDrag()?.let(viewModel::seekToMs)
                            latestBrightness?.let { b ->
                                viewModel.setScreenBrightness((b * 100f).roundToInt().coerceIn(10, 100))
                            }
                        } else {
                            controller.reset()
                        }
                        fourFingerTracker.onPointerCount(0)
                        activeGesture = null
                    }
                }
            },
        )

        // Subtitles, Visualizer, Synced Lyrics & Danmaku overlays
        var cues by remember { mutableStateOf<List<Cue>>(emptyList()) }
        DisposableEffect(Unit) {
            val l = object : Player.Listener {
                override fun onCues(cueGroup: CueGroup) {
                    cues = cueGroup.cues
                    currentCueText = cueGroup.cues
                        .mapNotNull { it.text?.toString()?.trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString(" ")
                        .ifBlank { null }
                }
            }
            viewModel.engine.player.addListener(l)
            onDispose { viewModel.engine.player.removeListener(l) }
        }
        if (!resolvedBackend.subtitlesAndOsdDisabled && cues.isNotEmpty()) {
            val subtitleLayout = LocalSubtitleLayout.current
            // Tranche 14-N : placement au doigt (surcharge persistée,
            // sans écraser les réglages globaux de sous-titres).
            val subtitleDragOn by PlayerUiPrefs.subtitleDragEnabled.collectAsState()
            val subtitleBottomOverride by PlayerUiPrefs.subtitleBottomOverride.collectAsState()
            val subtitleScaleMult by PlayerUiPrefs.subtitleScaleMultiplier.collectAsState()
            val effectiveBottom = if (subtitleBottomOverride >= 0f) {
                subtitleBottomOverride
            } else {
                subtitleLayout.bottom
            }
            val effectiveScale = subtitleLayout.scale * subtitleScaleMult
            AndroidView(
                factory = { ctx ->
                    SubtitleView(ctx).apply {
                        setApplyEmbeddedStyles(false); setStyle(viewModel.engine.captionStyle())
                        setFractionalTextSize(0.0533f * effectiveScale); setBottomPaddingFraction(effectiveBottom)
                    }
                },
                update = { v ->
                    v.setStyle(viewModel.engine.captionStyle())
                    v.setFractionalTextSize(0.0533f * effectiveScale)
                    v.setBottomPaddingFraction(effectiveBottom); v.setCues(cues)
                },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .heightIn(min = 64.dp, max = 180.dp)
                    .padding(
                        bottom = if (isInPipMode) 6.dp else if (state.controlsVisible) 108.dp else 20.dp,
                    )
                    .then(
                        if (subtitleDragOn && !isInPipMode) {
                            Modifier.pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) break
                                        if (pressed.size >= 2) {
                                            val zoom = event.calculateZoom()
                                            if (zoom != 1f) {
                                                PlayerUiPrefs.setSubtitleScaleMultiplier(
                                                    dev.endlesssea.player.subtitleScaleAfterPinch(
                                                        PlayerUiPrefs.subtitleScaleMultiplier.value,
                                                        zoom,
                                                    ),
                                                )
                                            }
                                        } else {
                                            val change = pressed.first()
                                            val delta = change.positionChange()
                                            if (delta.y != 0f) {
                                                val current = PlayerUiPrefs
                                                    .subtitleBottomOverride.value
                                                    .takeIf { it >= 0f }
                                                    ?: subtitleLayout.bottom
                                                PlayerUiPrefs.setSubtitleBottomOverride(
                                                    dev.endlesssea.player.subtitleBottomAfterDrag(
                                                        current,
                                                        delta.y,
                                                        viewport.height.toFloat(),
                                                    ),
                                                )
                                            }
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        val secondarySubLine = secondarySubText
        // §es-104 : position du second sous-titre réglable (haut historique / bas).
        val secondaryAtBottom by PlayerUiPrefs.secondarySubAtBottom.collectAsState()
        if (!resolvedBackend.subtitlesAndOsdDisabled && !secondarySubLine.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .align(if (secondaryAtBottom) Alignment.BottomCenter else Alignment.TopCenter)
                    .padding(
                        top = if (secondaryAtBottom) 0.dp else if (state.controlsVisible) 88.dp else 24.dp,
                        bottom = if (secondaryAtBottom) (if (state.controlsVisible) 150.dp else 64.dp) else 0.dp,
                        start = 24.dp, end = 24.dp,
                    ),
                shape = RoundedCornerShape(10.dp), color = Color.Black.copy(alpha = 0.72f),
            ) { Text(secondarySubLine, color = Color.White, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) }
        }
        if (AudioVisualizerStyle.of(visStyleId) != AudioVisualizerStyle.OFF) {
            AudioVisualizerOverlay(AudioVisualizerStyle.of(visStyleId), isPlaying, Modifier.align(Alignment.BottomCenter).padding(bottom = if (state.controlsVisible) 128.dp else 32.dp))
        }
        if (showLyrics && selectedLyrics != null) {
            SyncedLyricsOverlay(selectedLyrics, state.positionMs, Modifier.align(Alignment.BottomCenter).padding(bottom = if (state.controlsVisible) 118.dp else 28.dp))
        }
        if (danmakuOn && danmakuComments.isNotEmpty()) {
            DanmakuOverlay(danmakuComments, state.positionMs, danmakuOpacity, Modifier.align(Alignment.TopStart))
        }

        // Low-battery (<15%) pause notification banner
        if (!isInPipMode) lowBatteryWarningPct?.let { pct ->
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 74.dp, start = 16.dp, end = 16.dp)
                    .testTag("player_low_battery_banner"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                tonalElevation = 4.dp,
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Batterie faible ($pct %) — Lecture mise en pause.",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    TextButton(
                        onClick = {
                            viewModel.dismissLowBatteryWarning()
                            viewModel.engine.play()
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) { Text("Reprendre") }
                    TextButton(
                        onClick = viewModel::dismissLowBatteryWarning,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) { Text("Fermer") }
                }
            }
        }

        // Flash overlays & rich Gesture HUD (side vertical meters + center seek scrub)
        PlayerSideSwipeHud(
            gesture = activeGesture,
            brightnessOnLeft = gestures.brightnessOnLeft,
        )
        if (activeGesture != null || speedBoostText != null) {
            PlayerGestureHud(
                gesture = activeGesture,
                speedBoostText = speedBoostText,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 84.dp),
            )
        } else {
            state.toast?.let { txt ->
                Surface(
                    Modifier.align(Alignment.TopCenter).padding(top = 88.dp),
                    shape = RoundedCornerShape(16.dp),
                    // §max13c : toast en matériau courant (lisible garanti).
                    color = dev.endlesssea.app.max13c.LocalPlayerMaterial.current
                        .let { spec ->
                            Color(0xFF0B111C).copy(alpha = maxOf(spec.baseAlpha, 0.85f))
                        },
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        Color.White.copy(
                            alpha = dev.endlesssea.app.max13c.LocalPlayerMaterial
                                .current.borderAlpha,
                        ),
                    ),
                ) {
                    Text(txt, color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp))
                }
            }
        }
        state.skipFlash?.let { flash ->
            val fwd = flash.startsWith("+")
            Box(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 120.dp), contentAlignment = if (fwd) Alignment.CenterEnd else Alignment.CenterStart) {
                Surface(shape = RoundedCornerShape(28.dp), color = Color.Black.copy(alpha = 0.6f)) {
                    Text(if (fwd) "$flash  ▶▶" else "◀◀  $flash", color = Color.White, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp))
                }
            }
        }
        // Tranche 14-N : pastille décodeur vivant (optionnelle).
        val decoderBadgeOn by PlayerUiPrefs.decoderBadge.collectAsState()
        if (decoderBadgeOn && !isInPipMode) {
            Surface(
                modifier = Modifier.align(Alignment.TopStart)
                    .padding(top = 84.dp, start = 12.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.62f),
            ) {
                Text(
                    engineStats.decoderLabel +
                        if (engineStats.skipSilenceArmed) {
                            " · silences raccourcis"
                        } else {
                            ""
                        },
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        communitySkipVisible(state.skipSegments, state.positionMs)?.takeIf { state.skipSettings.showButton }?.let { vis ->
            val cd = state.skipCountdown?.takeIf { state.activeSkip?.startMs == vis.startMs }
            Surface(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).clickable { viewModel.skipSegment(vis) },
                shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
            ) {
                Text(vis.type.actionLabel + (cd?.let { " · $it s" } ?: ""), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }

        // HUD Controls (Classic / Glass / Glossy + 8 Seekbar styles + 36 customizable buttons)
        val chapters = remember(state.skipSegments, state.durationMs, state.playlistIndex) { viewModel.media3Chapters() }
        val progressThick by viewModel.progressThickness.collectAsState()
        val progressRound by viewModel.progressRounded.collectAsState()
        val thumbSize by viewModel.seekThumb.collectAsState()
        val bufferThick by viewModel.seekBuffer.collectAsState()
        val hideThumb by viewModel.seekHideThumb.collectAsState()
        // §habillages-lecteur : on lisait `of(null)`, donc le choix persiste
        // dans les preferences n'etait jamais applique.
        val playerThemeId by viewModel.playerTheme.collectAsState()
        // §es-092 : surcharge dédiée pour les thèmes qu'AppPrefs migrerait.
        val themeOverride by PlayerUiPrefs.themeOverride.collectAsState()
        val activeTheme = ThemeProvider.of(themeOverride ?: playerThemeId)
        val seekbarAtTop by PlayerUiPrefs.seekbarAtTop.collectAsState()
        val toolsAtTop by PlayerUiPrefs.toolsAtTop.collectAsState()
        val dockCompact by PlayerUiPrefs.dockCompact.collectAsState()

        val sleepBadgeText = when {
            sleepTimerState.stopAtEndOfItem -> "Fin ép."
            sleepTimerState.active -> formatSleepRemaining(sleepTimerState.remainingMs)
            else -> ""
        }
        val controlsState = PlayerControlsState(
            title = state.title,
            subtitle = currentLink?.let { "${it.server} — ${it.quality.label}" } ?: "",
            playing = playbackRequested, locked = state.locked,
            positionMs = state.positionMs, durationMs = state.durationMs, bufferedPositionMs = state.bufferedPositionMs,
            dragFraction = slidingPos, speed = state.speed, zoomMode = zoomMode,
            manualZoom = pinchScale != 1f || panX != 0f || panY != 0f || state.videoScale != 1f || videoRotation != 0,
            hasPrev = state.hasPrev, hasNext = state.hasNext, hasLinks = state.links.isNotEmpty(),
            filterActive = a4kMode != "off" || state.filterPresetName != "none",
            statsVisible = state.statsVisible, skipLoading = state.skipLoading,
            megaSkipSeconds = state.megaSkipSeconds, skipSeconds = state.skipSeconds,
            megaSkipLeft = megaSide == "left", activeSkip = state.activeSkip,
            skipCountdown = state.skipCountdown, customSkips = state.skipButtons,
            progressThickness = progressThick, progressRounded = progressRound,
            thumbSize = thumbSize, bufferThickness = bufferThick, autoHideThumb = hideThumb,
            chapters = chapters,
            activeEngineLabel = resolvedBackend.actualEngineLabel +
                if (engineStats.gpuEffectsActive) " · effets GPU" else "",
            effectiveDecoderLabel = resolvedBackend.effectiveDecoder.confValue.ifBlank { "Auto" },
            hudOpacity = hudOpacity,
            hudCompactMode = hudCompactMode,
            persistentHud = persistentHud, hiddenButtons = hiddenButtons,
            abLoop = abLoop, bookmarks = bookmarks, mirrorH = mirrorH, flipV = flipV,
            danmakuEnabled = danmakuOn, ambientEnabled = ambientOn, flowActiveFps = flowActiveFps,
            thermalLabel = viewModel.thermalLabel,
            isCasting = isCasting, castDeviceName = activeCastDeviceName, abrEnabled = abrEnabled,
            batterySaverActive = batterySaverState.active,
            upscaleLabel = buildList {
                if (engineStats.gpuEffectsActive && engineStats.upscaleHeight > engineStats.height) {
                    add("${engineStats.upscaleHeight}p GPU")
                }
                if (engineStats.gpuEffectsActive && a4kMode != "off") {
                    add(Anime4KMode.of(a4kMode).label)
                }
            }.joinToString(" · "),
            sleepTimerActive = sleepTimerState.active,
            sleepTimerLabel = sleepBadgeText,
            audioBoostPercent = audioConfig.boostPercent,
            eqEnabled = audioConfig.eqEnabled,
            syncBarVisible = showLiveSyncBar,
            audioDelayMs = audioDelayMs,
            subtitleDelayMs = subtitleDelayMs,
            seekbarAtTop = seekbarAtTop,
            toolsAtTop = toolsAtTop,
            miniPlayerActive = miniMode,
            dockCompact = dockCompact,
            buffering = state.loading,
            pipSupported = context.packageManager.hasSystemFeature(
                android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE,
            ),
        )
        val controlsActions = PlayerControlsActions(
            onBack = onBack,
            onTogglePlay = viewModel::togglePlayback,
            onPrev = { viewModel.playQueueOffset(-1, viaQueuePolicy = true) },
            onNext = { viewModel.playQueueOffset(1, viaQueuePolicy = true) },
            onDrag = { slidingPos = it; interactionVersion++ },
            onDragFinished = { f -> viewModel.seekToFraction(f); slidingPos = null },
            onDragCancelled = { slidingPos = null },
            onJumpRelative = viewModel::jumpBy,
            onOpenQuality = { showQualityDialog = true },
            onOpenSubtitles = { showCcSheet = true },
            onOpenSubtitleStyle = { showSubtitleStyleDialog = true },
            onOpenAudio = { showAudioEqDialog = true },
            onOpenFraming = { pinchScale = (pinchScale * state.videoScale).coerceIn(1f, 3f); viewModel.setVideoScale(1f); showFramingDialog = true },
            onToggleLock = viewModel::toggleLock,
            onToggleOrientation = {
                val nextTarget = if (isCurrentlyLandscape) "portrait" else "landscape"
                sessionOrientationOverride = nextTarget
                playerActivity?.requestedOrientation = orientationToActivityInfo(
                    resolvePlayerOrientationMode(
                        preference = orientationPref,
                        sourceAspect = sourceAspect,
                        sessionOverride = nextTarget,
                    ),
                )
                viewModel.showBriefToast(
                    if (nextTarget == "portrait") "Orientation : Portrait" else "Orientation : Paysage",
                )
            },
            onCycleZoom = { viewModel.setPlayerFramingMode(nextFramingMode(zoomMode)); panX = 0f; panY = 0f },
            onCycleSpeed = { viewModel.setSpeed(SPEED_STEPS[(SPEED_STEPS.indexOf(state.speed) + 1) % SPEED_STEPS.size]) },
            onOpenSpeed = { showSpeedDialog = true },
            onOpenCast = { viewModel.refreshCastDevices(); showCastDialog = true },
            onOpenFilters = { moreSheetTab = 1 },
            onOpenDecoder = { moreSheetTab = 0 },
            onOpenChapters = { showChaptersDialog = true },
            onToggleStats = viewModel::toggleStats,
            onRefreshSkip = viewModel::refreshSkip,
            onOpenMore = { moreSheetTab = 0 },
            onOpenPlaylist = { showPlaylist = true },
            onMegaJump = { viewModel.megaJump(state.megaSkipSeconds) },
            onMegaHold = { showMegaPicker = true },
            onOpenSkipEditor = { showSkipDialog = true },
            onSkipSegment = viewModel::skipActive,
            onCustomSkip = viewModel::customSkip,
            onCaptureScreenshot = { viewModel.captureScreenshot(videoSurfaceRef, currentCueText) },
            onStepFrame = viewModel.engine::stepFrame,
            onSetLoopA = { viewModel.engine.setLoopA(); viewModel.showBriefToast("Point A défini") },
            onSetLoopB = { viewModel.engine.setLoopB(); viewModel.showBriefToast("Boucle A–B active") },
            onClearLoop = { viewModel.engine.clearAbLoop(); viewModel.showBriefToast("Boucle A–B arrêtée") },
            onAddBookmark = { viewModel.addBookmarkHere() },
            onToggleMirror = { viewModel.engine.setMirrorHorizontal(!mirrorH) },
            onToggleFlip = { viewModel.engine.setFlipVertical(!flipV) },
            onToggleDanmaku = { extra.setDanmakuEnabled(!danmakuOn) },
            onOpenButtonCustomizer = { showButtonCustomizer = true },
            onEnterPip = { (context as? PlayerActivity)?.enterPip(force = true) },
            onToggleBatterySaver = viewModel::toggleBatterySaver,
            onOpenSleepTimer = { showSleepDialog = true },
            onToggleQuickFitCrop = {
                val next = if (zoomMode == 1) 0 else 1
                viewModel.setPlayerFramingMode(next)
                pinchScale = 1f; panX = 0f; panY = 0f
                viewModel.showBriefToast(if (next == 1) "Recadrer plein écran" else "Ajuster à l'écran")
            },
            onToggleSyncBar = { showLiveSyncBar = !showLiveSyncBar },
            onToggleMiniPlayer = { miniMode = !miniMode },
            onOpenAutoSync = { showCcSheet = true },
        )

        AnimatedVisibility(
            visible = !isInPipMode && state.locked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
        ) {
            Surface(
                onClick = viewModel::toggleLock,
                shape = RoundedCornerShape(18.dp),
                color = Color(0xCC0D131E),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("player_unlock_btn"),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Default.LockOpen,
                        contentDescription = "Déverrouiller",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        "Déverrouiller",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        // La barre s'efface des qu'une feuille de reglages est ouverte : elle
        // n'a plus de raison d'etre visible derriere, et elle debordait sous
        // les panneaux. `anyModalOpen` couvre toutes les feuilles et boites de
        // dialogue du lecteur (reglages, pistes, episodes, qualite, vitesse...).
        val hudVisible = !isInPipMode && !miniMode && state.controlsVisible && !state.locked && !anyModalOpen
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            activeTheme.TopControls(controlsState, controlsActions, Modifier)
        }
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            activeTheme.CenterControls(controlsState, controlsActions, Modifier)
        }
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            activeTheme.BottomControls(controlsState, controlsActions, Modifier)
        }

        // Verrouillé : le retour système ne doit pas fermer le lecteur.
        BackHandler(enabled = state.locked && !isInPipMode) {
            viewModel.showBriefToast("Lecteur verrouillé — déverrouillez pour quitter")
        }
        // Retour système en mini-lecteur = naviguer en PiP, pas fermer.
        // Tranche 14-N : seulement si le PiP automatique arrière est actif.
        val pipAutoBack by PlayerUiPrefs.pipAutoBack.collectAsState()
        BackHandler(
            enabled = pipAutoBack && dev.endlesssea.player.shouldEnterPipForNavigation(
                miniMode = miniMode,
                isInPipMode = isInPipMode,
                sdkInt = android.os.Build.VERSION.SDK_INT,
                hasError = state.error != null,
            ),
        ) {
            (context as? PlayerActivity)?.enterPip(force = true)
        }
        if (miniMode && !isInPipMode) {
            // §es-097 : fenêtre mini déplaçable (glisser), lecture/pause,
            // agrandir, fermer. Le PiP système reste inchangé.
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCC0A0E17),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, Color.White.copy(alpha = 0.25f),
                ),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            miniOffsetX = (miniOffsetX + drag.x)
                                .coerceIn(-viewport.width * 0.55f, 0f)
                            miniOffsetY = (miniOffsetY + drag.y)
                                .coerceIn(-viewport.height * 0.55f, 0f)
                        }
                    }
                    .testTag("player_mini_player"),
            ) {
                Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = viewModel::togglePlayback) {
                        Text(if (playbackRequested) "Pause" else "Lecture")
                    }
                    TextButton(onClick = { miniMode = false }) { Text(t("Agrandir")) }
                    // §mini-lecteur-navigation : PiP système = mini-lecteur
                    // survivant à la navigation dans l'application.
                    TextButton(
                        onClick = { (context as? PlayerActivity)?.enterPip(force = true) },
                        modifier = Modifier.testTag("player_mini_navigate"),
                    ) { Text(t("Naviguer")) }
                    TextButton(onClick = onBack) { Text(t("Fermer")) }
                }
            }
        }
        stillWatchingPromptAt?.let { shownAt ->
            var remaining by remember(shownAt) {
                mutableIntStateOf(dev.endlesssea.player.StillWatching.COUNTDOWN_SEC)
            }
            LaunchedEffect(shownAt) {
                while (remaining > 0) {
                    delay(1_000L)
                    remaining = dev.endlesssea.player.StillWatching.remainingSec(
                        shownAt, SystemClock.elapsedRealtime(),
                    )
                }
                // Sans réponse : on reste en pause, on ne ferme rien.
                stillWatchingPromptAt = null
                viewModel.resetAutoAdvanceCount()
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xE60A0E17),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                ),
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
                    .testTag("player_still_watching"),
            ) {
                Column(
                    Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        t("Vous regardez toujours ?"),
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        t("Pause automatique dans") + " $remaining s",
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = {
                            stillWatchingPromptAt = null
                            viewModel.resetAutoAdvanceCount()
                            viewModel.engine.play()
                        }) { Text(t("Continuer")) }
                        OutlinedButton(onClick = {
                            stillWatchingPromptAt = null
                            viewModel.resetAutoAdvanceCount()
                        }) { Text(t("Rester en pause")) }
                    }
                }
            }
        }
        if (state.loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EsLoadingIndicator() }
        state.error?.let { err ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(err, color = Color.White, maxLines = 6, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp).heightIn(max = 160.dp).verticalScroll(rememberScrollState()))
                    if (!isInPipMode) {
                        // Toujours une action de récupération, pas seulement
                        // « Retour » : réessayer, changer de source, ou
                        // relancer l'épisode suivant selon le cas.
                        if (err.startsWith("Reprise impossible")) {
                            TextButton(onClick = viewModel::retryRecovery) { Text(t("Réessayer")) }
                        } else if (state.nextEpisodeRetryAvailable) {
                            TextButton(onClick = viewModel::retryNextEpisode) { Text(t("Réessayer l'épisode suivant")) }
                        } else if (state.links.isNotEmpty()) {
                            TextButton(onClick = viewModel::retryCurrentPlayback) { Text(t("Réessayer")) }
                            if (state.links.size > 1) {
                                TextButton(onClick = viewModel::playNextSource) { Text(t("Source suivante")) }
                            }
                        }
                        TextButton(onClick = onBack) { Text(t("Retour")) }
                    }
                }
            }
        }
        if (!isInPipMode && state.statsVisible) {
            PlayerStatsOverlay(
                stats = engineStats, positionMs = state.positionMs, durationMs = state.durationMs,
                speed = state.speed, segmented = state.skipSegments.size, thermalLabel = viewModel.thermalLabel,
                activeA4k = Anime4KMode.of(a4kMode).label, activeFlowFps = flowActiveFps,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 96.dp),
            )
        }
        AnimatedVisibility(
            visible = !isInPipMode && showLiveSyncBar && !state.locked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = if (state.controlsVisible) 76.dp else 14.dp, start = 14.dp, end = 14.dp),
        ) {
            LiveSyncMiniBar(
                audioDelayMs = audioDelayMs,
                subtitleDelayMs = subtitleDelayMs,
                onShiftAudio = viewModel::shiftAudioDelay,
                onResetAudio = viewModel::resetAudioDelay,
                onShiftSubtitle = viewModel::shiftSubtitle,
                onResetSubtitle = viewModel::resetSubtitleDelay,
                onClose = { showLiveSyncBar = false },
            )
        }

        if (!isInPipMode && showSpeedDialog) {
            PlayerSpeedOverlay(
                viewModel = viewModel,
                currentSpeed = state.speed,
                onSelectSpeed = viewModel::setSpeed,
                onDismiss = { showSpeedDialog = false },
            )
        }
    }

    if (!isInPipMode) {
        moreSheetTab?.let { tab ->
            PlayerSettingsHubSheet(
                viewModel = viewModel, initialTab = tab, videoRotation = videoRotation,
                onRotationRestored = { videoRotation = it },
                onOpenButtonCustomizer = { showButtonCustomizer = true },
                onCaptureScreenshot = { viewModel.captureScreenshot(videoSurfaceRef, currentCueText) },
                onOpenFraming = { pinchScale = (pinchScale * state.videoScale).coerceIn(1f, 3f); viewModel.setVideoScale(1f); showFramingDialog = true },
                onOpenSubtitleStyle = { showSubtitleStyleDialog = true },
                onOpenPlaylist = { showPlaylist = true },
                onOpenSkipEditor = { showSkipDialog = true },
                onOpenMegaPicker = { showMegaPicker = true },
                onOpenQuality = { moreSheetTab = null; showQualityDialog = true },
                onOpenExternalPlayer = {
                    currentLink?.let { link ->
                        viewModel.engine.pause()
                        when (openKind(link.url, link.streamType)) {
                            OpenKind.PLAYER -> {
                                // §es-107 : départ mémorisé, retour interprété.
                                // Position lue sur le lecteur (l'état UI peut
                                // avoir jusqu'à 500 ms de retard).
                                val departurePos = viewModel.engine.player.currentPosition
                                    .coerceAtLeast(0L)
                                externalDeparturePos = departurePos
                                externalDepartureDur = state.durationMs
                                externalDepartureAt = SystemClock.elapsedRealtime()
                                dev.endlesssea.player.ExternalPlayerLaunch.spec(
                                    link.url, link.streamType, link.headers, link.subtitles,
                                ).warnings.firstOrNull()?.let { warning ->
                                    Toast.makeText(context, warning, Toast.LENGTH_LONG).show()
                                }
                                val intent = externalPlayerIntent(
                                    context, link, departurePos, state.title,
                                )
                                if (intent == null) {
                                    externalDeparturePos = null
                                    Toast.makeText(
                                        context,
                                        "Aucun lecteur externe compatible trouvé.",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                } else {
                                    runCatching {
                                        externalPlayerLauncher.launch(
                                            Intent.createChooser(
                                                intent, "Choisir un lecteur vidéo",
                                            ),
                                        )
                                    }.onFailure {
                                        externalDeparturePos = null
                                        Toast.makeText(
                                            context,
                                            "Aucun lecteur externe compatible trouvé.",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            }
                            else -> if (!viewExternal(context, link.url)) Toast.makeText(context, "Aucune application compatible.", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onDismiss = { moreSheetTab = null },
            )
        }
        if (showCcSheet) {
            PlayerSubtitlesSheet(
                viewModel = viewModel,
                onExportSidecar = { trk, hdrs -> pendingSubtitleExport = trk to hdrs; subtitleSavePicker.launch(subtitleExportFileName(state.title, trk)) },
                onOpenSubtitleStyle = { showSubtitleStyleDialog = true },
                onDismiss = { showCcSheet = false },
            )
        }
        if (showSubtitleStyleDialog) {
            PlayerSubtitleStyleDialog(
                viewModel = viewModel,
                onDismiss = { showSubtitleStyleDialog = false },
            )
        }
        if (showPlaylist) {
            ActivePlaylistSheet(
                viewModel = viewModel,
                state = state,
                onDismiss = { showPlaylist = false },
            )
        }
        if (showMegaPicker) {
            MegaSkipPickerDialog(
                initialSeconds = state.megaSkipSeconds,
                onConfirm = { viewModel.setMegaSkipFromHold(it); showMegaPicker = false },
                onDismiss = { showMegaPicker = false },
                megaSide = megaSide,
                onSideChange = viewModel::setMegaSkipSide,
            )
        }
        if (showSkipDialog) {
            CustomSkipDialog(
                buttons = state.skipButtons,
                onAdd = viewModel::addSkipButton,
                onUpdate = viewModel::updateSkipButton,
                onDelete = viewModel::deleteSkipButton,
                megaSkipSeconds = state.megaSkipSeconds,
                onEditMegaSkip = { showSkipDialog = false; showMegaPicker = true },
            ) { showSkipDialog = false }
        }
        if (showQualityDialog && state.links.isNotEmpty()) {
            PlayerQualityDialog(
                state = state,
                abrEnabled = abrEnabled,
                bandwidthEstimateLabel = engineStats.bandwidthEstimateLabel,
                measuredHeight = engineStats.height,
                onToggleAbr = viewModel::setAdaptiveBitrateEnabled,
                onSwitchQuality = viewModel::switchQuality,
            ) { showQualityDialog = false }
        }
        if (showCastDialog) {
            ActivePlayerCastDialog(
                viewModel = viewModel,
                onDismiss = {
                    viewModel.stopCastDiscovery()
                    showCastDialog = false
                },
            )
        }
        if (showChaptersDialog) {
            PlayerChaptersSheet(
                chapters = remember(state.skipSegments, state.durationMs, state.playlistIndex) {
                    viewModel.media3Chapters()
                },
                onSeek = viewModel.engine::seekTo,
                onDismiss = { showChaptersDialog = false },
                bookmarks = bookmarks,
                positionMs = state.positionMs,
                onAddBookmark = { viewModel.addBookmarkHere() },
                onRemoveBookmark = { viewModel.removeBookmark(it) },
            )
        }
        if (showButtonCustomizer) ButtonCustomizerDialog(viewModel) { showButtonCustomizer = false }
        if (showAudioEqDialog) {
            PlayerAudioEqualizerDialog(
                viewModel = viewModel,
                onOpenFullAudioSheet = { moreSheetTab = 2 },
                onDismiss = { showAudioEqDialog = false },
            )
        }
        if (showSleepDialog) {
            PlayerSleepTimerDialog(
                viewModel = viewModel,
                onDismiss = { showSleepDialog = false },
            )
        }
        if (showFramingDialog) {
            PlayerFramingDialog(
                zoomMode = zoomMode, pinchScale = pinchScale, panX = panX, panY = panY, panLimits = panLimits, videoRotation = videoRotation,
                onSetZoomMode = { viewModel.setPlayerFramingMode(it); pinchScale = 1f; panX = 0f; panY = 0f; viewModel.setVideoScale(1f) },
                onSetPinchScale = { pinchScale = it }, onSetPan = { x, y -> panX = x; panY = y }, onSetRotation = { videoRotation = it },
                onReset = { viewModel.setPlayerFramingMode(0); pinchScale = 1f; panX = 0f; panY = 0f; videoRotation = 0; viewModel.setVideoScale(1f) },
                onDismiss = { showFramingDialog = false },
            )
        }
    }
}

@Composable
private fun ActiveAmbientBackdrop(
    viewModel: PlayerViewModel,
    isPlaying: Boolean,
    positionMs: Long,
) {
    val extra = viewModel.extra
    val style by extra.ambientStyle.collectAsState()
    val profile by extra.ambientProfile.collectAsState()
    val batterySaver by extra.ambientBatterySaver.collectAsState()
    val intensity by extra.ambientIntensity.collectAsState()
    val saturation by extra.ambientSaturation.collectAsState()
    val spread by extra.ambientSpread.collectAsState()
    val blur by extra.ambientBlur.collectAsState()
    AmbientBackdropOverlay(
        config = AmbientConfig(
            enabled = true,
            style = AmbientStyle.of(style),
            profile = AmbientProfile.of(profile),
            batterySaver = batterySaver,
            intensity = intensity,
            saturationBoost = saturation,
            spread = spread,
            blurStrength = blur,
        ),
        isPlaying = isPlaying,
        positionMs = positionMs,
    )
}

@Composable
private fun ActivePlaylistSheet(
    viewModel: PlayerViewModel,
    state: PlayerUiState,
    onDismiss: () -> Unit,
) {
    val shuffle by PlayerUiPrefs.queueShuffle.collectAsState()
    val repeatAll by PlayerUiPrefs.queueRepeatAll.collectAsState()
    PlaylistSheet(
        state = state,
        onDismiss = onDismiss,
        onSelect = { viewModel.playPlaylistIndex(it); onDismiss() },
        shuffle = shuffle,
        repeatAll = repeatAll,
        onShuffleChange = viewModel::setQueueShuffle,
        onRepeatAllChange = viewModel::setQueueRepeatAll,
    )
}

/**
 * Isole les états de découverte Cast, qui peuvent évoluer rapidement, du
 * grand scope de composition du lecteur. Ils ne sont observés que pendant
 * l'ouverture effective du dialogue.
 */
@Composable
private fun ActivePlayerCastDialog(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    val devices by viewModel.castDevices.collectAsState()
    val isCasting by viewModel.isCasting.collectAsState()
    val sdkAvailable by viewModel.castSdkAvailable.collectAsState()
    val activeDeviceName by viewModel.activeCastDeviceName.collectAsState()
    val statusMessage by viewModel.castStatusMessage.collectAsState()
    PlayerCastDialog(
        devices = devices,
        isCasting = isCasting,
        sdkAvailable = sdkAvailable,
        activeDeviceName = activeDeviceName,
        statusMessage = statusMessage,
        onSelectDevice = viewModel::selectCastDevice,
        onCastCurrent = viewModel::castCurrentMedia,
        onDisconnect = viewModel::stopCasting,
        onRefresh = viewModel::refreshCastDevices,
        onDismiss = onDismiss,
    )
}

/**
 * §es-107 : intent lecteur externe avec position de départ et demande de
 * retour (extras MX Player / génériques). Le résultat est interprété par
 * [dev.endlesssea.player.ExternalPlaybackReturn]: position rapportée si
 * le lecteur la renvoie, estimation honnête sinon.
 */
private fun externalPlayerIntent(
    context: Context,
    link: VideoLink,
    startPositionMs: Long,
    title: String,
): Intent? {
    val spec = dev.endlesssea.player.ExternalPlayerLaunch.spec(
        url = link.url, streamType = link.streamType,
        headers = link.headers, subtitles = link.subtitles,
    )
    if (!spec.launchable) return null
    val sourceUri = runCatching { Uri.parse(link.url) }.getOrNull() ?: return null
    val targetUri = if (sourceUri.scheme == "file") {
        runCatching {
            FileProvider.getUriForFile(
                context, "dev.endlesssea.fileprovider", File(sourceUri.path.orEmpty()),
            )
        }.getOrNull() ?: return null
    } else sourceUri
    val mime = context.contentResolver.getType(targetUri)
        ?.takeIf { it != "application/octet-stream" } ?: spec.mimeType
    return Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(targetUri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = ClipData.newRawUri("Vidéo", targetUri)
        putExtra("position", startPositionMs.coerceAtLeast(0L))
        putExtra("return_result", true)
        if (title.isNotBlank()) putExtra("title", title)
        // En-têtes HTTP du lien (Referer/UA/cookies) : sans eux, beaucoup
        // de sources répondent 403 dans le lecteur externe. Deux formes
        // comprises par les lecteurs courants, assainies par la spec.
        if (spec.headersArray.isNotEmpty()) {
            putExtra("headers", spec.headersArray.toTypedArray())
        }
        spec.httpHeaderFields?.let { putExtra("http-header-fields", it) }
        if (spec.subtitleUrls.isNotEmpty()) {
            putExtra("subs", spec.subtitleUrls.map { Uri.parse(it) }.toTypedArray())
            putExtra("subs.name", spec.subtitleNames.toTypedArray())
        }
    }
}

private fun orientationToActivityInfo(mode: PlayerOrientationMode): Int = when (mode) {
    PlayerOrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
    PlayerOrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    PlayerOrientationMode.LANDSCAPE,
    PlayerOrientationMode.VIDEO,
    -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
}

private fun resolveInitialBrightness(
    activity: Activity?,
    sessionOverride: Float?,
    fallbackPercent: Int,
): Float {
    if (sessionOverride != null && sessionOverride.isFinite() && sessionOverride > 0f) {
        return sessionOverride.coerceIn(0.01f, 1f)
    }
    val winBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
    if (winBrightness.isFinite() && winBrightness > 0f) {
        return winBrightness.coerceIn(0.01f, 1f)
    }
    val sysBrightness = runCatching {
        activity?.contentResolver?.let { cr ->
            Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, -1)
        } ?: -1
    }.getOrDefault(-1)
    if (sysBrightness >= 0) {
        return (sysBrightness / 255f).coerceIn(0.01f, 1f)
    }
    return (fallbackPercent / 100f).coerceIn(0.01f, 1f)
}

@Composable
private fun LiveSyncMiniBar(
    audioDelayMs: Long,
    subtitleDelayMs: Long,
    onShiftAudio: (Long) -> Unit,
    onResetAudio: () -> Unit,
    onShiftSubtitle: (Long) -> Unit,
    onResetSubtitle: () -> Unit,
    onClose: () -> Unit,
) {
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    val currentDelay = if (activeTab == 0) subtitleDelayMs else audioDelayMs
    val shiftAction = if (activeTab == 0) onShiftSubtitle else onShiftAudio
    val resetAction = if (activeTab == 0) onResetSubtitle else onResetAudio

    Surface(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .testTag("player_live_sync_bar"),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xD90A101B),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        shadowElevation = 10.dp,
    ) {
        Box {
            if (Build.VERSION.SDK_INT >= 31) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.14f))
                        .blur(18.dp),
                )
            }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Default.Sync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        label = {
                            Text(
                                "Sous-titres (%+d ms)".format(subtitleDelayMs),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("sync_bar_tab_sub"),
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        label = {
                            Text(
                                "Audio (%+d ms)".format(audioDelayMs),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("sync_bar_tab_audio"),
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("sync_bar_close_btn"),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Fermer la barre de synchro",
                            tint = Color.White,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(-500L to "−500", -100L to "−100").forEach { (delta, label) ->
                        FilledTonalButton(
                            onClick = { shiftAction(delta) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) { Text("$label ms") }
                    }
                    OutlinedButton(
                        onClick = resetAction,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("sync_bar_reset_btn"),
                    ) {
                        Text(if (currentDelay == 0L) "0 ms" else "%+d ms".format(currentDelay))
                    }
                    listOf(100L to "+100", 500L to "+500").forEach { (delta, label) ->
                        FilledTonalButton(
                            onClick = { shiftAction(delta) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) { Text("$label ms") }
                    }
                }
            }
        }
    }
}


