package dev.endlesssea.app.ui.player

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import dev.endlesssea.app.ui.player.themes.fmtTime as formatTime
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.launch
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.player.themes.PlayerControlsActions
import dev.endlesssea.app.ui.player.themes.PlayerControlsState
import dev.endlesssea.app.ui.player.themes.ThemeProvider
import androidx.compose.ui.viewinterop.AndroidView
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import dev.endlesssea.app.ui.theme.EndlessSeaTheme

data class SubtitleLayout(val scale: Float = 1f, val bottom: Float = 0.10f)

val LocalSubtitleLayout = androidx.compose.runtime.staticCompositionLocalOf { SubtitleLayout() }

@AndroidEntryPoint
class PlayerActivity : ComponentActivity() {

    private val viewModel: PlayerViewModel by viewModels()

    @Inject lateinit var prefs: dev.endlesssea.app.di.AppPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // §plein-ecran : la barre d'état (heure) et la barre de navigation
        // gênaient la vidéo — immersion totale, elles ne reviennent qu'au
        // balayage et se recachent toutes seules.
        hideSystemBars()
        // §orientation-lecteur : horizontal par défaut, modifiable (bouton rotation + réglage)
        requestedOrientation = if (prefs.playerOrientation.value == "portrait") {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        viewModel.attachSession()
        setContent {
            val motionEnabled by prefs.enableAnimation.collectAsState()
            val toolOrder by viewModel.playerToolOrder.collectAsState()
            val themeMode by prefs.themeMode.collectAsState()
            val accentName by prefs.accent.collectAsState()
            val paletteId by prefs.palette.collectAsState()
            val fontId by prefs.fontId.collectAsState()
            val uiBrightness by prefs.uiBrightness.collectAsState()
            val textOutline by prefs.textOutline.collectAsState()
            val subScale by prefs.subScale.collectAsState()
            val subBg by prefs.subBgAlpha.collectAsState()
            val subBottom by prefs.subBottom.collectAsState()
            androidx.compose.runtime.LaunchedEffect(subScale, subBg) {
                val alpha = (subBg / 100f * 255).toInt().coerceIn(0, 255)
                viewModel.setSubtitleStyle(
                    dev.endlesssea.player.SubtitleStyle(
                        textScale = subScale,
                        backgroundColor = (alpha shl 24) or 0x000000,
                        foregroundColor = 0xFFFFFFFF.toInt(),
                        outlineColor = 0xFF000000.toInt(),
                    ),
                )
            }
            androidx.compose.runtime.CompositionLocalProvider(
                dev.endlesssea.app.ui.player.themes.LocalPlayerToolOrder provides
                    dev.endlesssea.app.ui.player.themes.PlayerToolOrder.parse(toolOrder),
                LocalSubtitleLayout provides SubtitleLayout(subScale, subBottom / 100f),
            ) {
                EndlessSeaTheme(
                    animationsEnabled = motionEnabled,
                    themeMode = themeMode,
                    accentArgb = dev.endlesssea.app.di.AppPrefs.ACCENTS[accentName] ?: 0xFFB9C1FF,
                    uiBrightness = uiBrightness,
                    textOutline = textOutline,
                    fontId = fontId,
                    paletteId = paletteId,
                ) {
                    PlayerScreen(viewModel = viewModel, onBack = { finish() })
                }
            }
        }
    }

    private var enteringPip = false

    fun enterPip() {
        if (android.os.Build.VERSION.SDK_INT < 26 || !prefs.pipEnabled.value) return
        val size = viewModel.engine.player.videoSize
        val width = size.width.takeIf { it > 0 } ?: 16
        val height = size.height.takeIf { it > 0 } ?: 9
        val ratio = android.util.Rational(width, height)
        val safe = if (ratio.toFloat() in 0.42f..2.4f) ratio else android.util.Rational(16, 9)
        enteringPip = true
        enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().setAspectRatio(safe).build())
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Picture-in-picture stays manual. Leaving the app must not shrink the video.
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        enteringPip = isInPictureInPictureMode
        viewModel.showControls(!isInPictureInPictureMode)
        if (!isInPictureInPictureMode) hideSystemBars()
    }

    override fun onPause() {
        super.onPause()
        if (android.os.Build.VERSION.SDK_INT >= 26 && isInPictureInPictureMode) return
        viewModel.engine.pause()
        lifecycleScope.launch { viewModel.persistPosition() }
    }

    override fun onDestroy() {
        if (isFinishing) viewModel.clearRecoverySession()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        val controller = androidx.core.view.WindowCompat
            .getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat
            .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.decorView.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
            )
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams
                    .LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }
}

private val SPEED_STEPS = listOf(0.5f, 1f, 1.25f, 1.5f, 2f)

