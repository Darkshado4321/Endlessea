@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.endlesssea.app.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Rational
import android.view.LayoutInflater
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.OptIn as AndroidOptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
import dev.endlesssea.app.ui.details.OpenKind
import dev.endlesssea.app.ui.details.openKind
import dev.endlesssea.app.ui.details.viewExternal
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

data class SubtitleLayout(val scale: Float = 1f, val bottom: Float = 0.10f)
val LocalSubtitleLayout = staticCompositionLocalOf { SubtitleLayout() }

private val SPEED_STEPS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

@AndroidEntryPoint
class PlayerActivity : ComponentActivity() {
    private val viewModel: PlayerViewModel by viewModels()
    @Inject lateinit var prefs: AppPrefs
    @Inject lateinit var themeManager: dev.endlesssea.app.ui.theme.ThemeManager
    private var mediaSession: androidx.media3.session.MediaSession? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideSystemBars()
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

            LaunchedEffect(subScale, subBg) {
                val alpha = (subBg / 100f * 255).toInt().coerceIn(0, 255)
                viewModel.setSubtitleStyle(
                    SubtitleStyle(
                        textScale = subScale,
                        backgroundColor = (alpha shl 24) or 0x000000,
                        foregroundColor = 0xFFFFFFFF.toInt(),
                        outlineColor = 0xFF000000.toInt(),
                    ),
                )
            }
            CompositionLocalProvider(
                LocalPlayerToolOrder provides PlayerToolOrder.parse(toolOrder),
                LocalSubtitleLayout provides SubtitleLayout(subScale, subBottom / 100f),
            ) {
                EndlessSeaTheme(
                    themeConfig = themeConfig,
                    animationsEnabled = motionEnabled,
                ) {
                    PlayerScreen(
                        viewModel = viewModel,
                        onBack = {
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            finish()
                        },
                    )
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= 26 && prefs.pipEnabled.value && viewModel.engine.player.isPlaying) {
            enterPip()
        }
    }

    fun enterPip() {
        if (Build.VERSION.SDK_INT < 26 || !prefs.pipEnabled.value) return
        val size = viewModel.engine.player.videoSize
        val width = size.width.takeIf { it > 0 } ?: 16
        val height = size.height.takeIf { it > 0 } ?: 9
        val ratio = Rational(width, height)
        val safe = if (ratio.toFloat() in 0.42f..2.4f) ratio else Rational(16, 9)
        val builder = PictureInPictureParams.Builder().setAspectRatio(safe)
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setAutoEnterEnabled(true)
        }
        enterPictureInPictureMode(builder.build())
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        viewModel.showControls(!isInPictureInPictureMode)
        if (!isInPictureInPictureMode) hideSystemBars()
    }

    override fun onPause() {
        super.onPause()
        if (Build.VERSION.SDK_INT >= 26 && isInPictureInPictureMode) return
        viewModel.engine.pause()
        lifecycleScope.launch { viewModel.persistPosition() }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        if (isFinishing) viewModel.clearRecoverySession()
        super.onDestroy()
    }

    override fun onResume() { super.onResume(); hideSystemBars() }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN
            )
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }
}

