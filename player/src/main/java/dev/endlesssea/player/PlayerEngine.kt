package dev.endlesssea.player

import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackSelectionParameters
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.flow.StateFlow

const val MIN_USER_PLAYBACK_SPEED = 0.5f
const val MAX_USER_PLAYBACK_SPEED = 3.0f
val USER_PLAYBACK_SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
const val MIN_MANUAL_SUB_SYNC_MS = -5_000L
const val MAX_MANUAL_SUB_SYNC_MS = 5_000L
const val MIN_MANUAL_AUDIO_SYNC_MS = -5_000L
const val MAX_MANUAL_AUDIO_SYNC_MS = 5_000L
const val DEFAULT_ABR_LOCKED_MAX_BITRATE = 4_000_000

fun clampUserPlaybackSpeed(speed: Float): Float =
    speed.coerceIn(MIN_USER_PLAYBACK_SPEED, MAX_USER_PLAYBACK_SPEED)

fun clampManualSubtitleSyncMs(ms: Long): Long =
    ms.coerceIn(MIN_MANUAL_SUB_SYNC_MS, MAX_MANUAL_SUB_SYNC_MS)

fun clampManualAudioSyncMs(ms: Long): Long =
    ms.coerceIn(MIN_MANUAL_AUDIO_SYNC_MS, MAX_MANUAL_AUDIO_SYNC_MS)

fun resolveAbrMaxVideoBitrate(
    adaptiveEnabled: Boolean,
    lockedMaxVideoBitrate: Int = DEFAULT_ABR_LOCKED_MAX_BITRATE,
): Int = if (adaptiveEnabled) Int.MAX_VALUE else lockedMaxVideoBitrate.coerceAtLeast(100_000)

fun buildAbrTrackSelectionParameters(
    current: TrackSelectionParameters,
    adaptiveEnabled: Boolean,
    lockedMaxVideoBitrate: Int = DEFAULT_ABR_LOCKED_MAX_BITRATE,
): TrackSelectionParameters = current.buildUpon()
    .setMaxVideoBitrate(resolveAbrMaxVideoBitrate(adaptiveEnabled, lockedMaxVideoBitrate))
    .setForceLowestBitrate(false)
    .build()

/** Replaceable playback contract (docs/en/07 §1). Media3 impl : [EsPlayer]. */
interface PlayerEngine {
    val isPlaying: StateFlow<Boolean>
    val positionMs: StateFlow<Long>
    val durationMs: StateFlow<Long>
    val availableSubtitles: StateFlow<List<SubtitleTrack>>
    val availableAudio: StateFlow<List<AudioTrackInfo>>

    fun prepare(links: List<VideoLink>, startPositionMs: Long = 0, startIndex: Int = 0)
    fun play()
    fun pause()
    fun seekTo(ms: Long)
    fun seekBy(deltaMs: Long)
    fun setSpeed(factor: Float)
    fun selectSubtitle(track: SubtitleTrack?)
    fun selectAudio(trackId: String?)
    fun setSubtitleStyle(style: SubtitleStyle)
    fun release()
}

data class PlaybackFailure(
    val code: Int,
    val name: String,
    val recoverable: Boolean,
)

/** Les erreurs réseau/source peuvent essayer un autre candidat ; les erreurs appareil ne le doivent pas. */
fun isRecoverableSourceError(code: Int): Boolean =
    code == androidx.media3.common.PlaybackException.ERROR_CODE_TIMEOUT ||
        code in androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED..
            androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED

data class AudioTrackInfo(
    val id: String,
    val label: String,
    val language: String?,
    val selected: Boolean = false,
)

