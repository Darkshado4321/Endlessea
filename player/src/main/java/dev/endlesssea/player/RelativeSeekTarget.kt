package dev.endlesssea.player

/**
 * Pending taps accumulate against the requested position, never a stale
 * decoder position.
 *
 * Overflow-safe : positions/deltas are clamped to a plausible media range
 * before addition, so an absurd delta (or a duration reported as
 * [Long.MAX_VALUE] for a live stream) cannot wrap around to a negative
 * target and restart playback from a nonsensical position.
 */
internal class RelativeSeekTarget {
    private var pending: Long? = null

    fun add(positionMs: Long, deltaMs: Long, durationMs: Long): Long {
        val duration = durationMs.coerceIn(0L, MAX_PLAUSIBLE_MS)
        val base = (pending ?: positionMs).coerceIn(0L, MAX_PLAUSIBLE_MS)
        val delta = deltaMs.coerceIn(-MAX_PLAUSIBLE_MS, MAX_PLAUSIBLE_MS)
        val next = (base + delta).coerceIn(0L, MAX_PLAUSIBLE_MS)
        return (if (duration > 0L) next.coerceAtMost(duration) else next)
            .also { pending = it }
    }

    fun take(): Long? = pending.also { pending = null }
    fun clear() { pending = null }

    private companion object {
        /** 24 h : au-delà, ce n'est plus une position de lecture. */
        const val MAX_PLAUSIBLE_MS = 24L * 60 * 60 * 1_000
    }
}
