package dev.endlesssea.app.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.endlesssea.core.diag.EsLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Exécute une coroutine de ViewModel avec capture des exceptions non gérées
 * (sans avaler CancellationException) et journalisation automatique dans EsLog.
 */
fun ViewModel.safeLaunch(
    context: CoroutineContext = EmptyCoroutineContext,
    category: String = "UI",
    component: String = this::class.java.simpleName,
    onError: ((Throwable) -> Unit)? = null,
    block: suspend CoroutineScope.() -> Unit,
): Job {
    val handler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        EsLog.e(
            category = category,
            component = component,
            message = throwable.message ?: throwable.javaClass.simpleName,
            details = throwable.stackTraceToString().take(600),
        )
        onError?.invoke(throwable)
    }
    return viewModelScope.launch(context + handler) {
        try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            EsLog.e(
                category = category,
                component = component,
                message = t.message ?: t.javaClass.simpleName,
                details = t.stackTraceToString().take(600),
            )
            onError?.invoke(t)
        }
    }
}

/**
 * Exécute une opération réseau/extension bornée dans le temps sans faire planter l'écran.
 */
suspend inline fun <T> runSafeTimed(
    timeoutMs: Long = 12_000L,
    category: String = "Network",
    component: String = "SafeCall",
    crossinline block: suspend () -> T,
): Result<T> = try {
    val value = withTimeoutOrNull(timeoutMs) { block() }
        ?: return Result.failure(IllegalStateException("Délai dépassé (${timeoutMs / 1000} s)"))
    Result.success(value)
} catch (ce: CancellationException) {
    throw ce
} catch (t: Throwable) {
    EsLog.e(category, component, t.message ?: t.javaClass.simpleName)
    Result.failure(t)
}