/** §stats — surimpression technique demandée par la conv. 1 (FPS, débit, résolution). */
data class PlayerStats(
    val width: Int = 0,
    val height: Int = 0,
    val pixelRatio: Float = 1f,
    val bitrate: Int = 0,
    val codec: String = "",
    val decoderName: String = "",
    val hdrMode: String = "SDR",
    val colorSpace: String = "",
    val bitDepth: Int = 8,
    val frameRate: Float = 0f,
    val displayRefreshHz: Float = 0f,
    val droppedFrames: Int = 0,
    val bufferedMs: Long = 0L,
    val speed: Float = 1f,
    val playbackState: Int = 0,
    val upscaleHeight: Int = 0,
    val gpuEffectsActive: Boolean = false,
    // Chantier G : les défauts annonçaient vo=gpu / « Lecteur avancé »
    // avant même toute lecture, alors que le moteur réel est Media3
    // tant que libmpv n'est pas initialisé.
    val voBackend: String = "media3",
    val activeEngineLabel: String = "Media3",
    val bandwidthEstimateBps: Long = 0L,
    /** Moteur réel (voir ActualPlaybackEngine.id), pas le choix demandé. */
    val actualEngineId: String = ActualPlaybackEngine.MEDIA3.id,
    /** Repli visible : avancé demandé, Media3 joue (phrase à afficher). */
    val engineFallbackNotice: String = "",
    // Tranche 14-N : étiquette moteur/décodeur vivant complète.
    val audioDecoderName: String = "",
    val audioCodec: String = "",
    val audioChannels: Int = 0,
    val audioSampleRateHz: Int = 0,
    val decoderModeId: String = DecoderMode.AUTO.id,
    val skipSilenceArmed: Boolean = false,
    val subtitleSpeed: Float = 1f,
    val displayModeLabel: String = "",
    // Tranche 15-D : direct et audio seul, état réel Media3.
    val isLive: Boolean = false,
    val behindLiveMs: Long = 0L,
    val audioOnly: Boolean = false,
) {
    val liveLabel: String
        get() = when {
            !isLive -> ""
            behindLiveMs <= 3_000L -> "Direct"
            else -> "Direct −${behindLiveMs / 1000} s"
        }
    /** « c2.qti.avc.decoder · matériel », jamais un nom inventé. */
    val decoderLabel: String get() = liveDecoderLabel(decoderName)
    val audioDecoderLabel: String get() = liveDecoderLabel(audioDecoderName)
    val decoderMode: DecoderMode get() = DecoderMode.of(decoderModeId)
    val resolution: String
        get() = if (width > 0 && height > 0) {
            val base = "${width}×${height}"
            val out = upscaledOutputSize(width, height, upscaleHeight)
            if (out.height > height && gpuEffectsActive) "$base → ${out.width}×${out.height} GPU" else base
        } else "—"

    val bitrateLabel: String
        get() = if (bitrate > 0) "%.2f Mb/s".format(bitrate / 1_000_000.0) else "—"

    val bandwidthEstimateLabel: String
        get() = if (bandwidthEstimateBps > 0L) "%.2f Mb/s".format(bandwidthEstimateBps / 1_000_000.0) else "—"

    val fpsLabel: String
        get() = buildString {
            if (frameRate > 0f) append("%.2f fps".format(frameRate)) else append("—")
            if (displayRefreshHz > 0f) append(" / %.0f Hz".format(displayRefreshHz))
        }

    val dynamicRangeLabel: String
        get() = buildString {
            append(hdrMode)
            if (bitDepth > 8) append(" · ${bitDepth}-bit")
            if (colorSpace.isNotBlank()) append(" · $colorSpace")
        }

    val bufferedLabel: String
        get() = "%d s".format((bufferedMs / 1000).coerceAtLeast(0))
}

data class SubtitleStyle(
    val textScale: Float = 1.0f,
    val fontName: String = "sans-serif",
    val foregroundColor: Int = 0xFFFFFFFF.toInt(),
    val outlineColor: Int = 0xFF000000.toInt(),
    val backgroundColor: Int = 0x80000000.toInt(),
)

// ---------------------------------------------------------------------------
// §fiabilite-A : logique pure du coeur Media3 (testee sans appareil).
// ---------------------------------------------------------------------------

/** En-tetes qu'OkHttp refuse (nom non-token, CR/LF) faisaient echouer tout
 *  `activateLink`: on filtre au lieu de perdre le flux. Dedoublonnage
 *  insensible a la casse, la derniere valeur gagne. */
