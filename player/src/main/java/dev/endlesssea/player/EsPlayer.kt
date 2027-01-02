package dev.endlesssea.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.CaptionStyleCompat
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Media3/ExoPlayer implementation of [PlayerEngine] (docs/en/07).
 *
 * - extension headers (Referer/UA/cookies post-CAPTCHA) injected via OkHttpDataSource
 * - external sidecar subtitles attached as SubtitleConfigurations
 * - position polled every second → [positionMs] (app persists it every 5 s, §7)
 */
@UnstableApi
class EsPlayer(
    context: Context,
    private val httpClient: OkHttpClient,
    private val scope: CoroutineScope,
) : PlayerEngine {

    private val appContext = context.applicationContext

    private val httpFactory = OkHttpDataSource.Factory(httpClient)

    /** §lecture-locale : DefaultDataSource choisit selon le schéma (http→OkHttp, content/file→natif).
     * Auparavant tout passait par OkHttpDataSource → les vidéos locales (content://) échouaient. */
    private val dataSourceFactory = androidx.media3.datasource.DefaultDataSource.Factory(appContext, httpFactory)

    private var renderConfig: PlayerRenderConfig = PlayerRenderConfig()
    private var perVideoEngineOverride: PlaybackEngineChoice? = null
    private val vulkanSupported: Boolean = PlayerRenderPolicy.isVulkanSupported(appContext)
    private val _resolvedBackend = MutableStateFlow(
        PlayerRenderPolicy.resolve(renderConfig, vulkanSupported),
    )
    val resolvedBackend: StateFlow<ResolvedRenderBackend> = _resolvedBackend

    private val dynamicCodecSelector = androidx.media3.exoplayer.mediacodec.MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
        val all = androidx.media3.exoplayer.mediacodec.MediaCodecUtil.getDecoderInfos(
            mimeType, requiresSecure, requiresTunneling,
        )
        if (!mimeType.startsWith("video/")) return@MediaCodecSelector all
        val backend = _resolvedBackend.value
        val filteredDv = if (
            renderConfig.doviProfile7 == DoviProfile7Mode.HDR10 &&
            mimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true)
        ) {
            emptyList()
        } else all
        when {
            !renderConfig.tryHwDec || backend.effectiveDecoder == RequestedDecoder.SW ->
                filteredDv.filter { it.softwareOnly }.ifEmpty { filteredDv }
            backend.effectiveDecoder == RequestedDecoder.HW ||
                backend.effectiveDecoder == RequestedDecoder.HW_PLUS ->
                filteredDv.sortedByDescending { it.hardwareAccelerated }
            else -> filteredDv
        }
    }

    private val bandwidthMeter = DefaultBandwidthMeter.Builder(appContext).build()
    private val audioDelayProcessor = AudioDelayProcessor()
    val libMpvBridge = LibMpvPlayerBridge(appContext)

    /**
     * §mpv-rendu-réel : le moteur mpv (libplacebo/HDR/shaders) est le rendu
     * qui plaît. Il était entièrement construit mais jamais branché dans le
     * chemin de lecture : le pont n'avait aucun appelant d'init dans la
     * lecture, la Surface du lecteur n'était jamais attachée, et aucun
     * routage de contrôle n'existait. L'app jouait donc TOUJOURS via Media3
     * et tous les réglages mpv (gpu-next, HDR, shaders, déband) étaient
     * inertes — la raison « le lecteur ne plaît pas ».
     *
     * Le rendu mpv est opt-in : il s'active seulement si le natif est
     * installé, la Surface du lecteur est disponible, et la politique de
     * rendu résout en LIBMPV. Sinon le chemin Media3 reste intégralement
     * intact (pas de régression).
     */
    @Volatile
    private var videoSurface: android.view.Surface? = null

    /** Vrai quand mpv rend les images (le pont pilote la lecture). */
    @Volatile
    private var mpvRendering = false

    private var mpvPositionJob: kotlinx.coroutines.Job? = null

    /** §cycle-de-vie : passé à true par [release], pour couper les boucles. */
    @Volatile
    private var released = false

    /** En-têtes du dernier lien préparé (Referer/UA/cookies), réutilisés par les sous-titres. */
    @Volatile
    private var currentHeaders: Map<String, String> = emptyMap()

    /**
     * §mpv-rendu-réel : mpv peut-il rendre cette lecture ?
     *
     * La politique de rendu ne connaît que Media3 ; mpv s'ajoute par-dessus
     * quand son pont est chargé et qu'une Surface est attachée. Cette propriété
     * remplace `resolved.actualEngine == ActualPlaybackEngine.LIBMPV`, qui
     * n'existe pas dans le module.
     */
    private val mpvWanted: Boolean
        get() = videoSurface != null && libMpvBridge.isInitialized

    /** Attache la Surface du lecteur (PlayerView) au pont mpv. */
    fun setVideoSurface(surface: android.view.Surface?) {
        val prev = videoSurface
        if (prev === surface) return
        videoSurface = surface
        if (mpvRendering) {
            if (surface != null) {
                runCatching { libMpvBridge.attachSurface(surface) }
            } else {
                // Surface perdue : repli Media3, jamais un écran noir.
                stopMpvRendering()
            }
        }
    }

    /**
     * Initialise le pont mpv (si possible) avant l'évaluation de la
     * politique de rendu, pour que `mpvActive` reflète la réalité et que
     * la résolution puisse choisir LIBMPV. Ne charge pas le média.
     */
    private fun prepareMpvEngine(): Boolean {
        if (videoSurface == null || !libMpvBridge.isAvailable()) return false
        if (libMpvBridge.isInitialized) return true
        return runCatching { libMpvBridge.initializeIfNeeded(renderConfig) }
            .getOrDefault(false)
    }

    /** Charge le média dans mpv, attache la Surface et démarre la lecture. */
    private fun startMpvRendering(link: VideoLink, positionMs: Long): Boolean {
        if (videoSurface == null || !libMpvBridge.isInitialized) return false
        if (!runCatching { libMpvBridge.attachSurface(videoSurface) }
            .getOrDefault(false)
        ) return false
        val ok = runCatching {
            libMpvBridge.loadMedia(link, positionMs)
            libMpvBridge.setPaused(false)
            true
        }.getOrDefault(false)
        if (!ok) {
            runCatching { libMpvBridge.detachSurface() }
            return false
        }
        mpvRendering = true
        _positionMs.value = positionMs.coerceAtLeast(0L)
        startMpvPositionPolling()
        return true
    }

    /** Met fin au rendu mpv (ne relance pas Media3 : l'appelant gère le repli). */
    private fun stopMpvRendering() {
        mpvPositionJob?.cancel()
        mpvPositionJob = null
        if (mpvRendering) {
            runCatching { libMpvBridge.setPaused(true) }
            runCatching { libMpvBridge.detachSurface() }
        }
        mpvRendering = false
    }

    /** Position courante de mpv, pollée pour la barre de lecture. */
    private fun startMpvPositionPolling() {
        mpvPositionJob?.cancel()
        mpvPositionJob = scope.launch {
            while (isActive && !released) {
                delay(500)
                if (!mpvRendering || released) break
                val pos = libMpvBridge.currentPositionMs()
                if (pos > 0) _positionMs.value = pos
            }
        }
    }

    val player: ExoPlayer = ExoPlayer.Builder(
        appContext,
        object : androidx.media3.exoplayer.DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink {
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(audioDelayProcessor))
                    .build()
            }
        }
            .setMediaCodecSelector(dynamicCodecSelector)
            .setEnableDecoderFallback(true),
    )
        .setBandwidthMeter(bandwidthMeter)
        .setMediaSourceFactory(DefaultMediaSourceFactory(appContext).setDataSourceFactory(dataSourceFactory))
        // Adaptive buffers: conservative on ≤ 2 GB RAM devices, deeper on modern phones for 4K/HLS.
        .setLoadControl(
            run {
                val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                val isLowRam = am?.isLowRamDevice == true
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        if (isLowRam) 15_000 else 30_000,
                        if (isLowRam) 30_000 else 60_000,
                        1_500,
                        if (isLowRam) 3_000 else 2_500,
                    )
                    .build()
            }
        )
        .setSeekForwardIncrementMs(10_000)
        .setSeekBackIncrementMs(10_000)
        .build()

    private var liveVideoEffect = LiveVideoEffect()
    private var appliedTargetHeight = 0
    private var videoEffectsEnabled = false

    /**
     * Chaine de shaders multi-passes active, ou null.
     *
     * Elle est tenue separee de `liveVideoEffect` a dessein. Ce dernier
     * fonctionne et possede deja sa mecanique de repli par paliers ; y
     * greffer le multi-passes melangerait deux systemes de repli dans un
     * meme fichier et risquerait de casser ce qui marche pour ajouter ce
     * qui manque.
     */
    private var shaderChainEffect: dev.endlesssea.player.shaders.ShaderChainEffect? = null

    /** Sources courantes, pour ne rebatir la chaine que si elles changent. */
    private var shaderChainSources: List<Pair<String, String>> = emptyList()

    /**
     * Remplace la chaine de shaders.
     *
     * @param sources couples (nom, code GLSL), deja dans l'ordre
     *   d'execution voulu — c'est l'appelant qui connait les preferences,
     *   pas le lecteur.
     */
    fun setShaderChain(sources: List<Pair<String, String>>) {
        if (sources == shaderChainSources) return
        shaderChainSources = sources
        shaderChainEffect =
            if (sources.isEmpty()) null
            else dev.endlesssea.player.shaders.ShaderChainEffect(sources)
        // Rebatir la liste d'effets suffit ; inutile de repasser par
        // `prepare()`, Media3 reconstruit son processeur d'images seul.
        if (videoEffectsEnabled) {
            runCatching { player.setVideoEffects(buildVideoEffects()) }
        }
    }

    /**
     * Liste d'effets, dans l'ordre d'application.
     *
     * La chaine de shaders passe AVANT `liveVideoEffect` : agrandissement
     * et restauration travaillent sur l'image d'origine, alors que la
     * correction colorimetrique s'applique au resultat final. L'ordre
     * inverse ferait agrandir des pixels deja corriges, et rendrait la
     * correction dependante du facteur d'agrandissement.
     */
    private fun buildVideoEffects(): List<androidx.media3.common.Effect> =
        listOfNotNull(shaderChainEffect, liveVideoEffect)
    private val _sourceAspect = MutableStateFlow(16f / 9f)
    val sourceAspect: StateFlow<Float> = _sourceAspect
    private fun publishSourceAspect() {
        val format = player.videoFormat ?: return
        if (format.width <= 0 || format.height <= 0) return
        val ratio = format.width * format.pixelWidthHeightRatio / format.height
        _sourceAspect.value = if (format.rotationDegrees == 90 || format.rotationDegrees == 270) 1f / ratio else ratio
    }
    private val _playbackRequested = MutableStateFlow(false)
    /** Transport icon follows intent, including buffering, rather than rendered frames. */
    val playbackRequested: StateFlow<Boolean> = _playbackRequested
    private fun publishPlaybackIntent() {
        _playbackRequested.value = playbackButtonShowsPause(player.playWhenReady, player.playbackState, player.playerError != null)
    }
    private val _isPlaying = MutableStateFlow(false)
    private val _positionMs = MutableStateFlow(0L)
    private val _durationMs = MutableStateFlow(0L)
    private val _availableSubtitles = MutableStateFlow<List<SubtitleTrack>>(emptyList())
    private val _availableAudio = MutableStateFlow<List<AudioTrackInfo>>(emptyList())

    /** §stats : surimpression technique (résolution, codec, débit, images perdues…). */
    private val _stats = MutableStateFlow(PlayerStats())

    /** §sous-titres : décalage courant (ms) de la piste externe active. */
    private val _subtitleDelayMs = MutableStateFlow(0L)
    val subtitleDelayMs: StateFlow<Long> = _subtitleDelayMs

    /** §audio : décalage live (ms) appliqué via AudioDelayProcessor. */
    private val _audioDelayMs = MutableStateFlow(0L)
    val audioDelayMs: StateFlow<Long> = _audioDelayMs

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted
    private var volumeBeforeMute = 1f

    /** §audio : boost de 100 % (normal) à 200 % (×2, +6 dB). */
    private val _audioBoostPercent = MutableStateFlow(100)
    val audioBoostPercent: StateFlow<Int> = _audioBoostPercent

    private val _playbackSpeed = MutableStateFlow(1f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed

    private val _adaptiveBitrateEnabled = MutableStateFlow(true)
    val adaptiveBitrateEnabled: StateFlow<Boolean> = _adaptiveBitrateEnabled

    private val _batterySaverActive = MutableStateFlow(false)
    val batterySaverActive: StateFlow<Boolean> = _batterySaverActive

    /** Pistes externes rattachées à la volée (décalage possible). */
    private data class ExtSub(
        val original: String,
        val label: String,
        var offsetMs: Long = 0L,
        var current: String = original,
    )

    private val externalSubs = mutableListOf<ExtSub>()

    private val audioEffectsController = PlayerAudioEffectsController()
    private var audioConfig = AudioProcessingConfig()
    private val _audioConfigState = MutableStateFlow(audioConfig)
    val audioConfigState: StateFlow<AudioProcessingConfig> = _audioConfigState

    private val _sleepTimerTriggered = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sleepTimerTriggered: SharedFlow<Unit> = _sleepTimerTriggered.asSharedFlow()
    private val sleepTimer = PlayerSleepTimer(scope) {
        pause()
        _sleepTimerTriggered.tryEmit(Unit)
    }
    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimer.state

    private val _abLoop = MutableStateFlow<Pair<Long?, Long?>>(null to null)
    val abLoop: StateFlow<Pair<Long?, Long?>> = _abLoop
    private val _mirrorHorizontal = MutableStateFlow(false)
    val mirrorHorizontal: StateFlow<Boolean> = _mirrorHorizontal
    private val _flipVertical = MutableStateFlow(false)
    val flipVertical: StateFlow<Boolean> = _flipVertical

    /** §sous-titres-doubles (Media3) : seconde piste (signes / dialogue) superposée. */
    private data class DualSubCue(val startMs: Long, val endMs: Long, val text: String)
    private var secondaryCues: List<DualSubCue> = emptyList()
    private val _secondarySubtitleTrack = MutableStateFlow<SubtitleTrack?>(null)
    val secondarySubtitleTrack: StateFlow<SubtitleTrack?> = _secondarySubtitleTrack
    private val _secondarySubtitleText = MutableStateFlow<String?>(null)
    val secondarySubtitleText: StateFlow<String?> = _secondarySubtitleText

    override val isPlaying: StateFlow<Boolean> = _isPlaying
    override val positionMs: StateFlow<Long> = _positionMs
    override val durationMs: StateFlow<Long> = _durationMs
    override val availableSubtitles: StateFlow<List<SubtitleTrack>> = _availableSubtitles
    override val availableAudio: StateFlow<List<AudioTrackInfo>> = _availableAudio

    val stats: StateFlow<PlayerStats> = _stats

    var subtitleStyle: SubtitleStyle = SubtitleStyle()
        private set

    private var activeAudioTrackId: String? = null
    private var activePrimarySubtitle: SubtitleTrack? = null
    private val _activeSubtitle = MutableStateFlow<SubtitleTrack?>(null)
    val activeSubtitle: StateFlow<SubtitleTrack?> = _activeSubtitle

    private var currentIndex = 0
    private var sourceLinks: List<VideoLink> = emptyList()
    private var playbackGeneration = 0L
    private val _playbackEnded = MutableSharedFlow<Long>(extraBufferCapacity = 1)

    /** Playback generation that reached STATE_ENDED, used to advance a queue exactly once. */
    val playbackEnded: SharedFlow<Long> = _playbackEnded.asSharedFlow()
    private val _playbackFailures = MutableSharedFlow<PlaybackFailure>(extraBufferCapacity = 2)
    val playbackFailures: SharedFlow<PlaybackFailure> = _playbackFailures.asSharedFlow()

    // --- Filet de securite des effets GPU -----------------------------------
    // La chaine d'effets (filtres, Anime4K, upscale) passe par OpenGL. Selon le
    // decodeur et le pilote de l'appareil, elle peut echouer *silencieusement* :
    // la lecture avance, le son sort, mais aucune image n'arrive -> ecran noir
    // ou image figee. L'utilisateur n'avait d'autre recours que de remettre
    // chaque reglage a sa valeur d'origine. On detecte le cas et on retire les
    // effets tout seuls.
    private val _videoEffectsDropped = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** Emis quand les effets GPU ont du etre retires d'office. Porte le motif. */
    val videoEffectsDropped: SharedFlow<String> = _videoEffectsDropped.asSharedFlow()

    private var effectsArmedAtMs = 0L
    private var framesSeenSinceEffects = false
    private var effectsFallbackDone = false

    /**
     * §effets-refuses : le refus etait oublie a la fermeture. A chaque
     * lancement, l'appareil incapable d'executer la chaine GL rejouait donc
     * la meme sequence : ecran noir, montre qui expire, repli. On retient
     * desormais le verdict, pour que la lecture demarre droit la fois
     * suivante. L'utilisateur peut le remettre a zero depuis Diagnostics.
     */
    private val effectsPrefs by lazy {
        appContext.getSharedPreferences("es_player_gl", Context.MODE_PRIVATE)
    }
    /**
     * §ecran-noir : vrai des que CET appareil a prouve qu'il ne sait pas faire
     * tourner la chaine d'effets (ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED, ou
     * aucune image produite). Tant que ce drapeau est leve, toute demande
     * d'activation est ignoree.
     *
     * Sans lui, le moindre changement de reglage rappelait
     * `configureVideoEffects(true, ...)`, qui remettait `effectsFallbackDone`
     * a false et rearmait la chaine GL defaillante : l'image repassait au noir
     * et il fallait remettre le reglage d'origine pour retrouver la lecture.
     */
    @Volatile
    private var effectsRefusedByDevice = false
        get() = field || effectsPrefs.getBoolean(KEY_EFFECTS_REFUSED, false)

    /**
     * Branche sur la preference persistante : une fois les effets refuses, ils
     * ne doivent plus jamais etre rearmes, meme apres recreation du lecteur ou
     * redemarrage de l'application.
     */
    fun blockVideoEffects() {
        effectsRefusedByDevice = true
        if (videoEffectsEnabled) dropVideoEffects("effets desactives pour cet appareil")
    }

    /** Signale a l'interface que les effets sont hors service pour cette session. */
    val effectsUnavailable: Boolean get() = effectsRefusedByDevice
    private val effectsWatchdog = android.os.Handler(android.os.Looper.getMainLooper())

    /** Delai laisse a la chaine GL pour produire sa premiere image. */
    private val EFFECTS_WATCHDOG_MS = 6_000L

    /** Tours de montre supplementaires quand la lecture n'est pas en cours. */
    private val WATCHDOG_MAX_RETRIES = 3
    private var watchdogRetries = 0

    /** Codes d'erreur qui designent la chaine d'effets, pas la source video. */
    private fun isVideoEffectsError(code: Int): Boolean = code in setOf(
        androidx.media3.common.PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED,
        androidx.media3.common.PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED,
        // §12-12 : quand la chaine GL se bloque, ExoPlayer ne rend pas toujours
        // une erreur d'effets mais un ERROR_CODE_TIMEOUT (detachement de
        // surface qui n'aboutit pas). Tant que les effets sont actifs, ce
        // timeout leur est imputable : le diagnostic du 12/12 montre quatre
        // ERROR_CODE_TIMEOUT juste apres les deux replis.
        androidx.media3.common.PlaybackException.ERROR_CODE_TIMEOUT,
    )

    /** Retire la chaine GL et relance, en gardant la position. */
    private fun dropVideoEffects(reason: String) {
        if (!videoEffectsEnabled || effectsFallbackDone) return
        effectsFallbackDone = true
        effectsRefusedByDevice = true
        effectsPrefs.edit().putBoolean(KEY_EFFECTS_REFUSED, true).apply()
        videoEffectsEnabled = false
        val pos = player.currentPosition.coerceAtLeast(0L)
        runCatching { player.setVideoEffects(emptyList()) }
        _stats.value = _stats.value.copy(gpuEffectsActive = false)
        runCatching {
            // On memorise l'intention de lecture : `prepare()` seul laissait
            // parfois l'utilisateur devant une image figee.
            val wasPlaying = player.playWhenReady
            player.prepare()
            if (player.isCurrentMediaItemSeekable) player.seekTo(pos)
            player.playWhenReady = wasPlaying
        }
        dev.endlesssea.core.diag.EsLog.e(
            "Player", "EsPlayer", "VIDEO_EFFECTS_FALLBACK", reason, recoverable = true,
        )
        _videoEffectsDropped.tryEmit(reason)
    }

    /**
     * Appele peu apres l'activation des effets. Si la lecture tourne mais
     * qu'aucune image n'est parvenue a l'ecran, la chaine GL est en cause.
     */
    private fun checkEffectsProducedFrames() {
        if (!videoEffectsEnabled || framesSeenSinceEffects || effectsFallbackDone) return
        if (effectsArmedAtMs == 0L) return
        if (android.os.SystemClock.elapsedRealtime() - effectsArmedAtMs < EFFECTS_WATCHDOG_MS) return
        // Mise en pause, mise en tampon, publicite de reseau : rien ne prouve
        // que la chaine GL soit en cause. On redonne un tour de montre au lieu
        // de couper les effets.
        if (player.playbackState != Player.STATE_READY || !player.playWhenReady) {
            if (watchdogRetries < WATCHDOG_MAX_RETRIES) {
                watchdogRetries += 1
                effectsWatchdog.postDelayed({ checkEffectsProducedFrames() }, EFFECTS_WATCHDOG_MS)
            }
            return
        }
        dropVideoEffects("aucune image rendue apres activation des effets")
    }
    val currentPlaybackGeneration: Long get() = playbackGeneration

    private val relativeSeekTarget = RelativeSeekTarget()
    private var relativeSeekJob: kotlinx.coroutines.Job? = null

    init {
        // Start with GL effects disabled for zero-copy HDR/low-lag playback until filters/upscale are requested.
        player.setVideoEffects(emptyList())
        player.addListener(object : Player.Listener {
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                cancelRelativeSeek()
                if (reason == Player.DISCONTINUITY_REASON_SEEK) playbackGeneration += 1
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { publishPlaybackIntent() }
            override fun onPlaybackStateChanged(playbackState: Int) {
                publishPlaybackIntent()
                if (
                    playbackState == Player.STATE_ENDED &&
                    player.playbackState == Player.STATE_ENDED &&
                    player.mediaItemCount > 0
                ) {
                    if (sleepTimer.notifyItemEnded()) return
                    _playbackEnded.tryEmit(playbackGeneration)
                }
            }
            override fun onRenderedFirstFrame() {
                // Une image est bien arrivee a l'ecran : la chaine GL tient.
                framesSeenSinceEffects = true
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                publishPlaybackIntent()
                if (videoEffectsEnabled && isVideoEffectsError(error.errorCode)) {
                    // L'echec vient des effets, pas du flux : on les retire et on
                    // repart, plutot que de laisser l'utilisateur sur un ecran noir.
                    dropVideoEffects("effets video refuses par l'appareil (${error.errorCodeName})")
                    return
                }
                val recoverable = isRecoverableSourceError(error.errorCode)
                dev.endlesssea.core.diag.EsLog.e(
                    "Player", "EsPlayer", error.errorCodeName,
                    (error.message ?: error.cause?.javaClass?.simpleName ?: "")
                        .replace(Regex("https?://\\S+"), "[url]").take(300),
                    recoverable = recoverable,
                )
                _playbackFailures.tryEmit(
                    PlaybackFailure(error.errorCode, error.errorCodeName, recoverable),
                )
            }
            override fun onIsPlayingChanged(playing: Boolean) { _isPlaying.value = playing }
            override fun onTracksChanged(tracks: Tracks) {
                publishTracks(tracks)
                publishSourceAspect()
                val format = tracks.groups
                    .filter { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }
                    .mapNotNull { group -> group.mediaTrackGroup.getFormat(0) }
                    .firstOrNull()
                if (format != null) {
                    val color = format.colorInfo
                    val bitDepth = color?.lumaBitdepth?.takeIf { it > 0 } ?: 8
                    val hdrMode = when {
                        format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION ||
                            format.codecs?.startsWith("dvhe", true) == true ||
                            format.codecs?.startsWith("dvh1", true) == true -> "Dolby Vision"
                        color?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR10"
                        color?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HLG"
                        bitDepth >= 10 -> "SDR ${bitDepth}-bit"
                        else -> "SDR"
                    }
                    val colorSpace = when (color?.colorSpace) {
                        C.COLOR_SPACE_BT2020 -> "BT.2020"
                        C.COLOR_SPACE_BT709 -> "BT.709"
                        C.COLOR_SPACE_BT601 -> "BT.601"
                        else -> ""
                    }
                    _stats.value = _stats.value.copy(
                        codec = format.codecs ?: format.sampleMimeType ?: "",
                        bitrate = format.bitrate.takeIf { it > 0 } ?: _stats.value.bitrate,
                        frameRate = format.frameRate.takeIf { it > 0f } ?: _stats.value.frameRate,
                        width = format.width.takeIf { it > 0 } ?: _stats.value.width,
                        height = format.height.takeIf { it > 0 } ?: _stats.value.height,
                        hdrMode = hdrMode,
                        colorSpace = colorSpace,
                        bitDepth = bitDepth,
                    )
                }
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                publishSourceAspect()
                _stats.value = _stats.value.copy(
                    width = videoSize.width, height = videoSize.height,
                    pixelRatio = videoSize.pixelWidthHeightRatio,
                )
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                _playbackSpeed.value = playbackParameters.speed
                _stats.value = _stats.value.copy(speed = playbackParameters.speed)
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                applyAudioBoost()
            }
        })
        player.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onDroppedVideoFrames(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long,
            ) {
                _stats.value = _stats.value.copy(droppedFrames = _stats.value.droppedFrames + droppedFrames)
            }

            override fun onVideoDecoderInitialized(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                _stats.value = _stats.value.copy(decoderName = decoderName)
            }

            // Preuve que des images sortent bien du rendu. onRenderedFirstFrame
            // ne suffisait pas : il n'est emis qu'au (re)demarrage du renderer,
            // si bien qu'activer les effets en cours de lecture ne declenchait
            // aucun evenement et le filet se refermait sur une lecture SAINE.
            override fun onVideoFrameProcessingOffset(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                totalProcessingOffsetUs: Long,
                frameCount: Int,
            ) {
                if (frameCount > 0) framesSeenSinceEffects = true
            }
        })
        scope.launch(Dispatchers.Main) {
            while (isActive) {
                val posNow = player.currentPosition.coerceAtLeast(0L)
                if (player.isPlaying) {
                    _positionMs.value = posNow
                    _durationMs.value = player.duration.coerceAtLeast(0)
                    val (loopA, loopB) = _abLoop.value
                    if (loopA != null && loopB != null && loopB > loopA && posNow >= loopB) {
                        player.seekTo(loopA)
                    }
                }
                if (secondaryCues.isNotEmpty()) {
                    val effectivePos = (posNow - _subtitleDelayMs.value).coerceAtLeast(0L)
                    val active = secondaryCues
                        .filter { effectivePos in it.startMs..it.endMs }
                        .joinToString("\n") { it.text }
                        .takeIf { it.isNotBlank() }
                    if (_secondarySubtitleText.value != active) _secondarySubtitleText.value = active
                } else if (_secondarySubtitleText.value != null) {
                    _secondarySubtitleText.value = null
                }
                _stats.value = _stats.value.copy(
                    bufferedMs = player.bufferedPosition,
                    playbackState = player.playbackState,
                    bandwidthEstimateBps = bandwidthMeter.bitrateEstimate.coerceAtLeast(0L),
                )
                val basePoll = when {
                    _abLoop.value.first != null && _abLoop.value.second != null -> 150L
                    secondaryCues.isNotEmpty() -> 250L
                    else -> 1_000L
                }
                val pollInterval = if (_batterySaverActive.value) {
                    val floor = if (_abLoop.value.first != null && _abLoop.value.second != null) 500L else 2_500L
                    maxOf(basePoll, floor)
                } else {
                    basePoll
                }
                delay(pollInterval)
            }
        }
    }

    override fun prepare(links: List<VideoLink>, startPositionMs: Long, startIndex: Int) {
        if (links.isEmpty()) {
            sourceLinks = emptyList()
            currentIndex = 0
            playbackGeneration += 1
            _availableSubtitles.value = emptyList()
            player.clearMediaItems()
            error("Aucun lien vidéo disponible")
        }
        sourceLinks = links.toList()
        activateLink(startIndex.coerceIn(0, sourceLinks.lastIndex), startPositionMs)
    }

    /** A stream link is an alternative source, not the next item in a playlist. */
    fun selectLink(index: Int, positionMs: Long) {
        if (index !in sourceLinks.indices || index == currentIndex) return
        activateLink(index, positionMs)
    }

    private fun activateLink(index: Int, positionMs: Long) {
        val link = sourceLinks[index]
        currentIndex = index
        playbackGeneration += 1
        prepareWithHeaders(link.headers)
        val item = MediaItem.Builder()
            .setMediaId("${link.server}:${link.quality.label}")
            .setUri(link.url)
            .setMimeType(
                when (link.streamType) {
                    StreamType.HLS -> MimeTypes.APPLICATION_M3U8
                    StreamType.DASH -> MimeTypes.APPLICATION_MPD
                    else -> MimeTypes.VIDEO_MP4 // progressive default; Media3 sniffs anyway
                }
            )
            .setSubtitleConfigurations(link.subtitles.map { it.toConfiguration() })
            .build()
        val sidecars = if (link.url.startsWith("http://") || link.url.startsWith("https://") ||
            EsAbyssDataSource.estLienAbyss(link.url)
        ) emptyList()
        else discoverLocalSidecars(appContext, link.url)
        val subtitleTracks = link.subtitles + sidecars.filter { it.role == "subtitle" }.map { sidecar ->
            SubtitleTrack(
                url = sidecar.uri,
                lang = "und",
                label = sidecar.name.substringBeforeLast('.').substringAfterLast('.').ifBlank { "Sous-titres" },
                format = subtitleFormat(sidecar.name),
            )
        }
        val playable = item.buildUpon()
            .setSubtitleConfigurations(subtitleTracks.map { readableSubtitle(it).toConfiguration() })
            .build()
        _availableSubtitles.value = subtitleTracks
        val isHlsDash = link.streamType == StreamType.HLS || link.streamType == StreamType.DASH
        val isDv = link.url.contains("dv", ignoreCase = true) ||
            link.quality.label.contains("dolby", ignoreCase = true)
        // §mpv-rendu-réel : préparer le pont mpv AVANT d'évaluer la politique,
        // pour que mpvActive reflète la réalité et que la résolution choisisse
        // LIBMPV quand c'est pertinent. Ensuite, si la politique résout en
        // mpv et que le pont peut charger, mpv rend vraiment ; sinon le
        // chemin Media3 suit, inchangé (pas de régression).
        prepareMpvEngine()
        val resolved = refreshBackendPolicy(isHlsDash = isHlsDash, isDv = isDv)
        if (mpvWanted) {
            if (startMpvRendering(link, positionMs)) {
                convertRemoteAssSubtitlesAsync(playbackGeneration, subtitleTracks, currentHeaders)
                return
            }
            // Échec du chargement mpv : détacher et repli Media3.
            runCatching { libMpvBridge.detachSurface() }
        }
        // Isolate stream headers per MediaSource so Referer/Cookie headers don't leak across streams.
        // Signed HLS masters used by several hosts require their query on relative child playlists/segments.
        val signedHlsRoot = link.url.toHttpUrlOrNull()?.takeIf {
            link.streamType == StreamType.HLS && it.querySize > 0
        }
        val linkHttpClient = if (signedHlsRoot == null) httpClient else httpClient.newBuilder()
            .addInterceptor { chain ->
                val request = chain.request()
                val inherited = inheritHlsSignedQuery(signedHlsRoot, request.url)
                chain.proceed(if (inherited == request.url) request else request.newBuilder().url(inherited).build())
            }
            .build()
        val linkHttpFactory = OkHttpDataSource.Factory(linkHttpClient).apply {
            if (link.headers.isNotEmpty()) setDefaultRequestProperties(link.headers)
        }
        val isRemoteHttp = link.url.startsWith("http://", ignoreCase = true) ||
            link.url.startsWith("https://", ignoreCase = true)
        // §abyss : un flux `esabyss://` porte de quoi ouvrir le CDN et déchiffrer
        // les 64 premiers Kio (voir EsAbyssDataSource). Les autres schémas passent
        // tels quels : cette fabrique ne change rien pour eux.
        val linkDataSourceFactory = EsAbyssDataSource.wrap(
            upstream = EsMediaCache.wrap(
                context = appContext,
                upstream = androidx.media3.datasource.DefaultDataSource.Factory(appContext, linkHttpFactory),
                isRemoteHttp = isRemoteHttp,
            ),
            httpClient = linkHttpClient,
            userAgent = "EndlessSea/2.0",
        )
        val linkMediaSourceFactory = DefaultMediaSourceFactory(appContext).setDataSourceFactory(linkDataSourceFactory)
        val audioChoices = sidecars.filter { it.role == "audio" }
        val audioUri = externalAudioUri?.takeIf { chosen -> audioChoices.any { it.uri == chosen } } ?: audioChoices.firstOrNull()?.uri
        if (audioUri != null && link.streamType != StreamType.HLS && link.streamType != StreamType.DASH) {
            val factory = linkMediaSourceFactory
            val audioMime = when (audioUri.substringAfterLast('.').substringBefore('?').lowercase()) {
                "ts" -> MimeTypes.VIDEO_MP2T
                "webm" -> MimeTypes.VIDEO_WEBM
                "aac" -> MimeTypes.AUDIO_AAC
                else -> MimeTypes.AUDIO_MP4
            }
            val audioItem = MediaItem.Builder().setUri(audioUri).setMimeType(audioMime).build()
            player.setMediaSource(
                androidx.media3.exoplayer.source.MergingMediaSource(
                    factory.createMediaSource(playable),
                    factory.createMediaSource(audioItem),
                ),
                positionMs.coerceAtLeast(0L),
            )
        } else {
            player.setMediaSource(
                linkMediaSourceFactory.createMediaSource(playable),
                positionMs.coerceAtLeast(0L),
            )
        }
        player.prepare()
        convertRemoteAssSubtitlesAsync(playbackGeneration, subtitleTracks, link.headers)
    }

    /** ASS effects are dropped; the dialogue becomes SRT so playback stays light. */
    private fun readableSubtitle(track: SubtitleTrack): SubtitleTrack {
        if (track.format != dev.endlesssea.extensions.api.model.SubtitleFormat.ASS &&
            track.format != dev.endlesssea.extensions.api.model.SubtitleFormat.SSA
        ) return track
        val out = java.io.File(appContext.cacheDir, "subs").apply { mkdirs() }
            .resolve(Integer.toHexString(track.url.hashCode()) + ".srt")
        if (out.isFile && out.length() > 0L) {
            return track.copy(url = android.net.Uri.fromFile(out).toString(), format = dev.endlesssea.extensions.api.model.SubtitleFormat.SRT)
        }
        val bytes = runCatching {
            appContext.contentResolver.openInputStream(android.net.Uri.parse(track.url))?.use { it.readBytes() }
        }.getOrNull() ?: return track
        val text = dev.endlesssea.core.subtitle.SubtitleEncodingDetector.decode(bytes).text
        val srt = dev.endlesssea.core.subtitle.AssDialogue.toSrt(text) ?: return track
        return runCatching {
            out.writeText(srt, Charsets.UTF_8)
            track.copy(url = android.net.Uri.fromFile(out).toString(), format = dev.endlesssea.extensions.api.model.SubtitleFormat.SRT)
        }.getOrDefault(track)
    }

    /** Downloads and converts remote HTTP(S) ASS/SSA subtitles off the main thread, then re-attaches them. */
    private fun convertRemoteAssSubtitlesAsync(
        generation: Long,
        tracks: List<SubtitleTrack>,
        headers: Map<String, String>,
    ) {
        val remoteAss = tracks.filter {
            (it.format == dev.endlesssea.extensions.api.model.SubtitleFormat.ASS ||
                it.format == dev.endlesssea.extensions.api.model.SubtitleFormat.SSA) &&
                (it.url.startsWith("http://") || it.url.startsWith("https://"))
        }
        if (remoteAss.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val converted = mutableMapOf<String, SubtitleTrack>()
            for (track in remoteAss) {
                runCatching {
                    val reqBuilder = okhttp3.Request.Builder().url(track.url)
                    headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                    val bytes = httpClient.newCall(reqBuilder.build()).execute().use { res ->
                        if (res.isSuccessful) res.body?.bytes() else null
                    } ?: return@runCatching
                    val text = dev.endlesssea.core.subtitle.SubtitleEncodingDetector.decode(bytes).text
                    val srt = dev.endlesssea.core.subtitle.AssDialogue.toSrt(text) ?: return@runCatching
                    val out = java.io.File(appContext.cacheDir, "subs").apply { mkdirs() }
                        .resolve(Integer.toHexString(track.url.hashCode()) + ".srt")
                    out.writeText(srt, Charsets.UTF_8)
                    converted[track.url] = track.copy(
                        url = android.net.Uri.fromFile(out).toString(),
                        format = dev.endlesssea.extensions.api.model.SubtitleFormat.SRT,
                    )
                }
            }
            if (converted.isEmpty()) return@launch
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                if (playbackGeneration != generation) return@withContext
                val updated = _availableSubtitles.value.map { converted[it.url] ?: it }
                _availableSubtitles.value = updated
                val current = player.currentMediaItem ?: return@withContext
                val pos = player.currentPosition
                val wasPlaying = player.playWhenReady
                player.setMediaItem(
                    current.buildUpon().setSubtitleConfigurations(updated.map { it.toConfiguration() }).build(),
                    pos,
                )
                player.prepare()
                player.playWhenReady = wasPlaying
            }
        }
    }

    private fun subtitleFormat(name: String) = when (name.substringAfterLast('.').lowercase()) {
        "srt" -> dev.endlesssea.extensions.api.model.SubtitleFormat.SRT
        "ass" -> dev.endlesssea.extensions.api.model.SubtitleFormat.ASS
        "ssa" -> dev.endlesssea.extensions.api.model.SubtitleFormat.SSA
        else -> dev.endlesssea.extensions.api.model.SubtitleFormat.VTT
    }

    /**
     * §sous-titres-externes : attache une piste (fichier local ou URL) à la
     * lecture en cours, sans perdre la position.
     */
    fun addExternalSubtitle(uri: String, label: String) {
        val current = player.currentMediaItem ?: return
        val pos = player.currentPosition
        // §sous-titres : le décalage par défaut de l'utilisateur s'applique
        // immédiatement à la piste qui vient d'être ajoutée.
        val wanted = _subtitleDelayMs.value
        val file = if (wanted != 0L) SubtitleShift.shiftToCache(appContext, uri, wanted) ?: uri else uri
        externalSubs.removeAll { it.original == uri }
        externalSubs.add(ExtSub(original = uri, label = label, offsetMs = wanted, current = file))
        val subs = current.localConfiguration?.subtitleConfigurations.orEmpty() +
            subtitleConfig(file, label, selected = true)
        val item = current.buildUpon().setSubtitleConfigurations(subs).build()
        player.setMediaItem(item, pos)
        player.prepare()
        player.play()
    }

    /**
     * §sous-titres (conversation 1) — décale la piste externe active de
     * [deltaMs] (bornes ±30 s). Le fichier décalé est réécrit dans le cache et
     * rattaché à la lecture en cours, qui reprend à la même position.
     * Renvoie le décalage appliqué (ms).
     */
    fun shiftSubtitle(deltaMs: Long): Long {
        val sub = externalSubs.lastOrNull() ?: run {
            _subtitleDelayMs.value = (_subtitleDelayMs.value + deltaMs).coerceIn(-30_000L, 30_000L)
            return _subtitleDelayMs.value
        }
        val next = (sub.offsetMs + deltaMs).coerceIn(-30_000L, 30_000L)
        val shifted = if (next == 0L) {
            sub.original
        } else {
            SubtitleShift.shiftToCache(appContext, sub.original, next) ?: sub.current
        }
        sub.offsetMs = next
        sub.current = shifted
        _subtitleDelayMs.value = next
        reattachSubtitles()
        return next
    }

    /** Force le décalage (sans le cumuler) — utilisé au démarrage. */
    fun setSubtitleDelay(ms: Long) {
        val target = ms.coerceIn(-30_000L, 30_000L)
        val delta = target - _subtitleDelayMs.value
        if (delta != 0L) shiftSubtitle(delta) else _subtitleDelayMs.value = target
    }

    /** Synchronisation manuelle directe bornée à ±5 secondes (±5 000 ms). */
    fun setManualSubtitleSyncMs(ms: Long): Long {
        val target = clampManualSubtitleSyncMs(ms)
        setSubtitleDelay(target)
        libMpvBridge.setSubDelayMs(target)
        return target
    }

    /** Décalage audio live (±5 000 ms) appliqué instantanément par [AudioDelayProcessor]. */
    fun setAudioDelay(ms: Long): Long {
        val applied = audioDelayProcessor.setDelayMs(ms)
        _audioDelayMs.value = applied
        libMpvBridge.setAudioDelayMs(applied)
        return applied
    }

    fun shiftAudioDelay(deltaMs: Long): Long = setAudioDelay(_audioDelayMs.value + deltaMs)

    fun toggleMute(): Boolean {
        val nextMuted = !_isMuted.value
        if (nextMuted) {
            volumeBeforeMute = player.volume.takeIf { it > 0.01f } ?: 1f
            player.volume = 0f
        } else {
            player.volume = volumeBeforeMute
        }
        _isMuted.value = nextMuted
        return nextMuted
    }

    /** Reconstruit les pistes externes (le fichier décalé remplace l'original). */
    private fun reattachSubtitles() {
        val current = player.currentMediaItem ?: return
        val pos = player.currentPosition
        val ours = (externalSubs.map { it.current } + externalSubs.map { it.original }).toSet()
        val kept = current.localConfiguration?.subtitleConfigurations.orEmpty()
            .filterNot { it.uri.toString() in ours }
        val rebuilt = kept + externalSubs.map { sub ->
            subtitleConfig(
                sub.current,
                sub.label + offsetLabel(sub.offsetMs),
                selected = sub == externalSubs.lastOrNull(),
            )
        }
        val item = current.buildUpon().setSubtitleConfigurations(rebuilt).build()
        player.setMediaItem(item, pos)
        player.prepare()
        player.play()
    }

    private fun offsetLabel(ms: Long): String = when {
        ms == 0L -> ""
        else -> " (${if (ms > 0) "+" else "−"}%.1f s)".format(kotlin.math.abs(ms) / 1000.0)
    }

    private fun subtitleConfig(file: String, label: String, selected: Boolean): MediaItem.SubtitleConfiguration {
        val clean = file.substringBefore('?').substringBefore('#').lowercase()
        val mime = when {
            clean.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            clean.endsWith(".ass") || clean.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            clean.endsWith(".ttml") || clean.endsWith(".dfxp") || clean.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        return MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(file))
            .setMimeType(mime)
            .setLabel(label)
            .setSelectionFlags(if (selected) C.SELECTION_FLAG_DEFAULT else 0)
            .build()
    }

    /**
     * §audio — boost jusqu'à 200 % (+6 dB), égaliseur 7 bandes, Tone Pad, AutoEq, DRC et Spatialisation
     * via [PlayerAudioEffectsController] attaché à la session audio d'ExoPlayer.
     */
    fun setAudioBoost(percent: Int) {
        val next = percent.coerceIn(100, 200)
        _audioBoostPercent.value = next
        audioConfig = audioConfig.copy(boostPercent = next)
        _audioConfigState.value = audioConfig
        applyAudioBoost()
    }

    fun applyAudioConfig(config: AudioProcessingConfig) {
        val prevPitch = audioConfig.pitchCorrection
        audioConfig = config
        _audioConfigState.value = config
        _audioBoostPercent.value = config.boostPercent.coerceIn(100, 200)
        applyAudioBoost()
        if (prevPitch != config.pitchCorrection) {
            setSpeed(player.playbackParameters.speed)
        }
    }

    fun resetAudioConfig() {
        applyAudioConfig(AudioProcessingConfig())
    }

    fun scheduleSleepTimer(minutes: Int) = sleepTimer.schedule(minutes)
    fun extendSleepTimer(extraMinutes: Int) = sleepTimer.extend(extraMinutes)
    fun scheduleSleepEndOfEpisode() = sleepTimer.scheduleEndOfItem()
    fun cancelSleepTimer() = sleepTimer.cancel()

    private fun applyAudioBoost() {
        val session = runCatching { player.audioSessionId }.getOrDefault(C.AUDIO_SESSION_ID_UNSET)
        if (session == C.AUDIO_SESSION_ID_UNSET || session == 0) return
        audioEffectsController.attach(session, audioConfig)
    }

    /** Sets extension headers (Referer/UA/cookies) on the shared OkHttpDataSource. */
    fun prepareWithHeaders(headers: Map<String, String>) {
        currentHeaders = headers
        httpFactory.setDefaultRequestProperties(headers)
    }

    override fun play() {
        if (player.mediaItemCount == 0) return
        if (player.playbackState == Player.STATE_ENDED) {
            // A user replay starts a fresh completion generation; it may auto-advance again.
            playbackGeneration += 1
            player.seekTo(0L)
        }
        if (player.playbackState == Player.STATE_IDLE || player.playerError != null) player.prepare()
        player.play()
    }
    override fun pause() = player.pause()
    private fun cancelRelativeSeek() {
        relativeSeekJob?.cancel(); relativeSeekJob = null; relativeSeekTarget.clear()
    }
    override fun seekTo(ms: Long) {
        cancelRelativeSeek()
        player.seekTo(ms.coerceAtLeast(0L))
    }
    override fun seekBy(deltaMs: Long) {
        // §mpv-rendu-réel : mpv n'a pas de média ExoPlayer ; on seek relatif
        // directement sur la position mpv courante.
        if (mpvRendering) {
            val base = _positionMs.value
            val target = (base + deltaMs).coerceAtLeast(0L)
            _positionMs.value = target
            libMpvBridge.seekTo(target)
            return
        }
        if (!player.isCurrentMediaItemSeekable) return
        _positionMs.value = relativeSeekTarget.add(player.currentPosition, deltaMs, player.duration)
        // A bounded 60 ms batch reduces decoder churn without dropping taps or waiting for buffering.
        if (relativeSeekJob == null) relativeSeekJob = scope.launch {
            delay(60)
            val target = relativeSeekTarget.take()
            relativeSeekJob = null
            if (target != null) player.seekTo(target)
        }
    }

    /**
     * §vitesse : 0,5× → 2,0× via `setPlaybackParameters` avec **correction du pitch**.
     */
    override fun setSpeed(factor: Float) {
        val speed = clampUserPlaybackSpeed(factor)
        _playbackSpeed.value = speed
        // §mpv-rendu-réel : le pont mpv pose la vitesse sur son moteur.
        if (mpvRendering) {
            libMpvBridge.setSpeed(speed)
            return
        }
        val pitch = if (audioConfig.pitchCorrection) 1f else speed
        player.setPlaybackParameters(PlaybackParameters(speed, pitch))
    }

    /** §vitesse : vitesse temporaire (appui long) — restaurée par l'écran. */
    fun setTemporarySpeed(factor: Float) {
        val speed = factor.coerceIn(0.25f, 4f)
        // §mpv-rendu-réel : mpv pilote la vitesse.
        if (mpvRendering) {
            _playbackSpeed.value = speed
            libMpvBridge.setSpeed(speed)
            return
        }
        val pitch = if (audioConfig.pitchCorrection) 1f else speed
        player.setPlaybackParameters(PlaybackParameters(speed, pitch))
    }

    /** Active ou verrouille le changement adaptatif de débit vidéo (ABR) selon la bande passante. */
    fun setAdaptiveBitrateEnabled(enabled: Boolean) {
        _adaptiveBitrateEnabled.value = enabled
        val builder = buildAbrTrackSelectionParameters(
            current = player.trackSelectionParameters,
            adaptiveEnabled = enabled,
        ).buildUpon()
        if (_batterySaverActive.value) {
            builder.setMaxVideoSize(Int.MAX_VALUE, 720)
        }
        player.trackSelectionParameters = builder.build()
    }

    /** Mode économie d'énergie lecteur : plafonne à 720p et espace les sondes de position. */
    fun setBatterySaverActive(enabled: Boolean, maxHeightPx: Int = 720) {
        _batterySaverActive.value = enabled
        val builder = player.trackSelectionParameters.buildUpon()
        if (enabled) {
            builder.setMaxVideoSize(Int.MAX_VALUE, maxHeightPx.coerceAtLeast(360))
        } else {
            builder.clearVideoSizeConstraints()
        }
        player.trackSelectionParameters = builder.build()
    }

    fun setLoopA(positionMs: Long = player.currentPosition.coerceAtLeast(0L)) {
        val (_, b) = _abLoop.value
        _abLoop.value = positionMs to b?.takeIf { it > positionMs }
    }

    fun setLoopB(positionMs: Long = player.currentPosition.coerceAtLeast(0L)) {
        val (a, _) = _abLoop.value
        val safeA = a ?: 0L
        if (positionMs > safeA) {
            _abLoop.value = safeA to positionMs
        }
    }

    fun clearAbLoop() {
        _abLoop.value = null to null
    }

    fun stepFrame(forward: Boolean) {
        if (!player.isCurrentMediaItemSeekable) return
        player.pause()
        val fps = _stats.value.frameRate.takeIf { it in 10f..144f } ?: 24f
        val frameMs = (1000f / fps).toLong().coerceIn(8L, 100L)
        val target = (player.currentPosition + if (forward) frameMs else -frameMs)
            .coerceIn(0L, player.duration.coerceAtLeast(0L))
        player.seekTo(target)
        _positionMs.value = target
    }

    fun setMirrorHorizontal(mirror: Boolean) { _mirrorHorizontal.value = mirror }
    fun setFlipVertical(flip: Boolean) { _flipVertical.value = flip }

    fun applyDisplayRefreshRate(surface: android.view.Surface?, targetFps: Float) {
        if (surface == null || targetFps <= 0f) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            runCatching {
                surface.setFrameRate(
                    targetFps,
                    android.view.Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                )
            }
        }
    }

    fun reportDisplayRefreshHz(hz: Float) {
        if (hz > 0f && _stats.value.displayRefreshHz != hz) {
            _stats.value = _stats.value.copy(displayRefreshHz = hz)
        }
    }

    /**
     * Enables the GPU filter chain or removes it entirely for native SurfaceView
     * playback. With no frame effects, Android/Media3 can use the device HDR path
     * and run with zero GL overhead.
     */
    fun setVideoEffectsEnabled(enabled: Boolean) {
        if (videoEffectsEnabled == enabled) return
        videoEffectsEnabled = enabled
        player.setVideoEffects(if (enabled) listOf(liveVideoEffect) else emptyList())
        _stats.value = _stats.value.copy(gpuEffectsActive = enabled)
        if (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING) {
            val pos = player.currentPosition.coerceAtLeast(0L)
            player.seekTo(pos)
        }
    }

    /** Atomically updates effect uniforms, target output resolution, and whether the GL chain is attached. */
    fun configureVideoEffects(enabled: Boolean, settings: LiveVideoSettings) {
        // §ecran-noir : cet appareil a deja refuse la chaine GL. On applique
        // les reglages sans elle plutot que de renvoyer l'image au noir.
        val effectsOn = enabled && !effectsRefusedByDevice
        val bounded = settings.bounded()
        val target = bounded.targetHeight
        val targetChanged = target != appliedTargetHeight
        val enabledChanged = videoEffectsEnabled != effectsOn
        if (targetChanged) {
            appliedTargetHeight = target
            liveVideoEffect = LiveVideoEffect()
        }
        val uniformsChanged = liveVideoEffect.update(bounded)
        if (enabledChanged || (effectsOn && targetChanged)) {
            videoEffectsEnabled = effectsOn
            runCatching { player.setVideoEffects(if (effectsOn) buildVideoEffects() else emptyList()) }
            // Arme le filet : si aucune image n'arrive, on retirera les effets.
            effectsWatchdog.removeCallbacksAndMessages(null)
            if (effectsOn) {
                effectsArmedAtMs = android.os.SystemClock.elapsedRealtime()
                framesSeenSinceEffects = false
                // `effectsFallbackDone` n'est PAS remis a false ici : c'est ce
                // qui rearmait une chaine GL deja reconnue defaillante.
                watchdogRetries = 0
                effectsWatchdog.postDelayed({ checkEffectsProducedFrames() }, EFFECTS_WATCHDOG_MS + 250L)
            } else {
                effectsArmedAtMs = 0L
            }
            if (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING) {
                if (player.isCurrentMediaItemSeekable) {
                    player.seekTo(player.currentPosition.coerceAtLeast(0L))
                }
            }
        } else if (uniformsChanged && !player.playWhenReady && player.playbackState == Player.STATE_READY && player.isCurrentMediaItemSeekable) {
            player.seekTo(player.currentPosition.coerceAtLeast(0L))
        }
        _stats.value = _stats.value.copy(
            upscaleHeight = target,
            gpuEffectsActive = effectsOn,
        )
    }

    /** Updates uniforms only unless targetHeight or active state requires graph change. */
    fun applyVideoSettings(settings: LiveVideoSettings) {
        configureVideoEffects(videoEffectsEnabled, settings)
    }

    override fun selectSubtitle(track: SubtitleTrack?) {
        activePrimarySubtitle = track
        _activeSubtitle.value = track
        val builder = player.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, track == null)
        if (track != null) {
            val match = player.currentTracks.groups
                .filter { it.type == C.TRACK_TYPE_TEXT }
                .firstNotNullOfOrNull { group ->
                    val g = group.mediaTrackGroup
                    val idx = (0 until g.length).firstOrNull { i ->
                        val fmt = g.getFormat(i)
                        (!track.label.isBlank() && fmt.label == track.label) ||
                            (!track.lang.isBlank() && fmt.language == track.lang)
                    }
                    idx?.let { TrackSelectionOverride(g, it) }
                }
            if (match != null) builder.addOverride(match)
        }
        player.trackSelectionParameters = builder.build()
    }

    /** §sous-titres-doubles (Media3) : charge une seconde piste (signes/panneaux) superposée à la piste principale. */
    fun selectSecondarySubtitle(track: SubtitleTrack?) {
        _secondarySubtitleTrack.value = track
        if (track == null) {
            secondaryCues = emptyList()
            _secondarySubtitleText.value = null
            return
        }
        scope.launch(Dispatchers.IO) {
            val bytes = runCatching {
                if (track.url.startsWith("http://", true) || track.url.startsWith("https://", true)) {
                    java.net.URL(track.url).openStream().use { it.readBytes() }
                } else {
                    appContext.contentResolver.openInputStream(android.net.Uri.parse(track.url))
                        ?.use { it.readBytes() }
                }
            }.getOrNull()
            val raw = bytes?.let { dev.endlesssea.core.subtitle.SubtitleEncodingDetector.decode(it).text }.orEmpty()
            val srt = if (raw.contains("[Script Info]", ignoreCase = true) || raw.contains("Dialogue:", ignoreCase = true)) {
                dev.endlesssea.core.subtitle.AssDialogue.toSrt(raw) ?: raw
            } else {
                raw
            }
            secondaryCues = parseSrtOrVttCues(srt)
        }
    }

    private fun parseSrtOrVttCues(text: String): List<DualSubCue> {
        if (text.isBlank()) return emptyList()
        val timeRegex = Regex("""(\d{1,2}:)?(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{1,2}:)?(\d{2}):(\d{2})[,.](\d{3})""")
        val lines = text.lines()
        val out = mutableListOf<DualSubCue>()
        var i = 0
        while (i < lines.size) {
            val m = timeRegex.find(lines[i])
            if (m != null) {
                val sMs = parseTsMs(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
                val eMs = parseTsMs(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
                i++
                val body = mutableListOf<String>()
                while (i < lines.size && lines[i].isNotBlank()) {
                    val clean = lines[i].replace(Regex("<[^>]+>"), "").trim()
                    if (clean.isNotEmpty()) body += clean
                    i++
                }
                if (body.isNotEmpty() && eMs >= sMs) {
                    out += DualSubCue(sMs, eMs, body.joinToString("\n"))
                }
            }
            i++
        }
        return out
    }

    private fun parseTsMs(hOpt: String, m: String, s: String, ms: String): Long {
        val hours = hOpt.trimEnd(':').toLongOrNull() ?: 0L
        val mins = m.toLongOrNull() ?: 0L
        val secs = s.toLongOrNull() ?: 0L
        val millis = ms.toLongOrNull() ?: 0L
        return ((hours * 3600L) + (mins * 60L) + secs) * 1000L + millis
    }

    fun applyRenderConfig(
        config: PlayerRenderConfig,
        perVideoOverride: PlaybackEngineChoice? = perVideoEngineOverride,
        recreatePipeline: Boolean = false,
    ) {
        val prevDecoder = _resolvedBackend.value.effectiveDecoder
        renderConfig = config
        perVideoEngineOverride = perVideoOverride
        val link = sourceLinks.getOrNull(currentIndex)
        val isHlsDash = link?.streamType == StreamType.HLS || link?.streamType == StreamType.DASH
        val isDv = link?.url?.contains("dv", true) == true || link?.quality?.label?.contains("dolby", true) == true
        val resolved = refreshBackendPolicy(isHlsDash = isHlsDash, isDv = isDv)
        // §mpv-rendu-réel : si mpv rendait et que la politique ne résout plus
        // en mpv (changement de moteur, lien HLS/DASH…), arrêter mpv pour
        // que le chemin Media3 reprenne le contrôle.
        if (mpvRendering && !mpvWanted) {
            stopMpvRendering()
        }
        if (recreatePipeline || resolved.effectiveDecoder != prevDecoder) {
            val wasPlaying = player.isPlaying
            val pos = player.currentPosition.coerceAtLeast(0L)
            if (sourceLinks.isNotEmpty() && currentIndex in sourceLinks.indices) {
                activateLink(currentIndex, pos)
                if (wasPlaying) player.play()
            }
        }
    }

    fun switchEnginePerVideo(choice: PlaybackEngineChoice) {
        val target = if (choice == _resolvedBackend.value.activeEngine) {
            if (choice == PlaybackEngineChoice.NATIVE) PlaybackEngineChoice.PLAYER else PlaybackEngineChoice.NATIVE
        } else choice
        applyRenderConfig(renderConfig, perVideoOverride = target, recreatePipeline = true)
    }

    private fun refreshBackendPolicy(isHlsDash: Boolean, isDv: Boolean): ResolvedRenderBackend {
        val resolved = PlayerRenderPolicy.resolve(
            config = renderConfig,
            vulkanSupported = vulkanSupported,
            isHlsOrDash = isHlsDash,
            isDolbyVisionStream = isDv,
            perVideoEngineOverride = perVideoEngineOverride,
        )
        _resolvedBackend.value = resolved
        _stats.value = _stats.value.copy(
            voBackend = resolved.voBackend,
            activeEngineLabel = resolved.activeEngine.name,
        )
        return resolved
    }

    fun exportHandoffState(rotationDegrees: Int): PlaybackHandoffState = PlaybackHandoffState(
        positionMs = player.currentPosition.coerceAtLeast(0L),
        audioTrackId = activeAudioTrackId,
        subtitleTrackLabel = activePrimarySubtitle?.label,
        subtitleDelayMs = _subtitleDelayMs.value,
        rotationDegrees = rotationDegrees,
        engineChoice = _resolvedBackend.value.activeEngine,
    )

    fun applyHandoffState(state: PlaybackHandoffState) {
        if (state.positionMs > 0) seekTo(state.positionMs)
        state.audioTrackId?.let { selectAudio(it) }
        val matchedSub = _availableSubtitles.value.firstOrNull {
            !state.subtitleTrackLabel.isNullOrBlank() && it.label == state.subtitleTrackLabel
        }
        if (matchedSub != null) selectSubtitle(matchedSub)
        setSubtitleDelay(state.subtitleDelayMs)
    }

    private var externalAudioUri: String? = null

    override fun selectAudio(trackId: String?) {
        activeAudioTrackId = trackId
        if (trackId?.startsWith("sidecar:") == true) {
            externalAudioUri = trackId.removePrefix("sidecar:")
            val playing = player.isPlaying
            activateLink(currentIndex, player.currentPosition)
            if (playing) player.play()
            return
        }
        val overrides = player.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_AUDIO }
            .mapIndexedNotNull { _, group ->
                group.mediaTrackGroup.takeIf { g ->
                    (0 until g.length).any { i -> (g.getFormat(i).id ?: "audio-$i") == trackId }
                }?.let { groupMatch ->
                    val idx = (0 until groupMatch.length).firstOrNull { (groupMatch.getFormat(it).id ?: "audio-$it") == trackId } ?: 0
                    TrackSelectionOverride(groupMatch, idx)
                }
            }.firstOrNull()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .apply { if (overrides != null) addOverride(overrides) }
            .build()
        _availableAudio.value = _availableAudio.value.map { it.copy(selected = it.id == trackId) }
    }

    override fun setSubtitleStyle(style: SubtitleStyle) {
        subtitleStyle = style
        // Applied by the view layer: PlayerView.setSubtitleView with CaptionStyleCompat
    }

    fun captionStyle(): CaptionStyleCompat = CaptionStyleCompat(
        subtitleStyle.foregroundColor,
        subtitleStyle.backgroundColor,
        android.graphics.Color.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
        subtitleStyle.outlineColor,
        android.graphics.Typeface.create(subtitleStyle.fontName, android.graphics.Typeface.NORMAL),
    )

    override fun release() {
        released = true
        sleepTimer.cancel()
        effectsWatchdog.removeCallbacksAndMessages(null)
        cancelRelativeSeek()
        audioEffectsController.release()
        // §mpv-rendu-réel : arrêter le polling + détacher avant de libérer le pont.
        stopMpvRendering()
        libMpvBridge.release()
        player.release()
    }

    private fun publishTracks(tracks: Tracks) {
        val sidecarActive = externalAudioUri != null && activeAudioTrackId?.startsWith("sidecar:") == true
        val embedded = tracks.groups
            .filter { it.type == C.TRACK_TYPE_AUDIO }
            .flatMap { group ->
                (0 until group.mediaTrackGroup.length).map { i ->
                    val f = group.mediaTrackGroup.getFormat(i)
                    val id = f.id ?: "audio-$i"
                    val isSelected = !sidecarActive && group.isTrackSelected(i)
                    if (isSelected) activeAudioTrackId = id
                    AudioTrackInfo(
                        id = id,
                        label = f.label ?: f.language ?: "Piste ${i + 1}",
                        language = f.language,
                        selected = isSelected,
                    )
                }
            }
        val local = runCatching {
            val url = sourceLinks.getOrNull(currentIndex)?.url ?: return@runCatching emptyList()
            if (url.startsWith("http://") || url.startsWith("https://")) emptyList()
            else discoverLocalSidecars(appContext, url).filter { it.role == "audio" }.map {
                val sid = "sidecar:${it.uri}"
                AudioTrackInfo(
                    id = sid,
                    label = it.name.substringBeforeLast('.').substringAfterLast('.', "Audio"),
                    language = null,
                    selected = sidecarActive && activeAudioTrackId == sid,
                )
            }
        }.getOrDefault(emptyList())
        _availableAudio.value = embedded + local
    }

    private fun SubtitleTrack.toConfiguration(): MediaItem.SubtitleConfiguration {
        val mime = when (format) {
            dev.endlesssea.extensions.api.model.SubtitleFormat.SRT -> MimeTypes.APPLICATION_SUBRIP
            dev.endlesssea.extensions.api.model.SubtitleFormat.VTT -> MimeTypes.TEXT_VTT
            dev.endlesssea.extensions.api.model.SubtitleFormat.ASS,
            dev.endlesssea.extensions.api.model.SubtitleFormat.SSA,
            -> MimeTypes.TEXT_SSA
            else -> MimeTypes.TEXT_VTT
        }
        return MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(url))
            .setMimeType(mime)
            .setLanguage(lang)
            .setLabel(label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
    }

    companion object {
        private const val KEY_EFFECTS_REFUSED = "effects_refused_by_device"

        /** L'appareil a-t-il deja refuse la chaine GL lors d'une session passee ? */
        fun effectsRefusedPreviously(context: Context): Boolean =
            context.applicationContext
                .getSharedPreferences("es_player_gl", Context.MODE_PRIVATE)
                .getBoolean(KEY_EFFECTS_REFUSED, false)

        /**
         * Oublie le refus memorise, pour laisser l'utilisateur retenter les
         * effets apres une mise a jour du systeme ou du pilote.
         */
        fun clearEffectsRefusal(context: Context) {
            context.applicationContext
                .getSharedPreferences("es_player_gl", Context.MODE_PRIVATE)
                .edit().remove(KEY_EFFECTS_REFUSED).apply()
        }
    }
}
