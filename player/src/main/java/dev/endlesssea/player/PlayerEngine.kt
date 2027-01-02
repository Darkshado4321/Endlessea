package dev.endlesssea.player

import androidx.media3.common.TrackSelectionParameters
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.core.util.Formats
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

/** Replaceable playback contract (docs/en/07 §1). Media3 impl: [EsPlayer]. */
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
    val activeEngineLabel: String = "Moteur intégré",
    val bandwidthEstimateBps: Long = 0L,
) {
    val resolution: String
        get() = if (width > 0 && height > 0) {
            val base = "${width}×${height}"
            val out = upscaledOutputSize(width, height, upscaleHeight)
            if (out.height > height && gpuEffectsActive) "$base → ${out.width}×${out.height} GPU" else base
        } else "—"

    val bitrateLabel: String
        get() = if (bitrate > 0) Formats.decimal(bitrate / 1_000_000.0, 2, " Mb/s") else "—"

    val bandwidthEstimateLabel: String
        get() = if (bandwidthEstimateBps > 0L) Formats.decimal(bandwidthEstimateBps / 1_000_000.0, 2, " Mb/s") else "—"

    val fpsLabel: String
        get() = buildString {
            if (frameRate > 0f) append(Formats.decimal(frameRate.toDouble(), 2, " fps")) else append("—")
            if (displayRefreshHz > 0f) append(" / " + Formats.decimal(displayRefreshHz.toDouble(), 0, " Hz"))
        }

    val dynamicRangeLabel: String
        get() = buildString {
            append(hdrMode)
            if (bitDepth > 8) append(" · ${bitDepth}-bit")
            if (colorSpace.isNotBlank()) append(" · $colorSpace")
        }

    val bufferedLabel: String
        get() = (bufferedMs / 1000).coerceAtLeast(0).toString() + " s"
}

data class SubtitleStyle(
    val textScale: Float = 1.0f,
    val fontName: String = "sans-serif",
    val foregroundColor: Int = 0xFFFFFFFF.toInt(),
    val outlineColor: Int = 0xFF000000.toInt(),
    val backgroundColor: Int = 0x80000000.toInt(),
)
