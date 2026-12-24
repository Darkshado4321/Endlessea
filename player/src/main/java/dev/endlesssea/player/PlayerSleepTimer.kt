package dev.endlesssea.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class SleepTimerState(
    val active: Boolean = false,
    val durationMinutes: Int = 0,
    val remainingMs: Long = 0L,
    val endAtMs: Long? = null,
    val stopAtEndOfItem: Boolean = false,
)

/**
 * Sleep timer controller for [PlayerEngine] / [EsPlayer].
 * Supports fixed countdown durations, live extensions, and stop-at-end-of-item mode.
 */
class PlayerSleepTimer(
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val waitMs: suspend (Long) -> Unit = { delay(it) },
    private val onTimeout: () -> Unit,
) {
    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state

    private var timerJob: Job? = null

    fun schedule(minutes: Int) {
        timerJob?.cancel()
        timerJob = null
        if (minutes <= 0) {
            _state.value = SleepTimerState()
            return
        }
        val durationMs = minutes * 60_000L
        val endAt = nowMs() + durationMs
        _state.value = SleepTimerState(
            active = true,
            durationMinutes = minutes,
            remainingMs = durationMs,
            endAtMs = endAt,
            stopAtEndOfItem = false,
        )
        startCountdown(endAt, minutes)
    }

    fun extend(extraMinutes: Int) {
        if (extraMinutes == 0) return
        val current = _state.value
        if (!current.active || current.stopAtEndOfItem || current.endAtMs == null) {
            if (extraMinutes > 0) schedule(extraMinutes)
            return
        }
        val newRemaining = (current.endAtMs - nowMs() + extraMinutes * 60_000L)
        if (newRemaining <= 0L) {
            cancel()
            return
        }
        val nextMinutes = ((newRemaining + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val newEndAt = nowMs() + newRemaining
        timerJob?.cancel()
        _state.value = SleepTimerState(
            active = true,
            durationMinutes = nextMinutes,
            remainingMs = newRemaining,
            endAtMs = newEndAt,
            stopAtEndOfItem = false,
        )
        startCountdown(newEndAt, nextMinutes)
    }

    fun scheduleEndOfItem() {
        timerJob?.cancel()
        timerJob = null
        _state.value = SleepTimerState(
            active = true,
            durationMinutes = 0,
            remainingMs = 0L,
            endAtMs = null,
            stopAtEndOfItem = true,
        )
    }

    /** Called by the player when the active item completes ; returns true if playback should stop. */
    fun notifyItemEnded(): Boolean {
        if (!_state.value.stopAtEndOfItem) return false
        _state.value = SleepTimerState()
        onTimeout()
        return true
    }

    fun cancel() {
        timerJob?.cancel()
        timerJob = null
        _state.value = SleepTimerState()
    }

    private fun startCountdown(endAt: Long, durationMinutes: Int) {
        timerJob = scope.launch {
            while (isActive) {
                val remaining = (endAt - nowMs()).coerceAtLeast(0L)
                if (remaining <= 0L) {
                    _state.value = SleepTimerState()
                    timerJob = null
                    onTimeout()
                    return@launch
                }
                _state.value = SleepTimerState(
                    active = true,
                    durationMinutes = durationMinutes,
                    remainingMs = remaining,
                    endAtMs = endAt,
                    stopAtEndOfItem = false,
                )
                waitMs(minOf(remaining, 1_000L))
            }
        }
    }
}

fun formatSleepRemaining(remainingMs: Long): String {
    val totalSec = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return when {
        h > 0L -> "%dh%02d".format(h, m)
        else -> "%d:%02d".format(m, s)
    }
}