@AndroidOptIn(UnstableApi::class)
@Composable
fun PlayerScreen(viewModel: PlayerViewModel, onBack: () -> Unit) {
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
    LaunchedEffect(screenBrightness) {
        (context as? Activity)?.window?.let { w -> w.attributes = w.attributes.apply { this.screenBrightness = screenBrightness / 100f } }
    }

    val anyModalOpen = moreSheetTab != null || showCcSheet || showPlaylist || showQualityDialog ||
        showChaptersDialog || showFramingDialog || showSkipDialog || showMegaPicker ||
        showButtonCustomizer || showSpeedDialog || showCastDialog
    LaunchedEffect(state.controlsVisible, isPlaying, state.locked, persistentHud, hudAutoHideSec, anyModalOpen, slidingPos, interactionVersion) {
        if (!persistentHud && state.controlsVisible && isPlaying && !state.locked && !anyModalOpen && slidingPos == null) {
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
    val gestures = GestureConfig(skipSeconds = state.skipSeconds, brightnessOnLeft = !swapVB, pinchZoomEnabled = pinchZoomOn)

    Box(
        Modifier.fillMaxSize().background(Color.Black).consumeWindowInsets(WindowInsets.systemBars).pointerInput(Unit) {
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
                        }
                    },
                    update = { v ->
                        if (v.player !== viewModel.engine.player) v.player = viewModel.engine.player
                        videoSurfaceRef = v.videoSurfaceView
                    },
                    onRelease = { it.player = null; videoSurfaceRef = null },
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

        if (pinchZoomOn) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    pinchScale = (pinchScale * zoom).coerceIn(1f, gestures.maxPinchZoom)
                    if (pinchScale <= 1.01f) { panX = 0f; panY = 0f }
                    else {
                        panX = (panX + pan.x).coerceIn(-currentPanLimits.width, currentPanLimits.width)
                        panY = (panY + pan.y).coerceIn(-currentPanLimits.height, currentPanLimits.height)
                    }
                }
            })
        }

        // Gesture layer (tap, double tap, long press, horizontal seek, vertical bright/vol)
        val playerActivity = context as? Activity
        val exo = viewModel.engine.player
        var activeGesture by remember { mutableStateOf<dev.endlesssea.player.DragGestureUpdate?>(null) }
        var speedBoostText by remember { mutableStateOf<String?>(null) }
        var speedBoost by remember { mutableStateOf(false) }
        var speedBeforeBoost by remember { mutableFloatStateOf(1f) }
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
                                    if (burst && side == 0) viewModel.togglePlayPause()
                                    else if (burst) viewModel.jumpBy(side * state.skipSeconds)
                                    else singleTap = launch {
                                        delay(viewConfiguration.doubleTapTimeoutMillis); taps.reset(); viewModel.toggleControls()
                                    }
                                }
                            },
                            onLongPress = {
                                singleTap?.cancel(); taps.reset()
                                if (!state.locked) {
                                    speedBeforeBoost = exo.playbackParameters.speed
                                    viewModel.engine.setTemporarySpeed(gestures.longPressSpeed)
                                    speedBoost = true
                                    speedBoostText = "Vitesse ×%.0f".format(gestures.longPressSpeed)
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
            }.pointerInput(state.locked, state.durationMs, gestures) {
                val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val gestureController = dev.endlesssea.player.VolumeBrightnessGestureController(gestures)
                detectDragGestures(
                    onDragStart = { start ->
                        gestureController.startDrag(
                            startX = start.x,
                            surfaceWidth = size.width.toFloat(),
                            surfaceHeight = size.height.toFloat(),
                            currentPositionMs = viewModel.uiState.value.positionMs,
                            durationMs = state.durationMs,
                            currentBrightness = playerActivity?.window?.attributes?.screenBrightness ?: 0.5f,
                            currentVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC),
                            maxVolume = maxVol,
                        )
                    },
                    onDrag = { _, amount ->
                        if (state.locked) return@detectDragGestures
                        val update = gestureController.onDrag(amount.x, amount.y, ::formatTime)
                        update.brightness?.let { b ->
                            playerActivity?.window?.let { w -> w.attributes = w.attributes.apply { this.screenBrightness = b } }
                        }
                        update.volume?.let { v ->
                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                        }
                        if (update.overlayText != null) {
                            activeGesture = update
                        }
                    },
                    onDragEnd = {
                        gestureController.endDrag()?.let(exo::seekTo)
                        if (speedBoost) { viewModel.engine.setTemporarySpeed(speedBeforeBoost); speedBoost = false; speedBoostText = null }
                        activeGesture = null
                    },
                    onDragCancel = {
                        gestureController.reset()
                        if (speedBoost) { viewModel.engine.setTemporarySpeed(speedBeforeBoost); speedBoost = false; speedBoostText = null }
                        activeGesture = null
                    },
                )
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
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = if (state.controlsVisible) 108.dp else 20.dp),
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
        lowBatteryWarningPct?.let { pct ->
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

        // Flash overlays & rich Gesture HUD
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
        val activeTheme = ThemeProvider.of(null)

        if (state.controlsVisible || state.locked) {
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
                activeEngineLabel = if (resolvedBackend.activeEngine == PlaybackEngineChoice.NATIVE) "Media3 natif" else "Lecteur avancé",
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
                onOpenAudio = { moreSheetTab = 2 },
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
                onEnterPip = { (context as? PlayerActivity)?.enterPip() },
                onToggleBatterySaver = viewModel::toggleBatterySaver,
            )
            if (state.locked) {
                Box(Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    SkinIconButton(Icons.Default.LockOpen, "Déverrouiller", viewModel::toggleLock, size = 48, background = Color.Black.copy(alpha = 0.6f))
                }
            } else {
                activeTheme.TopControls(controlsState, controlsActions, Modifier.align(Alignment.TopStart))
                activeTheme.CenterControls(controlsState, controlsActions, Modifier.align(Alignment.Center))
                activeTheme.BottomControls(controlsState, controlsActions, Modifier.align(Alignment.BottomCenter))
            }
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
        if (state.statsVisible) {
            PlayerStatsOverlay(
                stats = engineStats, positionMs = state.positionMs, durationMs = state.durationMs,
                speed = state.speed, segmented = state.skipSegments.size, thermalLabel = viewModel.thermalLabel,
                activeA4k = Anime4KMode.of(a4kMode).label, activeFlowFps = flowActiveFps,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 96.dp),
            )
        }
    }

    moreSheetTab?.let { tab ->
        PlayerSettingsHubSheet(
            viewModel = viewModel, initialTab = tab, videoRotation = videoRotation,
            onRotationRestored = { videoRotation = it },
            onOpenButtonCustomizer = { showButtonCustomizer = true },
            onCaptureScreenshot = { viewModel.captureScreenshot(videoSurfaceRef) },
            onOpenFraming = { pinchScale = (pinchScale * state.videoScale).coerceIn(1f, 3f); viewModel.setVideoScale(1f); showFramingDialog = true },
            onOpenPlaylist = { showPlaylist = true },
            onOpenSkipEditor = { showSkipDialog = true },
            onOpenMegaPicker = { showMegaPicker = true },
            onOpenExternalPlayer = {
                currentLink?.let { link ->
                    viewModel.engine.pause()
                    when (openKind(link.url, link.streamType)) {
                        OpenKind.PLAYER -> openWithExternalPlayer(context, link)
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
            onDismiss = { showCcSheet = false },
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
            onToggleAbr = viewModel::setAdaptiveBitrateEnabled,
            onSwitchQuality = viewModel::switchQuality,
        ) { showQualityDialog = false }
    }
    if (showSpeedDialog) {
        PlayerSpeedDialog(
            currentSpeed = state.speed,
            onSelectSpeed = viewModel::setSpeed,
            onDismiss = { showSpeedDialog = false },
        )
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

private fun openWithExternalPlayer(context: Context, link: VideoLink) {
    val sourceUri = runCatching { Uri.parse(link.url) }.getOrNull() ?: return
    val targetUri = if (sourceUri.scheme == "file") {
        runCatching { FileProvider.getUriForFile(context, "dev.endlesssea.fileprovider", File(sourceUri.path.orEmpty())) }.getOrNull() ?: return
    } else sourceUri
    val ext = targetUri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
    val mime = context.contentResolver.getType(targetUri) ?: when (ext) { "m3u8" -> "application/vnd.apple.mpegurl"; "mpd" -> "application/dash+xml"; else -> "video/*" }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(targetUri, mime); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = ClipData.newRawUri("Vidéo", targetUri)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Choisir un lecteur vidéo")) }
        .onFailure { Toast.makeText(context, "Aucun lecteur externe compatible trouvé.", Toast.LENGTH_LONG).show() }
}

private fun orientationToActivityInfo(mode: PlayerOrientationMode): Int = when (mode) {
    PlayerOrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
    PlayerOrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    PlayerOrientationMode.LANDSCAPE,
    PlayerOrientationMode.VIDEO,
    -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
}