fun sanitizeStreamHeaders(headers: Map<String, String>): Map<String, String> {
    val out = LinkedHashMap<String, Pair<String, String>>()
    for ((rawName, rawValue) in headers) {
        val name = rawName.trim()
        val value = rawValue.trim()
        if (name.isEmpty() || value.isEmpty()) continue
        if (!name.all { char ->
                char in '!'..'~' &&
                    char !in setOf('(', ')', '<', '>', '@', ',', ';', ':', '\', '"', '/', '[', ']', '?', '=', '{', '}', ' ')
            }
        ) continue
        if (value.any { it == '\r' || it == '\n' || it == '\u0000' }) continue
        out[name.lowercase()] = name to value
    }
    return out.values.toMap()
}

/**
 * Type MIME a declarer a Media3. Avant : tout flux non HLS/DASH etait force
 * en `video/mp4`, donc un `.m3u8`/`.mpd` mal etiquete par l'extension
 * (StreamType inconnu) partait en lecture progressive et echouait, et un
 * `.mkv`/`.ts` etait annonce mp4. L'extension du chemin (hors query) fait
 * foi quand elle est connue ; sinon on ne declare rien et Media3 renifle.
 */
fun inferStreamMimeType(url: String, streamType: StreamType): String? {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return when {
        // Tranche 15-D : RTSP (caméras/directs) et SmoothStreaming,
        // modules Media3 officiels ajoutés au bundle ; la fabrique par
        // défaut les instancie quand ils sont présents.
        path.startsWith("rtsp://") || path.startsWith("rtsps://") ->
            MimeTypes.APPLICATION_RTSP
        path.endsWith(".ism/manifest") || path.endsWith(".isml/manifest") ||
            path.endsWith(".ism") -> MimeTypes.APPLICATION_SS
        path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
        path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
        streamType == StreamType.HLS -> MimeTypes.APPLICATION_M3U8
        streamType == StreamType.DASH -> MimeTypes.APPLICATION_MPD
        path.endsWith(".mkv") -> MimeTypes.VIDEO_MATROSKA
        path.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
        path.endsWith(".ts") || path.endsWith(".m2ts") -> MimeTypes.VIDEO_MP2T
        path.endsWith(".mp4") || path.endsWith(".m4v") -> MimeTypes.VIDEO_MP4
        path.endsWith(".mp3") -> MimeTypes.AUDIO_MPEG
        path.endsWith(".aac") -> MimeTypes.AUDIO_AAC
        path.endsWith(".flac") -> MimeTypes.AUDIO_FLAC
        path.endsWith(".ogg") || path.endsWith(".opus") -> MimeTypes.AUDIO_OGG
        else -> null
    }
}

/** Un seek au-dela (ou exactement a) la fin declenche STATE_ENDED, donc
 *  l'avance automatique d'episode : on borne a 250 ms avant la fin quand la
 *  duree est connue. Duree inconnue/live (<=0) : seulement >= 0. */
fun clampSeekTargetMs(targetMs: Long, durationMs: Long): Long {
    val atLeastZero = targetMs.coerceAtLeast(0L)
    return if (durationMs > 500L) atLeastZero.coerceAtMost(durationMs - 250L) else atLeastZero
}

/** Statuts HTTP ou reessayer la meme URL ne sert a rien : il faut passer
 *  tout de suite au serveur suivant plutot que d'attendre les retries. */
fun isHttpStatusRetryable(status: Int?): Boolean = when {
    status == null -> true
    status == 408 || status == 429 -> true
    status in 500..599 -> true
    else -> false
}

const val MAX_LOAD_RETRIES = 3
const val MAX_PLAYER_RETRIES = 2

/**
 * Delai avant le prochain essai de chargement (manifest/segment), ou null
 * pour abandonner. Borne : [MAX_LOAD_RETRIES] essais, backoff croissant.
 * Erreurs de parsing et statuts definitifs : abandon immediat.
 */
fun loadRetryDelayMs(errorCount: Int, httpStatus: Int?, isParserError: Boolean): Long? {
    if (isParserError || !isHttpStatusRetryable(httpStatus)) return null
    if (errorCount < 1 || errorCount > MAX_LOAD_RETRIES) return null
    return when (errorCount) {
        1 -> 600L
        2 -> 1_500L
        else -> 3_500L
    }
}

/**
 * Delai avant de re-preparer le meme flux apres une erreur lecteur, ou null
 * pour remonter l'erreur (repli serveur / message visible). Borne a
 * [MAX_PLAYER_RETRIES] pour le reseau, 1 pour un echec decodeur (le repli
 * decodeur de Media3 peut alors choisir un autre codec). Les erreurs de
 * parsing ne se reparent pas en reessayant la meme URL.
 */
fun playerRetryDelayMs(attempt: Int, errorCode: Int, httpStatus: Int?): Long? {
    if (!isHttpStatusRetryable(httpStatus)) return null
    val isDecoder = errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
    if (isDecoder) return if (attempt == 0) 800L else null
    if (!isRecoverableSourceError(errorCode)) return null
    if (errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
        errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
        errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
        errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED
    ) return null
    if (attempt < 0 || attempt >= MAX_PLAYER_RETRIES) return null
    return if (attempt == 0) 1_000L else 3_000L
}

/** Tampon bloque : aucun progres de position tamponnee pendant la fenetre
 *  d'observation, et fenetre totale depassee. Sert a transformer un ecran
 *  noir/spinner infini en erreur visible recuperable (repli serveur). */
fun isBufferingStall(observedMs: Long, bufferedAdvanceMs: Long, windowMs: Long = 30_000L): Boolean =
    observedMs >= windowMs && bufferedAdvanceMs <= 0L
