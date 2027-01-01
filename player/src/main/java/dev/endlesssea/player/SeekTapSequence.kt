package dev.endlesssea.player

/**
 * A double tap starts seeking ; every subsequent tap in the burst is ONE
 * additional seek (direction may reverse mid-burst, historical behaviour).
 *
 * Windows are clamped : a zero/negative double-tap window made seeking
 * unreachable, an unbounded burst window turned an isolated tap minutes
 * later into a seek. Sides outside -1/0/1 reset the sequence instead of
 * being memorised as a phantom direction.
 */
class SeekTapSequence(doubleTapMs: Long, burstMs: Long = 900L) {
    private val doubleTapMs: Long = doubleTapMs.coerceIn(50L, 2_000L)
    private val burstMs: Long = burstMs.coerceIn(100L, 3_000L)
    private var previousAt: Long? = null
    private var previousSide: Int = 0
    private var seeking = false

    fun tap(nowMs: Long, side: Int): Boolean {
        if (side !in -1..1) {
            reset()
            return false
        }
        val elapsed = previousAt?.let { nowMs - it }
        val seek = elapsed != null && elapsed >= 0 &&
            if (seeking) elapsed <= burstMs else elapsed <= doubleTapMs && side == previousSide
        previousAt = nowMs
        previousSide = side
        seeking = seek
        return seek
    }

    fun reset() { previousAt = null; seeking = false; previousSide = 0 }
}