private val BUILTIN_PRESETS = listOf(
    VideoFilterPreset("Aucun", 0f, 0f, 0f),
    VideoFilterPreset("Qualité+", 8f, 12f, 0f),
    VideoFilterPreset("Cinéma", -4f, -8f, 4f),
    VideoFilterPreset("Nuit douce", -12f, 0f, 0f),
    // §couleurs-lecteur : demande « noir et blanc, vibrant, viv anime, autres »
    VideoFilterPreset("Noir & blanc", 0f, -100f, 0f),
    VideoFilterPreset("N&B doux", -4f, -85f, 0f),
    VideoFilterPreset("Vibrant", 4f, 40f, 0f),
    VideoFilterPreset("Anime vif", 6f, 55f, 4f),
    VideoFilterPreset("Pastel", 8f, -25f, 0f),
    VideoFilterPreset("Sepia rétro", 2f, -35f, 18f),
    VideoFilterPreset("Sombre", -14f, 10f, 0f),
    VideoFilterPreset("Froid", 0f, 8f, -14f),
    VideoFilterPreset("Chaud", 2f, 6f, 14f),
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@kotlin.OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)
@Composable
fun PlayerScreen(viewModel: PlayerViewModel, onBack: () -> Unit) {
    val toolOrder by viewModel.playerToolOrder.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val currentLink = state.links.getOrNull(state.currentLinkIndex)
    val renderMode by viewModel.videoRender.collectAsState()
    val isPlaying by viewModel.engine.isPlaying.collectAsState()
    val playbackRequested by viewModel.engine.playbackRequested.collectAsState()
    val subtitleTracks by viewModel.engine.availableSubtitles.collectAsState()
    val audioTracks by viewModel.engine.availableAudio.collectAsState()

    val context = LocalContext.current
    val playerScope = androidx.compose.runtime.rememberCoroutineScope()
    // §sous-titres : ouverture d'un .srt/.vtt depuis le téléphone
    val subFilePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.engine.addExternalSubtitle(uri.toString(), "Fichier local")
        }
    }
    var showCcDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var showImageSheet by remember { mutableStateOf(false) }
    var showDecoderDialog by remember { mutableStateOf(false) }
    var showChaptersDialog by remember { mutableStateOf(false) }
    /** §sheet-plus : panneau « Plus » (minuterie de veille + filtres vidéo). */
    var showMoreSheet by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }
    var interactionVersion by remember { mutableIntStateOf(0) }
    val resolvedBackend by viewModel.resolvedBackend.collectAsState()
    val secondarySubTrack by viewModel.secondarySubtitleTrack.collectAsState()
    val secondarySubText by viewModel.secondarySubtitleText.collectAsState()
    val chapters = remember(state.skipSegments, state.durationMs, state.playlistIndex) { viewModel.media3Chapters() }
    // §sous-titres : recherche en ligne + ouverture d'un fichier local
    var showSubSearch by remember { mutableStateOf(false) }
    var subQuery by remember { mutableStateOf("") }
    var subLoading by remember { mutableStateOf(false) }
    var subResults by remember {
        androidx.compose.runtime.mutableStateOf<List<OnlineSubtitle>>(emptyList())
    }
    var pendingSubtitleExport by remember {
        mutableStateOf<Pair<dev.endlesssea.extensions.api.model.SubtitleTrack, Map<String, String>>?>(null)
    }
    val subtitleSavePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain"),
    ) { destination ->
        val pending = pendingSubtitleExport
        pendingSubtitleExport = null
        if (destination != null && pending != null) {
            playerScope.launch {
                val result = exportSidecarSubtitle(context, pending.first, pending.second, destination)
                val message = result.fold(
                    onSuccess = { "Sous-titre enregistré sans la vidéo." },
                    onFailure = { "Téléchargement du sous-titre impossible : ${it.message ?: "erreur réseau"}" },
                )
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    var slidingPos by remember { mutableStateOf<Float?>(null) }
    // §cadrage-video : transformation graphique, le lecteur n'est pas reconstruit.
    val zoomMode by viewModel.playerFramingMode.collectAsState()
    var videoRotation by remember { mutableStateOf(0) }
    var showFramingDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var landscapeNow by remember { mutableStateOf(true) } // bascule visuelle §orientation-lecteur
    /** §megaskip : éditeur des boutons de saut personnalisés (CRUD hors-ligne). */
    var showSkipDialog by remember { mutableStateOf(false) }
    var showMegaPicker by remember { mutableStateOf(false) }
    /** §gestes-lecteur : pincer pour zoomer (1×–3×) + déplacement à deux doigts. */
    var pinchScale by remember { mutableStateOf(1f) }
    var panX by remember { mutableStateOf(0f) }
    var panY by remember { mutableStateOf(0f) }
    var viewport by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1,1)) }
    val sourceAspect by viewModel.engine.sourceAspect.collectAsState()
    val displayScale = dev.endlesssea.player.videoDisplayScale(
        viewport.width.toFloat().coerceAtLeast(1f), viewport.height.toFloat().coerceAtLeast(1f),
        sourceAspect, zoomMode,
    )
    val panLimits = dev.endlesssea.player.videoPanLimits(viewport.width.toFloat(), viewport.height.toFloat(),
        sourceAspect, zoomMode, pinchScale * state.videoScale)
    LaunchedEffect(state.playlistIndex) {
        pinchScale = 1f
        panX = 0f
        panY = 0f
        videoRotation = 0
    }
    LaunchedEffect(panLimits) {
        panX = panX.coerceIn(-panLimits.width, panLimits.width)
        panY = panY.coerceIn(-panLimits.height, panLimits.height)
    }
    val currentPanLimits by androidx.compose.runtime.rememberUpdatedState(panLimits)
    val openFraming: () -> Unit = {
        pinchScale = (pinchScale * state.videoScale).coerceIn(1f,3f)
        viewModel.setVideoScale(1f)
        showFramingDialog = true
    }

    val screenBrightness by viewModel.screenBrightness.collectAsState()
    LaunchedEffect(screenBrightness) {
        (context as? android.app.Activity)?.window?.let { window ->
            window.attributes = window.attributes.apply { this.screenBrightness = screenBrightness / 100f }
        }
    }
    val megaSide by viewModel.megaSkipSide.collectAsState()
    val progressThickness by viewModel.progressThickness.collectAsState()
    val progressRounded by viewModel.progressRounded.collectAsState()
    // §megaskip : segments en ligne + boutons personnalisés + stats
    val pinchZoomOn by viewModel.pinchZoomEnabled.collectAsState()
    val swapVB by viewModel.swapVolumeBrightness.collectAsState()
    // §gestes-lecteur (conversation 2) : seuils, pas et options des gestes
    // regroupés dans une configuration unique (plus de nombres magiques).
    val gestures = dev.endlesssea.player.GestureConfig(
        skipSeconds = state.skipSeconds,
        brightnessOnLeft = !swapVB,
        pinchZoomEnabled = pinchZoomOn,
    )
    val engineStats by viewModel.engineStats.collectAsState()
    // §theme-lecteur : chaque habillage change VRAIMENT la mise en page —
    // épaisseur et forme de la barre, voile du bas, taille du bouton central.
    val thumbSize by viewModel.seekThumb.collectAsState()
    val bufferThickness by viewModel.seekBuffer.collectAsState()
    val hideThumb by viewModel.seekHideThumb.collectAsState()
    LaunchedEffect(state.controlsVisible, isPlaying, state.locked, showMoreSheet, showPlaylist,
        showCcDialog, showAudioDialog, showFilterDialog, showQualityDialog, showSkipDialog,
        showImageSheet, showDecoderDialog, showChaptersDialog, slidingPos, interactionVersion) {
        if (state.controlsVisible && isPlaying && !state.locked && !showMoreSheet && !showPlaylist &&
            !showCcDialog && !showAudioDialog && !showFilterDialog && !showQualityDialog && !showSkipDialog &&
            !showImageSheet && !showDecoderDialog && !showChaptersDialog && slidingPos == null) {
            kotlinx.coroutines.delay(3_000)
            viewModel.showControls(false)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .consumeWindowInsets(WindowInsets.systemBars)
            .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (event.changes.any { it.pressed }) interactionVersion++
            }
        }
    }) {
        // Le mode FIT reste fixe : changer resizeMode recrée la surface et renvoie la lecture au début.
        // Ajuster, recadrer, étirer et les ratios passent par l'échelle du calque.
        Box(Modifier.fillMaxSize().onSizeChanged { viewport = it }.clipToBounds()) {
            if (zoomMode == 3) {
                VideoFramingBackdrop(
                    thumbnailUrl = state.playlist.getOrNull(state.playlistIndex)?.thumbnailUrl,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val autoFrameRate by viewModel.autoFrameRate.collectAsState()
            var playerSurfaceView by remember { mutableStateOf<android.view.SurfaceView?>(null) }
            LaunchedEffect(engineStats.frameRate, autoFrameRate, renderMode, playerSurfaceView) {
                val act = context as? android.app.Activity ?: return@LaunchedEffect
                @Suppress("DEPRECATION")
                val refreshHz = if (android.os.Build.VERSION.SDK_INT >= 30) {
                    act.display?.refreshRate ?: 60f
                } else {
                    act.windowManager?.defaultDisplay?.refreshRate ?: 60f
                }
                viewModel.engine.reportDisplayRefreshHz(refreshHz)
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    val fps = engineStats.frameRate
                    val sv = playerSurfaceView
                    if (sv != null && sv.holder.surface.isValid && autoFrameRate && fps > 1f) {
                        runCatching {
                            sv.holder.surface.setFrameRate(
                                fps,
                                android.view.Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                                android.view.Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS,
                            )
                        }
                    }
                }
            }
            androidx.compose.runtime.key(renderMode) {
                AndroidView(
                    factory = { ctx ->
                        (android.view.LayoutInflater.from(ctx).inflate(
                            if (renderMode == "surface") dev.endlesssea.app.R.layout.player_video_surface
                            else dev.endlesssea.app.R.layout.player_video_texture,
                            null, false,
                        ) as androidx.media3.ui.PlayerView).apply {
                            player = viewModel.engine.player
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            subtitleView?.visibility = android.view.View.GONE
                            resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                            playerSurfaceView = videoSurfaceView as? android.view.SurfaceView
                        }
                    },
                    update = { videoView ->
                        if (videoView.player !== viewModel.engine.player) videoView.player = viewModel.engine.player
                        if (videoView.resizeMode != androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                            videoView.resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        playerSurfaceView = videoView.videoSurfaceView as? android.view.SurfaceView
                    },
                    onRelease = {
                        it.player = null
                        playerSurfaceView = null
                    },
                    modifier = Modifier.fillMaxSize().graphicsLayer(
                        scaleX = displayScale.scaleX * pinchScale * state.videoScale,
                        scaleY = displayScale.scaleY * pinchScale * state.videoScale,
                        rotationZ = videoRotation.toFloat(),
                        translationX = panX.coerceIn(-panLimits.width, panLimits.width),
                        translationY = panY.coerceIn(-panLimits.height, panLimits.height),
                    ),
                )
            }
        }
        // §gestes-lecteur : pincement (zoom 1×–3×) + déplacement à deux doigts.
        if (pinchZoomOn) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            pinchScale = (pinchScale * zoom).coerceIn(1f, gestures.maxPinchZoom)
                            if (pinchScale <= 1.01f) {
                                // Retour au cadre normal : on recentre.
                                panX = 0f; panY = 0f
                            } else {
                                panX = (panX + pan.x).coerceIn(-currentPanLimits.width,currentPanLimits.width)
                                panY = (panY + pan.y).coerceIn(-currentPanLimits.height,currentPanLimits.height)
                            }
                        }
                    },
            )
        }

        // ---- §gestes-lecteur (façon mpv-android) :
        // tap = contrôles · double-tap gauche/droite = ±skip · long-press = vitesse ×2
        // (restaurée au relâchement) · glisser horizontal = seek avec aperçu ·
        // glisser vertical = luminosité à gauche / volume à droite.
        val playerCtx = androidx.compose.ui.platform.LocalContext.current
        val playerActivity = playerCtx as? android.app.Activity
        val exo = viewModel.engine.player
        var gestureOverlay by remember { mutableStateOf<String?>(null) }
        var gestureSeq by remember { mutableStateOf(0) }
        var speedBoost by remember { mutableStateOf(false) }
        var speedBeforeBoost by remember { mutableStateOf(1f) }
        fun flash(text: String) { gestureOverlay = text; gestureSeq += 1 }
        LaunchedEffect(gestureSeq) {
            val seq = gestureSeq
            if (gestureOverlay != null && !speedBoost) {
                kotlinx.coroutines.delay(1_200)
                if (gestureSeq == seq) gestureOverlay = null
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(state.skipSeconds, state.locked) {
                    kotlinx.coroutines.coroutineScope {
                        val taps = dev.endlesssea.player.SeekTapSequence(viewConfiguration.doubleTapTimeoutMillis, gestures.doubleTapWindowMs)
                        var singleTap: kotlinx.coroutines.Job? = null
                        try {
                            // No onDoubleTap callback: it would consume rapid taps in pairs.
                            detectTapGestures(
                                onTap = { offset ->
                                    if (!state.locked) {
                                        val fraction = offset.x / size.width.toFloat()
                                        val side = when {
                                            fraction < 0.34f -> -1
                                            fraction > 0.66f -> 1
                                            else -> 0
                                        }
                                        val burst = taps.tap(android.os.SystemClock.uptimeMillis(), side)
                                        singleTap?.cancel()
                                        if (burst && side == 0) viewModel.togglePlayPause()
                                        else if (burst) viewModel.jumpBy(side * state.skipSeconds)
                                        else singleTap = launch {
                                            kotlinx.coroutines.delay(viewConfiguration.doubleTapTimeoutMillis)
                                            taps.reset()
                                            viewModel.toggleControls()
                                        }
                                    }
                                },
                                onLongPress = {
                                    singleTap?.cancel(); taps.reset()
                                    if (!state.locked) {
                                        speedBeforeBoost = exo.playbackParameters.speed
                                        exo.setPlaybackSpeed(gestures.longPressSpeed)
                                        speedBoost = true
                                        gestureOverlay = "Vitesse ×%.0f".format(gestures.longPressSpeed)
                                    }
                                },
                                onPress = {
                                    try { tryAwaitRelease() } finally {
                                        if (speedBoost) {
                                            exo.setPlaybackSpeed(speedBeforeBoost)
                                            speedBoost = false
                                            gestureOverlay = null
                                        }
                                    }
                                },
                            )
                        } finally {
                            singleTap?.cancel()
                            if (speedBoost) { exo.setPlaybackSpeed(speedBeforeBoost); speedBoost = false }
                        }
                    }
                }
                .pointerInput(state.locked, state.durationMs) {
                    val audio = playerCtx.getSystemService(android.content.Context.AUDIO_SERVICE)
                        as android.media.AudioManager
                    val maxVol = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                    var accX = 0f; var accY = 0f
                    var mode = 0           // 0 rien · 1 seek · 2 luminosité · 3 volume
                    var baseMs = 0L
                    var seekTarget = 0L
                    var startX = 0f
                    var baseVol = 0
                    var baseBright = 0.5f
                    detectDragGestures(
                        onDragStart = { start ->
                            accX = 0f; accY = 0f; mode = 0
                            baseMs = viewModel.uiState.value.positionMs
                            seekTarget = baseMs
                            startX = start.x
                            baseVol = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                            baseBright = playerActivity?.window?.attributes?.screenBrightness
                                ?.takeIf { it in 0f..1f } ?: 0.5f
                        },
                        onDrag = { _, amount ->
                            if (state.locked) return@detectDragGestures
                            accX += amount.x; accY += amount.y
                            if (mode == 0 &&
                                (
                                    kotlin.math.abs(accX) > gestures.seekDeadZonePx ||
                                        kotlin.math.abs(accY) > gestures.seekDeadZonePx
                                    )
                            ) {
                                mode = if (kotlin.math.abs(accX) >= kotlin.math.abs(accY)) 1
                                else {
                                    // §gestes-lecteur : gauche = luminosité, droite = volume
                                    // (inversible depuis Réglages → Lecteur → Gestes).
                                    val leftSide = startX < size.width / 2f
                                    val brightnessSide =
                                        if (gestures.brightnessOnLeft) leftSide else !leftSide
                                    if (brightnessSide) 2 else 3
                                }
                            }
                            when (mode) {
                                1 -> {
                                    val dur = state.durationMs
                                    val span = 120_000L    // pleine largeur ≈ ±120 s
                                    seekTarget = baseMs +
                                        ((accX / size.width) * span).toLong()
                                    if (dur > 0) seekTarget = seekTarget.coerceIn(0L, dur)
                                    val d = (seekTarget - baseMs) / 1000
                                    flash("%+d s · %s".format(d, formatTime(seekTarget)))
                                }
                                2 -> {
                                    val b = (baseBright - accY / size.height).coerceIn(0.01f, 1f)
                                    playerActivity?.window?.let { w ->
                                        val lp = w.attributes
                                        lp.screenBrightness = b
                                        w.attributes = lp
                                    }
                                    flash("Luminosité ${(b * 100).toInt()} %")
                                }
                                3 -> {
                                    val v = (baseVol + (-accY / size.height) * maxVol)
                                        .toInt().coerceIn(0, maxVol)
                                    audio.setStreamVolume(
                                        android.media.AudioManager.STREAM_MUSIC, v, 0,
                                    )
                                    flash("Volume $v/$maxVol")
                                }
                            }
                        },
                        onDragEnd = {
                            if (mode == 1 && seekTarget != baseMs) exo.seekTo(seekTarget)
                            if (speedBoost) { exo.setPlaybackSpeed(1f); speedBoost = false }
                            gestureOverlay = null
                            mode = 0
                        },
                        onDragCancel = {
                            if (speedBoost) { exo.setPlaybackSpeed(1f); speedBoost = false }
                            gestureOverlay = null
                            mode = 0
                        },
                    )
                },
        )

        // ---- Bandeau flash du geste en cours (non bloquant, auto-effacé)
        gestureOverlay?.let { txt ->
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 88.dp),
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.66f),
            ) {
                Text(
                    txt,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }

        // ---- §marqueurs intro/outro : bouton « Passer » dans les plages éditées (vidéos locales)
        run {
            val markers = remember(state.playlistIndex) { PlayerLaunchStore.lastMarkers }
            if (markers.hasAny) {
                val posSec = state.positionMs / 1000
                val introStart = markers.introStartSec
                val introEnd = markers.introEndSec
                val inIntro = introStart != null && introEnd != null && posSec >= introStart && posSec < introEnd
                val outroFrom = markers.outroStartSec
                val inOutro = outroFrom != null && posSec >= outroFrom &&
                    state.durationMs - state.positionMs > 5_000
                if (inIntro || inOutro) {
                    val targetMs = if (inIntro) (introEnd ?: 0) * 1000L else state.durationMs
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 64.dp, end = 14.dp)
                            .clickable {
                                viewModel.engine.player.seekTo(targetMs.coerceAtMost(state.durationMs))
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                    ) {
                        Text(
                            if (inIntro) "Passer l'intro ⏭" else "Passer le générique ⏭",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        // ---- §auto-skip : saut automatique des marqueurs (une fois par plage)
        run {
            var introDoneAt by remember { mutableStateOf(-1L) }
            var outroDoneAt by remember { mutableStateOf(-1L) }
            LaunchedEffect(state.positionMs, state.autoSkipMarkers) {
                if (!state.autoSkipMarkers) return@LaunchedEffect
                val m = PlayerLaunchStore.lastMarkers
                if (!m.hasAny) return@LaunchedEffect
                val pos = state.positionMs / 1000
                val iS = m.introStartSec; val iE = m.introEndSec
                if (iS != null && iE != null && pos >= iS && pos < iE && introDoneAt < iS.toLong()) {
                    introDoneAt = iE.toLong()
                    viewModel.engine.player.seekTo(iE * 1000L)
                }
                val oS = m.outroStartSec
                if (oS != null && pos >= oS && outroDoneAt < 0 && state.durationMs - state.positionMs > 5_000) {
                    outroDoneAt = pos
                    viewModel.engine.player.seekTo(state.durationMs)
                }
            }
        }

        // ---- §qualité-lecteur : dialogue des liens (serveur + qualité) pendant la lecture
        if (showQualityDialog && state.links.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { showQualityDialog = false },
                confirmButton = {
                    TextButton(onClick = { showQualityDialog = false }) { Text(dev.endlesssea.app.i18n.t("Fermer")) }
                },
                title = { Text(dev.endlesssea.app.i18n.t("Qualité / serveur")) },
                text = {
                    Column {
                        state.links.forEachIndexed { i, link ->
                            val active = i == state.currentLinkIndex
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        when (dev.endlesssea.app.ui.details.openKind(link.url, link.streamType)) {
                                            dev.endlesssea.app.ui.details.OpenKind.PAGE ->
                                                context.startActivity(android.content.Intent(context, dev.endlesssea.app.ui.details.TrailerActivity::class.java).putExtra("url", link.url))
                                            dev.endlesssea.app.ui.details.OpenKind.TORRENT -> {
                                                val ok = dev.endlesssea.app.torrent.ExtensionTorrent.start(context, link.url, state.title)
                                                android.widget.Toast.makeText(
                                                    context,
                                                    if (ok) "Lien torrent de l'extension envoyé au moteur. Ouvre Téléchargements, puis Torrents, pour lancer la lecture."
                                                    else "Données mobiles désactivées dans Statistiques.",
                                                    android.widget.Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                            dev.endlesssea.app.ui.details.OpenKind.EXTERNAL -> {
                                                if (!dev.endlesssea.app.ui.details.viewExternal(context, link.url)) {
                                                    android.widget.Toast.makeText(context, "Aucune application ne peut ouvrir ce lien", android.widget.Toast.LENGTH_LONG).show()
                                                }
                                            }
                                            dev.endlesssea.app.ui.details.OpenKind.PLAYER -> viewModel.switchQuality(i)
                                        }
                                        showQualityDialog = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${link.server} — ${link.quality.label}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (active) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (link.streamType.name != "DIRECT_FILE") {
                                        Text(
                                            dev.endlesssea.app.i18n.t(link.streamType.name),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (active) {
                                    Icon(
                                        Icons.Filled.Check, null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                },
            )
        }

        // Retour visuel du saut (double appui)
        state.skipFlash?.let { flash ->
            val forward = flash.startsWith("+")
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 120.dp),
                contentAlignment = if (forward) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color.Black.copy(alpha = 0.6f),
                ) {
                    Text(
                        if (forward) "$flash  ▶▶" else "◀◀  $flash",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                    )
                }
            }
        }

        // ---- §sous-titres (conversation 1) : affichage réel des pistes.
        // Avant, les pistes étaient sélectionnables mais rien ne s'affichait :
        // Media3 exige une SubtitleView pour rendre les cues.
        var cues by remember { mutableStateOf<List<androidx.media3.common.text.Cue>>(emptyList()) }
        DisposableEffect(Unit) {
            val listener = object : androidx.media3.common.Player.Listener {
                override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                    cues = cueGroup.cues
                }
            }
            viewModel.engine.player.addListener(listener)
            onDispose { viewModel.engine.player.removeListener(listener) }
        }
        if (!resolvedBackend.subtitlesAndOsdDisabled && cues.isNotEmpty()) {
            val subtitleLayout = LocalSubtitleLayout.current
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx ->
                    androidx.media3.ui.SubtitleView(ctx).apply {
                        setApplyEmbeddedStyles(false)
                        setStyle(viewModel.engine.captionStyle())
                        setFractionalTextSize(0.0533f * subtitleLayout.scale)
                        setBottomPaddingFraction(subtitleLayout.bottom)
                    }
                },
                update = { view ->
                    view.setStyle(viewModel.engine.captionStyle())
                    view.setFractionalTextSize(0.0533f * subtitleLayout.scale)
                    view.setBottomPaddingFraction(subtitleLayout.bottom)
                    view.setCues(cues)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = if (state.controlsVisible) 104.dp else 20.dp),
            )
        }
        // §sous-titres-doubles (Media3) : seconde piste (signes / dialogue) superposée en haut
        val secText = secondarySubText
        if (!resolvedBackend.subtitlesAndOsdDisabled && !secText.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (state.controlsVisible) 88.dp else 24.dp, start = 24.dp, end = 24.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.72f),
            ) {
                Text(
                    secText,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        // ---- §theme-lecteur : interface Essentiel unique ; les anciennes skins sont retirées.
        val activeTheme = ThemeProvider.of(null)
        val scene by dev.endlesssea.app.scene.SceneAnchor.offer.collectAsState()
        if (scene != null && state.controlsVisible) {
            androidx.compose.material3.TextButton(
                onClick = { viewModel.engine.seekTo(scene!!.positionMs); dev.endlesssea.app.scene.SceneAnchor.clear() },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp),
            ) { Text("Scène de l'image · ${scene!!.label}") }
        }
        val pipOn by viewModel.pipEnabled.collectAsState()
        if (state.controlsVisible && pipOn && android.os.Build.VERSION.SDK_INT >= 26) {
            androidx.compose.material3.TextButton(
                onClick = { (context as? PlayerActivity)?.enterPip() },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp),
            ) { Text(dev.endlesssea.app.i18n.t("PiP")) }
        }
        if (state.controlsVisible || state.locked) {
            val controlsState = PlayerControlsState(
                title = state.title,
                subtitle = state.links.getOrNull(state.currentLinkIndex)
                    ?.let { "${it.server} — ${it.quality.label}" } ?: "",
                playing = playbackRequested,
                locked = state.locked,
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                dragFraction = slidingPos,
                speed = state.speed,
                zoomMode = zoomMode,
                manualZoom = pinchScale != 1f || panX != 0f || panY != 0f || state.videoScale != 1f || videoRotation != 0,
                hasPrev = state.hasPrev,
                hasNext = state.hasNext,
                hasLinks = state.links.isNotEmpty(),
                filterActive = state.filterPresetName != "none" && state.filterPresetName != "Aucun",
                statsVisible = state.statsVisible,
                skipLoading = state.skipLoading,
                megaSkipSeconds = state.megaSkipSeconds,
                skipSeconds = state.skipSeconds,
                megaSkipLeft = megaSide == "left",
                activeSkip = state.activeSkip,
                skipCountdown = state.skipCountdown,
                customSkips = state.skipButtons,
                progressThickness = progressThickness,
                bufferedPositionMs = state.bufferedPositionMs,
                thumbSize = thumbSize,
                bufferThickness = bufferThickness,
                autoHideThumb = hideThumb,
                progressRounded = progressRounded,
                chapters = chapters,
                activeEngineLabel = if (resolvedBackend.activeEngine == dev.endlesssea.player.PlaybackEngineChoice.NATIVE) "Media3" else "PLAYER",
                effectiveDecoderLabel = resolvedBackend.effectiveDecoder.confValue.ifBlank { "Auto" },
            )
            val controlsActions = PlayerControlsActions(
                onBack = onBack,
                onTogglePlay = { viewModel.togglePlayback() },
                onPrev = { viewModel.playQueueOffset(-1) },
                onNext = { viewModel.playQueueOffset(1) },
                onDrag = { slidingPos = it; interactionVersion++ },
                onDragFinished = { fraction ->
                    viewModel.engine.player.seekTo(
                        (fraction * state.durationMs.coerceAtLeast(1L)).toLong(),
                    )
                    slidingPos = null
                },
                onJumpRelative = { viewModel.jumpBy(it) },
                onOpenQuality = { showQualityDialog = true },
                onOpenSubtitles = { showCcDialog = true },
                onOpenAudio = { showAudioDialog = true },
                onToggleLock = { viewModel.toggleLock() },
                onToggleOrientation = {
                    val act = context as? android.app.Activity
                    landscapeNow = !landscapeNow
                    viewModel.setOrientationPreference(if (landscapeNow) "landscape" else "portrait")
                    act?.requestedOrientation = if (!landscapeNow) {
                        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    } else {
                        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                },
                onCycleZoom = {
                    viewModel.setPlayerFramingMode(dev.endlesssea.player.nextFramingMode(zoomMode))
                    panX = 0f
                    panY = 0f
                },
                onCycleSpeed = {
                    val next = SPEED_STEPS[(SPEED_STEPS.indexOf(state.speed) + 1) % SPEED_STEPS.size]
                    viewModel.setSpeed(next)
                },
                onOpenFilters = { showImageSheet = true },
                onOpenDecoder = { showDecoderDialog = true },
                onOpenChapters = { showChaptersDialog = true },
                onToggleStats = { viewModel.toggleStats() },
                onRefreshSkip = { viewModel.refreshSkip() },
                onOpenMore = { showMoreSheet = true },
                onOpenPlaylist = { showPlaylist = true },
                onMegaJump = { viewModel.megaJump(state.megaSkipSeconds) },
                onMegaHold = { showMegaPicker = true },
                onOpenSkipEditor = { showSkipDialog = true },
                onSkipSegment = { viewModel.skipActive() },
                onCustomSkip = { button -> viewModel.customSkip(button) },
            )
            if (state.locked) {
                Box(Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                    dev.endlesssea.app.ui.player.themes.SkinIconButton(
                        Icons.Default.LockOpen, "Déverrouiller", { viewModel.toggleLock() },
                        background = Color.Black.copy(alpha = 0.6f),
                    )
                }
            } else {
                activeTheme.TopControls(
                    controlsState,
                    controlsActions,
                    Modifier.align(Alignment.TopStart),
                )
            }
            if (!state.locked) {
                activeTheme.CenterControls(
                    controlsState, controlsActions,
                    Modifier.align(Alignment.Center),
                )
                activeTheme.BottomControls(
                    controlsState, controlsActions,
                    Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        // AniSkip / IntroDB : reste affiché quand les contrôles se cachent, y compris sur un téléchargement.
        run {
            val visible = dev.endlesssea.app.skip.communitySkipVisible(state.skipSegments, state.positionMs)
            if (visible != null && state.skipSettings.showButton) {
                val countdown = state.skipCountdown?.takeIf { state.activeSkip?.startMs == visible.startMs }
                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp)
                        .clickable { viewModel.skipSegment(visible) },
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                ) {
                    Text(
                        visible.type.actionLabel + (countdown?.let { " · $it s" } ?: " ⏭"),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            } else if (state.skipLoading && state.positionMs < 90_000L) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                ) {
                    Text(
                        dev.endlesssea.app.i18n.t("Recherche du générique…"),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                dev.endlesssea.app.ui.components.EsLoadingIndicator()
            }
        }
        state.error?.let { error ->
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        error,
                        color = Color.White,
                        maxLines = 6,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp).heightIn(max = 160.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
                    )
                    if (error.startsWith("Reprise impossible")) {
                        TextButton(onClick = viewModel::retryRecovery) { Text(dev.endlesssea.app.i18n.t("Réessayer")) }
                    }
                    TextButtonBack(onBack)
                }
            }
        }

        // ---- §stats : surimpression technique (résolution, débit, codec, fps)
        if (state.statsVisible) {
            PlayerStatsOverlay(
                stats = engineStats,
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                speed = state.speed,
                segmented = state.skipSegments.size,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 96.dp),
            )
        }
    }

    if (showPlaylist) {
        PlaylistSheet(state, onDismiss = { showPlaylist = false }, onSelect = { index ->
            viewModel.playPlaylistIndex(index)
            showPlaylist = false
        })
    }

    if (showMegaPicker) {
        var picked by remember(state.megaSkipSeconds) { androidx.compose.runtime.mutableIntStateOf(state.megaSkipSeconds.coerceIn(0, 255)) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showMegaPicker = false },
            title = { Text(dev.endlesssea.app.i18n.t("Durée du mégasaut")) },
            text = { SkipLengthWheel(state.megaSkipSeconds.coerceIn(0, 255)) { picked = it } },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setMegaSkipFromHold(picked)
                    showMegaPicker = false
                }) { Text(dev.endlesssea.app.i18n.t("OK")) }
            },
            dismissButton = {
                TextButton(onClick = { showMegaPicker = false }) { Text(dev.endlesssea.app.i18n.t("Annuler")) }
            },
        )
    }

    if (showImageSheet) {
        val upscale by viewModel.upscaleTarget.collectAsState()
        val autoFps by viewModel.autoFrameRate.collectAsState()
        val debandMode by viewModel.debanding.collectAsState()
        val debandGrain by viewModel.debandGrain.collectAsState()
        val enableHdrToys by viewModel.enableHdrToys.collectAsState()
        val hdrToneMap by viewModel.hdrToysToneMapping.collectAsState()
        val hdrGamut by viewModel.hdrToysGamutMapping.collectAsState()
        val boostSdr by viewModel.boostSdrToHdr.collectAsState()
        val hdrScreenOut by viewModel.hdrScreenOutput.collectAsState()
        val embedOn by viewModel.mediacodecEmbed.collectAsState()

        ModalBottomSheet(onDismissRequest = { showImageSheet = false }) {
            Column(Modifier.fillMaxWidth().heightIn(max = sheetLimit()).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text(dev.endlesssea.app.i18n.t("Image, Deband, HDR & Upscaling"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Text(dev.endlesssea.app.i18n.t("Mode de rendu"), style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = renderMode == "surface",
                        onClick = { viewModel.setVideoRender("surface") },
                        label = { Text(dev.endlesssea.app.i18n.t("HDR Natif (Surface · 0 lag)"), maxLines = 1, softWrap = false) },
                    )
                    FilterChip(
                        selected = renderMode != "surface",
                        onClick = { viewModel.setVideoRender("texture") },
                        label = { Text(dev.endlesssea.app.i18n.t("GPU / Deband / hdr-toys & CAS"), maxLines = 1, softWrap = false) },
                    )
                }
                Text(dev.endlesssea.app.i18n.t("Deband (anti-banding 8-bit)"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                Row(
                    Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    dev.endlesssea.player.DebandMode.entries.forEach { mode ->
                        FilterChip(
                            selected = debandMode == mode.id,
                            enabled = !embedOn,
                            onClick = { viewModel.setDebanding(mode.id) },
                            label = { Text(dev.endlesssea.app.i18n.t(mode.label), maxLines = 1, softWrap = false) },
                        )
                    }
                }
                if (debandMode == "gpu") {
                    Text("Grain Deband : $debandGrain", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                    Slider(value = debandGrain.toFloat(), onValueChange = { viewModel.setDebandGrain(it.toInt()) }, valueRange = 0f..200f)
                }
                Text(dev.endlesssea.app.i18n.t("Agrandissement CAS (Anime / Netteté)"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                Row(
                    Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0 to "Natif", 720 to "720p", 1080 to "1080p", 1440 to "1440p", 2160 to "4K").forEach { (value, label) ->
                        FilterChip(
                            selected = upscale == value,
                            enabled = !embedOn,
                            onClick = { viewModel.setUpscaleTarget(value) },
                            label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) },
                        )
                    }
                }
                Text(
                    dev.endlesssea.app.i18n.t("Netteté CAS %d %%").format((state.videoSharpen * 100).toInt()),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Slider(value = state.videoSharpen, onValueChange = { viewModel.setVideoSharpen(it) }, valueRange = 0f..2f)

                Row(
                    Modifier.fillMaxWidth().clickable { viewModel.setEnableHdrToys(!enableHdrToys) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(dev.endlesssea.app.i18n.t("Shaders hdr-toys (ASTRA / Bottosson)"), style = MaterialTheme.typography.bodyMedium)
                        Text(dev.endlesssea.app.i18n.t("Tone mapping HDR perceptuel & gamut mapping"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(checked = enableHdrToys, onCheckedChange = viewModel::setEnableHdrToys)
                }
                if (enableHdrToys) {
                    Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        dev.endlesssea.player.HdrToysToneMapper.entries.forEach { tm ->
                            FilterChip(selected = hdrToneMap == tm.id, onClick = { viewModel.setHdrToysToneMapping(tm.id) }, label = { Text(tm.label, maxLines = 1, softWrap = false) })
                        }
                    }
                    Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        dev.endlesssea.player.HdrToysGamutMapper.entries.forEach { gm ->
                            FilterChip(selected = hdrGamut == gm.id, onClick = { viewModel.setHdrToysGamutMapping(gm.id) }, label = { Text(gm.label, maxLines = 1, softWrap = false) })
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clickable { viewModel.setHdrScreenOutput(!hdrScreenOut) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(dev.endlesssea.app.i18n.t("Sortie HDR écran & Boost SDR → HDR"), style = MaterialTheme.typography.bodyMedium)
                        Text(dev.endlesssea.app.i18n.t(if (hdrScreenOut && boostSdr) "Sortie HDR et boost SDR actifs" else "Sortie standard"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(checked = hdrScreenOut, onCheckedChange = viewModel::setHdrScreenOutput)
                }
                Row(
                    Modifier.fillMaxWidth().clickable { viewModel.setAutoFrameRate(!autoFps) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(dev.endlesssea.app.i18n.t("Synchro FPS / Hz écran"), style = MaterialTheme.typography.bodyMedium)
                        Text(dev.endlesssea.app.i18n.t("Adapte la fréquence d'affichage à la vidéo (24/30/60 fps)"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(checked = autoFps, onCheckedChange = viewModel::setAutoFrameRate)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = { showImageSheet = false; showFilterDialog = true }) { Text(dev.endlesssea.app.i18n.t("Filtres couleur")) }
                    TextButton(onClick = { showImageSheet = false; openFraming() }) { Text(dev.endlesssea.app.i18n.t("Cadrage")) }
                    TextButton(onClick = { showImageSheet = false; showDecoderDialog = true }) { Text(dev.endlesssea.app.i18n.t("Décodeur")) }
                }
            }
        }
    }

    // ---- §megaskip : éditeur des boutons de saut personnalisés
    if (showSkipDialog) {
        dev.endlesssea.app.ui.player.CustomSkipDialog(
            buttons = state.skipButtons,
            onAdd = { label, seconds -> viewModel.addSkipButton(label, seconds) },
            onUpdate = { viewModel.updateSkipButton(it) },
            onDelete = { viewModel.deleteSkipButton(it) },
            onDismiss = { showSkipDialog = false },
        )
    }

    // ---- §sheet-plus : panneau « Plus » façon lecteurs pro — minuterie de veille
    // (Arrêt/15/30/45/60 min) + filtres vidéo en grille, tout au même endroit.
    if (showMoreSheet) {
        ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
            Column(Modifier.fillMaxWidth().heightIn(max = sheetLimit()).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        dev.endlesssea.app.i18n.t("Pendant la lecture"),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))

                // §reglages-rapides : les MÊMES préférences que Réglages → Lecteur,
                // accessibles sans quitter la vidéo (elles sont synchronisées).
                Text(
                    dev.endlesssea.app.i18n.t("Lecteur"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                listOf(
                    listOf(
                        "Liste" to { showMoreSheet = false; showPlaylist = true; Unit },
                        "Qualité" to { showMoreSheet = false; showQualityDialog = true; Unit },
                        "Audio" to { showMoreSheet = false; showAudioDialog = true; Unit },
                    ),
                    listOf(
                        "Sous-titres" to { showMoreSheet = false; showCcDialog = true; Unit },
                        "Image" to { showMoreSheet = false; showImageSheet = true; Unit },
                        "Cadrage" to { showMoreSheet = false; openFraming() },
                    ),
                    listOf(
                        "Décodeur" to { showMoreSheet = false; showDecoderDialog = true; Unit },
                        "Chapitres" to { showMoreSheet = false; showChaptersDialog = true; Unit },
                        "Verrou" to { viewModel.toggleLock(); showMoreSheet = false; Unit },
                    ),
                ).forEach { row ->
                    Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (label, action) ->
                            androidx.compose.material3.FilterChip(
                                selected = false,
                                onClick = action,
                                label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                }
                Text("Barre ${progressThickness} dp", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                androidx.compose.material3.Slider(
                    value = progressThickness.toFloat(),
                    onValueChange = { viewModel.setProgressThickness(it.toInt()) },
                    valueRange = 2f..14f,
                )
                currentLink?.let { currentLink ->
                    TextButton(onClick = {
                        showMoreSheet = false
                        viewModel.engine.pause()
                        when (dev.endlesssea.app.ui.details.openKind(currentLink.url, currentLink.streamType)) {
                            dev.endlesssea.app.ui.details.OpenKind.PLAYER -> openWithExternalPlayer(context, currentLink)
                            else -> if (!dev.endlesssea.app.ui.details.viewExternal(context, currentLink.url)) {
                                android.widget.Toast.makeText(context, "Aucune application ne peut ouvrir ce lien", android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    }) { Text(dev.endlesssea.app.i18n.t("Lire avec une autre application"), maxLines = 1, softWrap = false) }
                }
                Spacer(Modifier.height(8.dp))

// ---- Minuterie de veille
                Text(
                    dev.endlesssea.app.i18n.t("Minuterie de veille"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.sleepEndAt != null) {
                    Text(
                        "Pause programmée ${"%.0f".format(((state.sleepEndAt ?: 0L) - System.currentTimeMillis()) / 60_000f)} min restantes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0 to "Arrêt", 15 to "15'", 30 to "30'", 45 to "45'", 60 to "60'").forEach { (min, label) ->
                        val remain = state.sleepEndAt
                        val sel = if (min == 0) remain == null else remain != null
                        FilterChip(
                            selected = sel,
                            onClick = { viewModel.scheduleSleep(min) },
                            label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // ---- Toast lecteur bref (§minuterie : pause programmée, etc.)
    LaunchedEffect(state.toast) {
        state.toast?.let {
            kotlinx.coroutines.delay(2_400)
            viewModel.clearToast()
        }
    }
    state.toast?.let {
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = 100.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.66f),
            ) {
                Text(
                    it, color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }
    }

    // ---- §sous-titres-en-ligne : recherche multi-sources + téléchargement
    if (showSubSearch) {
        var subLangFilter by remember { mutableStateOf("fre,eng") }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            if (subQuery.isBlank()) subQuery = state.title
        }
        val activeQueueItem = PlayerLaunchStore.queue.getOrNull(state.playlistIndex)
        AlertDialog(
            onDismissRequest = { showSubSearch = false },
            confirmButton = {
                TextButton(onClick = {
                    subLoading = true
                    playerScope.launch {
                        subResults = OnlineSubtitles.search(
                            query = subQuery,
                            langs = subLangFilter,
                            jimakuKey = (context as? PlayerActivity)?.prefs?.jimakuKey?.value.orEmpty(),
                            season = activeQueueItem?.season,
                            episode = activeQueueItem?.episodeNumber?.toInt(),
                        )
                        subLoading = false
                    }
                }) { Text(dev.endlesssea.app.i18n.t("Chercher")) }
            },
            dismissButton = {
                TextButton(onClick = { showSubSearch = false }) { Text(dev.endlesssea.app.i18n.t("Fermer")) }
            },
            title = { Text(dev.endlesssea.app.i18n.t("Sous-titres en ligne")) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    androidx.compose.material3.OutlinedTextField(
                        value = subQuery,
                        onValueChange = { subQuery = it },
                        label = { Text(dev.endlesssea.app.i18n.t("Titre du film / de l'épisode")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("fre,eng" to "FR + EN", "fre" to "FR", "eng" to "EN", "all" to "Toutes").forEach { (code, label) ->
                            FilterChip(
                                selected = subLangFilter == code,
                                onClick = { subLangFilter = code },
                                label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (subLoading) {
                        dev.endlesssea.app.ui.components.EsLoadingIndicator()
                    } else if (subResults.isEmpty()) {
                        Text(
                            dev.endlesssea.app.i18n.t("Aucun résultat pour l'instant — lancez une recherche."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(
                            Modifier.heightIn(max = 320.dp)
                                .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                        ) {
                            subResults.forEach { sub ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        showSubSearch = false
                                        playerScope.launch {
                                            val path = OnlineSubtitles.download(context, sub)
                                            if (path != null) {
                                                viewModel.engine.addExternalSubtitle(path, sub.lang)
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "Sous-titre chargé (${sub.lang})",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            } else {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "Échec du téléchargement du sous-titre",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            sub.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${sub.lang} · ${sub.format.uppercase()} · ${sub.source}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(onClick = {
                                        val fmt = runCatching {
                                            dev.endlesssea.extensions.api.model.SubtitleFormat.valueOf(sub.format.uppercase())
                                        }.getOrDefault(dev.endlesssea.extensions.api.model.SubtitleFormat.SRT)
                                        val track = dev.endlesssea.extensions.api.model.SubtitleTrack(
                                            url = sub.downloadUrl,
                                            lang = sub.lang,
                                            label = sub.name,
                                            format = fmt,
                                        )
                                        pendingSubtitleExport = track to mapOf("User-Agent" to "TemporaryUserAgent")
                                        subtitleSavePicker.launch(subtitleExportFileName(state.title, track))
                                    }) {
                                        Text(dev.endlesssea.app.i18n.t("Enregistrer"))
                                    }
                                }
                            }
                        }
                    }
                }
            },
        )
    }

    // ---- Boîte « Filtres vidéo » : préréglages + réglage fin + sauvegarde
    if (showFilterDialog) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            confirmButton = { TextButton(onClick = { showFilterDialog = false }) { Text(dev.endlesssea.app.i18n.t("Fermer")) } },
            title = { Text(dev.endlesssea.app.i18n.t("Filtres vidéo")) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        dev.endlesssea.app.i18n.t("Préréglages intégrés"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BUILTIN_PRESETS.forEach { preset ->
                            val sel = state.filterPresetName == preset.name
                            Text(
                                dev.endlesssea.app.i18n.t(preset.name),
                                color = if (sel) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier
                                    .background(
                                        if (sel) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        RoundedCornerShape(14.dp),
                                    )
                                    .clickable { viewModel.applyPreset(preset) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (state.savedPresets.isNotEmpty()) {
                        Text(
                            dev.endlesssea.app.i18n.t("Mes préréglages"), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        state.savedPresets.forEach { preset ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    dev.endlesssea.app.i18n.t(preset.name),
                                    Modifier.weight(1f).clickable { viewModel.applyPreset(preset) }
                                        .padding(vertical = 8.dp),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                IconButton(onClick = { viewModel.deletePreset(preset.name) }) {
                                    Icon(
                                        Icons.Filled.Close, "Supprimer ${preset.name}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        dev.endlesssea.app.i18n.t("Réglage fin"), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Text("Luminosité ${state.filterBrightness.toInt()}",
                        style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = state.filterBrightness,
                        onValueChange = { viewModel.applyFilter(it, state.filterSaturation, state.filterHue, "perso") },
                        valueRange = -40f..40f,
                    )
                    Text("Saturation ${state.filterSaturation.toInt()}",
                        style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = state.filterSaturation,
                        onValueChange = { viewModel.applyFilter(state.filterBrightness, it, state.filterHue, "perso") },
                        valueRange = -40f..40f,
                    )
                    Text("Teinte ${state.filterHue.toInt()}°",
                        style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = state.filterHue,
                        onValueChange = { viewModel.applyFilter(state.filterBrightness, state.filterSaturation, it, "perso") },
                        valueRange = -60f..60f,
                    )
                    // §filtres-video : réglages avancés demandés (contraste, gamma,
                    // netteté, température) — appliqués en direct, sans quitter.
                    Text("Contraste ${"%.2f".format(state.filterContrast)}",
                        style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = state.filterContrast,
                        onValueChange = {
                            viewModel.applyAdvanced(it, state.filterGamma, state.filterSharp, state.filterTemp)
                        },
                        valueRange = 0.5f..2f,
                    )
                    Text("Gamma ${"%.2f".format(state.filterGamma)}",
                        style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = state.filterGamma,
                        onValueChange = {
                            viewModel.applyAdvanced(state.filterContrast, it, state.filterSharp, state.filterTemp)
                        },
                        valueRange = 0.5f..2f,
                    )
                    Text("Netteté ${(state.filterSharp * 100).toInt()} %",
                        style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = state.filterSharp,
                        onValueChange = {
                            viewModel.applyAdvanced(state.filterContrast, state.filterGamma, it, state.filterTemp)
                        },
                        valueRange = 0f..1f,
                    )
                    Text(
                        dev.endlesssea.app.i18n.t("Température ") + when {
                            state.filterTemp > 0.05f -> "chaude"
                            state.filterTemp < -0.05f -> "froide"
                            else -> "neutre"
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Slider(
                        value = state.filterTemp,
                        onValueChange = {
                            viewModel.applyAdvanced(state.filterContrast, state.filterGamma, state.filterSharp, it)
                        },
                        valueRange = -1f..1f,
                    )
                    Text(
                        dev.endlesssea.app.i18n.t("Amélioration de l'image"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Text(
                        dev.endlesssea.app.i18n.t("Traitements légers (pas d'upscale IA : ça ramerait sur mobile) — ") +
                            "contraste local, éclat, lissage du grain, rendu cinéma ou mode nuit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            "none" to "Aucun", "propre" to "Plus net", "anime" to "Anime",
                            "anime_fort" to "Anime fort", "net" to "Netteté douce",
                            "eclat" to "Éclat", "doux" to "Anti-grain",
                            "cinema" to "Cinéma", "nuit" to "Nuit",
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = state.enhance == key,
                                onClick = { viewModel.setEnhance(key) },
                                label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                    TextButton(onClick = {
                        viewModel.applyAdvanced(1f, 1f, 0f, 0f)
                        viewModel.setEnhance("none")
                        viewModel.applyFilter(0f, 0f, 0f, "none")
                    }) { Text(dev.endlesssea.app.i18n.t("Tout réinitialiser")) }
                    Spacer(Modifier.width(6.dp))
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text(dev.endlesssea.app.i18n.t("Nom du nouveau préréglage"), maxLines = 1, softWrap = false) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = {
                            viewModel.saveCurrentAsPreset(presetName)
                            presetName = ""
                        },
                        enabled = presetName.isNotBlank(),
                    ) { Text(dev.endlesssea.app.i18n.t("Enregistrer le préréglage courant")) }
                }
            },
        )
    }

    if (showFramingDialog) {
        AlertDialog(onDismissRequest={showFramingDialog=false}, title={Text(dev.endlesssea.app.i18n.t("Cadrage de l’image"))},
            confirmButton={TextButton(onClick={showFramingDialog=false}) {Text(dev.endlesssea.app.i18n.t("Terminé"))}},
            text={Column(Modifier.heightIn(max=480.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                listOf(
                    0 to "Centrer — image entière au milieu, proportions conservées",
                    1 to "Recadrer — remplit en coupant les bords",
                    2 to "Étirer — remplit, peut déformer",
                    4 to "16:9",
                    5 to "4:3",
                    6 to "21:9",
                    7 to "18:9",
                    8 to "2.35:1 — cinémascope",
                    3 to "Fond flou — image entière sur une miniature",
                ).forEach { (mode, label) ->
                    TextButton(onClick = {
                        viewModel.setPlayerFramingMode(mode)
                        pinchScale = 1f; panX = 0f; panY = 0f; viewModel.setVideoScale(1f)
                    }) {
                        Text((if (zoomMode == mode && pinchScale == 1f && videoRotation == 0) "✓ " else "") + label)
                    }
                }
                Text(dev.endlesssea.app.i18n.t("Rotation"), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 90, 180, 270).forEach { degrees ->
                        TextButton(onClick = { videoRotation = degrees }) {
                            Text((if (videoRotation == degrees) "✓ " else "") + "${degrees}°")
                        }
                    }
                }
                Text(dev.endlesssea.app.i18n.t("Le cadrage est une transformation : la lecture ne reprend pas au début. Pincer pour zoomer, glisser pour déplacer. Le bouton de cadrage fait défiler les modes. En rendu surface, ces transformations peuvent être ignorées : le rendu texture les applique."),
                    style = MaterialTheme.typography.bodySmall)
                Text(dev.endlesssea.app.i18n.t("Le fond flou est une miniature étendue ; son flou est coupé sur les appareils à faible mémoire."),
                    style = MaterialTheme.typography.bodySmall)
                Text(dev.endlesssea.app.i18n.t("Ajuster manuellement"),style=MaterialTheme.typography.titleSmall)
                Text(dev.endlesssea.app.i18n.t("Zoom : ×%.2f").format(pinchScale))
                Slider(value=pinchScale,onValueChange={pinchScale=it},valueRange=1f..3f)
                Text(dev.endlesssea.app.i18n.t("Position horizontale"))
                Slider(value=if(panLimits.width>0f) (panX/panLimits.width).coerceIn(-1f,1f) else 0f,
                    onValueChange={panX=it*panLimits.width},valueRange=-1f..1f,enabled=panLimits.width>0f)
                Text(dev.endlesssea.app.i18n.t("Position verticale"))
                Slider(value=if(panLimits.height>0f) (panY/panLimits.height).coerceIn(-1f,1f) else 0f,
                    onValueChange={panY=it*panLimits.height},valueRange=-1f..1f,enabled=panLimits.height>0f)
                Text(dev.endlesssea.app.i18n.t("Les déplacements restent limités aux bords. Contenir, recadrer et fond flou gardent les proportions ; Étirer les déforme."),style=MaterialTheme.typography.bodySmall)
                TextButton(onClick={viewModel.setPlayerFramingMode(0);pinchScale=1f;panX=0f;panY=0f;videoRotation=0;viewModel.setVideoScale(1f)}) {Text(dev.endlesssea.app.i18n.t("Centrer"))}
            }})
    }

    // ---- Boîte « Sous-titres »
    if (showCcDialog) {
        AlertDialog(
            onDismissRequest = { showCcDialog = false },
            confirmButton = { TextButton(onClick = { showCcDialog = false }) { Text(dev.endlesssea.app.i18n.t("Fermer")) } },
            title = { Text(dev.endlesssea.app.i18n.t("Paroles / sous-titres")) },
            text = {
                Column(Modifier.heightIn(max=360.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    TextButton(onClick={showCcDialog=false;showSubSearch=true}) {Text(dev.endlesssea.app.i18n.t("Rechercher en ligne"))}
                    TextButton(onClick={showCcDialog=false;subFilePicker.launch(arrayOf("*/*"))}) {Text(dev.endlesssea.app.i18n.t("Ouvrir un fichier de sous-titres"))}
                    // §sous-titres : décalage ± des pistes externes (pas de 0,5 s).
                    val delayState by viewModel.subtitleDelayMs.collectAsState()
                    Text(
                        dev.endlesssea.app.i18n.t("Décalage : ") + (if (delayState >= 0) "+" else "−") +
                            "%.1f s".format(kotlin.math.abs(delayState) / 1000.0),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { viewModel.shiftSubtitle(-500) }) { Text(dev.endlesssea.app.i18n.t("− 0,5 s")) }
                        TextButton(onClick = { viewModel.shiftSubtitle(500) }) { Text(dev.endlesssea.app.i18n.t("+ 0,5 s")) }
                        TextButton(onClick = { viewModel.resetSubtitleDelay() }) { Text(dev.endlesssea.app.i18n.t("Recaler")) }
                    }
                    Text(
                        dev.endlesssea.app.i18n.t("Le décalage de cette fiche est retenu. Il s'applique aux sous-titres externes ; les pistes intégrées ne bougent pas."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    val downloadableSubtitles = currentLink?.subtitles.orEmpty().filter {
                        it.url.startsWith("https://", ignoreCase = true) || it.url.startsWith("http://", ignoreCase = true)
                    }
                    if (downloadableSubtitles.isNotEmpty()) {
                        Text(dev.endlesssea.app.i18n.t("Sous-titres de la source — téléchargement seul"), style = MaterialTheme.typography.labelLarge)
                        downloadableSubtitles.forEach { track ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(track.label.ifBlank { track.lang }, style = MaterialTheme.typography.bodyMedium)
                                    Text(dev.endlesssea.app.i18n.t(track.format.name), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = {
                                    pendingSubtitleExport = track to currentLink?.headers.orEmpty()
                                    subtitleSavePicker.launch(subtitleExportFileName(state.title, track))
                                }) { Text(dev.endlesssea.app.i18n.t("Télécharger")) }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        dev.endlesssea.app.i18n.t("Désactivé"),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.engine.selectSubtitle(null); showCcDialog = false }
                            .padding(vertical = 10.dp),
                    )
                    subtitleTracks.forEach { track ->
                        Text(
                            track.label.ifBlank { track.lang },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.engine.selectSubtitle(track); showCcDialog = false }
                                .padding(vertical = 10.dp),
                        )
                    }
                    if (subtitleTracks.size > 1) {
                        Spacer(Modifier.height(10.dp))
                        Text(dev.endlesssea.app.i18n.t("Sous-titre secondaire (Signes / Double piste Media3)"), style = MaterialTheme.typography.labelLarge)
                        Text(
                            dev.endlesssea.app.i18n.t("Aucun (piste unique)"),
                            color = if (secondarySubTrack == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.engine.selectSecondarySubtitle(null) }
                                .padding(vertical = 6.dp),
                        )
                        subtitleTracks.forEach { track ->
                            val selectedSec = secondarySubTrack?.url == track.url && secondarySubTrack?.label == track.label
                            Text(
                                (if (selectedSec) "✓ " else "") + track.label.ifBlank { track.lang },
                                color = if (selectedSec) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.engine.selectSecondarySubtitle(track) }
                                    .padding(vertical = 6.dp),
                            )
                        }
                    }
                }
            },
        )
    }

    // ---- Feuille « Décodeur & Bascule Moteur (PLAYER ↔ Media3/Native) »
    if (showDecoderDialog) {
        val reqDecoder by viewModel.requestedDecoder.collectAsState()
        val gpuNext by viewModel.gpuNext.collectAsState()
        val useVulkan by viewModel.useVulkan.collectAsState()
        val embedOn by viewModel.mediacodecEmbed.collectAsState()
        val audioCaps = remember { dev.endlesssea.player.probeMedia3AudioCapabilities() }
        val cfg = viewModel.currentRenderConfig()
        val confPreview = remember(cfg, resolvedBackend) {
            dev.endlesssea.player.HdrToysConfigGenerator.buildPlayerConf(cfg, resolvedBackend)
        }
        ModalBottomSheet(onDismissRequest = { showDecoderDialog = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = sheetLimit())
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(dev.endlesssea.app.i18n.t("Décodeur & Moteur de lecture"), style = MaterialTheme.typography.titleMedium)
                Text(
                    resolvedBackend.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(dev.endlesssea.app.i18n.t("Bascule moteur (vidéo en cours · handoff complet)"), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        dev.endlesssea.player.PlaybackEngineChoice.PLAYER to "PLAYER",
                        dev.endlesssea.player.PlaybackEngineChoice.NATIVE to "Media3 / Native",
                    ).forEach { (choice, label) ->
                        FilterChip(
                            selected = resolvedBackend.activeEngine == choice,
                            onClick = {
                                viewModel.switchEnginePerVideo(choice, videoRotation) { restored ->
                                    videoRotation = restored
                                }
                            },
                            label = { Text(label, maxLines = 1, softWrap = false) },
                        )
                    }
                }
                Text(dev.endlesssea.app.i18n.t("Décodeur"), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    dev.endlesssea.player.RequestedDecoder.entries.forEach { dec ->
                        FilterChip(
                            selected = reqDecoder == dec.id,
                            onClick = { viewModel.setRequestedDecoder(dec.id) },
                            label = { Text(dec.label, maxLines = 1, softWrap = false) },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().clickable(enabled = !embedOn) { viewModel.setGpuNext(!gpuNext) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("vo=gpu-next (sans Vulkan : opengl-pbo=no)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Switch(checked = gpuNext, enabled = !embedOn, onCheckedChange = viewModel::setGpuNext)
                }
                Row(Modifier.fillMaxWidth().clickable(enabled = viewModel.isVulkanSupported && !embedOn) { viewModel.setUseVulkan(!useVulkan) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Vulkan expérimental (HW+ zéro-copie)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Switch(checked = useVulkan, enabled = viewModel.isVulkanSupported && !embedOn, onCheckedChange = viewModel::setUseVulkan)
                }
                Row(Modifier.fillMaxWidth().clickable { viewModel.setMediacodecEmbed(!embedOn) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("MediaCodec embed (DV direct, sans OSD/sous-titres)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Switch(checked = embedOn, onCheckedChange = viewModel::setMediacodecEmbed)
                }
                Text(dev.endlesssea.app.i18n.t("Compatibilité audio Media3"), style = MaterialTheme.typography.labelLarge)
                Text(
                    audioCaps.filter { it.supported }.joinToString(" · ") { "${it.label}${if (it.hardwareAccelerated) " (HW)" else ""}" }
                        .ifBlank { "Décodeurs plateforme standard" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("player.conf", style = MaterialTheme.typography.labelLarge)
                Text(
                    confPreview,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)).padding(8.dp),
                )
            }
        }
    }

    // ---- Feuille « Chapitres & Segments Media3 »
    if (showChaptersDialog) {
        ModalBottomSheet(onDismissRequest = { showChaptersDialog = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = sheetLimit())
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(dev.endlesssea.app.i18n.t("Chapitres & Segments"), style = MaterialTheme.typography.titleMedium)
                if (chapters.isEmpty()) {
                    Text(
                        dev.endlesssea.app.i18n.t("Aucun chapitre ou segment détecté pour cette vidéo."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    chapters.forEach { chap ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.engine.seekTo(chap.startMs)
                                    showChaptersDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(chap.title, style = MaterialTheme.typography.bodyLarge)
                                Text(chap.categoryLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                "${formatTime(chap.startMs)} → ${formatTime(chap.endMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    // ---- Boîte « Piste audio »
    if (showAudioDialog) {
        AlertDialog(
            onDismissRequest = { showAudioDialog = false },
            confirmButton = { TextButton(onClick = { showAudioDialog = false }) { Text(dev.endlesssea.app.i18n.t("Fermer")) } },
            title = { Text(dev.endlesssea.app.i18n.t("Piste audio")) },
            text = {
                Column {
                    // §audio : boost du volume jusqu'à 200 % (×2, +6 dB).
                    val boostState by viewModel.audioBoostPercent.collectAsState()
                    Text("Boost audio : $boostState %", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = boostState.toFloat(),
                        onValueChange = { viewModel.setAudioBoost(it.toInt()) },
                        valueRange = 100f..200f,
                        steps = 9,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        dev.endlesssea.app.i18n.t("Au-delà de 100 %, le son est amplifié (LoudnessEnhancer) sans ré-encodage."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    audioTracks.forEach { track ->
                        Text(
                            listOfNotNull(track.label.ifBlank { null }, track.language)
                                .joinToString(" · ").ifBlank { track.id },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.engine.selectAudio(track.id); showAudioDialog = false }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            },
        )
    }
}

private fun openWithExternalPlayer(
    context: android.content.Context,
    link: dev.endlesssea.extensions.api.model.VideoLink,
) {
    val sourceUri = runCatching { android.net.Uri.parse(link.url) }.getOrNull()
    if (sourceUri == null || sourceUri.scheme?.let { it in setOf("content", "file", "http", "https") } != true) {
        android.widget.Toast.makeText(context, "Cette source ne peut pas être transmise à un lecteur externe.", android.widget.Toast.LENGTH_LONG).show()
        return
    }
    val targetUri = if (sourceUri.scheme == "file") {
        runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "dev.endlesssea.fileprovider",
                java.io.File(sourceUri.path.orEmpty()),
            )
        }.getOrElse {
            android.widget.Toast.makeText(context, "Ce fichier n'est pas partageable avec les autres applications.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
    } else sourceUri
    val extension = targetUri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
    val mimeType = context.contentResolver.getType(targetUri) ?: when (extension) {
        "m3u8" -> "application/vnd.apple.mpegurl"
        "mpd" -> "application/dash+xml"
        else -> "video/*"
    }
    val viewIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
        setDataAndType(targetUri, mimeType)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = android.content.ClipData.newRawUri("Vidéo", targetUri)
    }
    if (link.headers.isNotEmpty()) {
        android.widget.Toast.makeText(
            context,
            "Attention : certains lecteurs externes ne reprennent pas les en-têtes du serveur. La lecture EndlessSea reste disponible.",
            android.widget.Toast.LENGTH_LONG,
        ).show()
    }
    runCatching {
        context.startActivity(android.content.Intent.createChooser(viewIntent, "Choisir un lecteur vidéo"))
    }.onFailure {
        android.widget.Toast.makeText(context, "Aucun lecteur externe compatible trouvé.", android.widget.Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun sheetLimit() = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.88f

@Composable
private fun TextButtonBack(onBack: () -> Unit) {
    TextButton(onClick = onBack) { Text(dev.endlesssea.app.i18n.t("Retour")) }
}


/**
 * §stats — surimpression technique demandée dans la conversation « lecteur
 * complet » : résolution, débit, codec, images/s, images perdues, tampon,
 * vitesse, position et nombre de segments Megaskip connus.
 */
@Composable
private fun PlayerStatsOverlay(
    stats: dev.endlesssea.player.PlayerStats,
    positionMs: Long,
    durationMs: Long,
    speed: Float,
    segmented: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xBD090C14),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                dev.endlesssea.app.i18n.t("STATISTIQUES VIDÉO"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            listOf(
                "Résolution" to stats.resolution,
                "Plage / HDR" to stats.dynamicRangeLabel,
                "FPS / Écran" to stats.fpsLabel,
                "Débit" to stats.bitrateLabel,
                "Codec" to stats.codec.ifBlank { "—" },
                "Décodeur" to stats.decoderName.ifBlank { "—" },
                "Rendu" to if (stats.gpuEffectsActive) "GPU CAS" else "Natif (0 lag)",
                "Perdues" to stats.droppedFrames.toString(),
                "Tampon" to stats.bufferedLabel,
                "Vitesse" to "%.2f×".format(speed),
                "Position" to "${formatTime(positionMs)} / ${formatTime(durationMs)}",
                "Segments" to segmented.toString(),
            ).forEach { (label, value) ->
                Row(Modifier.padding(vertical = 1.dp)) {
                    Text(
                        dev.endlesssea.app.i18n.t(label),
                        color = Color.White.copy(alpha = 0.68f),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(88.dp),
                    )
                    Text(
                        value,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun SkipLengthWheel(initial: Int, onCenter: (Int) -> Unit) {
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = initial.coerceIn(0, 255))
    androidx.compose.runtime.LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow {
            val info = listState.layoutInfo
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { kotlin.math.abs((it.offset + it.size / 2) - viewportCenter) }?.index ?: initial
        }.collect { onCenter(it.coerceIn(0, 255)) }
    }
    Box(Modifier.fillMaxWidth().height(180.dp)) {
        Box(
            Modifier.align(Alignment.Center).fillMaxWidth().height(36.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), RoundedCornerShape(8.dp)),
        )
        androidx.compose.foundation.lazy.LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 72.dp),
        ) {
            items(256) { second ->
                Text(
                    "${second}s",
                    modifier = Modifier.height(36.dp).clickable {
                        onCenter(second)
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}


