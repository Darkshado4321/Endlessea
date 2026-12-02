package dev.endlesssea.core.download

/** Remaining time from a measured window. Negative means unknown — never invent a duration. */
fun segmentEtaSeconds(elapsedMs: Long, completedInWindow: Int, remaining: Int): Long {
    if (elapsedMs < 800 || completedInWindow <= 0 || remaining <= 0) return -1
    return remaining.toLong() * elapsedMs / completedInWindow / 1000
}

/** Short French label for a known remaining time. Null hides the estimate. */
fun formatRemaining(etaSeconds: Long): String? = when {
    etaSeconds < 0 -> null
    etaSeconds < 45 -> "moins d'une min"
    else -> {
        val minutes = (etaSeconds + 30) / 60
        when {
            minutes < 60 -> "$minutes min"
            minutes % 60 == 0L -> "${minutes / 60} h"
            else -> "${minutes / 60} h ${minutes % 60} min"
        }
    }
}
