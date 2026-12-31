package dev.endlesssea.app.ui.player

import dev.endlesssea.app.ui.common.safeLaunch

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

internal fun nextFallbackIndex(size: Int, current: Int, attempted: Set<Int>): Int? {
    if (size <= 1) return null
    for (step in 1 until size) {
        val candidate = (current + step) % size
        if (candidate !in attempted) return candidate
    }
    return null
}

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
    val sleepTimerState: StateFlow<dev.endlesssea.player.SleepTimerState> = engine.sleepTimerState
    val audioProcessingConfig: StateFlow<dev.endlesssea.player.AudioProcessingConfig> = engine.audioConfigState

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
    private val attemptedLinkIndexes = mutableSetOf<Int>()
    private var fallbackInProgress = false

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
        safeLaunch {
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
    private var toastJob: kotlinx.coroutines.Job? = null
    private var appliedEffectSettings: List<Any>? = null

    init {
        safeLaunch {
            PlayerLaunchStore.candidateUpdates.collect { update ->
                if (update.mediaId != mediaId || update.episodeId != episodeId) return@collect
                _uiState.value = _uiState.value.copy(
                    links = (_uiState.value.links + update.links)
                        .distinctBy { Triple(it.url, it.audioLang, it.quality) },
                )
            }
        }
        safeLaunch {
            engine.playbackFailures.collect { failure ->
                if (!failure.recoverable || fallbackInProgress) {
                    if (!failure.recoverable) {
                        _uiState.value = _uiState.value.copy(
                            error = "Lecture interrompue (${failure.name})",
                            loading = false,
                        )
                    }
                    return@collect
                }
                val state = _uiState.value
                val current = state.currentLinkIndex
                attemptedLinkIndexes += current
                val next = nextFallbackIndex(state.links.size, current, attemptedLinkIndexes)
                if (next == null) {
                    _uiState.value = state.copy(
                        error = "Tous les flux vérifiés ont échoué. Relancez la recherche depuis la fiche.",
                        loading = false,
                    )
                    return@collect
                }
                fallbackInProgress = true
                val failedServer = state.links.getOrNull(current)?.server.orEmpty()
                if (failedServer.isNotBlank()) {
                    dev.endlesssea.app.downloads.SourcePriorityEngine.recordServerFailure(failedServer)
                }
                attemptedLinkIndexes += next
                val position = engine.player.currentPosition.coerceAtLeast(state.positionMs).coerceAtLeast(0L)
                val nextLink = state.links[next]
                dev.endlesssea.core.diag.EsLog.e(
                    "Player", "AutomaticFallback", "Flux récupérable en échec",
                    "${failedServer.ifBlank { "serveur inconnu" }} -> ${nextLink.server.ifBlank { "serveur suivant" }} · ${failure.name}",
                    recoverable = true,
                )
                runCatching {
                    engine.prepare(state.links, startPositionMs = position, startIndex = next)
                    engine.play()
                    _uiState.value = state.copy(currentLinkIndex = next, error = null, loading = false)
                    showBriefToast("Serveur indisponible — passage automatique à ${nextLink.server}")
                }.onFailure {
                    _uiState.value = state.copy(error = "Repli automatique impossible", loading = false)
                }
                fallbackInProgress = false
            }
        }
        // Smart GL chain: attach VideoEffects atomically whenever rendering on texture AND filters/upscale are active.
        runCatching { engine.setVideoEffectsEnabled(false) }
        runCatching { engine.applyRenderConfig(prefs.buildPlayerRenderConfig()) }
        safeLaunch {
            prefs.videoRender.collect { _ ->
                appliedEffectSettings = null
                rebuildEffects()
            }
        }
        // Le moteur a du retirer les effets GPU pour sauver la lecture : on
        // remet les reglages concernes a plat, sinon ils se reappliqueraient au
        // media suivant et l'ecran redeviendrait noir.
        safeLaunch {
            engine.videoEffectsDropped.collect { reason ->
                // §ecran-noir : le refus est desormais persiste. Le lecteur
                // etant recree a chaque ouverture, un drapeau en memoire etait
                // oublie et la chaine GL defaillante reessayee.
                prefs.setGpuEffectsBlocked(true)
                resetVideoEffectSettings()
                // Le motif exact est porte a l'ecran : « refuses par l'appareil »
                // (erreur du decodeur) et « aucune image rendue » (chaine GL
                // muette) n'ont pas la meme cause ni le meme remede.
                showBriefToast("Effets video desactives — $reason")
                dev.endlesssea.core.diag.EsLog.e("Player", "PlayerViewModel", "effets retires", reason)
            }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                prefs.debanding, prefs.debandThreshold, prefs.debandGrain,
                prefs.enableHdrToys, prefs.hdrToysToneMapping,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                syncRenderAndEffects()
            }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                prefs.hdrToysGamutMapping, prefs.boostSdrToHdr, prefs.hdrScreenOutput,
                prefs.astraShadowWeight, prefs.astraExposureValue,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                syncRenderAndEffects()
            }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                prefs.requestedDecoder, prefs.mediacodecEmbed, prefs.gpuNext,
                prefs.useVulkan, prefs.playbackEngine,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                syncRenderAndEffects()
            }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                prefs.tryHwDec, prefs.doviProfile7, prefs.mpvSharpen, prefs.inverseToneMapping,
            ) { a, b, c, d -> listOf<Any>(a, b, c, d) }.collect {
                syncRenderAndEffects()
            }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                prefs.extra.anime4kMode, prefs.extra.anime4kTier, prefs.extra.anime4k4k,
                prefs.extra.postProcessingFx, prefs.extra.shaderPreset,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                rebuildEffects()
            }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                prefs.extra.colorBrightness, prefs.extra.colorContrast, prefs.extra.colorSaturation,
                prefs.extra.colorGamma, prefs.extra.colorTemperature,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect {
                rebuildEffects()
            }
        }
        safeLaunch {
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
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                prefs.audioBoostPercent, prefs.extra.eqEnabled, prefs.extra.eqPreset,
                prefs.extra.eqCustomBands, prefs.extra.audioPitchCorrection,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect { pushAudioConfig() }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                prefs.extra.tonePadEnabled, prefs.extra.tonePadX, prefs.extra.tonePadY,
                prefs.extra.tonePadFocused, prefs.extra.autoEqId,
            ) { a, b, c, d, e -> listOf<Any>(a, b, c, d, e) }.collect { pushAudioConfig() }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                prefs.extra.autoEqCustomRaw, prefs.extra.audioDrcEnabled, prefs.extra.audioSpatialEnabled,
            ) { a, b, c -> listOf<Any>(a, b, c) }.collect { pushAudioConfig() }
        }
        safeLaunch {
            engine.sleepTimerState.collect { st ->
                _uiState.value = _uiState.value.copy(sleepEndAt = st.endAtMs)
            }
        }
        safeLaunch {
            engine.sleepTimerTriggered.collect {
                showBriefToast("Minuterie — lecture mise en pause")
            }
        }
        // §sous-titres / §audio : décalage des pistes externes
        runCatching { engine.setSubtitleDelay(prefs.subtitleDelayMs.value.toLong()) }
        runCatching { engine.setAudioDelay(prefs.audioDelayMs.value.toLong()) }
        // §thermique & batterie : surveillance thermique, économie d'énergie et coupure préventive < 15 %
        thermal.start()
        batteryMonitor.start()
        batterySaverController.start()
        safeLaunch {
            batterySaverController.state.collect { st ->
                engine.setBatterySaverActive(st.active, st.capVideoHeightPx ?: 720)
                rebuildEffects()
            }
        }
        safeLaunch {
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
        safeLaunch {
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
                        showBriefToast("Appareil chaud : upscaling réduit (${if (cooled == 0) "natif" else "${cooled}p"})", 1_800L)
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
                    showBriefToast("Appareil chaud : upscaling → ${next.label}", 1_800L)
                }
            }
        }
        // Persistance de la position toutes les 5 s (spec §7 « mémorisation de la position »)
        safeLaunch {
            while (isActive) {
                delay(5_000)
                persistPosition()
            }
        }
        // Progression live (barre de lecture)
        safeLaunch {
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
                    loadSkipSegments(force = true, notifyUser = false)
                }
                if (engine.player.playbackState == androidx.media3.common.Player.STATE_ENDED) persistPosition()
                delay(if (batterySaverController.state.value.active) 1_200L else 500L)
            }
        }
        // Préférences lecteur : saut double appui + dernier filtre utilisé
        safeLaunch {
            prefs.skipSeconds.collect { v ->
                val title = mediaId?.let { prefs.titleSkipSeconds(it) }
                _uiState.value = _uiState.value.copy(skipSeconds = title ?: v)
            }
        }
        safeLaunch {
            prefs.megaSkipSeconds.collect { v ->
                val title = mediaId?.let { prefs.titleMegaSkipSeconds(it) }
                _uiState.value = _uiState.value.copy(megaSkipSeconds = title ?: v)
            }
        }
        safeLaunch {
            prefs.autoSkipMarkers.collect { v -> _uiState.value = _uiState.value.copy(autoSkipMarkers = v) }
        }
        safeLaunch {
            prefs.videoPresetsJson.collect { _uiState.value = _uiState.value.copy(savedPresets = parsePresets(it)) }
        }
        // §application-immediate : TOUT réglage d'image (y compris changé depuis
        // la page Réglages pendant la lecture) reconstruit la chaîne d'effets
        // sur-le-champ — plus besoin de quitter puis rouvrir la vidéo.
        safeLaunch {
            prefs.upscaleTarget.collect { rebuildEffects() }
        }
        safeLaunch {
            prefs.videoScale.collect { v ->
                _uiState.value = _uiState.value.copy(videoScale = v); rebuildEffects()
            }
        }
        safeLaunch {
            prefs.videoSharpen.collect { v ->
                _uiState.value = _uiState.value.copy(videoSharpen = v); rebuildEffects()
            }
        }
        safeLaunch {
            prefs.videoEnhance.collect { v ->
                _uiState.value = _uiState.value.copy(enhance = v); rebuildEffects()
            }
        }
        safeLaunch {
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
        safeLaunch {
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
        safeLaunch {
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
                if (skipSettingsChanged(settings)) loadSkipSegments(force = true, notifyUser = false)
            }
        }
        skipSettingsSnapshot = _uiState.value.skipSettings
        safeLaunch {
            prefs.playerStats.collect { v -> _uiState.value = _uiState.value.copy(statsVisible = v) }
        }
        // §megaskip : boutons personnalisés (base locale → dispo hors-ligne)
        safeLaunch {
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
        if (v > 1.05f && prefs.videoRender.value == "surface") prefs.setVideoRender("texture")
        rebuildEffects()
    }

    /** §upscale : intensité du renforcement de contours. */
    fun setVideoSharpen(v: Float) {
        _uiState.value = _uiState.value.copy(videoSharpen = v)
        prefs.setVideoSharpen(v)
        if (v > 0.05f && prefs.videoRender.value == "surface") prefs.setVideoRender("texture")
        rebuildEffects()
    }

    fun setEnhance(mode: String) {
        _uiState.value = _uiState.value.copy(enhance = mode)
        prefs.setVideoEnhance(mode)
        if (mode != "none" && prefs.videoRender.value == "surface") prefs.setVideoRender("texture")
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
            // §shaders : sans cette entree, changer la chaine ne
            // reconstruirait rien. `rebuildEffects` compare cette liste a
            // la precedente et abandonne si elle est identique ; un
            // reglage absent de la liste serait donc enregistre en
            // preference et jamais applique a l'image.
            prefs.shaderChain.value,
        )
    }

    private fun syncRenderAndEffects() {
        // §ecran-noir : si l'appareil a deja refuse la chaine GL, on verrouille
        // le moteur avant toute tentative plutot que d'attendre un nouvel echec.
        if (prefs.gpuEffectsBlocked.value) runCatching { engine.blockVideoEffects() }
        runCatching { engine.applyRenderConfig(prefs.buildPlayerRenderConfig()) }
        rebuildEffects()
    }

    private fun rebuildEffects() {
        effectsJob?.cancel()
        val settings = effectSettings()
        if (settings == appliedEffectSettings) return
        effectsJob = safeLaunch {
            // Slider and preference emissions are one edit, not many graph rebuilds/seeks.
            delay(120)
            runCatching { applyCurrentEffects(settings) }.onFailure {
                showBriefToast("Réglage vidéo refusé : ${it.message ?: "valeur invalide"}")
            }
        }
    }

    private fun buildEffectiveVideoSettings(): dev.endlesssea.player.LiveVideoSettings =
        PlayerVideoSettingsHelper.buildEffectiveVideoSettings(
            state = _uiState.value,
            prefs = prefs,
            suppressGpuShaders = batterySaverController.state.value.suppressGpuShaders,
            thermalStatus = thermal.status.value,
        )

    private fun applyCurrentEffects(settings: List<Any>) {
        val effective = buildEffectiveVideoSettings()
        val embed = prefs.mediacodecEmbed.value

        // §shaders : la chaine multi-passes compte comme un effet actif.
        //
        // Sans cette ligne, un utilisateur qui n'active QUE des shaders —
        // sans toucher a la couleur ni a la nettete — tomberait sur
        // `effective.isIdentity() == true`, la chaine GL ne serait pas
        // attachee, et aucun shader ne s'executerait. Le reglage serait
        // coche et sans effet : exactement le defaut que tout ce chantier
        // corrige. Le cas est d'autant plus probable qu'il correspond a
        // l'usage le plus naturel.
        val chainIds = if (embed) emptyList() else prefs.shaderChain.value
        val chainSources = if (chainIds.isEmpty()) {
            emptyList()
        } else {
            ShaderChainLoader.load(appContext, chainIds)
        }
        runCatching { engine.setShaderChain(chainSources) }

        val shouldUseGpu = !embed &&
            !prefs.gpuEffectsBlocked.value &&
            prefs.videoRender.value != "surface" &&
            (!effective.isIdentity() || chainSources.isNotEmpty())
        engine.configureVideoEffects(shouldUseGpu, effective)
        appliedEffectSettings = settings
    }

    fun applyPreset(preset: VideoFilterPreset) =
        applyFilter(preset.brightness, preset.saturation, preset.hue, preset.name)

    // ---- §minuterie (player module PlayerSleepTimer) : arrêt ou fin d'épisode
    fun scheduleSleep(minutes: Int) {
        if (minutes <= 0) {
            engine.cancelSleepTimer()
            showBriefToast("Minuterie désactivée")
            return
        }
        engine.scheduleSleepTimer(minutes)
        showBriefToast("Pause dans $minutes min")
    }

    fun extendSleep(extraMinutes: Int) {
        engine.extendSleepTimer(extraMinutes)
        val st = engine.sleepTimerState.value
        if (st.active && !st.stopAtEndOfItem) {
            val mins = ((st.remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            showBriefToast("Minuterie : $mins min restantes")
        }
    }

    fun scheduleSleepEndOfEpisode() {
        engine.scheduleSleepEndOfEpisode()
        showBriefToast("Pause en fin d'épisode")
    }

    fun cancelSleep() = scheduleSleep(0)

    fun clearToast() {
        toastJob?.cancel()
        toastJob = null
        if (_uiState.value.toast != null) _uiState.value = _uiState.value.copy(toast = null)
    }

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
        skipFlashJob = safeLaunch {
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
    ) = safeLaunch {
        if (links.isEmpty()) {
            _uiState.value = _uiState.value.copy(title = title, loading = false, error = "Aucun lien vidéo exploitable.")
            return@safeLaunch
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
        val audioDelay = mediaId?.takeIf { it.isNotBlank() }?.let { prefs.titleAudioDelayMs(it) }
            ?: prefs.audioDelayMs.value
        runCatching { engine.setAudioDelay(audioDelay.toLong()) }
        // §reglages-morts : le repli etait 1f en dur, si bien que le reglage
        // « Vitesse de lecture par defaut » ne servait a rien : le lecteur
        // demarrait toujours a la vitesse normale. La vitesse memorisee pour
        // ce titre reste prioritaire, sinon on prend bien le choix global.
        val speed = mediaId?.takeIf { it.isNotBlank() }?.let { prefs.titlePlaybackSpeed(it) }
            ?: prefs.defaultSpeed.value
        runCatching { engine.setSpeed(speed) }
        _uiState.value = _uiState.value.copy(speed = speed)
        countThisSession = !PlayerLaunchStore.consumePrivate()
        dev.endlesssea.app.scene.SceneAnchor.consider(title, PlayerLaunchStore.queue.firstOrNull { it.episodeId == episodeId }?.episodeNumber)
        val selectedLinkIndex = startIndex.coerceIn(0, links.size - 1)
        attemptedLinkIndexes.clear()
        attemptedLinkIndexes += selectedLinkIndex
        fallbackInProgress = false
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
        val history = episodeId?.let { historyDao.byEpisode(prefs.activeProfileId.value, it) }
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
        safeLaunch {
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
    fun playQueueOffset(offset: Int) = safeLaunch {
        if (_uiState.value.loading) return@safeLaunch
        val queue = PlayerLaunchStore.queue
        val target = PlayerLaunchStore.queueIndex + offset
        if (target !in queue.indices) return@safeLaunch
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
            showBriefToast("La source ne répond pas. Réessayez.")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            showBriefToast(e.message ?: "Épisode indisponible")
        } finally {
            _uiState.value = _uiState.value.copy(loading = false)
        }
    }

    private suspend fun refreshQueueFlags() {
        val q = PlayerLaunchStore.queue
        val i = PlayerLaunchStore.queueIndex
        _uiState.value = _uiState.value.copy(
            playlist = q.map { item ->
                val saved = item.episodeId?.let { historyDao.byEpisode(prefs.activeProfileId.value, it) }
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
        attemptedLinkIndexes.clear()
        attemptedLinkIndexes += index
        fallbackInProgress = false
        engine.selectLink(index, pos)
        engine.play()
        _uiState.value = _uiState.value.copy(currentLinkIndex = index, error = null)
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
    fun loadSkipSegments(force: Boolean = false, notifyUser: Boolean = false) = safeLaunch {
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
            return@safeLaunch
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
        )
        if (notifyUser) {
            showBriefToast(
                if (segments.isEmpty()) "Aucun segment trouvé" else "${segments.size} segment(s) trouvé(s)",
            )
        }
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
                )
                showBriefToast("${segment.type.label} passée", 1_600L)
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
        showBriefToast("${button.label} · ${button.human}", 1_500L)
    }

    fun addSkipButton(label: String, seconds: Int) = safeLaunch {
        skipRepository.addButton(label, seconds)
    }

    fun updateSkipButton(button: dev.endlesssea.app.skip.CustomSkipButton) = safeLaunch {
        skipRepository.updateButton(button)
    }

    fun deleteSkipButton(id: Long) = safeLaunch { skipRepository.deleteButton(id) }

    /** §stats : bascule la surimpression technique (résolution/débit/codec). */
    fun toggleStats() = prefs.setPlayerStats(!_uiState.value.statsVisible)

    fun refreshSkip() = loadSkipSegments(force = true, notifyUser = true)

    // §lecteur-placement : réglages qui influencent l'interface Essentiel.
    val megaSkipSide: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.megaSkipSide
    val playerToolOrder: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.playerToolOrder
    fun movePlayerTool(id: String, delta: Int) {
        prefs.setPlayerToolOrder(dev.endlesssea.app.ui.player.themes.PlayerToolOrder.move(prefs.playerToolOrder.value, id, delta))
    }
    /** §habillages-lecteur : habillage choisi pour les commandes. */
    val playerTheme: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.playerTheme
    val progressThickness: kotlinx.coroutines.flow.StateFlow<Int> get() = prefs.progressThickness
    val progressRounded: kotlinx.coroutines.flow.StateFlow<Boolean> get() = prefs.progressRounded
    val playerFramingMode: kotlinx.coroutines.flow.StateFlow<Int> get() = prefs.playerFramingMode
    fun setPlayerFramingMode(v: Int) = prefs.setPlayerFramingMode(v)

    /** Un changement de surface ne doit pas renvoyer la lecture au début. */
    fun restoreIfRestarted(anchorMs: Long) {
        if (anchorMs < 3_000) return
        safeLaunch {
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

    /**
     * Remet TOUS les reglages d'image a leur valeur d'origine, en un geste.
     *
     * C'est la sortie de secours : un reglage video refuse par l'appareil
     * laissait un ecran noir ou fige, et il fallait retrouver un par un les
     * reglages touches pour revenir en arriere. Appele automatiquement quand le
     * moteur retire les effets, et disponible comme bouton dans la feuille
     * « Image ».
     */
    fun resetVideoEffectSettings() {
        prefs.setVideoScale(1f)
        prefs.setVideoSharpen(0f)
        prefs.setVideoEnhance("none")
        prefs.setVideoAdvanced(1f, 1f, 0f, 0f)
        prefs.setUpscaleTarget(0)
        prefs.setDebanding("off")
        prefs.setEnableHdrToys(false)
        prefs.setBoostSdrToHdr(false)
        prefs.setInverseToneMapping(false)
        prefs.setMpvSharpen(0f)
        prefs.extra.setAnime4kMode("off")
        prefs.extra.setShaderPreset("none")
        prefs.extra.setPostProcessingFx("none")
        prefs.extra.setColorFilterPreset(dev.endlesssea.player.ColorFilterPreset.NATURAL.id)
        prefs.extra.setColorBrightness(0f)
        prefs.extra.setColorContrast(1f)
        prefs.extra.setColorSaturation(0f)
        prefs.extra.setColorGamma(1f)
        prefs.extra.setColorTemperature(0f)
        prefs.extra.setColorHue(0f)
        prefs.extra.setColorSharpness(0f)
        prefs.extra.setFxBloom(0f)
        prefs.extra.setFxScanlines(0f)
        prefs.extra.setFxVignette(0f)
        prefs.extra.setFlowEnabled(false)
        _uiState.value = _uiState.value.copy(
            videoScale = 1f, videoSharpen = 0f, enhance = "none",
            filterContrast = 1f, filterGamma = 1f, filterSharp = 0f, filterTemp = 0f,
            filterBrightness = 0f, filterSaturation = 0f, filterHue = 0f,
        )
        appliedEffectSettings = null
        rebuildEffects()
    }

    /** §rendu-vidéo : "texture" (filtres/CAS) ou "surface" (perf/HDR natif). */
    val videoRender: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.videoRender
    /**
     * @param retryEffects true uniquement quand l'utilisateur choisit lui-meme
     * le pipeline dans la feuille de reglages. Activer un effet (deband, HDR,
     * amelioration) bascule aussi en « texture », mais cet appel automatique ne
     * doit PAS lever le verrou pose apres un echec : sinon l'ecran noir
     * reviendrait des la premiere case cochee.
     */
    fun setVideoRender(v: String, retryEffects: Boolean = false) {
        val mode = if (v == "surface") "surface" else "texture"
        prefs.setVideoRender(mode)
        if (mode == "surface") prefs.setUpscaleTarget(0)
        else if (retryEffects) {
            // Porte de sortie : sans elle le verrou serait definitif.
            prefs.setGpuEffectsBlocked(false)
        }
        rebuildEffects()
    }

    /** §gestes-lecteur : pincer pour zoomer · inverseur volume/luminosité. */
    val pinchZoomEnabled: kotlinx.coroutines.flow.StateFlow<Boolean> get() = prefs.pinchZoom
    val swapVolumeBrightness: kotlinx.coroutines.flow.StateFlow<Boolean> get() = prefs.swapVolumeBrightness
    val doubleTapLeft: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.doubleTapLeft
    val doubleTapCenter: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.doubleTapCenter
    val doubleTapRight: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.doubleTapRight
    val longPressAction: kotlinx.coroutines.flow.StateFlow<String> get() = prefs.longPressAction
    fun setPinchZoom(v: Boolean) = prefs.setPinchZoom(v)
    fun setSwapVolumeBrightness(v: Boolean) = prefs.setSwapVolumeBrightness(v)

    /** §stats : flux technique du moteur (résolution, débit, codec, images perdues). */
    /** §sous-titres : décalage affiché dans la boîte « Sous-titres ». */
    val subtitleDelayMs: kotlinx.coroutines.flow.StateFlow<Long> = engine.subtitleDelayMs

    /** §audio : décalage live (AudioDelayProcessor) & mute. */
    val audioDelayMs: kotlinx.coroutines.flow.StateFlow<Long> = engine.audioDelayMs
    val isMuted: kotlinx.coroutines.flow.StateFlow<Boolean> = engine.isMuted
    val activeSubtitle = engine.activeSubtitle

    /** §audio : boost courant (100–200 %). */
    val audioBoostPercent: kotlinx.coroutines.flow.StateFlow<Int> = engine.audioBoostPercent

    /** §sous-titres : décale la piste externe (et retient le réglage). */
    fun shiftSubtitle(deltaMs: Long) {
        val value = engine.shiftSubtitle(deltaMs)
        rememberSubtitleDelay(value.toInt())
        showBriefToast(
            "Sous-titres " + (if (value >= 0) "+" else "−") + "%.2f s".format(kotlin.math.abs(value) / 1000.0),
            1_500L,
        )
    }

    /** §sous-titres : remet le décalage à zéro pour cette fiche. */
    fun resetSubtitleDelay() {
        engine.setSubtitleDelay(0L)
        rememberSubtitleDelay(0)
        showBriefToast("Sous-titres recalés (0 ms)", 1_500L)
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

    fun shiftAudioDelay(deltaMs: Long) {
        val value = engine.shiftAudioDelay(deltaMs)
        rememberAudioDelay(value.toInt())
        showBriefToast(
            "Audio " + (if (value >= 0) "+" else "−") + "${kotlin.math.abs(value)} ms",
            1_500L,
        )
    }

    fun setManualAudioDelayMs(ms: Long) {
        val value = engine.setAudioDelay(ms)
        rememberAudioDelay(value.toInt())
    }

    fun resetAudioDelay() {
        engine.setAudioDelay(0L)
        rememberAudioDelay(0)
        showBriefToast("Audio recalé (0 ms)", 1_500L)
    }

    private fun rememberAudioDelay(ms: Int) {
        val id = mediaId?.takeIf { it.isNotBlank() }
        if (id != null) prefs.setTitleAudioDelayMs(id, ms) else prefs.setAudioDelayMs(ms)
    }

    fun toggleMute() {
        val muted = engine.toggleMute()
        showBriefToast(if (muted) "Son coupé" else "Son rétabli", 1_400L)
    }

    fun cycleSubtitleTrack() {
        val subs = engine.availableSubtitles.value
        if (subs.isEmpty()) {
            showBriefToast("Aucun sous-titre disponible", 1_500L)
            return
        }
        val current = engine.activeSubtitle.value
        val curIdx = subs.indexOfFirst { it.url == current?.url && it.label == current.label }
        val next = when {
            curIdx < 0 -> subs.first()
            curIdx == subs.lastIndex -> null
            else -> subs[curIdx + 1]
        }
        engine.selectSubtitle(next)
        showBriefToast(
            if (next == null) "Sous-titres désactivés" else "Sous-titre : ${next.label.ifBlank { next.lang }}",
            1_600L,
        )
    }

    fun cycleAudioTrack() {
        val tracks = engine.availableAudio.value
        if (tracks.isEmpty()) {
            showBriefToast("Aucune autre piste audio", 1_500L)
            return
        }
        val curIdx = tracks.indexOfFirst { it.selected }
        val next = tracks[((curIdx.coerceAtLeast(-1)) + 1) % tracks.size]
        engine.selectAudio(next.id)
        val lbl = listOfNotNull(next.label.ifBlank { null }, next.language).joinToString(" · ").ifBlank { next.id }
        showBriefToast("Piste audio : $lbl", 1_600L)
    }

    /** §audio : applique le boost (100–200 %) et le retient. */
    fun setAudioBoost(percent: Int) {
        engine.setAudioBoost(percent)
        prefs.setAudioBoostPercent(percent)
    }

    fun resetAudioEffects() {
        prefs.setAudioBoostPercent(100)
        prefs.extra.setEqEnabled(false)
        prefs.extra.setEqPreset(dev.endlesssea.player.EqPreset.FLAT.id)
        prefs.extra.setTonePadEnabled(false)
        prefs.extra.setAudioDrcEnabled(false)
        prefs.extra.setAudioSpatialEnabled(false)
        prefs.extra.setAutoEqId("off")
        prefs.extra.setAudioPitchCorrection(true)
        engine.resetAudioConfig()
        showBriefToast("Réglages audio réinitialisés", 1_600L)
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
        safeLaunch {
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
        safeLaunch {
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
    ): SubtitleSearchOutcome = PlayerSubtitleHelper.searchOnlineSubtitlesDetailed(
        prefs = prefs,
        query = query,
        langs = langs,
        season = season,
        episode = episode,
    )

    fun downloadOnlineSubtitleToStorage(sub: OnlineSubtitle, attachAfter: Boolean = false) {
        safeLaunch {
            val title = _uiState.value.title.ifBlank { "Sous-titre" }
            val msg = PlayerSubtitleHelper.downloadOnlineSubtitle(
                context = appContext,
                http = okHttpClient,
                prefs = prefs,
                engine = engine,
                seriesTitle = title,
                sub = sub,
                attachAfter = attachAfter,
            )
            showBriefToast(msg)
        }
    }

    fun downloadSubtitleTrackToStorage(
        track: dev.endlesssea.extensions.api.model.SubtitleTrack,
        headers: Map<String, String> = emptyMap(),
    ) {
        safeLaunch {
            val title = _uiState.value.title.ifBlank { "Sous-titre" }
            val msg = PlayerSubtitleHelper.downloadSubtitleTrack(
                context = appContext,
                http = okHttpClient,
                prefs = prefs,
                seriesTitle = title,
                track = track,
                headers = headers,
            )
            showBriefToast(msg)
        }
    }

    fun translateAndAttachSubtitle(sourceUri: String, label: String, targetLangIso2: String) {
        safeLaunch {
            showBriefToast("Traduction des sous-titres vers $targetLangIso2…")
            val msg = PlayerSubtitleHelper.translateAndAttachSubtitle(
                context = appContext,
                prefs = prefs,
                engine = engine,
                sourceUri = sourceUri,
                label = label,
                targetLangIso2 = targetLangIso2,
            )
            showBriefToast(msg)
        }
    }

    fun captureScreenshot(videoSurface: android.view.View?) {
        safeLaunch {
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
        when (val action = parsePlayerScriptCommand(cmd)) {
            is PlayerScriptAction.Seek -> jumpBy(action.deltaSeconds)
            is PlayerScriptAction.Speed -> setSpeed(action.factor)
            PlayerScriptAction.ToggleAbLoop -> {
                val (a, b) = abLoop.value
                when {
                    a == null -> engine.setLoopA()
                    b == null -> engine.setLoopB()
                    else -> engine.clearAbLoop()
                }
            }
            PlayerScriptAction.StepForward -> engine.stepFrame(true)
            PlayerScriptAction.StepBackward -> engine.stepFrame(false)
            PlayerScriptAction.TogglePause -> togglePlayback()
            PlayerScriptAction.ToggleStats -> toggleStats()
            is PlayerScriptAction.Unknown -> showBriefToast("Commande exécutée : ${action.raw}")
        }
    }

    fun showBriefToast(message: String, durationMs: Long = 2_200L) {
        toastJob?.cancel()
        _uiState.value = _uiState.value.copy(toast = message)
        toastJob = safeLaunch {
            delay(durationMs)
            if (_uiState.value.toast == message) {
                _uiState.value = _uiState.value.copy(toast = null)
            }
        }
    }

    fun switchEnginePerVideo(
        choice: dev.endlesssea.player.PlaybackEngineChoice,
        rotationDegrees: Int,
        onRotationRestored: (Int) -> Unit,
    ) {
        val handoff = engine.exportHandoffState(rotationDegrees)
        engine.switchEnginePerVideo(choice)
        safeLaunch {
            delay(250)
            engine.applyHandoffState(handoff)
            onRotationRestored(handoff.rotationDegrees)
        }
        val nextLabel = if (engine.resolvedBackend.value.activeEngine == dev.endlesssea.player.PlaybackEngineChoice.NATIVE) {
            "Media3 natif"
        } else "Media3 avec effets GPU"
        showBriefToast("Moteur : $nextLabel (position, pistes & rotation conservées)", 2_000L)
    }

    fun media3Chapters(): List<dev.endlesssea.player.Media3ChapterSegment> {
        val markers = PlayerLaunchStore.lastMarkers
        return buildMedia3Chapters(
            skipSegments = _uiState.value.skipSegments,
            introStartSec = markers.introStartSec,
            introEndSec = markers.introEndSec,
            outroStartSec = markers.outroStartSec,
            durationMs = _uiState.value.durationMs,
        )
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
                profileId = prefs.activeProfileId.value,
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
        safeLaunch { persistPosition() }
        batteryMonitor.stop()
        batterySaverController.stop()
        castController.release()
        engine.release()
        super.onCleared()
    }
}
