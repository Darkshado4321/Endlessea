package dev.endlesssea.app.util

import android.content.Context
import dev.endlesssea.core.diag.StartupGuardLogic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persistance du mode sans échec (ES-169) — décisions dans
 * [StartupGuardLogic] (logique pure testée), stockage ici.
 *
 * SharedPreferences dédiées, écritures synchrones (`commit`) aux seuls
 * moments critiques : un plantage doit être enregistré avant la mort du
 * processus, et la décision de lancement doit survivre à un crash immédiat.
 * Aucune donnée de contenu, aucun envoi réseau : deux clés locales.
 */
object StartupGuard {

    private const val PREFS = "startup_guard"
    private const val KEY_CRASH_TIMES = "crash_times_ms"
    private const val KEY_SAFE_MODE = "safe_mode_active"

    private val lock = Any()
    private val _safeMode = MutableStateFlow(false)

    /** Vrai pendant toute la session dégradée (lu par les diagnostics). */
    val safeMode: StateFlow<Boolean> = _safeMode.asStateFlow()

    private val _recentCrashes = MutableStateFlow(0)
    val recentCrashes: StateFlow<Int> = _recentCrashes.asStateFlow()

    /**
     * À appeler le plus tôt possible (`attachBaseContext`) : décide si ce
     * lancement est dégradé et persiste l'état élagué.
     */
    fun beginLaunch(context: Context): Boolean = synchronized(lock) {
        val decision = StartupGuardLogic.onLaunch(readState(context), System.currentTimeMillis())
        writeState(context, decision.state, decision.safeMode)
        _safeMode.value = decision.safeMode
        _recentCrashes.value = decision.recentCrashes
        decision.safeMode
    }

    /** Appelé par le gestionnaire de crash, avant que le processus meure. */
    fun recordCrash(context: Context) {
        synchronized(lock) {
            val next = StartupGuardLogic.onCrash(readState(context), System.currentTimeMillis())
            // Le drapeau du lancement courant ne change pas : la décision
            // de dégradation se prend au prochain lancement.
            writeState(context, next, _safeMode.value)
            _recentCrashes.value = next.crashTimestamps.size
        }
    }

    /**
     * Session restée en vie assez longtemps : l'historique est effacé, le
     * prochain lancement sera normal. La session courante reste dégradée
     * jusqu'au redémarrage si elle l'était (état déjà appliqué).
     */
    fun markStable(context: Context) {
        synchronized(lock) {
            writeState(context, StartupGuardLogic.onStable(), _safeMode.value)
            _recentCrashes.value = 0
        }
    }

    /** Sortie manuelle depuis les diagnostics : effet au prochain lancement. */
    fun clear(context: Context) {
        synchronized(lock) {
            writeState(context, StartupGuardLogic.onManualClear(), safeMode = false)
            _safeMode.value = false
            _recentCrashes.value = 0
        }
    }

    fun isSafeMode(): Boolean = _safeMode.value

    private fun readState(context: Context): StartupGuardLogic.State {
        val raw = prefs(context).getString(KEY_CRASH_TIMES, null) ?: return StartupGuardLogic.State()
        val times = raw.split(',').mapNotNull { it.trim().toLongOrNull() }
        return StartupGuardLogic.State(times)
    }

    private fun writeState(context: Context, state: StartupGuardLogic.State, safeMode: Boolean) {
        prefs(context).edit()
            .putString(KEY_CRASH_TIMES, state.crashTimestamps.joinToString(","))
            .putBoolean(KEY_SAFE_MODE, safeMode)
            .commit()
    }

    private fun prefs(context: Context) =
        (context.applicationContext ?: context).getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
