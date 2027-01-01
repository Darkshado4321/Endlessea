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

import dev.endlesssea.core.util.Formats
import dev.endlesssea.extensions.api.model.derive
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

    /**
     * Tranche 14-N : mode décodeur simple (Auto/Matériel/Logiciel),
     * mémoire des décodeurs en échec, ordre structuré. Le mode simple
     * prime quand il est posé explicitement ; sinon le réglage
     * historique est traduit, sans changer sa valeur stockée.
     */
    @Volatile
    private var decoderModeOverride: DecoderMode? = null

    @Volatile
    private var decoderFailures: DecoderFailureMemory = DecoderFailureMemory()

    /** Dernier décodeur vidéo réellement initialisé (pour le repli). */
    @Volatile
    private var lastVideoDecoderName: String = ""

    @Volatile
    private var lastVideoMimeType: String = ""

    val decoderMode: DecoderMode
        get() = decoderModeOverride ?: DecoderMode.fromLegacy(
            renderConfig.tryHwDec,
            _resolvedBackend.value.effectiveDecoder,
        )

    private val dynamicCodecSelector = androidx.media3.exoplayer.mediacodec.MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
        val all = androidx.media3.exoplayer.mediacodec.MediaCodecUtil.getDecoderInfos(
            mimeType, requiresSecure, requiresTunneling,
        )
        if (!mimeType.startsWith("video/")) return@MediaCodecSelector all
        val filteredDv = if (
            renderConfig.doviProfile7 == DoviProfile7Mode.HDR10 &&
            mimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true)
        ) {
            emptyList()
        } else all
        if (filteredDv.size <= 1) return@MediaCodecSelector filteredDv
        val byName = filteredDv.associateBy { it.name }
        val ordered = orderDecoderCandidates(
            candidates = filteredDv.map {
                DecoderCandidate(it.name, it.hardwareAccelerated, it.softwareOnly)
            },
            mode = decoderMode,
            mimeType = mimeType,
            failures = decoderFailures,
        )
        // Repli structuré : aucun candidat n'est supprimé, les échecs
        // connus et le mauvais type passent simplement en dernier.
        ordered.mapNotNull { byName[it.name] }.ifEmpty { filteredDv }
    }

    /** §fiabilite-A : retries de chargement bornes avec backoff. Sans politique
     *  explicite, Media3 reessayait aussi les 403/404 (retardant le repli
     *  serveur) et sans plafond clair cote application. */
    private val loadErrorPolicy = object :
        androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(loadErrorInfo: androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val delay = loadRetryDelayMs(
                errorCount = loadErrorInfo.errorCount,
                httpStatus = httpStatusOf(loadErrorInfo.exception),
                isParserError = loadErrorInfo.exception is androidx.media3.common.ParserException,
            )
            return delay ?: C.TIME_UNSET
        }
        override fun getMinimumLoadableRetryCount(dataType: Int): Int = MAX_LOAD_RETRIES
    }

    private fun httpStatusOf(error: Throwable?): Int? {
        var cause: Throwable? = error
        while (cause != null) {
            if (cause is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
        }
        return null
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
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(appContext)
                .setDataSourceFactory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(loadErrorPolicy)
        )
        // Casque debranche : pause au lieu de basculer sur le haut-parleur.
        .setHandleAudioBecomingNoisy(true)
        // Lecture ecran eteint / PiP : le Wi-Fi ne doit pas s'endormir
        // (permission WAKE_LOCK deja declaree dans le manifeste).
        .setWakeMode(C.WAKE_MODE_NETWORK)
        // Adaptive buffers : conservative on ≤ 2 GB RAM devices, deeper on modern phones for 4K/HLS.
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
                    // Back-buffer : revenir de quelques secondes ne doit pas
                    // re-telecharger ni re-tamponner (seek arriere frequent).
                    .setBackBuffer(if (isLowRam) 10_000 else 15_000, true)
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
        // `prepare`, Media3 reconstruit son processeur d'images seul.
        if (videoEffectsEnabled) {
            runCatching { player.setVideoEffects(buildVideoEffects()) }
        }
    }

    /**
     * Liste d'effets, dans l'ordre d'application.
     *
     * La chaine de shaders passe AVANT `liveVideoEffect`: agrandissement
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
    /** §max13c : plafond débit économie de données (0 = aucun). */
    private var dataSaverCapBps: Int = 0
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
    private var secondaryCues: List<SubtitleCue> = emptyList()
    private val _secondarySubtitleTrack = MutableStateFlow<SubtitleTrack?>(null)
    val secondarySubtitleTrack: StateFlow<SubtitleTrack?> = _secondarySubtitleTrack
    private val _secondarySubtitleText = MutableStateFlow<String?>(null)
    val secondarySubtitleText: StateFlow<String?> = _secondarySubtitleText

    /**
     * Échec de chargement du second sous-titre, affiché dans le panneau.
     * Avant : piste « sélectionnée » mais aucune réplique, sans explication
     * (rapport 11-L §6.3).
     */
    private val _secondarySubtitleError = MutableStateFlow<String?>(null)
    val secondarySubtitleError: StateFlow<String?> = _secondarySubtitleError

    /**
     * §es-104 tranche 3 : délai **indépendant** du second sous-titre.
     * Avant, il héritait du délai principal : corriger l'un décalait
     * l'autre. Borné comme le principal (±30 s).
     */
    private val _secondarySubtitleDelayMs = MutableStateFlow(0L)
    val secondarySubtitleDelayMs: StateFlow<Long> = _secondarySubtitleDelayMs

    fun setSecondarySubtitleDelayMs(ms: Long) {
        _secondarySubtitleDelayMs.value = ms.coerceIn(-30_000L, 30_000L)
    }

    /**
     * Tranche 14-N : vitesse propre + encodage des sous-titres externes,
     * skip-silence opt-in. Portée dite : pistes externes/secondaires
     * relues par l'application, pas les pistes embarquées Media3.
     */
    private val _subtitleSpeed = MutableStateFlow(1f)
    val subtitleSpeed: StateFlow<Float> = _subtitleSpeed

    @Volatile
    private var subtitleEncoding: SubtitleEncodingChoice = SubtitleEncodingChoice.AUTO
    val subtitleEncodingChoice: SubtitleEncodingChoice get() = subtitleEncoding

    @Volatile
    private var skipSilenceConfig: SkipSilenceConfig = SkipSilenceConfig()
    private var skipSilenceArmedNow: Boolean = false

    /** Répliques de la piste externe principale, pour les trous. */
    @Volatile
    private var primaryCues: List<SubtitleCue> = emptyList()

    fun setSubtitleSpeed(speed: Float) {
        val safe = sanitizeSubtitleSpeed(speed)
        if (safe == _subtitleSpeed.value) return
        _subtitleSpeed.value = safe
        _stats.value = _stats.value.copy(subtitleSpeed = safe)
        // Réécrire la piste externe à la nouvelle vitesse, position gardée.
        val sub = externalSubs.lastOrNull()
        if (sub != null) {
            val rebuilt = materializeExternalSubtitle(sub.original, sub.offsetMs, safe)
                ?: sub.current
            sub.current = rebuilt
            reattachSubtitles()
        }
    }

    fun setSubtitleEncoding(choice: SubtitleEncodingChoice) {
        if (choice == subtitleEncoding) return
        subtitleEncoding = choice
        val sub = externalSubs.lastOrNull()
        if (sub != null) {
            val rebuilt = SubtitleShift.shiftToCache(
                appContext, sub.original, sub.offsetMs,
                _subtitleSpeed.value, subtitleEncoding,
            ) ?: sub.current
            sub.current = rebuilt
            reattachSubtitles()
            loadPrimaryCues(sub.original)
        }
        // Second sous-titre : relire avec le nouvel encodage.
        _secondarySubtitleTrack.value?.let { selectSecondarySubtitle(it) }
    }

    fun setSkipSilenceConfig(config: SkipSilenceConfig) {
        skipSilenceConfig = config.sanitized
        if (!skipSilenceConfig.enabled) applySkipSilenceArmed(false)
    }

    val skipSilenceState: SkipSilenceConfig get() = skipSilenceConfig

    private fun applySkipSilenceArmed(armed: Boolean) {
        if (armed == skipSilenceArmedNow) return
        skipSilenceArmedNow = armed
        // Processeur de silence Media3 : seuil interne fixe, dit dans
        // les réglages ; ici on ne fait qu'armer/désarmer.
        runCatching { player.setSkipSilenceEnabled(armed) }
        _stats.value = _stats.value.copy(skipSilenceArmed = armed)
    }

    /** Charge les répliques d'une piste externe locale (trous silence). */
    private fun loadPrimaryCues(uri: String) {
        scope.launch(Dispatchers.IO) {
            val text = SubtitleShift.readText(appContext, uri, subtitleEncoding)
            val srt = when {
                text == null -> null
                text.contains("[Script Info]", ignoreCase = true) ||
                    text.contains("Dialogue:", ignoreCase = true) ->
                    dev.endlesssea.core.subtitle.AssDialogue.toSrt(text) ?: text
                else -> LegacySubtitleFormats.convert(uri, text)?.srt ?: text
            }
            primaryCues = srt?.let { SubtitleCueParser.parse(it) }.orEmpty()
        }
    }

    /**
     * Pose le mode décodeur simple et recrée le pipeline à position
     * égale si un flux joue. [failures] = mémoire persistée par l'écran.
     */
    fun setDecoderMode(mode: DecoderMode?, failures: DecoderFailureMemory? = null) {
        if (failures != null) decoderFailures = failures
        val changed = mode != decoderModeOverride
        decoderModeOverride = mode
        _stats.value = _stats.value.copy(decoderModeId = decoderMode.id)
        if (!changed) return
        if (sourceLinks.isNotEmpty() && currentIndex in sourceLinks.indices &&
            player.mediaItemCount > 0
        ) {
            val wasPlaying = player.playWhenReady
            val pos = player.currentPosition.coerceAtLeast(0L)
            activateLink(currentIndex, pos, preserveExternalSubtitles = true)
            if (wasPlaying) player.play()
        }
    }

    fun decoderFailureMemory(): DecoderFailureMemory = decoderFailures

    fun clearDecoderFailures() {
        decoderFailures = decoderFailures.cleared()
    }

    /** URL du lien courant, pour l'empreinte locale (jamais journalisée). */
    fun currentLinkUrl(): String? = sourceLinks.getOrNull(currentIndex)?.url

    fun reportDisplayModeLabel(label: String) {
        if (_stats.value.displayModeLabel != label) {
            _stats.value = _stats.value.copy(displayModeLabel = label)
        }
    }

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

    @Volatile private var released = false
    private var pollJob: kotlinx.coroutines.Job? = null
    private var retryJob: kotlinx.coroutines.Job? = null
    private var stallJob: kotlinx.coroutines.Job? = null
    /** Essais de re-preparation du flux courant (borne, cf. playerRetryDelayMs). */
    private var retryAttempt = 0
    private var lastRetryPositionMs = -1L
    private var stallEmittedGeneration = -1L
    private var behindLiveRetries = 0
    private var currentHeaders: Map<String, String> = emptyMap()
    private var batterySaverMaxHeightPx = 720
    private var secondaryGeneration = 0L
    private var currentIndex = 0
    private var sourceLinks: List<VideoLink> = emptyList()

    // §chantier-L/H : focus audio (politique pure AudioFocusPolicy).
    private var audioFocusState = AudioFocusPolicy.State(isPlaying = false, userPaused = true)
    private var audioFocusRequest: android.media.AudioFocusRequest? = null
    private var noisyReceiver: android.content.BroadcastReceiver? = null
    private val audioFocusListener = android.media.AudioManager.OnAudioFocusChangeListener { change ->
        val event = when (change) {
            android.media.AudioManager.AUDIOFOCUS_GAIN -> AudioFocusPolicy.Event.FOCUS_GAIN
            android.media.AudioManager.AUDIOFOCUS_LOSS -> AudioFocusPolicy.Event.FOCUS_LOSS
            android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ->
                AudioFocusPolicy.Event.FOCUS_LOSS_TRANSIENT
            android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                AudioFocusPolicy.Event.FOCUS_LOSS_TRANSIENT_CAN_DUCK
            else -> return@OnAudioFocusChangeListener
        }
        applyAudioFocusDecision(event)
    }

    private fun applyAudioFocusDecision(event: AudioFocusPolicy.Event) {
        if (released) return
        val decision = AudioFocusPolicy.onEvent(audioFocusState, event)
        audioFocusState = decision.nextState
        player.volume = decision.volumeFactor
        if (decision.pause) player.pause()
        if (decision.resume) player.play()
    }

    private fun requestAudioFocusAndNoisy() {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE)
            as? android.media.AudioManager ?: return
        val attrs = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        val request = android.media.AudioFocusRequest.Builder(
            android.media.AudioManager.AUDIOFOCUS_GAIN,
        ).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()
        audioFocusRequest = request
        am.requestAudioFocus(request)
        if (noisyReceiver == null) {
            val receiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: android.content.Intent?) {
                    // Casque débranché : pause, jamais de son sur haut-parleur.
                    applyAudioFocusDecision(AudioFocusPolicy.Event.BECOMING_NOISY)
                }
            }
            noisyReceiver = receiver
            runCatching {
                appContext.registerReceiver(
                    receiver,
                    android.content.IntentFilter(
                        android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY,
                    ),
                )
            }
        }
    }

    private fun abandonAudioFocusAndNoisy() {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE)
            as? android.media.AudioManager
        audioFocusRequest?.let { req -> runCatching { am?.abandonAudioFocusRequest(req) } }
        audioFocusRequest = null
        noisyReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        noisyReceiver = null
        player.volume = 1f
    }
    private var playbackGeneration = 0L
    private val _playbackEnded = MutableSharedFlow<Long>(extraBufferCapacity = 1)

    /** Playback generation that reached STATE_ENDED, used to advance a queue exactly once. */
    val playbackEnded: SharedFlow<Long> = _playbackEnded.asSharedFlow()
    private val _playbackFailures = MutableSharedFlow<PlaybackFailure>(extraBufferCapacity = 2)
    val playbackFailures: SharedFlow<PlaybackFailure> = _playbackFailures.asSharedFlow()

    // --- Filet de securite des effets GPU -----------------------------------
    // La chaine d'effets (filtres, Anime4K, upscale) passe par OpenGL. Selon le
    // decodeur et le pilote de l'appareil, elle peut echouer *silencieusement*:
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
     * `configureVideoEffects(true,...)`, qui remettait `effectsFallbackDone`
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
            // On memorise l'intention de lecture : `prepare` seul laissait
            // parfois l'utilisateur devant une image figee.
            val wasPlaying = player.playWhenReady
            // Seek avant prepare : apres prepare, isCurrentMediaItemSeekable
            // peut etre encore faux et la position etait perdue (retour a 0).
            if (player.isCurrentMediaItemSeekable) player.seekTo(pos)
            player.prepare()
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
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    playbackGeneration += 1
                    // Le watchdog tampon est lie a la generation : le re-armer
                    // apres un seek, sinon un tampon bloque post-seek reste muet.
                    cancelStallWatchdog()
                    if (player.playbackState == Player.STATE_BUFFERING) armStallWatchdog()
                }
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { publishPlaybackIntent() }
            override fun onPlaybackStateChanged(playbackState: Int) {
                publishPlaybackIntent()
                when (playbackState) {
                    Player.STATE_READY -> {
                        cancelStallWatchdog()
                        _durationMs.value = player.duration.coerceAtLeast(0L)
                        _positionMs.value = player.currentPosition.coerceAtLeast(0L)
                    }
                    Player.STATE_BUFFERING -> armStallWatchdog()
                    Player.STATE_IDLE, Player.STATE_ENDED -> cancelStallWatchdog()
                }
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
                // §fiabilite-A : fenetre live depassee (live/HLS) : se recaler
                // sur la position par defaut au lieu d'une erreur definitive.
                if (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW &&
                    behindLiveRetries < 2
                ) {
                    behindLiveRetries += 1
                    runCatching {
                        val wasPlaying = player.playWhenReady
                        player.seekToDefaultPosition()
                        player.prepare()
                        player.playWhenReady = wasPlaying
                    }
                    return
                }
                // Tranche 14-N : repli décodeur structuré. Un échec de
                // décodage marque le décodeur vivant comme en échec pour
                // ce MIME ; la re-préparation ci-dessous choisira alors
                // le candidat suivant au lieu de réessayer le même.
                if (error.errorCode ==
                    androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode ==
                    androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                ) {
                    if (lastVideoDecoderName.isNotBlank() && lastVideoMimeType.isNotBlank()) {
                        decoderFailures = decoderFailures.markFailed(
                            lastVideoMimeType, lastVideoDecoderName,
                        )
                    }
                }
                // Re-preparation bornee du meme flux (transitoire reseau,
                // decodeur) avant de remonter l'erreur au repli serveur.
                val posAtError = player.currentPosition.coerceAtLeast(0L)
                if (lastRetryPositionMs >= 0L && posAtError > lastRetryPositionMs + 60_000L) {
                    retryAttempt = 0
                }
                val retryDelay = if (released) null else playerRetryDelayMs(
                    attempt = retryAttempt,
                    errorCode = error.errorCode,
                    httpStatus = httpStatusOf(error),
                )
                if (retryDelay != null) {
                    retryAttempt += 1
                    lastRetryPositionMs = posAtError
                    val generation = playbackGeneration
                    val wasPlaying = player.playWhenReady
                    dev.endlesssea.core.diag.EsLog.e(
                        "Player", "EsPlayer", "RETRY_SAME_STREAM",
                        "${error.errorCodeName} tentative $retryAttempt a ${posAtError}ms",
                        recoverable = true,
                    )
                    retryJob?.cancel()
                    retryJob = scope.launch(Dispatchers.Main) {
                        delay(retryDelay)
                        if (released || playbackGeneration != generation) return@launch
                        runCatching {
                            if (player.isCurrentMediaItemSeekable) player.seekTo(posAtError)
                            player.prepare()
                            player.playWhenReady = wasPlaying
                        }
                    }
                    return
                }
                val recoverable = isRecoverableSourceError(error.errorCode) ||
                    error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ||
                    error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED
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
                    lastVideoMimeType = format.sampleMimeType ?: lastVideoMimeType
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
                // Tranche 14-N : format audio vivant pour l'étiquette.
                val audioFormat = tracks.groups
                    .filter { it.type == C.TRACK_TYPE_AUDIO && it.length > 0 }
                    .firstNotNullOfOrNull { group ->
                        (0 until group.mediaTrackGroup.length)
                            .firstOrNull { group.isTrackSelected(it) }
                            ?.let { group.mediaTrackGroup.getFormat(it) }
                    }
                if (audioFormat != null) {
                    _stats.value = _stats.value.copy(
                        audioCodec = audioFormat.codecs
                            ?: audioFormat.sampleMimeType ?: "",
                        audioChannels = audioFormat.channelCount.coerceAtLeast(0),
                        audioSampleRateHz = audioFormat.sampleRate.coerceAtLeast(0),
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
                lastVideoDecoderName = decoderName
                _stats.value = _stats.value.copy(
                    decoderName = decoderName,
                    decoderModeId = decoderMode.id,
                )
            }

            override fun onAudioDecoderInitialized(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                _stats.value = _stats.value.copy(audioDecoderName = decoderName)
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
        pollJob = scope.launch(Dispatchers.Main) {
            while (isActive && !released) {
                val posNow = player.currentPosition.coerceAtLeast(0L)
                // Position/duree publiees aussi en pause : avant, un seek en
                // pause ou un demarrage en pause laissaient l'UI sur des
                // valeurs perimees (duree 0, reprise fausse).
                if (player.mediaItemCount > 0) {
                    _positionMs.value = posNow
                    _durationMs.value = player.duration.coerceAtLeast(0)
                }
                if (player.isPlaying) {
                    val (loopA, loopB) = _abLoop.value
                    if (loopA != null && loopB != null && loopB > loopA && posNow >= loopB) {
                        player.seekTo(loopA)
                    }
                }
                if (secondaryCues.isNotEmpty()) {
                    val effectivePos = subtitleLookupPositionMs(
                        posNow,
                        _secondarySubtitleDelayMs.value,
                        _subtitleSpeed.value,
                    )
                    val active = secondaryCues
                        .filter { effectivePos in it.startMs..it.endMs }
                        .joinToString("\n") { it.text }
                        .takeIf { it.isNotBlank() }
                    if (_secondarySubtitleText.value != active) _secondarySubtitleText.value = active
                } else if (_secondarySubtitleText.value != null) {
                    _secondarySubtitleText.value = null
                }
                // Tranche 14-N : tampon = avance réelle, pas la position
                // absolue tamponnée (qui grandissait avec la lecture).
                val liveWindow = runCatching {
                    val timeline = player.currentTimeline
                    if (timeline.isEmpty) null else {
                        val window = androidx.media3.common.Timeline.Window()
                        timeline.getWindow(player.currentMediaItemIndex, window)
                        window
                    }
                }.getOrNull()
                _stats.value = _stats.value.copy(
                    bufferedMs = (player.bufferedPosition - posNow).coerceAtLeast(0L),
                    playbackState = player.playbackState,
                    bandwidthEstimateBps = bandwidthMeter.bitrateEstimate.coerceAtLeast(0L),
                    isLive = liveWindow?.isLive == true,
                    behindLiveMs = if (liveWindow?.isLive == true) {
                        (liveWindow.durationMs - posNow).coerceAtLeast(0L)
                    } else {
                        0L
                    },
                    audioOnly = _audioOnly.value,
                )
                if (skipSilenceConfig.enabled) {
                    val cueSource = when {
                        primaryCues.isNotEmpty() -> primaryCues
                        else -> secondaryCues
                    }
                    val activeLabel = _activeSubtitle.value?.label
                    val activeLang = _activeSubtitle.value?.lang
                    applySkipSilenceArmed(
                        skipSilenceArmed(
                            config = skipSilenceConfig,
                            positionMs = posNow,
                            cues = cueSource.map { CueWindow(it.startMs, it.endMs) },
                            hearingImpairedTrack = looksHearingImpaired(activeLabel, activeLang),
                            isPlaying = player.isPlaying,
                        ),
                    )
                }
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

    private fun cancelStallWatchdog() {
        stallJob?.cancel(); stallJob = null
    }

    /** Tampon sans progres pendant 30 s : erreur visible recuperable plutot
     *  qu'un spinner/ecran noir infini. Une seule emission par activation. */
    private fun armStallWatchdog() {
        if (released || stallJob?.isActive == true) return
        val generation = playbackGeneration
        val bufferedAtArm = player.bufferedPosition.coerceAtLeast(0L)
        stallJob = scope.launch(Dispatchers.Main) {
            delay(30_000L)
            if (released || playbackGeneration != generation) return@launch
            if (player.playbackState != Player.STATE_BUFFERING || !player.playWhenReady) return@launch
            val advance = player.bufferedPosition.coerceAtLeast(0L) - bufferedAtArm
            if (!isBufferingStall(30_000L, advance)) {
                // Le tampon avance, lentement : re-armer une fenetre.
                stallJob = null
                armStallWatchdog()
                return@launch
            }
            if (stallEmittedGeneration == generation) return@launch
            stallEmittedGeneration = generation
            dev.endlesssea.core.diag.EsLog.e(
                "Player", "EsPlayer", "BUFFERING_STALL",
                "aucun progres de tampon en 30 s", recoverable = true,
            )
            _playbackFailures.tryEmit(
                PlaybackFailure(
                    androidx.media3.common.PlaybackException.ERROR_CODE_TIMEOUT,
                    "ERROR_CODE_BUFFERING_STALL",
                    recoverable = true,
                ),
            )
        }
    }

    override fun prepare(links: List<VideoLink>, startPositionMs: Long, startIndex: Int) {
        if (released) return
        if (links.isEmpty()) {
            // Erreur visible via le canal habituel (repli/message) plutot
            // qu'une exception dont l'appelant devait deviner le sens.
            sourceLinks = emptyList()
            currentIndex = 0
            playbackGeneration += 1
            _availableSubtitles.value = emptyList()
            _positionMs.value = 0L
            _durationMs.value = 0L
            cancelStallWatchdog(); retryJob?.cancel()
            player.stop()
            player.clearMediaItems()
            publishPlaybackIntent()
            _playbackFailures.tryEmit(
                PlaybackFailure(
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    "ERROR_CODE_NO_STREAM_LINK",
                    recoverable = true,
                ),
            )
            return
        }
        sourceLinks = links.toList()
        activateLink(startIndex.coerceIn(0, sourceLinks.lastIndex), startPositionMs)
    }

    /**
     * Même épisode, nouvelle liste de liens (source/qualité/réessai) :
     * les sous-titres externes et le second sous-titre choisis pour cet
     * épisode sont conservés. [prepare] reste le chemin « nouvel
     * épisode », qui les efface pour ne pas les rattacher au suivant.
     */
    fun prepareSameEpisode(links: List<VideoLink>, startPositionMs: Long, startIndex: Int) {
        if (released) return
        if (links.isEmpty()) {
            prepare(links, startPositionMs, startIndex)
            return
        }
        sourceLinks = links.toList()
        activateLink(
            startIndex.coerceIn(0, sourceLinks.lastIndex),
            startPositionMs,
            preserveExternalSubtitles = true,
        )
    }

    /** A stream link is an alternative source, not the next item in a playlist. */
    fun selectLink(index: Int, positionMs: Long) {
        if (released || index !in sourceLinks.indices) return
        // Re-choisir la qualite courante apres une erreur doit reessayer,
        // pas etre ignore silencieusement.
        if (index == currentIndex && player.playerError == null &&
            player.playbackState != Player.STATE_IDLE
        ) return
        activateLink(
            index,
            maxOf(positionMs, _positionMs.value).coerceAtLeast(0L),
            preserveExternalSubtitles = true,
        )
    }

    private fun activateLink(
        index: Int,
        positionMs: Long,
        preserveExternalSubtitles: Boolean = false,
    ) {
        if (released) return
        // §mpv-rendu-réel : remettre à zéro un rendu mpv précédent avant de
        // (re)charger (changement de lien/qualité) ; le pont re-s'attache et
        // re-charge dans startMpvRendering si mpv est choisi.
        if (mpvRendering) stopMpvRendering()
        // §chantier-L (E→B) : un lien signé expiré connu ne doit pas être
        // essayé si une alternative non expirée existe.
        val requested = sourceLinks[index]
        val nowMs = System.currentTimeMillis()
        if (requested.expiresAtMs in 1..nowMs) {
            val alternative = sourceLinks.indexOfFirst {
                it.url.isNotBlank() && (it.expiresAtMs == 0L || it.expiresAtMs > nowMs)
            }
            if (alternative >= 0 && alternative != index) {
                activateLink(alternative, positionMs, preserveExternalSubtitles)
                return
            }
        }
        val link = sourceLinks[index]
        currentIndex = index
        playbackGeneration += 1
        retryAttempt = 0
        behindLiveRetries = 0
        lastRetryPositionMs = -1L
        retryJob?.cancel(); cancelStallWatchdog()
        if (!preserveExternalSubtitles) {
            // Les pistes externes/secondaires de l'episode precedent ne
            // doivent pas etre rattachees au nouvel episode. En revanche,
            // un changement de source/qualite du meme episode les garde :
            // avant, le sous-titre en ligne choisi disparaissait en
            // silence des que la source basculait (rapport 11-L §6.3).
            externalSubs.clear()
            primaryCues = emptyList()
            secondaryCues = emptyList()
            _secondarySubtitleTrack.value = null
            _secondarySubtitleText.value = null
            _secondarySubtitleError.value = null
            activePrimarySubtitle = null
            _activeSubtitle.value = null
        }
        _positionMs.value = positionMs.coerceAtLeast(0L)
        _durationMs.value = 0L
        if (link.url.isBlank()) {
            player.stop(); player.clearMediaItems(); publishPlaybackIntent()
            _playbackFailures.tryEmit(
                PlaybackFailure(
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    "ERROR_CODE_BLANK_STREAM_URL",
                    recoverable = true,
                ),
            )
            return
        }
        prepareWithHeaders(link.headers)
        val item = MediaItem.Builder()
            .setMediaId("${link.server}:${link.quality.label}")
            .setUri(link.url)
            .apply {
                // §chantier-L (E→B) : MIME déclaré par la source d'abord
                // (effectiveMimeType), sinon déduit du chemin/type ; inconnu
                // = non déclaré, Media3 renifle au lieu d'un faux video/mp4.
                (link.effectiveMimeType()
                    ?: inferStreamMimeType(link.url, link.streamType))
                    ?.let { setMimeType(it) }
            }
            .setSubtitleConfigurations(link.subtitles.map { it.toConfiguration() })
            .build()
        val sidecars = if (link.url.startsWith("http://") || link.url.startsWith("https://")) emptyList()
            else discoverLocalSidecars(appContext, link.url)
        val sidecarSubs = sidecars.filter { it.role == "subtitle" }
        val baseSubtitleTracks = link.subtitles + sidecarSubs.mapIndexed { idx, sidecar ->
            SubtitleTrack(
                url = sidecar.uri,
                lang = guessSidecarLanguage(sidecar.name) ?: "und",
                label = sidecarSubtitleDisplayName(sidecar.name, idx),
                format = subtitleFormat(sidecar.name),
            )
        }
        // Configurations : fichier courant (eventuellement decale).
        // Pistes publiees : fichier original non decale, sinon AutoSync
        // mesurerait des repliques deja decalees et appliquerait le
        // decalage deux fois.
        val preservedConfigTracks = if (preserveExternalSubtitles) {
            externalSubs.map { sub ->
                SubtitleTrack(
                    url = sub.current,
                    lang = "und",
                    label = sub.label + offsetLabel(sub.offsetMs),
                    format = subtitleFormat(sub.current),
                )
            }.filter { track -> baseSubtitleTracks.none { it.url == track.url } }
        } else {
            emptyList()
        }
        val preservedTracks = if (preserveExternalSubtitles) {
            externalSubs.map { sub ->
                SubtitleTrack(
                    url = sub.original,
                    lang = "und",
                    label = sub.label + offsetLabel(sub.offsetMs),
                    format = subtitleFormat(sub.original),
                )
            }.filter { track -> baseSubtitleTracks.none { it.url == track.url } }
        } else {
            emptyList()
        }
        val subtitleTracks = baseSubtitleTracks + preservedConfigTracks
        if (preserveExternalSubtitles) {
            // La piste externe conservee reste la piste active affichee ;
            // une piste du lien precedent, elle, n'existe plus forcement.
            val active = preservedTracks.lastOrNull()
            activePrimarySubtitle = active
            _activeSubtitle.value = active
        }
        val playable = item.buildUpon()
            .setSubtitleConfigurations(subtitleTracks.map { readableSubtitle(it).toConfiguration() })
            .build()
        _availableSubtitles.value = baseSubtitleTracks + preservedTracks
        // derive plutôt que copy : MIME/débit/expiration survivent.
        sourceLinks = sourceLinks.mapIndexed { i, existing ->
            if (i == index) existing.derive(subtitles = subtitleTracks) else existing
        }
        val inferredMime = link.effectiveMimeType()
            ?: inferStreamMimeType(link.url, link.streamType)
        val isHlsDash = inferredMime == MimeTypes.APPLICATION_M3U8 ||
            inferredMime == MimeTypes.APPLICATION_MPD
        val isDv = link.url.contains("dv", ignoreCase = true) ||
            link.quality.label.contains("dolby", ignoreCase = true)
        // §mpv-rendu-réel : préparer le pont mpv AVANT d'évaluer la politique,
        // pour que mpvActive reflète la réalité et que la résolution choisisse
        // LIBMPV quand c'est pertinent. Ensuite, si la politique résout en
        // mpv et que le pont peut charger, mpv rend vraiment ; sinon le
        // chemin Media3 suit, inchangé (pas de régression).
        prepareMpvEngine()
        val resolved = refreshBackendPolicy(isHlsDash = isHlsDash, isDv = isDv)
        if (resolved.actualEngine == ActualPlaybackEngine.LIBMPV && videoSurface != null) {
            if (startMpvRendering(link, positionMs)) {
                convertRemoteAssSubtitlesAsync(playbackGeneration, subtitleTracks, currentHeaders)
                return
            }
            // Échec du chargement mpv : détacher et repli Media3.
            runCatching { libMpvBridge.detachSurface() }
        }
        // Isolate stream headers per MediaSource so Referer/Cookie headers don't leak across streams.
        val linkHttpFactory = OkHttpDataSource.Factory(httpClient).apply {
            if (currentHeaders.isNotEmpty()) setDefaultRequestProperties(currentHeaders)
        }
        val isRemoteHttp = link.url.startsWith("http://", ignoreCase = true) ||
            link.url.startsWith("https://", ignoreCase = true)
        val linkDataSourceFactory = EsMediaCache.wrap(
            context = appContext,
            upstream = androidx.media3.datasource.DefaultDataSource.Factory(appContext, linkHttpFactory),
            isRemoteHttp = isRemoteHttp,
            headers = currentHeaders,
        )
        val linkMediaSourceFactory = DefaultMediaSourceFactory(appContext)
            .setDataSourceFactory(linkDataSourceFactory)
            .setLoadErrorHandlingPolicy(loadErrorPolicy)
        val audioChoices = sidecars.filter { it.role == "audio" }
        val audioUri = externalAudioUri?.takeIf { chosen -> audioChoices.any { it.uri == chosen } } ?: audioChoices.firstOrNull()?.uri
        if (audioUri != null && link.streamType != StreamType.HLS && link.streamType != StreamType.DASH) {
            val factory = linkMediaSourceFactory
            val audioMime = inferStreamMimeType(audioUri, StreamType.DIRECT_FILE)
                ?: MimeTypes.AUDIO_MP4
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
        convertRemoteAssSubtitlesAsync(playbackGeneration, subtitleTracks, currentHeaders)
    }

    /**
     * Corps HTTP lu en flux, borne a 8 Mio, chunked compris
     * (contentLength = -1). Null si depassement ou corps illisible.
     */
    private fun readBoundedSubtitleBytes(body: okhttp3.ResponseBody): ByteArray? =
        runCatching {
            body.byteStream().use { input ->
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(chunk)
                    if (read < 0) break
                    if (buffer.size() + read > 8 * 1024 * 1024) return@use null
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            }
        }.getOrNull()

    /** ASS effects are dropped ; the dialogue becomes SRT so playback stays light. */
    private fun readableSubtitle(track: SubtitleTrack): SubtitleTrack {
        val legacy = LegacySubtitleFormat.isLegacyExtension(track.url)
        if (!legacy &&
            track.format != dev.endlesssea.extensions.api.model.SubtitleFormat.ASS &&
            track.format != dev.endlesssea.extensions.api.model.SubtitleFormat.SSA
        ) return track
        val out = java.io.File(appContext.cacheDir, "subs").apply { mkdirs() }
            .resolve(Integer.toHexString((track.url + "|15d").hashCode()) + ".srt")
        if (out.isFile && out.length() > 0L) {
            return track.copy(url = android.net.Uri.fromFile(out).toString(), format = dev.endlesssea.extensions.api.model.SubtitleFormat.SRT)
        }
        // Lecture bornee : ce chemin tourne sur le thread appelant (UI) et un
        // fichier demesure y gelait l'ecran.
        val bytes = runCatching {
            appContext.contentResolver.openInputStream(android.net.Uri.parse(track.url))?.use { input ->
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(chunk)
                    if (read < 0) break
                    if (buffer.size() + read > 8 * 1024 * 1024) return@use null
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            }
        }.getOrNull() ?: return track
        val text = decodeSubtitleBytes(bytes, subtitleEncoding).text
        val srt = LegacySubtitleFormats.convert(track.url, text)?.srt
            ?: dev.endlesssea.core.subtitle.AssDialogue.toSrt(text) ?: return track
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
                        // Lecture bornee en flux : contentLength vaut -1 en
                        // chunked, l'ancien controle rejetait donc ces
                        // reponses pourtant valides (rapport 11-L §6.3).
                        if (res.isSuccessful) res.body?.let { readBoundedSubtitleBytes(it) } else null
                    } ?: return@runCatching
                    val text = decodeSubtitleBytes(bytes, subtitleEncoding).text
                    val srt = dev.endlesssea.core.subtitle.AssDialogue.toSrt(text) ?: return@runCatching
                    val out = java.io.File(appContext.cacheDir, "subs").apply { mkdirs() }
                        .resolve(Integer.toHexString((track.url + "|15d").hashCode()) + ".srt")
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
                // Les configurations externes (fichier decale) ne sont pas
                // dans la liste publiee (original) : les garder telles
                // quelles, sinon la conversion ASS d'une autre piste
                // annulait le decalage choisi.
                val externalUris = externalSubs
                    .flatMap { listOf(it.current, it.original) }.toSet()
                val keptExternal = current.localConfiguration
                    ?.subtitleConfigurations.orEmpty()
                    .filter { it.uri.toString() in externalUris }
                val rebuilt = updated
                    .filterNot { it.url in externalUris }
                    .map { it.toConfiguration() } + keptExternal
                player.setMediaItem(
                    current.buildUpon().setSubtitleConfigurations(rebuilt).build(),
                    pos,
                )
                player.prepare()
                player.playWhenReady = wasPlaying
            }
        }
    }

    private fun subtitleFormat(name: String) =
        when (name.substringBefore('?').substringBefore('#')
            .substringAfterLast('.').lowercase()) {
            "srt", "sbv", "smi", "sami", "sub", "mpl", "mpl2", "lrc" ->
                dev.endlesssea.extensions.api.model.SubtitleFormat.SRT
            "ass" -> dev.endlesssea.extensions.api.model.SubtitleFormat.ASS
            "ssa" -> dev.endlesssea.extensions.api.model.SubtitleFormat.SSA
            else -> dev.endlesssea.extensions.api.model.SubtitleFormat.VTT
        }

    // ---------------------------------------------------- tranche 15-D
    private val _audioOnly = MutableStateFlow(false)
    val audioOnly: StateFlow<Boolean> = _audioOnly

    /**
     * Audio seul réel : la piste vidéo est désactivée dans la sélection
     * Media3 (économie données/batterie), audio et sous-titres restent.
     * Réversible sans recharger le flux.
     */
    fun setAudioOnly(enabled: Boolean) {
        if (_audioOnly.value == enabled) return
        _audioOnly.value = enabled
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, enabled)
            .build()
        _stats.value = _stats.value.copy(audioOnly = enabled)
    }

    /** Revenir au direct (bord live) ; false si le flux n'est pas live. */
    fun seekToLiveEdge(): Boolean {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return false
        val window = androidx.media3.common.Timeline.Window()
        timeline.getWindow(player.currentMediaItemIndex, window)
        if (!window.isLive) return false
        player.seekToDefaultPosition()
        player.playWhenReady = true
        return true
    }

    /**
     * Réparation des répliques de la piste externe active : aperçu
     * chiffré dans l'avis, fichier SRT réparé rattaché à position égale.
     * Piste embarquée : dit, pas promis (Media3 ne donne pas les cues).
     */
    fun repairExternalSubtitle(): SubtitleRepairReport? {
        val sub = externalSubs.lastOrNull() ?: run {
            _subtitleNotice.value =
                "Réparation impossible ici : aucune piste externe active " +
                    "(une piste embarquée n'est pas modifiable dans le lecteur)."
            return null
        }
        val text = SubtitleShift.readText(appContext, sub.original, subtitleEncoding)
            ?: run {
                _subtitleNotice.value = "Réparation impossible : fichier illisible."
                return null
            }
        val cues = LegacySubtitleFormats.convert(sub.original, text)?.cues
            ?: when {
                text.contains("Dialogue:", ignoreCase = true) ->
                    dev.endlesssea.core.subtitle.AssDialogue.toSrt(text)
                        ?.let { LegacySubtitleFormats.parseSrt(it) }
                else -> LegacySubtitleFormats.parseSrt(text)
            }
            ?: emptyList()
        if (cues.isEmpty()) {
            _subtitleNotice.value = "Aucune réplique lisible à réparer dans cette piste."
            return null
        }
        val (repaired, report) = LegacySubtitleFormats.repair(
            cues.map { TimedCue(it.startMs, it.endMs, it.text) },
        )
        val shifted = LegacySubtitleFormats.toSrt(
            repaired.map { cue ->
                val start = transformSubtitleTimeMs(cue.startMs, sub.offsetMs, _subtitleSpeed.value)
                val end = transformSubtitleTimeMs(cue.endMs, sub.offsetMs, _subtitleSpeed.value)
                cue.copy(startMs = start, endMs = maxOf(end, start + LegacySubtitleFormats.MIN_CUE_MS))
            },
        )
        val dir = java.io.File(appContext.cacheDir, "subs").apply { mkdirs() }
        val digestBytes = java.security.MessageDigest.getInstance("SHA-256")
            .digest(shifted.toByteArray(Charsets.UTF_8))
        val digest = Formats.toHexLower(digestBytes).take(16)
        val out = java.io.File(dir, "repaired_$digest.srt")
        val ok = runCatching { out.writeText(shifted, Charsets.UTF_8); true }.getOrDefault(false)
        if (!ok) {
            _subtitleNotice.value = "Réparation impossible : écriture du fichier refusée."
            return null
        }
        sub.current = android.net.Uri.fromFile(out).toString()
        reattachSubtitles()
        _subtitleNotice.value = report.summaryFr()
        return report
    }

    /**
     * Piste de sous-titres recommandée par la politique de sélection
     * (langue préférée, forcés/malentendants/commentaires pondérés).
     * Branche TrackSelectionPolicy, jusque-là jamais appelée.
     */
    fun recommendedSubtitle(
        preferredLanguages: List<String>,
        preferHearingImpaired: Boolean = false,
    ): SubtitleTrack? {
        val tracks = _availableSubtitles.value
        if (tracks.isEmpty()) return null
        val policyTracks = tracks.map { track ->
            TrackSelectionPolicy.Track(
                id = track.url,
                language = track.lang,
                label = track.label,
                isForced = track.label.contains("forc", ignoreCase = true),
                isHearingImpaired = looksHearingImpaired(track.label, track.lang),
                isCommentary = track.label.contains("comment", ignoreCase = true),
            )
        }
        val chosen = TrackSelectionPolicy.chooseSubtitles(
            tracks = policyTracks,
            preferredLanguages = preferredLanguages,
            mode = TrackSelectionPolicy.SubtitleMode.ALWAYS,
            audioLanguage = _availableAudio.value.firstOrNull { it.selected }?.language,
            preferHearingImpaired = preferHearingImpaired,
        ) ?: return null
        return tracks.firstOrNull { it.url == chosen.id }
    }

    /** Piste audio recommandée (même politique, commentaires écartés). */
    fun recommendedAudio(preferredLanguages: List<String>): AudioTrackInfo? {
        val tracks = _availableAudio.value
        if (tracks.isEmpty()) return null
        val chosen = TrackSelectionPolicy.chooseAudio(
            tracks = tracks.map { info ->
                TrackSelectionPolicy.Track(
                    id = info.id,
                    language = info.language,
                    label = info.label,
                    isCommentary = info.label.contains("comment", ignoreCase = true),
                )
            },
            preferredLanguages = preferredLanguages,
        ) ?: return null
        return tracks.firstOrNull { it.id == chosen.id }
    }

    /** Dernier avis sous-titres visible (conversion, réparation, échec). */
    private val _subtitleNotice = MutableStateFlow("")
    val subtitleNotice: StateFlow<String> = _subtitleNotice

    /**
     * Fichier réellement rattachable pour une piste externe : converti
     * en SRT si format hérité (15-D), décalé/mis à vitesse si demandé,
     * sinon l'original. Null seulement si un format hérité local est
     * illisible — l'appelant le dit au lieu de promettre un chargement.
     */
    private fun materializeExternalSubtitle(uri: String, offsetMs: Long, speed: Float): String? {
        val legacy = LegacySubtitleFormat.isLegacyExtension(uri)
        if (!legacy && offsetMs == 0L && speed == 1f) return uri
        val shifted = SubtitleShift.shiftToCache(
            appContext, uri, offsetMs, speed, subtitleEncoding,
        )
        if (shifted != null) return shifted
        return if (legacy && !uri.startsWith("http")) null else uri
    }

    /**
     * §sous-titres-externes : attache une piste (fichier local ou URL) à la
     * lecture en cours, sans perdre la position. Renvoie false si rien
     * n'a été rattaché (aucun média, format hérité illisible).
     */
    fun addExternalSubtitle(uri: String, label: String): Boolean {
        val current = player.currentMediaItem ?: return false
        val pos = player.currentPosition
        // §sous-titres : le décalage par défaut de l'utilisateur s'applique
        // immédiatement à la piste qui vient d'être ajoutée.
        val wanted = _subtitleDelayMs.value
        val file = materializeExternalSubtitle(uri, wanted, _subtitleSpeed.value)
            ?: run {
                _subtitleNotice.value =
                    "Sous-titre illisible : ce fichier n'a pas pu être converti."
                return false
            }
        if (LegacySubtitleFormat.isLegacyExtension(uri)) {
            _subtitleNotice.value = "Format converti et réparé en SRT lisible."
        }
        loadPrimaryCues(uri)
        externalSubs.removeAll { it.original == uri }
        externalSubs.add(ExtSub(original = uri, label = label, offsetMs = wanted, current = file))
        // Publier la piste : sans cela le panneau et AutoSync ignoraient
        // le sous-titre en ligne qui vient d'etre applique (piste active
        // restee sur l'ancienne, absente de la liste).
        // URL publiee = original non decale (mesure AutoSync juste) ;
        // la configuration, elle, pointe sur le fichier decale.
        val track = SubtitleTrack(
            url = uri,
            lang = "und",
            label = label,
            format = subtitleFormat(uri),
        )
        _availableSubtitles.value = _availableSubtitles.value
            .filterNot { it.url == uri || it.url == file } + track
        activePrimarySubtitle = track
        _activeSubtitle.value = track
        val subs = current.localConfiguration?.subtitleConfigurations.orEmpty() +
            subtitleConfig(file, label, selected = true)
        val item = current.buildUpon().setSubtitleConfigurations(subs).build()
        val wasPlaying = player.playWhenReady
        player.setMediaItem(item, pos.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = wasPlaying
        return true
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
        val shifted = materializeExternalSubtitle(sub.original, next, _subtitleSpeed.value)
            ?: sub.current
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
        val wasPlaying = player.playWhenReady
        player.setMediaItem(item, pos.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = wasPlaying
        // Libelles publies a jour (decalage affiche), URL originale gardee.
        val byOriginal = externalSubs.associateBy { it.original }
        _availableSubtitles.value = _availableSubtitles.value.map { track ->
            byOriginal[track.url]?.let { sub ->
                track.copy(label = sub.label + offsetLabel(sub.offsetMs))
            } ?: track
        }
        _activeSubtitle.value?.let { active ->
            byOriginal[active.url]?.let { sub ->
                val updated = active.copy(label = sub.label + offsetLabel(sub.offsetMs))
                activePrimarySubtitle = updated
                _activeSubtitle.value = updated
            }
        }
    }

    private fun offsetLabel(ms: Long): String {
        val parts = buildList {
            if (ms != 0L) {
                add("${if (ms > 0) "+" else "−"}${Formats.decimal(kotlin.math.abs(ms) / 1000.0, 1, " s")})
            }
            if (_subtitleSpeed.value != 1f) {
                add("vitesse ${subtitleSpeedLabel(_subtitleSpeed.value)}")
            }
        }
        return if (parts.isEmpty()) "" else " (${parts.joinToString(", ")})"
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
        currentHeaders = sanitizeStreamHeaders(headers)
        httpFactory.setDefaultRequestProperties(currentHeaders)
    }

    override fun play() {
        if (released) return
        // §mpv-rendu-réel : le lecteur mpv pilote la lecture via le pont.
        if (mpvRendering) {
            requestAudioFocusAndNoisy()
            audioFocusState = AudioFocusPolicy.onUserPlayPause(audioFocusState, playing = true)
            libMpvBridge.setPaused(false)
            return
        }
        if (player.mediaItemCount == 0) return
        requestAudioFocusAndNoisy()
        audioFocusState = AudioFocusPolicy.onUserPlayPause(audioFocusState, playing = true)
        player.volume = if (audioFocusState.ducked) AudioFocusPolicy.DUCK_FACTOR else 1f
        if (player.playbackState == Player.STATE_ENDED) {
            // A user replay starts a fresh completion generation ; it may auto-advance again.
            playbackGeneration += 1
            player.seekTo(0L)
        }
        if (player.playbackState == Player.STATE_IDLE || player.playerError != null) {
            // Reprise manuelle apres erreur : nouveau budget de retries.
            retryAttempt = 0
            retryJob?.cancel()
            if (player.isCurrentMediaItemSeekable) {
                player.seekTo(clampSeekTargetMs(player.currentPosition, player.duration))
            }
            player.prepare()
        }
        player.play()
    }
    override fun pause() {
        if (released) return
        // §mpv-rendu-réel : mpv pilote la lecture.
        if (mpvRendering) {
            audioFocusState = AudioFocusPolicy.onUserPlayPause(audioFocusState, playing = false)
            libMpvBridge.setPaused(true)
            abandonAudioFocusAndNoisy()
            return
        }
        audioFocusState = AudioFocusPolicy.onUserPlayPause(audioFocusState, playing = false)
        player.pause()
        abandonAudioFocusAndNoisy()
    }
    private fun cancelRelativeSeek() {
        relativeSeekJob?.cancel(); relativeSeekJob = null; relativeSeekTarget.clear()
    }
    override fun seekTo(ms: Long) {
        if (released) return
        cancelRelativeSeek()
        // §mpv-rendu-réel : mpv a sa propre durée ; on seek directement.
        if (mpvRendering) {
            val target = ms.coerceAtLeast(0L)
            _positionMs.value = target
            libMpvBridge.seekTo(target)
            return
        }
        val target = clampSeekTargetMs(ms, player.duration)
        _positionMs.value = target
        player.seekTo(target)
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
            if (target != null && !released) {
                player.seekTo(clampSeekTargetMs(target, player.duration))
            }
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
        // §max13c : un plafond économie de données posé reste prioritaire.
        if (dataSaverCapBps > 0) builder.setMaxVideoBitrate(dataSaverCapBps)
        if (_batterySaverActive.value) {
            builder.setMaxVideoSize(Int.MAX_VALUE, batterySaverMaxHeightPx)
        }
        player.trackSelectionParameters = builder.build()
    }

    // §max13c : répéter l'élément courant (Media3 REPEAT_MODE_ONE).
    // Opt-in, défaut OFF = enchaînement historique. Quand actif, Media3 ne
    // passe pas par STATE_ENDED : l'avance automatique d'épisode ne part pas.
    private val _repeatOne = MutableStateFlow(false)
    val repeatOne: StateFlow<Boolean> = _repeatOne

    fun setRepeatOne(enabled: Boolean) {
        _repeatOne.value = enabled
        player.repeatMode = if (enabled) {
            androidx.media3.common.Player.REPEAT_MODE_ONE
        } else {
            androidx.media3.common.Player.REPEAT_MODE_OFF
        }
    }

    // §max13c : plafond débit économie de données (0 = aucun plafond,
    // ABR historique). Prioritaire sur le verrou ABR tant qu'il est posé ;
    // le retirer restaure le comportement ABR courant.
    fun setDataSaverCapBps(capBps: Int) {
        dataSaverCapBps = capBps.coerceAtLeast(0)
        val builder = if (dataSaverCapBps > 0) {
            player.trackSelectionParameters.buildUpon()
                .setMaxVideoBitrate(dataSaverCapBps)
                .setForceLowestBitrate(false)
        } else {
            buildAbrTrackSelectionParameters(
                current = player.trackSelectionParameters,
                adaptiveEnabled = _adaptiveBitrateEnabled.value,
            ).buildUpon()
        }
        if (_batterySaverActive.value) {
            builder.setMaxVideoSize(Int.MAX_VALUE, batterySaverMaxHeightPx)
        }
        player.trackSelectionParameters = builder.build()
    }

    // §max13c : fondu volume minuterie sommeil. factor null = restaurer
    // (duck audio-focus ou 1), sauf muet utilisateur qu'on ne défait pas.
    fun applySleepFadeVolume(factor: Float?) {
        if (_isMuted.value) return
        player.volume = factor?.coerceIn(0f, 1f)
            ?: if (audioFocusState.ducked) AudioFocusPolicy.DUCK_FACTOR else 1f
    }

    /** Mode économie d'énergie lecteur : plafonne à 720p et espace les sondes de position. */
    fun setBatterySaverActive(enabled: Boolean, maxHeightPx: Int = 720) {
        _batterySaverActive.value = enabled
        batterySaverMaxHeightPx = maxHeightPx.coerceAtLeast(360)
        val builder = player.trackSelectionParameters.buildUpon()
        if (enabled) {
            builder.setMaxVideoSize(Int.MAX_VALUE, batterySaverMaxHeightPx)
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
        val target = clampSeekTargetMs(
            player.currentPosition + if (forward) frameMs else -frameMs,
            player.duration,
        )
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
        _secondarySubtitleError.value = null
        secondaryGeneration += 1
        if (track == null) {
            secondaryCues = emptyList()
            _secondarySubtitleText.value = null
            return
        }
        val generation = ++secondaryGeneration
        // En-tetes du flux seulement si meme hote : un Cookie du CDN
        // video ne doit pas partir vers l'hebergeur du sous-titre.
        val streamHost = sourceLinks.getOrNull(currentIndex)?.url
            ?.let { runCatching { java.net.URI(it.trim()).host?.lowercase() }.getOrNull() }
        val trackHost = runCatching {
            java.net.URI(track.url.trim()).host?.lowercase()
        }.getOrNull()
        val sameHost = streamHost != null && trackHost != null && streamHost == trackHost
        val headers = if (sameHost) {
            currentHeaders
        } else {
            currentHeaders.filterKeys {
                it.lowercase() !in setOf("cookie", "authorization", "proxy-authorization")
            }
        }
        scope.launch(Dispatchers.IO) {
            val bytes = runCatching {
                if (track.url.startsWith("http://", true) || track.url.startsWith("https://", true)) {
                    // Meme client + en-tetes que le flux (Referer/Cookie),
                    // taille bornee : URL.openStream echouait en 403 et
                    // pouvait charger un fichier demesure en memoire.
                    val req = okhttp3.Request.Builder().url(track.url).apply {
                        headers.forEach { (k, v) -> header(k, v) }
                    }.build()
                    httpClient.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            res.body?.let { readBoundedSubtitleBytes(it) }
                        } else {
                            null
                        }
                    }
                } else {
                    appContext.contentResolver.openInputStream(android.net.Uri.parse(track.url))
                        ?.use { input ->
                            val buffer = java.io.ByteArrayOutputStream()
                            val chunk = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(chunk)
                                if (read < 0) break
                                if (buffer.size() + read > 8 * 1024 * 1024) return@use null
                                buffer.write(chunk, 0, read)
                            }
                            buffer.toByteArray()
                        }
                }
            }.getOrNull()
            if (released || generation != secondaryGeneration) return@launch
            val raw = bytes?.let { decodeSubtitleBytes(it, subtitleEncoding).text }.orEmpty()
            val srt = if (raw.contains("[Script Info]", ignoreCase = true) || raw.contains("Dialogue:", ignoreCase = true)) {
                dev.endlesssea.core.subtitle.AssDialogue.toSrt(raw) ?: raw
            } else {
                raw
            }
            secondaryCues = parseSrtOrVttCues(srt)
            _secondarySubtitleText.value = null
            // Echec visible plutot que piste muette : le panneau affiche
            // ce message et l'utilisateur peut choisir une autre piste.
            _secondarySubtitleError.value = when {
                bytes == null || bytes.isEmpty() ->
                    "Second sous-titre illisible ou inaccessible : choisissez une autre piste."
                secondaryCues.isEmpty() ->
                    "Aucune réplique lisible dans ce second sous-titre : choisissez une autre piste."
                else -> null
            }
        }
    }

    // §es-105 : parseur partagé avec l'AutoSync local (SubtitleCueParser),
    // pour que l'alignement lise exactement les répliques affichées.
    private fun parseSrtOrVttCues(text: String): List<SubtitleCue> =
        SubtitleCueParser.parse(text)

    fun applyRenderConfig(
        config: PlayerRenderConfig,
        perVideoOverride: PlaybackEngineChoice? = perVideoEngineOverride,
        recreatePipeline: Boolean = false,
    ) {
        val prevDecoder = _resolvedBackend.value.effectiveDecoder
        renderConfig = config
        perVideoEngineOverride = perVideoOverride
        val link = sourceLinks.getOrNull(currentIndex)
        val isHlsDash = link?.let {
            (it.effectiveMimeType() ?: inferStreamMimeType(it.url, it.streamType)) in
                setOf(MimeTypes.APPLICATION_M3U8, MimeTypes.APPLICATION_MPD)
        } == true
        val isDv = link?.url?.contains("dv", true) == true || link?.quality?.label?.contains("dolby", true) == true
        val resolved = refreshBackendPolicy(isHlsDash = isHlsDash, isDv = isDv)
        // §mpv-rendu-réel : si mpv rendait et que la politique ne résout plus
        // en mpv (changement de moteur, lien HLS/DASH…), arrêter mpv pour
        // que le chemin Media3 reprenne le contrôle.
        if (mpvRendering && resolved.actualEngine != ActualPlaybackEngine.LIBMPV) {
            stopMpvRendering()
        }
        if (recreatePipeline || resolved.effectiveDecoder != prevDecoder) {
            val wasPlaying = player.playWhenReady
            val pos = player.currentPosition.coerceAtLeast(0L)
            if (sourceLinks.isNotEmpty() && currentIndex in sourceLinks.indices) {
                activateLink(currentIndex, pos, preserveExternalSubtitles = true)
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
            activeEngineLabel = resolved.actualEngineLabel,
            actualEngineId = resolved.actualEngine.id,
            engineFallbackNotice = if (resolved.isMpvFallback) resolved.reason else "",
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
            val playing = player.playWhenReady
            activateLink(
                currentIndex,
                player.currentPosition,
                preserveExternalSubtitles = true,
            )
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
        // Applied by the view layer : PlayerView.setSubtitleView with CaptionStyleCompat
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
        if (released) return
        released = true
        playbackGeneration += 1
        secondaryGeneration += 1
        pollJob?.cancel(); pollJob = null
        retryJob?.cancel(); retryJob = null
        cancelStallWatchdog()
        sleepTimer.cancel()
        effectsWatchdog.removeCallbacksAndMessages(null)
        cancelRelativeSeek()
        applySkipSilenceArmed(false)
        _isPlaying.value = false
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
                        label = audioTrackDisplayName(
                            TrackNameInput(
                                label = f.label,
                                language = f.language,
                                commentary = (f.roleFlags and C.ROLE_FLAG_COMMENTARY) != 0,
                                hearingImpaired = (f.roleFlags and
                                    C.ROLE_FLAG_DESCRIBES_VIDEO) != 0 ||
                                    looksHearingImpaired(f.label, f.language),
                                isDefault = (f.selectionFlags and
                                    C.SELECTION_FLAG_DEFAULT) != 0,
                                channelCount = f.channelCount,
                                codec = f.codecs ?: f.sampleMimeType,
                                bitrateBps = f.bitrate.coerceAtLeast(0),
                            ),
                            i,
                        ),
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
        val dedupedLabels = dedupeTrackNames(embedded.map { it.label })
        _availableAudio.value = embedded.mapIndexed { idx, info ->
            info.copy(label = dedupedLabels[idx])
        } + local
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
