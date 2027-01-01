package dev.endlesssea.app.util

import android.os.Handler
import android.os.Looper
import dev.endlesssea.core.diag.EsLog
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Initialisations différées du démarrage (ES-168) : ce qui n'est pas
 * nécessaire à la première image attend que le fil principal soit au repos
 * (premier frame composé), au lieu de concurrencer le lancement.
 *
 * Garde-fous :
 * - chaque tâche est isolée (`runCatching`) : un échec d'init de fond ne
 *   doit jamais faire planter le démarrage, il est journalisé (expurgé) ;
 * - filet de sécurité temporel : si l'idle ne vient jamais (fil principal
 *   saturé), les tâches partent quand même après [FALLBACK_DELAY_MS];
 * - exécution unique, dans l'ordre d'enregistrement.
 */
object DeferredInit {

    private const val FALLBACK_DELAY_MS = 5_000L

    private val done = AtomicBoolean(false)

    fun runWhenIdle(tasks: List<Pair<String, () -> Unit>>) {
        if (tasks.isEmpty()) return
        val runAll = {
            if (done.compareAndSet(false, true)) {
                tasks.forEach { (name, task) ->
                    runCatching(task).onFailure { e ->
                        EsLog.e(
                            "Startup", name, "Initialisation différée en échec",
                            e.message ?: e.javaClass.simpleName,
                        )
                    }
                }
            }
        }
        val mainHandler = Handler(Looper.getMainLooper())
        Looper.getMainLooper().queue.addIdleHandler {
            runAll()
            false // one-shot
        }
        mainHandler.postDelayed(runAll, FALLBACK_DELAY_MS)
    }
}
