package dev.endlesssea.app.util

import android.content.Context
import dev.endlesssea.core.diag.DiagnosticRedactor
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * §diagnostic : enregistre la pile d'appel de TOUT plantage non rattrapé.
 *
 * Android tue l'application sans rien montrer ; sans journal, impossible de
 * savoir pourquoi « ça se ferme tout seul ». On écrit donc la trace dans
 * `filesDir/last_crash.txt`, lisible ensuite dans Réglages → Diagnostic.
 *
 * ES-169 : installé dès `attachBaseContext` (avant Hilt et toute init),
 * trace expurgée par [DiagnosticRedactor] (aucun secret, aucune URL
 * complète, aucun contenu utilisateur), et chaque plantage alimente
 * [StartupGuard] pour le mode sans échec après crashs répétés.
 * Zéro télémétrie : le fichier ne quitte l'appareil que par export manuel.
 */
object CrashReporter {

    private const val FILE = "last_crash.txt"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            installed = true
            val app = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                runCatching { StartupGuard.recordCrash(app) }
                runCatching { write(app, thread, error) }
                previous?.uncaughtException(thread, error)
            }
        }
    }

    private fun write(context: Context, thread: Thread, error: Throwable) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.FRANCE).format(Date())
        val version = runCatching {
            val p = context.packageManager.getPackageInfo(context.packageName, 0)
            "${p.versionName} (${p.versionCode})"
        }.getOrDefault("?")
        val text = buildString {
            appendLine("EndlessSea $version — $stamp")
            appendLine("Appareil : ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} — Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
            appendLine("Thread : ${thread.name}")
            appendLine("Mode sans échec : ${if (StartupGuard.isSafeMode()) "oui" else "non"}")
            appendLine()
            appendLine(android.util.Log.getStackTraceString(error))
        }
        File(context.filesDir, FILE).writeText(DiagnosticRedactor.redact(text))
    }

    /** Dernier plantage enregistré (null si aucun), déjà expurgé à l'écriture. */
    fun lastCrash(context: Context): String? =
        File(context.applicationContext.filesDir, FILE)
            .takeIf { it.exists() && it.length() > 0 }
            ?.let { runCatching { DiagnosticRedactor.redact(it.readText()) }.getOrNull() }

    fun clear(context: Context) {
        runCatching { File(context.applicationContext.filesDir, FILE).delete() }
    }
}
