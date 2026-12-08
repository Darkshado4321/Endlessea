package dev.endlesssea.app.ui.player

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.endlesssea.app.ui.player.session.PlaybackRecoveryState
import dev.endlesssea.app.ui.player.session.PlaybackRecoveryStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.data.db.WatchHistoryDao
import dev.endlesssea.data.db.WatchHistoryEntity
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.player.EsPlayer
import dev.endlesssea.player.SubtitleStyle
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/** Préréglage de filtre vidéo sauvegardé (teinte/saturation/luminosité). */
data class VideoFilterPreset(val name: String, val brightness: Float, val saturation: Float, val hue: Float)

data class PlayerUiState(
    val title: String = "",
    val loading: Boolean = true,
    val controlsVisible: Boolean = true,
    val locked: Boolean = false,
    val speed: Float = 1f,
    val error: String? = null,
    val positionMs: Long = 0,
    val bufferedPositionMs: Long = 0,
    val playlist: List<PlayerLaunchStore.QueueItem> = emptyList(),
    val playlistIndex: Int = -1,
    val durationMs: Long = 0,
    val skipSeconds: Int = 10,
    /** §mégaskip : secondes du grand saut (bouton dédié). */
    val megaSkipSeconds: Int = 85,
    /** §auto-skip : sauter seul les marqueurs intro/outro. */
    val autoSkipMarkers: Boolean = true,
    /** Liens de la lecture courante (sélecteur qualité §qualité-lecteur). */
    val links: List<VideoLink> = emptyList(),
    /** Index du lien actuellement joué (pour le badge du dialogue qualité). */
    val currentLinkIndex: Int = 0,
    // Filtre vidéo courant (constant : aucun = tout à 0)
    val filterBrightness: Float = 0f,
    val filterSaturation: Float = 0f,
    val filterHue: Float = 0f,
    val filterPresetName: String = "none",
    val savedPresets: List<VideoFilterPreset> = emptyList(),
    /** Affichage bref du saut (double appui) : « −15 s » / « +15 s » ou null. */
    val skipFlash: String? = null,
    /** §minuterie : timestamp de fin de minuterie (null = inactive), pause auto. */
    val sleepEndAt: Long? = null,
    /** Notification brève affichée en surimpression (ex: pause par minuterie). */
    val toast: String? = null,
    /** §épisode-suivant : y a-t-il un élément avant / après dans la file ? */
    val hasPrev: Boolean = false,
    val hasNext: Boolean = false,
    // §filtres-video : réglages avancés (contraste, gamma, netteté, température)
    val filterContrast: Float = 1f,
    val filterGamma: Float = 1f,
    val filterSharp: Float = 0f,
    val filterTemp: Float = 0f,
    /** §amelioration-video : "none" | "net" | "eclat" | "doux" | "cinema" | "nuit". */
    val enhance: String = "none",
    /** §upscale : facteur d'agrandissement (1 = natif, 1.5, 2). */
    val videoScale: Float = 1f,
    /** §upscale : intensité du renforcement de contours (0..2). */
    val videoSharpen: Float = 0.6f,
    // ---------------------------------------------------------------- megaskip
    /** Segments connus du média courant (intro / récap / générique / aperçu). */
    val skipSegments: List<dev.endlesssea.app.skip.SkipSegment> = emptyList(),
    /** Segment en cours de lecture (bouton « Passer » affiché). */
    val activeSkip: dev.endlesssea.app.skip.SkipSegment? = null,
    /** Secondes restantes avant le saut automatique (null = pas de compte à rebours). */
    val skipCountdown: Int? = null,
    /** Boutons de saut personnalisés (base locale, hors-ligne). */
    val skipButtons: List<dev.endlesssea.app.skip.CustomSkipButton> = emptyList(),
    /** Réglages Megaskip (auto-saut, fournisseurs, délai). */
    val skipSettings: dev.endlesssea.app.skip.SkipSettings = dev.endlesssea.app.skip.SkipSettings(),
    /** §stats : surimpression technique visible. */
    val statsVisible: Boolean = false,
    /** §segments : état du chargement des segments (pour le bouton « Rafraîchir »). */
    val skipLoading: Boolean = false,
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext context: Context,
    okHttp: OkHttpClient,
    private val historyDao: WatchHistoryDao,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    private val skipRepository: dev.endlesssea.app.skip.SkipRepository,
    private val mediaDao: dev.endlesssea.data.db.MediaDao,
    /** §suivi (conversation 11) : épisodes vus synchronisés avec les services. */
    private val trackers: dev.endlesssea.app.tracking.TrackerRepository,
    private val recoveryResolver: PlaybackRecoveryResolver,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val pipEnabled = prefs.pipEnabled
    val engine = EsPlayer(context, okHttp, viewModelScope)
    private val okHttpClient = okHttp
    private val appContext = context

    /** §thermique (conversation 1) : surveille la chauffe pendant la lecture. */
    private val thermal = dev.endlesssea.player.ThermalMonitor(context, viewModelScope)
    val thermalStatus: kotlinx.coroutines.flow.StateFlow<Int> = thermal.status
    val thermalLabel: String get() = thermal.label
    val extra: dev.endlesssea.app.di.PlayerExtraPrefs get() = prefs.extra
    val net: dev.endlesssea.app.di.NetworkDownloadPrefs get() = prefs.net
    val appPrefs: dev.endlesssea.app.di.AppPrefs get() = prefs

    val abLoop = engine.abLoop
    val mirrorHorizontal = engine.mirrorHorizontal
    val flipVertical = engine.flipVertical

    private val batteryMonitor = dev.endlesssea.player.PlayerBatteryMonitor(appContext) { pct ->
        engine.pause()
        showBriefToast("Batterie faible ($pct %) — lecture mise en pause")
    }
    val lowBatteryWarningPercent: StateFlow<Int?> = batteryMonitor.lowBatteryWarningPercent
    fun dismissLowBatteryWarning() = batteryMonitor.dismissWarning()

    private val batterySaverController = dev.endlesssea.player.PlayerBatterySaverController(appContext)
    val batterySaverState: StateFlow<dev.endlesssea.player.BatterySaverState> = batterySaverController.state

    fun toggleBatterySaver() {
        batterySaverController.toggleUserMode()
        val active = batterySaverController.state.value.active
        showBriefToast(
            if (active) "Économie d'énergie lecteur activée (720p max, GPU & réseau allégés)"
            else "Économie d'énergie lecteur désactivée",
        )
    }

    fun setBatterySaverOverride(enabled: Boolean?) {
        batterySaverController.setUserEnabled(enabled)
        val st = batterySaverController.state.value
        showBriefToast(
            when {
                enabled == null -> if (st.active) "Économie d'énergie auto (active)" else "Économie d'énergie auto (désactivée)"
                enabled -> "Économie d'énergie lecteur activée (720p max, GPU & réseau allégés)"
                else -> "Économie d'énergie lecteur désactivée"
            },
        )
    }

    private val castController = dev.endlesssea.player.PlayerCastController(appContext)
    val castDevices: StateFlow<List<dev.endlesssea.player.CastDeviceUi>> = castController.devices
    val isCasting: StateFlow<Boolean> = castController.isCasting
    val castSdkAvailable: StateFlow<Boolean> = castController.sdkAvailable
    val activeCastDeviceName: StateFlow<String?> = castController.activeDeviceName
    val castStatusMessage: StateFlow<String?> = castController.statusMessage

    val adaptiveBitrateEnabled: StateFlow<Boolean> = engine.adaptiveBitrateEnabled

    fun setAdaptiveBitrateEnabled(enabled: Boolean) {
        engine.setAdaptiveBitrateEnabled(enabled)
        showBriefToast(
            if (enabled) "Débit adaptatif (ABR) activé" else "Débit adaptatif (ABR) verrouillé",
        )
    }

    fun refreshCastDevices() = castController.startDiscovery()
    fun stopCastDiscovery() = castController.stopDiscovery()
    fun selectCastDevice(routeId: String) {
        val state = _uiState.value
        val link = state.links.getOrNull(state.currentLinkIndex) ?: return
        val pos = engine.player.currentPosition.coerceAtLeast(state.positionMs)
        engine.pause()
        castController.connectToRoute(routeId, link.url, state.title, pos)
    }
    fun castCurrentMedia() {
        val state = _uiState.value
        val link = state.links.getOrNull(state.currentLinkIndex) ?: return
        val pos = engine.player.currentPosition.coerceAtLeast(state.positionMs)
        engine.pause()
        castController.castMedia(link.url, state.title, pos)
    }
    fun stopCasting() = castController.disconnect()

    private val _bookmarks = MutableStateFlow<List<Pair<Long, String>>>(emptyList())
    val bookmarks: StateFlow<List<Pair<Long, String>>> = _bookmarks

    private val _danmakuComments = MutableStateFlow<List<DanmakuComment>>(emptyList())
    val danmakuComments: StateFlow<List<DanmakuComment>> = _danmakuComments

    private val _lyricsResults = MutableStateFlow<List<LyricsTrack>>(emptyList())
    val lyricsResults: StateFlow<List<LyricsTrack>> = _lyricsResults
    private val _selectedLyrics = MutableStateFlow<LyricsTrack?>(null)
    val selectedLyrics: StateFlow<LyricsTrack?> = _selectedLyrics
    private val _lyricsLoading = MutableStateFlow(false)
    val lyricsLoading: StateFlow<Boolean> = _lyricsLoading

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState

    private data class SessionRequest(
        val launch: PlayerLaunchStore.Launch? = null,
        val recovery: PlaybackRecoveryState? = null,
    )

    private val recoveryStore = PlaybackRecoveryStore(savedStateHandle)
    private val sessionOwner = dev.endlesssea.app.ui.player.session.PlaybackSessionOwner<SessionRequest> {
        it.launch?.links?.isNotEmpty() == true || it.recovery?.isValid == true
    }
    private val autoAdvanceGate = PlaybackAutoAdvanceGate()

    /** Called on every Activity creation; a retained ViewModel never consumes or rebuilds twice. */
    fun attachSession() {
        var hadPendingLaunch = false
        when (val attachment = sessionOwner.attach(
            consume = {
                PlayerLaunchStore.consumePending().also { hadPendingLaunch = it != null }
                    ?.let { SessionRequest(launch = it) }
            },
            restore = {
                if (hadPendingLaunch) null else recoveryStore.read()?.let { SessionRequest(recovery = it) }
            },
        )) {
            is dev.endlesssea.app.ui.player.session.PlaybackSessionOwner.Attachment.Start -> {
                val request = attachment.request
                val launch = request.launch
                if (launch != null) {
                    prepare(launch.mediaId, launch.episodeId, launch.title.ifBlank { "Lecture" },
                        launch.links, launch.startIndex)
                } else {
                    request.recovery?.let(::restorePlayback)
                }
            }
            dev.endlesssea.app.ui.player.session.PlaybackSessionOwner.Attachment.Retained -> Unit
            dev.endlesssea.app.ui.player.session.PlaybackSessionOwner.Attachment.Unavailable -> {
                _uiState.value = _uiState.value.copy(loading = false,
                    error = "Session de lecture indisponible. Rouvrez la vidéo depuis sa fiche ou la bibliothèque.")
            }
        }
    }

    private fun restorePlayback(state: PlaybackRecoveryState) {
        _uiState.value = _uiState.value.copy(loading = true, error = null, title = state.title)
        viewModelScope.launch {
            try {
                val restored = recoveryResolver.restore(state)
                PlayerLaunchStore.setQueue(restored.queue, restored.queueIndex)
                PlayerLaunchStore.resolver = { id -> recoveryResolver.resolveLinks(state.mediaId, id) }
                PlayerLaunchStore.updateMarkers(
                    restored.queue.getOrNull(restored.queueIndex)?.markers ?: PlayerLaunchStore.SkipMarkers(),
                )
                prepare(
                    mediaId = state.mediaId,
                    episodeId = state.episodeId,
                    title = state.title.ifBlank { "Lecture" },
                    links = restored.links,
                    startIndex = 0,
                    recoveryPositionMs = state.positionMs,
                ).join()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    error = "Reprise impossible : ${error.message ?: "source indisponible"}. Rouvrez la vidéo depuis sa fiche.",
                )
            }
        }
    }

    /** Explicit retry for a transient offline/network failure while restoring a session. */
    fun retryRecovery() {
        recoveryStore.read()?.let(::restorePlayback)
    }

    /** Do not relaunch a task after the user intentionally closed the player. */
    fun clearRecoverySession() = recoveryStore.clear()

    private var episodeId: String? = null
    private var mediaId: String? = null
    private var countThisSession = true

    /** §megaskip : dernier état des fournisseurs (détecte un changement de réglage). */
    private var skipSettingsSnapshot: dev.endlesssea.app.skip.SkipSettings? = null

    private fun skipSettingsChanged(now: dev.endlesssea.app.skip.SkipSettings): Boolean {
        val before = skipSettingsSnapshot ?: return false
        skipSettingsSnapshot = now
        return before.providerTheIntroDb != now.providerTheIntroDb ||
            before.providerIntroDb != now.providerIntroDb ||
            before.providerAniSkip != now.providerAniSkip
    }

    private var effectsJob: kotlinx.coroutines.Job? = null
    private var appliedEffectSettings: List<Any>? = null

    init {
        // Smart GL chain: only attach VideoEffects when rendering on texture AND filters/upscale are active.
        runCatching { engine.setVideoEffectsEnabled(false) }
        runCatching { engine.applyRenderConfig(prefs.buildPlayerRenderConfig()) }
        viewModelScope.launch {
            prefs.videoRender.collect { mode ->
                val identity = buildEffectiveVideoSettings().isIdentity()
                val embed = prefs.mediacodecEmbed.value
                runCatching { engine.setVideoEffectsEnabled(!embed && mode != "surface" && !identity) }
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.debanding, prefs.debandThreshold, prefs.debandGrain,
                prefs.enableHdrToys, prefs.hdrToysToneMapping,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                syncRenderAndEffects()
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.hdrToysGamutMapping, prefs.boostSdrToHdr, prefs.hdrScreenOutput,
                prefs.astraShadowWeight, prefs.astraExposureValue,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                syncRenderAndEffects()
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.requestedDecoder, prefs.mediacodecEmbed, prefs.gpuNext,
                prefs.useVulkan, prefs.playbackEngine,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                syncRenderAndEffects()
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.tryHwDec, prefs.doviProfile7, prefs.mpvSharpen, prefs.inverseToneMapping,
            ) { a, b, c, d -> listOf<Any>(a, b, c, d) }.collect {
                syncRenderAndEffects()
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.extra.anime4kMode, prefs.extra.anime4kTier, prefs.extra.anime4k4k,
                prefs.extra.postProcessingFx, prefs.extra.shaderPreset,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                rebuildEffects()
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.extra.colorBrightness, prefs.extra.colorContrast, prefs.extra.colorSaturation,
                prefs.extra.colorGamma, prefs.extra.colorTemperature,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                rebuildEffects()
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.extra.colorHue, prefs.extra.colorSharpness, prefs.extra.fxBloom,
                prefs.extra.fxScanlines, prefs.extra.fxVignette,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                rebuildEffects()
            }
        }
        // §audio : sync 7-band EQ, 2D Tone Pad, AutoEq, DRC, Spatializer, Pitch Correction & Boost
        fun pushAudioConfig() {
            runCatching {
                engine.applyAudioConfig(prefs.extra.buildAudioProcessingConfig(prefs.audioBoostPercent.value))
            }
        }
        pushAudioConfig()
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.audioBoostPercent, prefs.extra.eqEnabled, prefs.extra.eqPreset,
                prefs.extra.eqCustomBands, prefs.extra.audioPitchCorrection,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect { pushAudioConfig() }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.extra.tonePadEnabled, prefs.extra.tonePadX, prefs.extra.tonePadY,
                prefs.extra.tonePadFocused, prefs.extra.autoEqId,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect { pushAudioConfig() }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.extra.autoEqCustomRaw, prefs.extra.audioDrcEnabled, prefs.extra.audioSpatialEnabled,
            ) { a, b, c -> listOf<Any>(a, b, c) }.collect { pushAudioConfig() }
        }
        // §sous-titres / §audio : décalage des pistes externes
        runCatching { engine.setSubtitleDelay(prefs.subtitleDelayMs.value.toLong()) }
        // §thermique & batterie : surveillance thermique, économie d'énergie et coupure préventive < 15 %
        thermal.start()
        batteryMonitor.start()
        batterySaverController.start()
        viewModelScope.launch {
            batterySaverController.state.collect { st ->
                engine.setBatterySaverActive(st.active, st.capVideoHeightPx ?: 720)
                rebuildEffects()
            }
        }
        viewModelScope.launch {
            engine.playbackEnded.collect { generation ->
                if (generation != engine.currentPlaybackGeneration) return@collect
                val queue = PlayerLaunchStore.queue
                val index = PlayerLaunchStore.queueIndex
                val nextIndex = autoAdvanceGate.nextIndex(
                    generation = generation,
                    queueSize = queue.size,
                    currentIndex = index,
                    loading = _uiState.value.loading,
                ) ?: return@collect
                playQueueOffset(nextIndex - index)
            }
        }
        viewModelScope.launch {
            thermal.status.collect { status ->
                if (!prefs.thermalGuard.value) return@collect
                val hotTarget = prefs.upscaleTarget.value
                if (hotTarget in setOf(720, 1080, 1440, 2160)) {
                    val cooled = when {
                        status >= 4 -> 0
                        hotTarget == 2160 -> 1080
                        hotTarget == 1440 -> 720
                        hotTarget == 1080 -> 720
                        else -> 0
                    }
                    if (status >= 3 && cooled != hotTarget) {
                        prefs.setUpscaleTarget(cooled)
                        _uiState.value = _uiState.value.copy(toast = "Appareil chaud : upscaling réduit (${if (cooled == 0) "natif" else "${cooled}p"})")
                        kotlinx.coroutines.delay(1_800)
                        _uiState.value = _uiState.value.copy(toast = null)
                    }
                }
                val current = dev.endlesssea.player.UpscalingLevel.of(prefs.upscaleLevel.value)
                if (current == dev.endlesssea.player.UpscalingLevel.OFF) return@collect
                // modéré = on évite le cran le plus lourd ; sévère = un cran de
                // plus ; critique = upscaling coupé.
                val steps = when {
                    status >= 4 -> 3
                    status >= 3 -> 1
                    status == 2 && current == dev.endlesssea.player.UpscalingLevel.QUALITY -> 1
                    else -> 0
                }
                if (steps == 0) return@collect
                val next = dev.endlesssea.player.UpscalingLevel.downgrade(current, steps)
                if (next != current) {
                    prefs.setUpscaleLevel(next.id)
                    prefs.setVideoScale(next.scale)
                    prefs.setVideoSharpen(next.sharpen)
                    _uiState.value = _uiState.value.copy(
                        toast = "Appareil chaud : upscaling → ${next.label}",
                    )
                    kotlinx.coroutines.delay(1_800)
                    _uiState.value = _uiState.value.copy(toast = null)
                }
            }
        }
        // Persistance de la position toutes les 5 s (spec §7 « mémorisation de la position »)
        viewModelScope.launch {
            while (isActive) {
                delay(5_000)
                persistPosition()
            }
        }
        // Progression live (barre de lecture)
        viewModelScope.launch {
            while (isActive) {
                _uiState.value = _uiState.value.copy(
                    positionMs = engine.player.currentPosition.coerceAtLeast(0),
                    bufferedPositionMs = engine.player.bufferedPosition.coerceAtLeast(0),
                    durationMs = engine.player.duration.coerceAtLeast(0),
                )
                // §megaskip : détection du segment courant + saut automatique
                handleSkipAt(engine.player.currentPosition.coerceAtLeast(0))
                val measuredDuration = engine.player.duration
                if (!skipDurationRetried && measuredDuration > 20_000L &&
                    _uiState.value.skipSegments.isEmpty() && !_uiState.value.skipLoading
                ) {
                    skipDurationRetried = true
                    loadSkipSegments(force = true)
                }
                if (engine.player.playbackState == androidx.media3.common.Player.STATE_ENDED) persistPosition()
                delay(if (batterySaverController.state.value.active) 1_200L else 500L)
            }
        }
        // Préférences lecteur : saut double appui + dernier filtre utilisé
        viewModelScope.launch {
            prefs.skipSeconds.collect { v ->
                val title = mediaId?.let { prefs.titleSkipSeconds(it) }
                _uiState.value = _uiState.value.copy(skipSeconds = title ?: v)
            }
        }
        viewModelScope.launch {
            prefs.megaSkipSeconds.collect { v ->
                val title = mediaId?.let { prefs.titleMegaSkipSeconds(it) }
                _uiState.value = _uiState.value.copy(megaSkipSeconds = title ?: v)
            }
        }
        viewModelScope.launch {
            prefs.autoSkipMarkers.collect { v -> _uiState.value = _uiState.value.copy(autoSkipMarkers = v) }
        }
        viewModelScope.launch {
            prefs.videoPresetsJson.collect { _uiState.value = _uiState.value.copy(savedPresets = parsePresets(it)) }
        }
        // §application-immediate : TOUT réglage d'image (y compris changé depuis
        // la page Réglages pendant la lecture) reconstruit la chaîne d'effets
        // sur-le-champ — plus besoin de quitter puis rouvrir la vidéo.
        viewModelScope.launch {
            prefs.upscaleTarget.collect { rebuildEffects() }
        }
        viewModelScope.launch {
            prefs.videoScale.collect { v ->
                _uiState.value = _uiState.value.copy(videoScale = v); rebuildEffects()
            }
        }
        viewModelScope.launch {
            prefs.videoSharpen.collect { v ->
                _uiState.value = _uiState.value.copy(videoSharpen = v); rebuildEffects()
            }
        }
        viewModelScope.launch {
            prefs.videoEnhance.collect { v ->
                _uiState.value = _uiState.value.copy(enhance = v); rebuildEffects()
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.videoContrast, prefs.videoGamma, prefs.videoSharp, prefs.videoTemp,
            ) { c, g, sh, t -> listOf(c, g, sh, t) }.collect { v ->
                _uiState.value = _uiState.value.copy(
                    filterContrast = v[0], filterGamma = v[1],
                    filterSharp = v[2], filterTemp = v[3],
                )
                rebuildEffects()
            }
        }
        _uiState.value = _uiState.value.copy(
            filterContrast = prefs.videoContrast.value,
            filterGamma = prefs.videoGamma.value,
            filterSharp = prefs.videoSharp.value,
            filterTemp = prefs.videoTemp.value,
            enhance = prefs.videoEnhance.value,
            videoScale = prefs.videoScale.value,
            videoSharpen = prefs.videoSharpen.value,
        )
        applyFilter(
            prefs.videoBrightness.value, prefs.videoSaturation.value, prefs.videoHue.value,
            prefs.videoPreset.value, persist = false,
        )
        // §megaskip : réglages (auto-saut par type, fournisseurs, délai) en direct
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.skipAutoIntro, prefs.skipAutoRecap, prefs.skipAutoCredits,
                prefs.skipAutoPreview, prefs.skipCountdown,
            ) { a, b, c, d, countdown -> listOf(a, b, c, d) to countdown }.collect { (flags, countdown) ->
                _uiState.value = _uiState.value.copy(
                    skipSettings = _uiState.value.skipSettings.copy(
                        autoIntro = flags[0], autoRecap = flags[1],
                        autoCredits = flags[2], autoPreview = flags[3],
                        countdownSec = countdown,
                    ),
                )
            }
        }
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                prefs.skipProviderTheIntroDb, prefs.skipProviderIntroDb, prefs.skipProviderAniSkip,
                prefs.skipShowButton,
            ) { a, b, c, d -> listOf(a, b, c, d) }.collect { flags ->
                val settings = _uiState.value.skipSettings.copy(
                    providerTheIntroDb = flags[0], providerIntroDb = flags[1],
                    providerAniSkip = flags[2], showButton = flags[3],
                )
                _uiState.value = _uiState.value.copy(skipSettings = settings)
                // Un changement de fournisseurs relance la recherche (cache conservé).
                if (skipSettingsChanged(settings)) loadSkipSegments(force = true)
            }
        }
        skipSettingsSnapshot = _uiState.value.skipSettings
        viewModelScope.launch {
            prefs.playerStats.collect { v -> _uiState.value = _uiState.value.copy(statsVisible = v) }
        }
        // §megaskip : boutons personnalisés (base locale → dispo hors-ligne)
        viewModelScope.launch {
            skipRepository.observeButtons().collect { buttons ->
                _uiState.value = _uiState.value.copy(skipButtons = buttons)
            }
        }
    }

    // ------------------------------------------------------------------ filtres vidéo

    private fun parsePresets(json: String): List<VideoFilterPreset> = runCatching {
        val arr = org.json.JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    VideoFilterPreset(
                        name = o.getString("name"),
                        brightness = o.optDouble("b", 0.0).toFloat(),
                        saturation = o.optDouble("s", 0.0).toFloat(),
                        hue = o.optDouble("h", 0.0).toFloat(),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    /** Applique le triplet au moteur (et persiste si [persist]=true). Valeurs -100..100 / hue -180..180. */
    fun applyFilter(brightness: Float, saturation: Float, hue: Float, presetName: String, persist: Boolean = true) {
        _uiState.value = _uiState.value.copy(
            filterBrightness = brightness, filterSaturation = saturation,
            filterHue = hue, filterPresetName = presetName,
        )
        if (persist) prefs.setVideoFilter(brightness, saturation, hue, presetName)
        rebuildEffects()
    }

    /** §filtres-video : contraste / gamma (via luminosité) / netteté / température. */
    fun applyAdvanced(contrast: Float, gamma: Float, sharp: Float, temp: Float) {
        _uiState.value = _uiState.value.copy(
            filterContrast = contrast, filterGamma = gamma,
            filterSharp = sharp, filterTemp = temp,
        )
        prefs.setVideoAdvanced(contrast, gamma, sharp, temp)
        rebuildEffects()
    }

    /** §amelioration-video : profils d'amélioration d'image légers (sans surcoût GPU notable). */
    /** §upscale : facteur d'agrandissement choisi par l'utilisateur. */
    fun setVideoScale(v: Float) {
        _uiState.value = _uiState.value.copy(videoScale = v)
        prefs.setVideoScale(v)
        rebuildEffects()
    }

    /** §upscale : intensité du renforcement de contours. */
    fun setVideoSharpen(v: Float) {
        _uiState.value = _uiState.value.copy(videoSharpen = v)
        prefs.setVideoSharpen(v)
        rebuildEffects()
    }

    fun setEnhance(mode: String) {
        _uiState.value = _uiState.value.copy(enhance = mode)
        prefs.setVideoEnhance(mode)
        rebuildEffects()
    }

    /**
     * Recompose TOUTE la chaîne d'effets (filtres + amélioration) et la pousse au
     * moteur. Un seul point d'entrée : c'est ce qui corrige les filtres « qui ne
     * s'appliquaient qu'après avoir quitté la vidéo » (chaînes concurrentes).
     */
    private fun effectSettings(): List<Any> = _uiState.value.let {
        listOf(
            it.videoScale, it.videoSharpen, it.enhance, it.filterContrast, it.filterGamma,
            it.filterSharp, it.filterTemp, it.filterBrightness, it.filterSaturation, it.filterHue,
            prefs.upscaleTarget.value, prefs.debanding.value, prefs.debandThreshold.value,
            prefs.debandGrain.value, prefs.enableHdrToys.value, prefs.hdrToysToneMapping.value,
            prefs.hdrToysGamutMapping.value, prefs.boostSdrToHdr.value, prefs.hdrScreenOutput.value,
            prefs.astraShadowWeight.value, prefs.astraExposureValue.value,
            prefs.mpvSharpen.value, prefs.inverseToneMapping.value, prefs.mediacodecEmbed.value,
            prefs.extra.anime4kMode.value, prefs.extra.anime4kTier.value, prefs.extra.anime4k4k.value,
            prefs.extra.postProcessingFx.value, prefs.extra.shaderPreset.value,
            prefs.extra.colorBrightness.value, prefs.extra.colorContrast.value,
            prefs.extra.colorSaturation.value, prefs.extra.colorGamma.value,
            prefs.extra.colorTemperature.value, prefs.extra.colorHue.value,
            prefs.extra.colorSharpness.value, prefs.extra.fxBloom.value,
            prefs.extra.fxScanlines.value, prefs.extra.fxVignette.value,
            batterySaverController.state.value.suppressGpuShaders,
        )
    }

    private fun syncRenderAndEffects() {
        runCatching { engine.applyRenderConfig(prefs.buildPlayerRenderConfig()) }
        rebuildEffects()
    }

    private fun rebuildEffects() {
        effectsJob?.cancel()
        val settings = effectSettings()
        if (settings == appliedEffectSettings) return
        effectsJob = viewModelScope.launch {
            // Slider and preference emissions are one edit, not many graph rebuilds/seeks.
            delay(120)
            runCatching { applyCurrentEffects(settings) }.onFailure {
                _uiState.value = _uiState.value.copy(toast = "Réglage vidéo refusé : ${it.message ?: "valeur invalide"}")
            }
        }
    }

    private fun buildEffectiveVideoSettings(): dev.endlesssea.player.LiveVideoSettings {
        if (batterySaverController.state.value.suppressGpuShaders) {
            return dev.endlesssea.player.LiveVideoSettings()
        }
        val st = _uiState.value
        val cfg = prefs.buildPlayerRenderConfig()
        val style = when (st.enhance) {
            "anime" -> dev.endlesssea.player.LiveVideoSettings(saturation = .08f, sharpness = .55f)
            "anime_fort" -> dev.endlesssea.player.LiveVideoSettings(saturation = .12f, contrast = 1.08f, sharpness = .95f)
            "net" -> dev.endlesssea.player.LiveVideoSettings(saturation = .04f, sharpness = .35f)
            "propre" -> dev.endlesssea.player.LiveVideoSettings(contrast = 1.06f, sharpness = .72f, saturation = .03f)
            "eclat" -> dev.endlesssea.player.LiveVideoSettings(saturation = .18f, contrast = 1.22f)
            "doux" -> dev.endlesssea.player.LiveVideoSettings(brightness = .02f, saturation = -.06f, contrast = .92f)
            "cinema" -> dev.endlesssea.player.LiveVideoSettings(contrast = 1.1f, temperature = .4f)
            "nuit" -> dev.endlesssea.player.LiveVideoSettings(brightness = .14f, contrast = .95f)
            else -> dev.endlesssea.player.LiveVideoSettings()
        }
        val extraTarget = if (prefs.extra.anime4k4k.value && prefs.upscaleTarget.value == 0) 2160 else prefs.upscaleTarget.value
        val target = if (cfg.mediacodecEmbed) 0 else extraTarget.let { if (it in setOf(720, 1080, 1440, 2160)) it else 0 }
        val effectiveSharp = maxOf(
            style.sharpness,
            st.filterSharp * .85f,
            cfg.mpvSharpen,
            prefs.extra.colorSharpness.value,
            if (target > 0) maxOf(st.videoSharpen, 0.45f) else 0f,
        )
        val debandInt = when (cfg.debandMode) {
            dev.endlesssea.player.DebandMode.CPU -> 1
            dev.endlesssea.player.DebandMode.GPU -> 2
            dev.endlesssea.player.DebandMode.NONE -> 0
        }
        val hdrTone = if (cfg.enableHdrToys) cfg.hdrToysToneMapping.shaderMode else 0
        val hdrGamut = if (cfg.enableHdrToys) cfg.hdrToysGamutMapping.shaderMode else 0
        val hdrBoost = when {
            cfg.hdrScreenOutput && cfg.boostSdrToHdr -> 0.55f
            cfg.inverseToneMapping -> 0.45f
            else -> 0f
        }
        val baseCombined = style.copy(
            brightness = style.brightness + st.filterBrightness / 100f,
            saturation = style.saturation + st.filterSaturation / 100f,
            hue = st.filterHue,
            contrast = style.contrast * st.filterContrast,
            gamma = st.filterGamma,
            temperature = style.temperature + st.filterTemp,
            sharpness = effectiveSharp,
            targetHeight = target,
            debandMode = if (cfg.mediacodecEmbed) 0 else debandInt,
            debandThreshold = cfg.debandThreshold.toFloat(),
            debandGrain = cfg.debandGrain.toFloat(),
            hdrToneMapMode = if (cfg.mediacodecEmbed) 0 else hdrTone,
            hdrBoost = if (cfg.mediacodecEmbed) 0f else hdrBoost,
            astraShadowWeight = cfg.astra.shadowWeight,
            astraExposure = cfg.astra.exposureValue,
            gamutMode = if (cfg.mediacodecEmbed) 0 else hdrGamut,
        )
        val mergedExtra = prefs.extra.buildLiveVideoSettings(baseCombined)
        val guardedTier = if (prefs.thermalGuard.value) {
            dev.endlesssea.player.UpscalingLevel.recommendUpscaleTier(
                dev.endlesssea.player.Anime4KTier.of(prefs.extra.anime4kTier.value),
                thermal.status.value,
            )
        } else {
            dev.endlesssea.player.Anime4KTier.of(prefs.extra.anime4kTier.value)
        }
        val allowA4k = !cfg.mediacodecEmbed && !(cfg.gpuNext && !prefs.isVulkanSupported)
        return mergedExtra.copy(
            brightness = baseCombined.brightness + prefs.extra.colorBrightness.value,
            contrast = baseCombined.contrast * prefs.extra.colorContrast.value,
            saturation = baseCombined.saturation + prefs.extra.colorSaturation.value,
            gamma = baseCombined.gamma * prefs.extra.colorGamma.value,
            temperature = baseCombined.temperature + prefs.extra.colorTemperature.value,
            hue = baseCombined.hue + prefs.extra.colorHue.value,
            anime4kMode = if (allowA4k) mergedExtra.anime4kMode else 0,
            anime4kStrength = if (allowA4k) guardedTier.sharpenGain else 0f,
            fxMode = if (cfg.mediacodecEmbed) 0 else mergedExtra.fxMode,
        ).bounded()
    }

    private fun applyCurrentEffects(settings: List<Any>) {
        val effective = buildEffectiveVideoSettings()
        val embed = prefs.mediacodecEmbed.value
        val shouldUseGpu = !embed && prefs.videoRender.value != "surface" && !effective.isIdentity()
        runCatching { engine.setVideoEffectsEnabled(shouldUseGpu) }
        engine.applyVideoSettings(effective)
        appliedEffectSettings = settings
    }

    fun applyPreset(preset: VideoFilterPreset) =
        applyFilter(preset.brightness, preset.saturation, preset.hue, preset.name)

    // ---- §minuterie (mpv-infinity) : 0/off ou 15/30/45/60 min puis pause automatique
    private var sleepJob: kotlinx.coroutines.Job? = null

    fun scheduleSleep(minutes: Int) {
        sleepJob?.cancel()
        sleepJob = null
        if (minutes <= 0) {
            _uiState.value = _uiState.value.copy(sleepEndAt = null, toast = "Minuterie désactivée")
            return
        }
        val endAt = System.currentTimeMillis() + minutes * 60_000L
        _uiState.value = _uiState.value.copy(sleepEndAt = endAt, toast = "Pause dans $minutes min")
        sleepJob = viewModelScope.launch {
            kotlinx.coroutines.delay(minutes * 60_000L)
            engine.pause()
            _uiState.value = _uiState.value.copy(sleepEndAt = null, toast = "Minuterie — lecture mise en pause")
        }
    }

    fun clearToast() { if (_uiState.value.toast != null) _uiState.value = _uiState.value.copy(toast = null) }

    /** Enregistre le filtre courant comme préréglage nommé (dans les préférences JSON). */
    fun saveCurrentAsPreset(name: String) {
        val n = name.trim().ifBlank { return }
        val current = _uiState.value
        val next = (current.savedPresets.filter { it.name != n } +
            VideoFilterPreset(n, current.filterBrightness, current.filterSaturation, current.filterHue))
        val arr = org.json.JSONArray()
        next.forEach {
            arr.put(org.json.JSONObject().apply {
                put("name", it.name); put("b", it.brightness.toDouble()); put("s", it.saturation.toDouble()); put("h", it.hue.toDouble())
            })
        }
        prefs.setVideoPresetsJson(arr.toString())
        _uiState.value = _uiState.value.copy(filterPresetName = n)
    }

    fun deletePreset(name: String) {
        val next = _uiState.value.savedPresets.filter { it.name != name }
        val arr = org.json.JSONArray()
        next.forEach {
            arr.put(org.json.JSONObject().apply {
                put("name", it.name); put("b", it.brightness.toDouble()); put("s", it.saturation.toDouble()); put("h", it.hue.toDouble())
            })
        }
        prefs.setVideoPresetsJson(arr.toString())
    }

    // ------------------------------------------------------------------ sauts

    /** Double appui à gauche/droite : avance/recul de [seconds], flash visuel côté écran. */
    private var skipFlashJob: kotlinx.coroutines.Job? = null
    private var skipFlashSeconds = 0L

    fun jumpBy(seconds: Int) {
        engine.seekBy(seconds * 1000L)
        skipFlashSeconds += seconds
        _uiState.value = _uiState.value.copy(
            skipFlash = if (skipFlashSeconds >= 0) "+${skipFlashSeconds} s" else "${skipFlashSeconds} s",
            positionMs = engine.positionMs.value,
        )
        skipFlashJob?.cancel()
        skipFlashJob = viewModelScope.launch {
            delay(700)
            skipFlashSeconds = 0L
            _uiState.value = _uiState.value.copy(skipFlash = null)
        }
    }

    /** Prépare la lecture (stream extension ou fichier local) puis reprend la position. */
    fun prepare(
        mediaId: String?,
        episodeId: String?,
        title: String,
        links: List<VideoLink>,
        startIndex: Int = 0,
        recoveryPositionMs: Long? = null,
    ) = viewModelScope.launch {
        if (links.isEmpty()) {
            _uiState.value = _uiState.value.copy(title = title, loading = false, error = "Aucun lien vidéo exploitable.")
            return@launch
        }
        _uiState.value = _uiState.value.copy(title = title, loading = true, error = null)
        this@PlayerViewModel.mediaId = mediaId
        this@PlayerViewModel.episodeId = episodeId
        refreshBookmarks()
        mediaId?.takeIf { it.isNotBlank() }?.let { id ->
            prefs.titleSkipSeconds(id)?.let { seconds -> _uiState.value = _uiState.value.copy(skipSeconds = seconds) }
            prefs.titleMegaSkipSeconds(id)?.let { seconds -> _uiState.value = _uiState.value.copy(megaSkipSeconds = seconds) }
        }
        val subtitleDelay = mediaId?.takeIf { it.isNotBlank() }?.let { prefs.titleSubtitleDelayMs(it) }
            ?: prefs.subtitleDelayMs.value
        runCatching { engine.setSubtitleDelay(subtitleDelay.toLong()) }
        val speed = mediaId?.takeIf { it.isNotBlank() }?.let { prefs.titlePlaybackSpeed(it) } ?: 1f
        runCatching { engine.setSpeed(speed) }
        _uiState.value = _uiState.value.copy(speed = speed)
        countThisSession = !PlayerLaunchStore.consumePrivate()
        dev.endlesssea.app.scene.SceneAnchor.consider(title, PlayerLaunchStore.queue.firstOrNull { it.episodeId == episodeId }?.episodeNumber)
        val selectedLinkIndex = startIndex.coerceIn(0, links.size - 1)
        links.getOrNull(selectedLinkIndex)?.let { link ->
            if (countThisSession) mediaId?.takeIf { it.isNotBlank() }?.let { prefs.rememberPlayback(it, link.server, link.audioLang.name) }
        }
        _uiState.value = _uiState.value.copy(links = links, currentLinkIndex = selectedLinkIndex)
        val recoveryIdentity = mediaId?.takeIf { it.isNotBlank() }?.let { id ->
            episodeId?.takeIf { it.isNotBlank() }?.let { id to it }
        }
        recoveryStore.save(recoveryIdentity?.let { (id, episode) ->
            PlaybackRecoveryState(id, episode, title, recoveryPositionMs?.coerceAtLeast(0L) ?: 0L)
        })
        val history = episodeId?.let { historyDao.byEpisode(it) }
        val resumeMs = recoveryPositionMs?.coerceAtLeast(0L)
            ?: history?.takeUnless { it.watched }?.positionMs?.coerceAtLeast(0L)
            ?: 0L
        recoveryStore.save(recoveryIdentity?.let { (id, episode) -> PlaybackRecoveryState(id, episode, title, resumeMs) })
        runCatching {
            engine.prepare(links, startPositionMs = resumeMs, startIndex = selectedLinkIndex)
            engine.play()
        }.onFailure {
            _uiState.value = _uiState.value.copy(error = it.message ?: "Lecture impossible", loading = false)
        }
        _uiState.value = _uiState.value.copy(loading = false)
        refreshQueueFlags()
        // §megaskip : segments du nouvel épisode (cache d'abord, réseau ensuite)
        _uiState.value = _uiState.value.copy(skipSegments = emptyList(), activeSkip = null)
        skipDurationRetried = false
        viewModelScope.launch {
            // On attend une durée exploitable (AniSkip l'exige) — au plus 6 s.
            var waited = 0
            while (engine.durationMs.value <= 0 && waited < 12) { delay(500); waited++ }
            loadSkipSegments()
        }
    }

    /**
     * §épisode-suivant — passe à l'élément voisin de la file (offset −1 ou +1).
     * Fonctionne pour les épisodes d'extension (liens résolus à la demande) comme
     * pour les vidéos locales (liens déjà connus).
     */
    fun playQueueOffset(offset: Int) = viewModelScope.launch {
        if (_uiState.value.loading) return@launch
        val queue = PlayerLaunchStore.queue
        val target = PlayerLaunchStore.queueIndex + offset
        if (target !in queue.indices) return@launch
        _uiState.value = _uiState.value.copy(loading = true, error = null)
        val item = queue[target]
        try {
        kotlinx.coroutines.withTimeout(90_000) {
        persistPosition()
        // The resolver rechecks local availability, so deletion/download during playback takes effect.
        val resolver = PlayerLaunchStore.resolver
        val id = item.episodeId
        val links = if (resolver != null && id != null) resolver(id) else item.links
        check(links.isNotEmpty()) { "Aucun lien pour « ${item.title} »" }
        PlayerLaunchStore.queueIndex = target
        PlayerLaunchStore.updateMarkers(item.markers)
        prepare(
            mediaId = item.mediaId ?: mediaId, episodeId = item.episodeId,
            title = item.title, links = links, startIndex = 0,
        ).join()
        }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            _uiState.value = _uiState.value.copy(toast = "La source ne répond pas. Réessayez.")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(toast = e.message ?: "Épisode indisponible")
        } finally {
            _uiState.value = _uiState.value.copy(loading = false)
        }
    }

    private suspend fun refreshQueueFlags() {
        val q = PlayerLaunchStore.queue
        val i = PlayerLaunchStore.queueIndex
        _uiState.value = _uiState.value.copy(
            playlist = q.map { item ->
                val saved = item.episodeId?.let { historyDao.byEpisode(it) }
                item.copy(positionMs = saved?.positionMs ?: item.positionMs,
                    durationMs = saved?.durationMs?.takeIf { it > 0L } ?: item.durationMs, watched = saved?.watched ?: item.watched)
            },
            playlistIndex = i,
            hasPrev = i > 0 && q.isNotEmpty(),
            hasNext = i >= 0 && i < q.lastIndex,
        )
    }

    fun playPlaylistIndex(index: Int) {
        if (_uiState.value.loading || index == PlayerLaunchStore.queueIndex) return
        playQueueOffset(index - PlayerLaunchStore.queueIndex)
    }
    val seekThumb get() = prefs.seekThumb
    val seekBuffer get() = prefs.seekBuffer
    val seekHideThumb get() = prefs.seekHideThumb
    fun setSeekThumb(v: Int) = prefs.setSeekThumb(v)
    fun setSeekBuffer(v: Int) = prefs.setSeekBuffer(v)
    fun setSeekHideThumb(v: Boolean) = prefs.setSeekHideThumb(v)

    fun togglePlayback() {
        if (dev.endlesssea.player.playbackButtonShowsPause(engine.player.playWhenReady,
                engine.player.playbackState, engine.player.playerError != null)) {
            engine.pause()
        } else {
            _uiState.value = _uiState.value.copy(error = null)
            engine.play()
        }
    }

    val screenBrightness get() = prefs.playerScreenBrightness
    fun setScreenBrightness(value: Int) = prefs.setPlayerScreenBrightness(value)

    fun setSpeed(speed: Float) {
        val value = dev.endlesssea.player.clampUserPlaybackSpeed(speed)
        engine.setSpeed(value)
        mediaId?.takeIf { it.isNotBlank() }?.let { prefs.setTitlePlaybackSpeed(it, value) }
        _uiState.value = _uiState.value.copy(speed = value)
    }

    /** §orientation-lecteur : mémorise le choix portrait/paysage. */
    fun setOrientationPreference(v: String) = prefs.setPlayerOrientation(v)

    /** §qualité-lecteur : bascule vers le lien i (même position) sans relancer l'activité. */
    fun switchQuality(index: Int) {
        if (index !in _uiState.value.links.indices || index == _uiState.value.currentLinkIndex) return
        _uiState.value.links.getOrNull(index)?.let { link ->
            mediaId?.takeIf { it.isNotBlank() && countThisSession }?.let { prefs.rememberPlayback(it, link.server, link.audioLang.name) }
        }
        val pos = engine.player.currentPosition.coerceAtLeast(0)
        engine.selectLink(index, pos)
        engine.play()
        _uiState.value = _uiState.value.copy(currentLinkIndex = index)
    }

    fun megaJump(deltaSec: Int) { engine.seekBy(deltaSec * 1000L) }

    // ------------------------------------------------------------------ megaskip

    /** Segments déjà sautés (évite la boucle quand la position reste dans la plage). */
    private val skippedSegments = mutableSetOf<String>()
    /** Une seule nouvelle requête une fois la durée réelle du fichier connue. */
    private var skipDurationRetried = false

    /**
     * §megaskip : charge les segments du média courant. Hors-ligne d'abord (cache
     * Room), puis TheIntroDB → IntroDB → AniSkip. [force] pour forcer le réseau.
     */
    fun loadSkipSegments(force: Boolean = false) = viewModelScope.launch {
        val state = _uiState.value
        // Un fichier téléchargé a souvent une durée connue du lecteur avant que
        // l'état d'écran ne l'ait copiée. AniSkip refuse une durée nulle.
        val measured = when {
            engine.durationMs.value > 20_000L -> engine.durationMs.value
            engine.player.duration > 20_000L -> engine.player.duration
            state.durationMs > 20_000L -> state.durationMs
            else -> 0L
        }
        val duration = if (measured > 0L) measured else 1_440_000L
        val target = buildSkipTarget(state.title, duration)
        if (target.isAnonymous) {
            _uiState.value = _uiState.value.copy(skipSegments = emptyList(), skipLoading = false)
            return@launch
        }
        _uiState.value = _uiState.value.copy(skipLoading = true)
        val cacheOnly = !force && batterySaverController.state.value.suppressBackgroundNetworkLookups
        val segments = runCatching {
            skipRepository.load(target, _uiState.value.skipSettings, force, cacheOnly = cacheOnly)
        }.getOrDefault(emptyList())
        skippedSegments.clear()
        _uiState.value = _uiState.value.copy(
            skipSegments = segments,
            skipLoading = false,
            toast = if (force) {
                if (segments.isEmpty()) "Aucun segment trouvé" else "${segments.size} segment(s) trouvé(s)"
            } else _uiState.value.toast,
        )
    }

    /** Identité du média : ids externes de la fiche + saison/épisode déduits. */
    private suspend fun buildSkipTarget(title: String, durationMs: Long): dev.endlesssea.app.skip.SkipTarget {
        var tmdb: String? = null
        var imdb: String? = null
        var tvdb: String? = null
        var mal: String? = null
        var anilist: String? = null
        val stored = mediaId?.let { id -> runCatching { mediaDao.byId(id) }.getOrNull() }
        stored?.externalIdsJson?.takeIf { it.isNotBlank() }?.let { json ->
            runCatching {
                val o = org.json.JSONObject(json)
                fun idOf(vararg keys: String) = keys.firstNotNullOfOrNull { key ->
                    o.optString(key).takeIf { it.isNotBlank() && it != "0" && it != "null" }
                }
                tmdb = idOf("tmdb", "tmdb_id")
                imdb = idOf("imdb", "imdb_id")
                tvdb = idOf("tvdb", "tvdb_id")
                mal = idOf("mal", "mal_id")
                anilist = idOf("anilist", "anilist_id")
            }
        }
        mediaId?.let { id ->
            runCatching { trackers.linkOf(id) }.getOrNull()?.let { link ->
                when (link.service) {
                    "MAL" -> if (mal.isNullOrBlank()) mal = link.remoteId.substringAfter(':')
                    "ANILIST" -> if (anilist.isNullOrBlank()) anilist = link.remoteId.substringAfter(':')
                }
            }
        }
        val queueItem = PlayerLaunchStore.queue.getOrNull(PlayerLaunchStore.queueIndex)
        val series = stored?.title?.takeIf { it.isNotBlank() }
            ?: dev.endlesssea.app.skip.cleanPlaybackTitle(queueItem?.title ?: title)
        var season = queueItem?.season?.takeIf { it > 0 } ?: 0
        var episode = queueItem?.episodeNumber?.toInt()?.takeIf { it > 0 } ?: 0
        if (episode <= 0 || season <= 0) {
            val parsed = dev.endlesssea.app.skip.SkipTarget.parseSeasonEpisode(
                listOfNotNull(episodeId, title, queueItem?.title).joinToString(" "),
            )
            if (season <= 0) season = parsed.first
            if (episode <= 0) episode = parsed.second
        }
        // Ids d'épisodes d'extension : « <mediaId>:S1:E3 » (spec doc 09).
        Regex("(?i):[Ss](\\d+):[Ee](\\d+)").find(episodeId.orEmpty())?.let {
            season = it.groupValues[1].toInt()
            episode = it.groupValues[2].toInt()
        }
        if (episode <= 0) episode = 1
        if (season <= 0) season = 1
        return dev.endlesssea.app.skip.SkipTarget(
            title = series.ifBlank { null },
            mediaId = mediaId,
            season = season,
            episode = episode,
            tmdbId = tmdb, imdbId = imdb, tvdbId = tvdb,
            malId = mal, anilistId = anilist,
            durationMs = durationMs,
        )
    }

    /** Boucle de lecture : segment courant, compte à rebours, saut automatique. */
    private fun handleSkipAt(positionMs: Long) {
        val state = _uiState.value
        if (state.skipSegments.isEmpty()) {
            if (state.activeSkip != null) {
                _uiState.value = state.copy(activeSkip = null, skipCountdown = null)
            }
            return
        }
        val segment = state.skipSegments.firstOrNull { it.contains(positionMs) }
        if (segment == null) {
            if (state.activeSkip != null) {
                _uiState.value = state.copy(activeSkip = null, skipCountdown = null)
            }
            return
        }
        val key = "${segment.type.key}:${segment.startMs}"
        val auto = state.skipSettings.autoFor(segment.type)
        val elapsed = (positionMs - segment.startMs) / 1000L
        val remaining = (state.skipSettings.countdownSec - elapsed).coerceAtLeast(0L).toInt()
        if (auto && remaining <= 0) {
            if (skippedSegments.add(key)) {
                engine.seekTo(segment.endMs)
                _uiState.value = _uiState.value.copy(
                    activeSkip = null, skipCountdown = null,
                    toast = "${segment.type.label} passée",
                )
                viewModelScope.launch {
                    delay(1_600)
                    _uiState.value = _uiState.value.copy(toast = null)
                }
            }
            return
        }
        _uiState.value = state.copy(
            activeSkip = if (auto && !state.skipSettings.showButton) null else segment,
            skipCountdown = if (auto) remaining else null,
        )
    }

    /** Saut manuel du segment courant (« Passer l'intro »). */
    fun skipActive() {
        val segment = _uiState.value.activeSkip ?: return
        skippedSegments += "${segment.type.key}:${segment.startMs}"
        engine.seekTo(segment.endMs)
        _uiState.value = _uiState.value.copy(activeSkip = null, skipCountdown = null)
    }

    /** Saut vers la fin d'un segment donné (barre mégaskip). */
    fun skipSegment(segment: dev.endlesssea.app.skip.SkipSegment) {
        skippedSegments += "${segment.type.key}:${segment.startMs}"
        engine.seekTo(segment.endMs)
    }

    /** Bouton personnalisé : saut relatif à la position courante. */
    fun customSkip(button: dev.endlesssea.app.skip.CustomSkipButton) {
        engine.seekBy(button.seconds * 1000L)
        _uiState.value = _uiState.value.copy(toast = "${button.label} · ${button.human}")
        viewModelScope.launch { delay(1_500); _uiState.value = _uiState.value.copy(toast = null) }
    }

    fun addSkipButton(label: String, seconds: Int) = viewModelScope.launch {
        skipRepository.addButton(label, seconds)
    }

    fun updateSkipButton(button: dev.endlesssea.app.skip.CustomSkipButton) = viewModelScope.launch {
        skipRepository.updateButton(button)
    }

    fun deleteSkipButton(id: Long) = viewModelScope.launch { skipRepository.deleteButton(id) }

    /** §stats : bascule la surimpression technique (résolution/débit/codec). */
    fun toggleStats() = prefs.setPlayerStats(!_uiState.value.statsVisible)

    fun refreshSkip() = loadSkipSegments(force = true)

    // §lecteur-placement : réglages qui influencent l'interface Essentiel.
    val megaSkipSide: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.megaSkipSide
    val playerToolOrder: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.playerToolOrder
    fun movePlayerTool(id: String, delta: Int) {
        prefs.setPlayerToolOrder(dev.endlesssea.app.ui.player.themes.PlayerToolOrder.move(prefs.playerToolOrder.value, id, delta))
    }
    val progressThickness: kotlinx.coroutines.flow.StateFlow<Int> get() = prefs.progressThickness
    val progressRounded: kotlinx.coroutines.flow.StateFlow<Boolean> get() = prefs.progressRounded
    val playerFramingMode: kotlinx.coroutines.flow.StateFlow<Int> get() = prefs.playerFramingMode
    fun setPlayerFramingMode(v: Int) = prefs.setPlayerFramingMode(v)

    /** Un changement de surface ne doit pas renvoyer la lecture au début. */
    fun restoreIfRestarted(anchorMs: Long) {
        if (anchorMs < 3_000) return
        viewModelScope.launch {
            delay(120)
            val now = engine.player.currentPosition
            if (now + 1_500 < anchorMs) engine.seekTo(anchorMs)
        }
    }

    fun togglePlayPause() {
        if (engine.player.isPlaying) engine.pause() else engine.play()
    }
    fun setMegaSkipSide(v: String) = prefs.setMegaSkipSide(v)

    /** Maintien du mégasaut : change sa durée pour cette fiche, ou le réglage général hors fiche. */
    fun setMegaSkipFromHold(seconds: Int) {
        val safe = seconds.coerceIn(0, 255)
        val id = mediaId?.takeIf { it.isNotBlank() }
        if (id != null) prefs.setTitleNumber(id, "mega", safe) else prefs.setMegaSkipSeconds(safe)
        _uiState.value = _uiState.value.copy(megaSkipSeconds = safe)
    }

    val upscaleTarget: kotlinx.coroutines.flow.StateFlow<Int> get() = prefs.upscaleTarget
    val autoFrameRate: kotlinx.coroutines.flow.StateFlow<Boolean> get() = prefs.autoFrameRate
    fun setAutoFrameRate(v: Boolean) = prefs.setAutoFrameRate(v)

    fun setUpscaleTarget(v: Int) {
        val safe = if (v in setOf(720, 1080, 1440, 2160)) v else 0
        prefs.setUpscaleTarget(safe)
        if (safe > 0) prefs.setVideoRender("texture")
        rebuildEffects()
    }

    fun titleChoice(key: String): String? {
        val id = mediaId?.takeIf { it.isNotBlank() } ?: return null
        return when (key) {
            "quality" -> prefs.titleQuality(id)
            "audioPref" -> prefs.titleAudio(id)
            "skip" -> prefs.titleSkipSeconds(id)?.toString()
            "mega" -> prefs.titleMegaSkipSeconds(id)?.toString()
            else -> null
        }
    }

    fun setTitleChoice(key: String, value: String?) {
        val id = mediaId?.takeIf { it.isNotBlank() } ?: return
        if (key == "skip" || key == "mega") {
            val number = value?.toIntOrNull()
            prefs.setTitleNumber(id, key, number)
            if (key == "skip") _uiState.value = _uiState.value.copy(skipSeconds = number ?: prefs.skipSeconds.value)
            if (key == "mega") _uiState.value = _uiState.value.copy(megaSkipSeconds = number ?: prefs.megaSkipSeconds.value)
        } else {
            prefs.setTitleChoice(id, key, value)
        }
    }
    fun setProgressThickness(v: Int) = prefs.setProgressThickness(v)
    fun setProgressRounded(v: Boolean) = prefs.setProgressRounded(v)

    /** §rendu-vidéo : "texture" (filtres/CAS) ou "surface" (perf/HDR natif). */
    val videoRender: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.videoRender
    fun setVideoRender(v: String) {
        val mode = if (v == "surface") "surface" else "texture"
        prefs.setVideoRender(mode)
        if (mode == "surface") prefs.setUpscaleTarget(0)
        rebuildEffects()
    }

    /** §gestes-lecteur : pincer pour zoomer · inverseur volume/luminosité. */
    val pinchZoomEnabled: kotlinx.coroutines.flow.StateFlow<Boolean> get() = prefs.pinchZoom
    val swapVolumeBrightness: kotlinx.coroutines.flow.StateFlow<Boolean> get() = prefs.swapVolumeBrightness
    fun setPinchZoom(v: Boolean) = prefs.setPinchZoom(v)
    fun setSwapVolumeBrightness(v: Boolean) = prefs.setSwapVolumeBrightness(v)

    /** §stats : flux technique du moteur (résolution, débit, codec, images perdues). */
    /** §sous-titres : décalage affiché dans la boîte « Sous-titres ». */
    val subtitleDelayMs: kotlinx.coroutines.flow.StateFlow<Long> = engine.subtitleDelayMs

    /** §audio : boost courant (100–200 %). */
    val audioBoostPercent: kotlinx.coroutines.flow.StateFlow<Int> = engine.audioBoostPercent

    /** §sous-titres : décale la piste externe (et retient le réglage). */
    fun shiftSubtitle(deltaMs: Long) {
        val value = engine.shiftSubtitle(deltaMs)
        rememberSubtitleDelay(value.toInt())
        _uiState.value = _uiState.value.copy(
            toast = "Sous-titres " + (if (value >= 0) "+" else "−") + "%.1f s".format(kotlin.math.abs(value) / 1000.0),
        )
        viewModelScope.launch { kotlinx.coroutines.delay(1_500); _uiState.value = _uiState.value.copy(toast = null) }
    }

    /** §sous-titres : remet le décalage à zéro pour cette fiche. */
    fun resetSubtitleDelay() {
        engine.setSubtitleDelay(0L)
        rememberSubtitleDelay(0)
        _uiState.value = _uiState.value.copy(toast = "Sous-titres recalés")
        viewModelScope.launch { kotlinx.coroutines.delay(1_500); _uiState.value = _uiState.value.copy(toast = null) }
    }

    /** §sous-titres : synchro manuelle directe dans la plage ±5 s. */
    fun setManualSubtitleDelayMs(ms: Long) {
        val value = engine.setManualSubtitleSyncMs(ms)
        rememberSubtitleDelay(value.toInt())
    }

    private fun rememberSubtitleDelay(ms: Int) {
        val id = mediaId?.takeIf { it.isNotBlank() }
        if (id != null) prefs.setTitleSubtitleDelayMs(id, ms) else prefs.setSubtitleDelayMs(ms)
    }

    /** §audio : applique le boost (100–200 %) et le retient. */
    fun setAudioBoost(percent: Int) {
        engine.setAudioBoost(percent)
        prefs.setAudioBoostPercent(percent)
    }

    val engineStats: kotlinx.coroutines.flow.StateFlow<dev.endlesssea.player.PlayerStats>
        get() = engine.stats
    val resolvedBackend: StateFlow<dev.endlesssea.player.ResolvedRenderBackend>
        get() = engine.resolvedBackend
    val secondarySubtitleTrack = engine.secondarySubtitleTrack
    val secondarySubtitleText = engine.secondarySubtitleText

    val isVulkanSupported: Boolean get() = prefs.isVulkanSupported
    val debanding: StateFlow<String> get() = prefs.debanding
    val debandIterations: StateFlow<Int> get() = prefs.debandIterations
    val debandThreshold: StateFlow<Int> get() = prefs.debandThreshold
    val debandGrain: StateFlow<Int> get() = prefs.debandGrain
    val requestedDecoder: StateFlow<String> get() = prefs.requestedDecoder
    val mediacodecEmbed: StateFlow<Boolean> get() = prefs.mediacodecEmbed
    val gpuNext: StateFlow<Boolean> get() = prefs.gpuNext
    val useVulkan: StateFlow<Boolean> get() = prefs.useVulkan
    val enableHdrToys: StateFlow<Boolean> get() = prefs.enableHdrToys
    val hdrToysToneMapping: StateFlow<String> get() = prefs.hdrToysToneMapping
    val hdrToysGamutMapping: StateFlow<String> get() = prefs.hdrToysGamutMapping
    val boostSdrToHdr: StateFlow<Boolean> get() = prefs.boostSdrToHdr
    val hdrScreenOutput: StateFlow<Boolean> get() = prefs.hdrScreenOutput

    fun setDebanding(v: String) = prefs.setDebanding(v)
    fun setDebandThreshold(v: Int) = prefs.setDebandThreshold(v)
    fun setDebandGrain(v: Int) = prefs.setDebandGrain(v)
    fun setRequestedDecoder(v: String) = prefs.setRequestedDecoder(v)
    fun setMediacodecEmbed(v: Boolean) = prefs.setMediacodecEmbed(v)
    fun setGpuNext(v: Boolean) = prefs.setGpuNext(v)
    fun setUseVulkan(v: Boolean) = prefs.setUseVulkan(v)
    fun setEnableHdrToys(v: Boolean) = prefs.setEnableHdrToys(v)
    fun setHdrToysToneMapping(v: String) = prefs.setHdrToysToneMapping(v)
    fun setHdrToysGamutMapping(v: String) = prefs.setHdrToysGamutMapping(v)
    fun setBoostSdrToHdr(v: Boolean) = prefs.setBoostSdrToHdr(v)
    fun setHdrScreenOutput(v: Boolean) = prefs.setHdrScreenOutput(v)
    fun currentRenderConfig() = prefs.buildPlayerRenderConfig()

    fun refreshBookmarks() {
        val key = mediaId?.takeIf { it.isNotBlank() } ?: episodeId ?: "global"
        _bookmarks.value = prefs.extra.bookmarks(key)
    }

    fun addBookmarkHere(label: String = "") {
        val key = mediaId?.takeIf { it.isNotBlank() } ?: episodeId ?: "global"
        val pos = engine.player.currentPosition.coerceAtLeast(0L)
        val lbl = label.ifBlank { "Signet · ${dev.endlesssea.app.ui.player.themes.fmtTime(pos)}" }
        prefs.extra.addBookmark(key, pos, lbl)
        refreshBookmarks()
        showBriefToast("Signet ajouté : $lbl")
    }

    fun removeBookmark(posMs: Long) {
        val key = mediaId?.takeIf { it.isNotBlank() } ?: episodeId ?: "global"
        prefs.extra.removeBookmark(key, posMs)
        refreshBookmarks()
    }

    fun applyButtonLayoutPreset(hiddenButtons: Set<String>) {
        val current = prefs.extra.hiddenPlayerButtons.value
        current.filter { it !in hiddenButtons }.forEach { prefs.extra.togglePlayerButtonVisible(it) }
        hiddenButtons.filter { it !in current }.forEach { prefs.extra.togglePlayerButtonVisible(it) }
    }

    fun addDanmakuNote(text: String) {
        val clean = text.trim().take(140)
        if (clean.isBlank()) return
        val pos = engine.player.currentPosition.coerceAtLeast(0L)
        val note = DanmakuComment("note_${System.currentTimeMillis()}", pos, clean)
        _danmakuComments.value = (_danmakuComments.value + note).sortedBy { it.timeMs }
        prefs.extra.setDanmakuEnabled(true)
        showBriefToast("Danmaku ajouté à ${dev.endlesssea.app.ui.player.themes.fmtTime(pos)}")
    }

    fun loadDanmakuFromUri(uri: android.net.Uri) {
        viewModelScope.launch {
            val raw = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            }.orEmpty()
            val parsed = PlayerMediaHelpers.parseDanmakuPayload(raw)
            if (parsed.isEmpty()) {
                showBriefToast("Aucun commentaire Danmaku reconnu dans ce fichier.")
            } else {
                _danmakuComments.value = parsed
                prefs.extra.setDanmakuEnabled(true)
                showBriefToast("${parsed.size} commentaires Danmaku chargés")
            }
        }
    }

    fun searchLyrics(query: String, artist: String = "", force: Boolean = true) {
        if (!force && batterySaverController.state.value.suppressBackgroundNetworkLookups) return
        viewModelScope.launch {
            _lyricsLoading.value = true
            val found = runCatching { LrclibClient.search(query, artist) }.getOrDefault(emptyList())
            _lyricsResults.value = found
            if (found.isNotEmpty() && _selectedLyrics.value == null) {
                _selectedLyrics.value = found.first()
                prefs.extra.setShowLyricsOverlay(true)
            }
            _lyricsLoading.value = false
        }
    }

    fun selectLyricsTrack(track: LyricsTrack?) {
        _selectedLyrics.value = track
        prefs.extra.setShowLyricsOverlay(track != null)
    }

    suspend fun searchOnlineSubtitlesDetailed(
        query: String,
        langs: String,
        season: Int?,
        episode: Int?,
    ): SubtitleSearchOutcome {
        val keys = OnlineSubtitleKeys(
            wyzieKey = prefs.extra.wyzieApiKey.value,
            includeAiSubtitles = prefs.extra.includeAiSubtitles.value,
            openSubtitlesApiKey = prefs.extra.openSubtitlesApiKey.value,
            subdlApiKey = prefs.extra.subdlApiKey.value,
            subsourceApiKey = prefs.extra.subsourceApiKey.value,
            betaSeriesApiKey = prefs.extra.betaSeriesApiKey.value,
            jimakuKey = prefs.jimakuKey.value,
        )
        return OnlineSubtitles.searchDetailed(
            query = query,
            langs = langs,
            keys = keys,
            season = season,
            episode = episode,
        )
    }

    fun downloadOnlineSubtitleToStorage(sub: OnlineSubtitle, attachAfter: Boolean = false) {
        viewModelScope.launch {
            val title = _uiState.value.title.ifBlank { "Sous-titre" }
            val res = dev.endlesssea.app.downloads.SubtitleDownloader.downloadOnlineSubtitle(
                context = appContext,
                http = okHttpClient,
                storageRoot = prefs.storageRoot.value,
                seriesTitle = title,
                sub = sub,
            )
            res.onSuccess { saved ->
                if (attachAfter) engine.addExternalSubtitle(saved.cacheUri, "${sub.lang} · ${sub.source}")
                showBriefToast("Sous-titre enregistré : ${saved.fileName}")
            }.onFailure { err ->
                showBriefToast("Téléchargement impossible : ${err.message ?: "erreur réseau"}")
            }
        }
    }

    fun downloadSubtitleTrackToStorage(
        track: dev.endlesssea.extensions.api.model.SubtitleTrack,
        headers: Map<String, String> = emptyMap(),
    ) {
        viewModelScope.launch {
            val title = _uiState.value.title.ifBlank { "Sous-titre" }
            val res = dev.endlesssea.app.downloads.SubtitleDownloader.downloadSubtitleTrack(
                context = appContext,
                http = okHttpClient,
                storageRoot = prefs.storageRoot.value,
                seriesTitle = title,
                episodeTitle = title,
                track = track,
                headers = headers,
            )
            res.onSuccess { saved ->
                showBriefToast("Sous-titre enregistré : ${saved.fileName}")
            }.onFailure { err ->
                showBriefToast("Téléchargement impossible : ${err.message ?: "erreur réseau"}")
            }
        }
    }

    fun translateAndAttachSubtitle(sourceUri: String, label: String, targetLangIso2: String) {
        viewModelScope.launch {
            showBriefToast("Traduction des sous-titres vers $targetLangIso2…")
            val provider = SubtitleTranslationProvider.of(prefs.extra.subTranslateProvider.value)
            val key = prefs.extra.subTranslateApiKey.value
            val result = SubtitleTranslator.translateToCache(
                context = appContext,
                sourceUri = sourceUri,
                targetLangIso2 = targetLangIso2,
                provider = provider,
                apiKey = key,
            )
            result.onSuccess { translatedUri ->
                engine.addExternalSubtitle(translatedUri, "$label ($targetLangIso2)")
                showBriefToast("Sous-titre traduit chargé ($targetLangIso2)")
            }.onFailure { err ->
                showBriefToast("Traduction impossible : ${err.message ?: "erreur réseau"}")
            }
        }
    }

    fun captureScreenshot(videoSurface: android.view.View?) {
        viewModelScope.launch {
            val res = PlayerMediaHelpers.captureVideoScreenshot(
                context = appContext,
                videoSurface = videoSurface,
                format = prefs.extra.screenshotFormat.value,
            )
            res.onSuccess { name -> showBriefToast("Capture enregistrée : $name") }
                .onFailure { err -> showBriefToast(err.message ?: "Capture impossible") }
        }
    }

    fun executeScriptCommand(cmd: String) {
        val normalized = cmd.trim().lowercase()
        when {
            normalized.startsWith("seek ") -> {
                val sec = normalized.removePrefix("seek ").trim().toIntOrNull() ?: return
                jumpBy(sec)
            }
            normalized.startsWith("speed ") -> {
                val spd = normalized.removePrefix("speed ").trim().toFloatOrNull() ?: return
                setSpeed(spd)
            }
            normalized == "ab-loop" -> {
                val (a, b) = abLoop.value
                when {
                    a == null -> engine.setLoopA()
                    b == null -> engine.setLoopB()
                    else -> engine.clearAbLoop()
                }
            }
            normalized == "frame-step" -> engine.stepFrame(true)
            normalized == "frame-back-step" -> engine.stepFrame(false)
            normalized == "cycle-pause" -> togglePlayback()
            normalized == "stats" -> toggleStats()
            else -> showBriefToast("Commande exécutée : $cmd")
        }
    }

    fun showBriefToast(message: String) {
        _uiState.value = _uiState.value.copy(toast = message)
        viewModelScope.launch {
            delay(2_200)
            if (_uiState.value.toast == message) clearToast()
        }
    }

    fun switchEnginePerVideo(
        choice: dev.endlesssea.player.PlaybackEngineChoice,
        rotationDegrees: Int,
        onRotationRestored: (Int) -> Unit,
    ) {
        val handoff = engine.exportHandoffState(rotationDegrees)
        engine.switchEnginePerVideo(choice)
        viewModelScope.launch {
            delay(250)
            engine.applyHandoffState(handoff)
            onRotationRestored(handoff.rotationDegrees)
        }
        val nextLabel = if (engine.resolvedBackend.value.activeEngine == dev.endlesssea.player.PlaybackEngineChoice.NATIVE) {
            "Media3 natif"
        } else "Lecteur avancé"
        _uiState.value = _uiState.value.copy(toast = "Moteur : $nextLabel (position, pistes & rotation conservées)")
        viewModelScope.launch { delay(2_000); clearToast() }
    }

    fun media3Chapters(): List<dev.endlesssea.player.Media3ChapterSegment> {
        val out = mutableListOf<dev.endlesssea.player.Media3ChapterSegment>()
        _uiState.value.skipSegments.forEach { seg ->
            out += dev.endlesssea.player.Media3ChapterSegment(
                title = seg.type.label,
                startMs = seg.startMs,
                endMs = seg.endMs,
                categoryLabel = seg.type.name,
            )
        }
        val markers = PlayerLaunchStore.lastMarkers
        val iS = markers.introStartSec; val iE = markers.introEndSec
        if (iS != null && iE != null && out.none { it.categoryLabel == "INTRO" }) {
            out += dev.endlesssea.player.Media3ChapterSegment("Intro", iS * 1000L, iE * 1000L, "INTRO")
        }
        val oS = markers.outroStartSec
        if (oS != null && out.none { it.categoryLabel == "CREDITS" || it.categoryLabel == "OUTRO" }) {
            val dur = _uiState.value.durationMs.coerceAtLeast(oS * 1000L + 90_000L)
            out += dev.endlesssea.player.Media3ChapterSegment("Outro / Crédits", oS * 1000L, dur, "OUTRO")
        }
        return out.sortedBy { it.startMs }
    }

    fun toggleLock() = _uiState.value.let { _uiState.value = it.copy(locked = !it.locked) }
    fun toggleControls() = _uiState.value.let { _uiState.value = it.copy(controlsVisible = !it.controlsVisible) }
    fun showControls(visible: Boolean) { _uiState.value = _uiState.value.copy(controlsVisible = visible) }

    fun setSubtitleStyle(style: SubtitleStyle) = engine.setSubtitleStyle(style)

    suspend fun persistPosition() {
        val ep = episodeId ?: return
        val pos = engine.positionMs.value
        val dur = engine.durationMs.value
        val ended = engine.player.playbackState == androidx.media3.common.Player.STATE_ENDED
        if (!ended && (pos <= 0 || dur <= 0)) return
        if (!countThisSession) return
        recoveryStore.updatePosition(mediaId, ep, pos)
        val nearEnd = dur > 0 && (dur - pos) <= 15_000L
        val watched = ended || nearEnd || (dur > 0 && pos.toFloat() / dur >= 0.9f)
        if (prefs.recordHistory.value) historyDao.upsert(
            WatchHistoryEntity(
                episodeId = ep,
                mediaId = mediaId ?: "",
                positionMs = pos,
                durationMs = dur,
                watched = watched,
            )
        )
        // §suivi (conversation 11) : à 90 % de lecture, l'épisode est coché sur
        // AniList / MAL / Shikimori (si un compte est connecté et le réglage
        // activé). Hors ligne, la progression est gardée localement.
        if (watched) {
            mediaId?.let { dev.endlesssea.app.ui.details.recordLocalEpisode(appContext, it, PlayerLaunchStore.queue.firstOrNull { item -> item.episodeId == ep }?.episodeNumber?.toInt() ?: 0) }
        }
        if (watched && prefs.autoMarkWatched.value) {
            val id = mediaId
            if (!id.isNullOrBlank()) {
                val queue = PlayerLaunchStore.queue
                val index = queue.indexOfFirst { it.episodeId == ep }
                val item = queue.getOrNull(index)
                val link = runCatching { trackers.linkOf(id) }.getOrNull()
                val number = if (link?.autoMatchSeason == null && index >= 0) {
                    dev.endlesssea.app.tracking.EpisodeMatching.absoluteNumber(
                        queue.map { it.season to it.episodeNumber }, index,
                    )
                } else item?.episodeNumber
                val season = if (link?.autoMatchSeason == null) null else item?.season
                runCatching { trackers.markEpisodeWatched(id, ep, number, season) }
                val lang = item?.title?.let { dev.endlesssea.app.ui.details.detectDub(it)?.id }
                runCatching { trackers.markSeasonWatched(id, item?.season, item?.episodeNumber, lang) }
            }
        }
    }

    override fun onCleared() {
        viewModelScope.launch { persistPosition() }
        batteryMonitor.stop()
        batterySaverController.stop()
        castController.release()
        engine.release()
        super.onCleared()
    }
}
