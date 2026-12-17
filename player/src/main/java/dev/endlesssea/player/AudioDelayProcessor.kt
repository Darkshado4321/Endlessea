package dev.endlesssea.player

import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Live audio synchronization [BaseAudioProcessor] for Media3's AudioSink.
 *
 * - Positive delay (> 0 ms): inserts bounded zero-PCM silence frames so audio lags smoothly behind video.
 * - Negative delay (< 0 ms): skips bounded incoming PCM frames so audio advances to match video/subtitles.
 * - Live adjustments via [setDelayMs] apply immediately without recreating ExoPlayer.
 */
@UnstableApi
class AudioDelayProcessor : BaseAudioProcessor() {

    @Volatile
    private var targetDelayMs: Long = 0L

    @Volatile
    private var appliedDelayMs: Long = 0L

    private var pendingSilenceBytes: Long = 0L
    private var pendingSkipBytes: Long = 0L

    fun currentDelayMs(): Long = targetDelayMs

    fun setDelayMs(delayMs: Long): Long {
        val clamped = clampManualAudioSyncMs(delayMs)
        val delta = clamped - targetDelayMs
        targetDelayMs = clamped
        reconcilePendingDelta(delta)
        return clamped
    }

    private fun reconcilePendingDelta(deltaMs: Long) {
        val format = inputAudioFormat
        if (format == AudioFormat.NOT_SET || format.bytesPerFrame <= 0 || format.sampleRate <= 0) {
            return
        }
        val bytesDelta = msToAlignedBytes(abs(deltaMs), format)
        if (deltaMs > 0L) {
            if (pendingSkipBytes >= bytesDelta) {
                pendingSkipBytes -= bytesDelta
            } else {
                pendingSilenceBytes += (bytesDelta - pendingSkipBytes)
                pendingSkipBytes = 0L
            }
            appliedDelayMs = targetDelayMs
        } else if (deltaMs < 0L) {
            if (pendingSilenceBytes >= bytesDelta) {
                pendingSilenceBytes -= bytesDelta
            } else {
                pendingSkipBytes += (bytesDelta - pendingSilenceBytes)
                pendingSilenceBytes = 0L
            }
            appliedDelayMs = targetDelayMs
        }
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        return if (inputAudioFormat.bytesPerFrame > 0 && inputAudioFormat.sampleRate > 0) {
            inputAudioFormat
        } else {
            AudioFormat.NOT_SET
        }
    }

    override fun onFlush() {
        val format = inputAudioFormat
        if (format != AudioFormat.NOT_SET && format.bytesPerFrame > 0 && format.sampleRate > 0) {
            if (targetDelayMs > 0L) {
                pendingSilenceBytes = msToAlignedBytes(targetDelayMs, format)
                pendingSkipBytes = 0L
            } else if (targetDelayMs < 0L) {
                pendingSilenceBytes = 0L
                pendingSkipBytes = msToAlignedBytes(-targetDelayMs, format)
            } else {
                pendingSilenceBytes = 0L
                pendingSkipBytes = 0L
            }
            appliedDelayMs = targetDelayMs
        } else {
            pendingSilenceBytes = 0L
            pendingSkipBytes = 0L
        }
    }

    override fun onReset() {
        pendingSilenceBytes = 0L
        pendingSkipBytes = 0L
        appliedDelayMs = 0L
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val format = inputAudioFormat
        val bpf = format.bytesPerFrame.coerceAtLeast(1)

        if (pendingSilenceBytes > 0L) {
            val chunk = minOf(pendingSilenceBytes, MAX_SILENCE_CHUNK_BYTES.toLong()).toInt()
            val alignedChunk = (chunk / bpf) * bpf
            if (alignedChunk > 0) {
                val out = replaceOutputBuffer(alignedChunk)
                for (i in 0 until alignedChunk) {
                    out.put(0.toByte())
                }
                out.flip()
                pendingSilenceBytes -= alignedChunk
                return
            }
        }

        if (pendingSkipBytes > 0L) {
            val skipNow = minOf(pendingSkipBytes, inputBuffer.remaining().toLong()).toInt()
            val alignedSkip = (skipNow / bpf) * bpf
            if (alignedSkip > 0) {
                inputBuffer.position(inputBuffer.position() + alignedSkip)
                pendingSkipBytes -= alignedSkip
            }
            if (!inputBuffer.hasRemaining()) return
        }

        val remaining = inputBuffer.remaining()
        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    private fun msToAlignedBytes(ms: Long, format: AudioFormat): Long {
        if (ms <= 0L) return 0L
        val frames = ((ms.toDouble() * format.sampleRate.toDouble()) / 1000.0).roundToLong()
        return frames.coerceAtLeast(0L) * format.bytesPerFrame.toLong()
    }

    private companion object {
        const val MAX_SILENCE_CHUNK_BYTES = 16 * 1024
    }
}
