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
import androidx.lifecycle.lifecycleScope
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
import dev.endlesssea.app.ui.player.themes.*
import dev.endlesssea.app.ui.player.themes.fmtTime as formatTime
import dev.endlesssea.app.ui.theme.EndlessSeaTheme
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
        viewModel.attachSession()
        setContent {
            val motionEnabled by prefs.enableAnimation.collectAsState()
            val toolOrder by viewModel.playerToolOrder.collectAsState()
            val themeConfig by themeManager.themeConfig.collectAsState()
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
            CompositionLocalProvider(
                LocalPlayerToolOrder provides PlayerToolOrder.parse(toolOrder),
                LocalSubtitleLayout provides SubtitleLayout(subScale, subBottom / 100f, subBg, subTextColor),
            ) {
                EndlessSeaTheme(
                    themeConfig = themeConfig,
                    animationsEnabled = motionEnabled,
                ) {
                    PlayerScreen(
                        viewModel = viewModel,
                        isInPipMode = isInPipMode,
                        onBack = {
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            finish()
                        },
                    )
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
        runCatching { setPictureInPictureParams(buildPipParams()) }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(): PictureInPictureParams {
        val (rw, rh) = computePipAspectRatio(pipWidth, pipHeight)
        val actions = listOf(
            createPipRemoteAction(
                requestCode = 1,
                action = PipRemoteActionType.SKIP_BACK,
                iconRes = android.R.drawable.ic_media_rew,
                title = "Reculer de $pipSkipSec s",
            ),
            createPipRemoteAction(
                requestCode = 2,
                action = PipRemoteActionType.PLAY_PAUSE,
                iconRes = if (pipPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                title = if (pipPlaying) "Pause" else "Lecture",
            ),
            createPipRemoteAction(
                requestCode = 3,
                action = PipRemoteActionType.SKIP_FORWARD,
                iconRes = android.R.drawable.ic_media_ff,
                title = "Avancer de $pipSkipSec s",
            ),
        )
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(rw, rh))
            .setActions(actions)
        pipSourceRect?.takeIf { !it.isEmpty && it.width() > 0 && it.height() > 0 }?.let {
            builder.setSourceRectHint(it)
        }
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setAutoEnterEnabled(shouldAutoEnterPip(pipAutoEnabled, pipPlaying, pipHasError))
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
        pipPlaying = viewModel.engine.playbackRequested.value
        pipAutoEnabled = prefs.pipEnabled.value
        pipHasError = viewModel.uiState.value.error != null
        pipSkipSec = viewModel.uiState.value.skipSeconds.coerceAtLeast(1)
        val size = viewModel.engine.player.videoSize
        if (size.width > 0 && size.height > 0) {
            pipWidth = size.width
            pipHeight = size.height
        }
        if (!force && !shouldAutoEnterPip(pipAutoEnabled, pipPlaying, pipHasError)) return
        runCatching { enterPictureInPictureMode(buildPipParams()) }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        viewModel.showControls(!isInPictureInPictureMode)
        if (!isInPictureInPictureMode) hideSystemBars()
    }

    override fun onPause() {
        super.onPause()
        if (Build.VERSION.SDK_INT >= 26 && (isInPictureInPictureMode || isInPipMode)) return
        viewModel.engine.pause()
        lifecycleScope.launch { viewModel.persistPosition() }
    }

    override fun onStop() {
        super.onStop()
        val activePip = Build.VERSION.SDK_INT >= 26 && (isInPictureInPictureMode || isInPipMode)
        if (shouldPausePlaybackOnStop(activePip, isChangingConfigurations)) {
            viewModel.engine.pause()
            lifecycleScope.launch { viewModel.persistPosition() }
        }
    }

    override fun onDestroy() {
        if (pipReceiverRegistered) {
            runCatching { unregisterReceiver(pipActionReceiver) }
            pipReceiverRegistered = false
        }
        mediaSession?.release()
        mediaSession = null
        if (isFinishing) viewModel.clearRecoverySession()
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
    val ambientStyle by extra.ambientStyle.collectAsState()
    val ambientProfile by extra.ambientProfile.collectAsState()
    val ambientBattery by extra.ambientBatterySaver.collectAsState()
    val ambientInt by extra.ambientIntensity.collectAsState()
    val ambientSat by extra.ambientSaturation.collectAsState()
    val ambientSpread by extra.ambientSpread.collectAsState()
    val ambientBlur by extra.ambientBlur.collectAsState()
    val a4kMode by extra.anime4kMode.collectAsState()
    val flowOn by extra.flowEnabled.collectAsState()
    val flowFps by extra.flowTargetFps.collectAsState()
    val visStyleId by extra.audioVisualizerStyle.collectAsState()
    val showLyrics by extra.showLyricsOverlay.collectAsState()
    val lowBatteryWarningPct by viewModel.lowBatteryWarningPercent.collectAsState()
    val castDevices by viewModel.castDevices.collectAsState()
    val isCasting by viewModel.isCasting.collectAsState()
    val castSdkAvailable by viewModel.castSdkAvailable.collectAsState()
    val activeCastDeviceName by viewModel.activeCastDeviceName.collectAsState()
    val castStatusMessage by viewModel.castStatusMessage.collectAsState()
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
    var showExternalPlayerDialog by remember { mutableStateOf(false) }
    var showLiveSyncBar by remember { mutableStateOf(false) }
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

    val anyModalOpen = moreSheetTab != null || showCcSheet || showPlaylist || showQualityDialog ||
        showChaptersDialog || showFramingDialog || showSkipDialog || showMegaPicker ||
        showButtonCustomizer || showSpeedDialog || showCastDialog || showAudioEqDialog ||
        showSleepDialog || showSubtitleStyleDialog || showExternalPlayerDialog
    LaunchedEffect(anyModalOpen, isInPipMode) {
        if (!anyModalOpen && !isInPipMode) {
            (context as? PlayerActivity)?.reapplyImmersiveBars()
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
    val flowActiveFps = if (flowOn) PlayerFlowConfig(true, flowFps).effectiveTargetFps(engineStats.displayRefreshHz) else 0
    LaunchedEffect(engineStats.frameRate, autoFrameRate, flowActiveFps, videoSurfaceRef) {
        val act = context as? Activity ?: return@LaunchedEffect
        @Suppress("DEPRECATION")
        val refreshHz = if (Build.VERSION.SDK_INT >= 30) act.display?.refreshRate ?: 60f else act.windowManager?.defaultDisplay?.refreshRate ?: 60f
        viewModel.engine.reportDisplayRefreshHz(refreshHz)
        val sv = videoSurfaceRef as? android.view.SurfaceView
        if (sv != null && sv.holder.surface.isValid) {
            val targetFps = when {
                flowActiveFps > 0 -> flowActiveFps.toFloat()
                autoFrameRate && engineStats.frameRate > 1f -> engineStats.frameRate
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
    val gestures = GestureConfig(
        skipSeconds = state.skipSeconds,
        brightnessOnLeft = !swapVB,
        pinchZoomEnabled = pinchZoomOn,
        doubleTapLeft = TapAction.of(dtLeft, TapAction.SEEK),
        doubleTapCenter = TapAction.of(dtCenter, TapAction.PLAY_PAUSE),
        doubleTapRight = TapAction.of(dtRight, TapAction.SEEK),
        holdAction = HoldAction.of(holdPref, HoldAction.SPEED),
    )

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
                            showSubtitleStyleDialog = false; showExternalPlayerDialog = false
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
        Box(Modifier.fillMaxSize().onSizeChanged { viewport = it }.clipToBounds()) {
            if (ambientOn) {
                AmbientBackdropOverlay(
                    config = AmbientConfig(
                        enabled = true,
                        style = AmbientStyle.of(ambientStyle),
                        profile = AmbientProfile.of(ambientProfile),
                        batterySaver = ambientBattery,
                        intensity = ambientInt,
                        saturationBoost = ambientSat,
                        spread = ambientSpread,
                        blurStrength = ambientBlur,
                    ),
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
                                    val side = when { frac < 0.34f -> -1; frac > 0.66f -> 1; else -> 0 }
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
                                            TapAction.SEEK -> if (side != 0) viewModel.jumpBy(side * state.skipSeconds)
                                            TapAction.PLAY_PAUSE -> viewModel.togglePlayPause()
                                            TapAction.EPISODE -> {
                                                val target = state.playlistIndex + (if (side == -1) -1 else 1)
                                                if (target in state.playlist.indices) viewModel.playPlaylistIndex(target)
                                            }
                                            TapAction.SCREENSHOT -> viewModel.captureScreenshot(videoSurfaceRef)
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
                                        HoldAction.SCREENSHOT -> viewModel.captureScreenshot(videoSurfaceRef)
                                        HoldAction.SPEED -> {
                                            speedBeforeBoost = exo.playbackParameters.speed
                                            viewModel.engine.setTemporarySpeed(gestures.longPressSpeed)
                                            speedBoost = true
                                            speedBoostText = "Vitesse ×%.0f".format(gestures.longPressSpeed)
                                        }
                                    }
                                }
                            },
                            onPress = {
                                try { tryAwaitRelease() } finally {
                                    if (speedBoost) {
                                        viewModel.engine.setTemporarySpeed(speedBeforeBoost)
                                        speedBoost = false
                                        speedBoostText = null
                                    }
                                }
                            },
                        )
                    } finally {
                        singleTap?.cancel()
                        if (speedBoost) {
                            viewModel.engine.setTemporarySpeed(speedBeforeBoost)
                            speedBoost = false
                            speedBoostText = null
                        }
                    }
                }
            }.pointerInput(Unit) {
                val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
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
                                    if (moved > viewConfiguration.touchSlop) {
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
                            controller.endDrag()?.let(exo::seekTo)
                            latestBrightness?.let { b ->
                                viewModel.setScreenBrightness((b * 100f).roundToInt().coerceIn(10, 100))
                            }
                        } else {
                            controller.reset()
                        }
                        if (speedBoost) {
                            viewModel.engine.setTemporarySpeed(speedBeforeBoost)
                            speedBoost = false
                            speedBoostText = null
                        }
                        activeGesture = null
                    }
                }
            },
        )

        // Subtitles, Visualizer, Synced Lyrics & Danmaku overlays
        var cues by remember { mutableStateOf<List<Cue>>(emptyList()) }
        DisposableEffect(Unit) {
            val l = object : Player.Listener { override fun onCues(cueGroup: CueGroup) { cues = cueGroup.cues } }
            viewModel.engine.player.addListener(l)
            onDispose { viewModel.engine.player.removeListener(l) }
        }
        if (!resolvedBackend.subtitlesAndOsdDisabled && cues.isNotEmpty()) {
            val subtitleLayout = LocalSubtitleLayout.current
            AndroidView(
                factory = { ctx ->
                    SubtitleView(ctx).apply {
                        setApplyEmbeddedStyles(false); setStyle(viewModel.engine.captionStyle())
                        setFractionalTextSize(0.0533f * subtitleLayout.scale); setBottomPaddingFraction(subtitleLayout.bottom)
                    }
                },
                update = { v ->
                    v.setStyle(viewModel.engine.captionStyle())
                    v.setFractionalTextSize(0.0533f * subtitleLayout.scale)
                    v.setBottomPaddingFraction(subtitleLayout.bottom); v.setCues(cues)
                },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(
                    bottom = if (isInPipMode) 6.dp else if (state.controlsVisible) 108.dp else 20.dp,
                ),
            )
        }
        val secondarySubLine = secondarySubText
        if (!resolvedBackend.subtitlesAndOsdDisabled && !secondarySubLine.isNullOrBlank()) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = if (state.controlsVisible) 88.dp else 24.dp, start = 24.dp, end = 24.dp),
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
                    color = Color(0xCC0A0E17),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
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
        communitySkipVisible(state.skipSegments, state.positionMs)?.takeIf { state.skipSettings.showButton }?.let { vis ->
            val cd = state.skipCountdown?.takeIf { state.activeSkip?.startMs == vis.startMs }
            Surface(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).clickable { viewModel.skipSegment(vis) },
                shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
            ) {
                Text(vis.type.actionLabel + (cd?.let { " · $it s" } ?: " ⏭"), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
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
        val activeTheme = ThemeProvider.of(playerThemeId)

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
            activeEngineLabel = if (resolvedBackend.activeEngine == PlaybackEngineChoice.NATIVE) "Media3 natif" else "Media3 GPU",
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
        )
        val controlsActions = PlayerControlsActions(
            onBack = onBack,
            onTogglePlay = viewModel::togglePlayback,
            onPrev = { viewModel.playQueueOffset(-1) },
            onNext = { viewModel.playQueueOffset(1) },
            onDrag = { slidingPos = it; interactionVersion++ },
            onDragFinished = { f -> exo.seekTo((f * state.durationMs.coerceAtLeast(1L)).toLong()); slidingPos = null },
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
            onCaptureScreenshot = { viewModel.captureScreenshot(videoSurfaceRef) },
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
        val hudVisible = !isInPipMode && state.controlsVisible && !state.locked && !anyModalOpen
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

        if (state.loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EsLoadingIndicator() }
        state.error?.let { err ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(err, color = Color.White, maxLines = 6, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp).heightIn(max = 160.dp).verticalScroll(rememberScrollState()))
                    if (err.startsWith("Reprise impossible")) TextButton(onClick = viewModel::retryRecovery) { Text(t("Réessayer")) }
                    TextButton(onClick = onBack) { Text(t("Retour")) }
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
                onCaptureScreenshot = { viewModel.captureScreenshot(videoSurfaceRef) },
                onOpenFraming = { pinchScale = (pinchScale * state.videoScale).coerceIn(1f, 3f); viewModel.setVideoScale(1f); showFramingDialog = true },
                onOpenSubtitleStyle = { showSubtitleStyleDialog = true },
                onOpenPlaylist = { showPlaylist = true },
                onOpenSkipEditor = { showSkipDialog = true },
                onOpenMegaPicker = { showMegaPicker = true },
                onOpenExternalPlayer = {
                    if (currentLink != null) showExternalPlayerDialog = true
                    else Toast.makeText(context, "Aucun flux actif.", Toast.LENGTH_SHORT).show()
                },
                onDismiss = { moreSheetTab = null },
            )
        }
        if (showExternalPlayerDialog) {
            val link = currentLink
            val targets = remember(link?.url) { link?.let { externalPlayerTargets(context, it) }.orEmpty() }
            AlertDialog(
                onDismissRequest = { showExternalPlayerDialog = false },
                title = { Text("Choisir un lecteur") },
                text = {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "Chaque entrée lance une application de lecture réellement distincte. Les en-têtes du flux sont transmis quand l'application les accepte.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (targets.isEmpty()) {
                            Text("Aucun autre lecteur vidéo compatible n'est installé.")
                        } else {
                            targets.forEach { target ->
                                FilledTonalButton(
                                    onClick = {
                                        link?.let {
                                            viewModel.engine.pause()
                                            openWithExternalPlayer(context, it, target.packageName)
                                        }
                                        showExternalPlayerDialog = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text(target.label) }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            link?.let {
                                viewModel.engine.pause()
                                openWithExternalPlayer(context, it)
                            }
                            showExternalPlayerDialog = false
                        },
                        enabled = link != null,
                    ) { Text("Sélecteur système") }
                },
                dismissButton = { TextButton(onClick = { showExternalPlayerDialog = false }) { Text("Annuler") } },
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
        if (showPlaylist) PlaylistSheet(state, onDismiss = { showPlaylist = false }, onSelect = { viewModel.playPlaylistIndex(it); showPlaylist = false })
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
            PlayerCastDialog(
                devices = castDevices,
                isCasting = isCasting,
                sdkAvailable = castSdkAvailable,
                activeDeviceName = activeCastDeviceName,
                statusMessage = castStatusMessage,
                onSelectDevice = viewModel::selectCastDevice,
                onCastCurrent = viewModel::castCurrentMedia,
                onDisconnect = viewModel::stopCasting,
                onRefresh = viewModel::refreshCastDevices,
                onDismiss = {
                    viewModel.stopCastDiscovery()
                    showCastDialog = false
                },
            )
        }
        if (showChaptersDialog) PlayerChaptersSheet(remember(state.skipSegments, state.durationMs, state.playlistIndex) { viewModel.media3Chapters() }, viewModel.engine::seekTo) { showChaptersDialog = false }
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

private data class ExternalPlayerTarget(val packageName: String, val label: String)

private fun externalPlayerTargets(context: Context, link: VideoLink): List<ExternalPlayerTarget> {
    val intent = externalPlayerIntent(context, link) ?: return emptyList()
    return context.packageManager.queryIntentActivities(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        .asSequence()
        .filter { it.activityInfo.packageName != context.packageName }
        .map { ExternalPlayerTarget(it.activityInfo.packageName, it.loadLabel(context.packageManager).toString()) }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
        .toList()
}

private fun externalPlayerIntent(context: Context, link: VideoLink): Intent? {
    val sourceUri = runCatching { Uri.parse(link.url) }.getOrNull() ?: return null
    val targetUri = if (sourceUri.scheme == "file") {
        runCatching { FileProvider.getUriForFile(context, "dev.endlesssea.fileprovider", File(sourceUri.path.orEmpty())) }.getOrNull() ?: return null
    } else sourceUri
    val ext = targetUri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
    val mime = context.contentResolver.getType(targetUri) ?: when (ext) { "m3u8" -> "application/vnd.apple.mpegurl"; "mpd" -> "application/dash+xml"; else -> "video/*" }
    return Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(targetUri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = ClipData.newRawUri("Vidéo", targetUri)
        if (link.headers.isNotEmpty()) {
            putExtra(android.provider.Browser.EXTRA_HEADERS, Bundle().apply {
                link.headers.forEach { (name, value) -> putString(name, value) }
            })
        }
    }
}

private fun openWithExternalPlayer(context: Context, link: VideoLink, packageName: String? = null) {
    val intent = externalPlayerIntent(context, link) ?: return
    packageName?.let(intent::setPackage)
    val launched = runCatching {
        context.startActivity(if (packageName == null) Intent.createChooser(intent, "Choisir un lecteur vidéo") else intent)
    }.isSuccess
    if (!launched) Toast.makeText(context, "Ce lecteur ne peut pas ouvrir ce flux.", Toast.LENGTH_LONG).show()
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


