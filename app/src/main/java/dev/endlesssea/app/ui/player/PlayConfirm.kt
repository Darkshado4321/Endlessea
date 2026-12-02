package dev.endlesssea.app.ui.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Confirmation de lecture, activable. Désactivée, la lecture démarre tout de suite. */
object PlayConfirm {
    @Volatile var enabled: Boolean = false

    data class Pending(val title: String, val action: () -> Unit)

    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending

    fun request(title: String, action: () -> Unit) {
        if (!enabled) action() else _pending.value = Pending(title.ifBlank { "cette vidéo" }, action)
    }

    fun confirm() {
        val next = _pending.value
        _pending.value = null
        next?.action?.invoke()
    }

    fun dismiss() {
        _pending.value = null
    }
}
