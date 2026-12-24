package dev.endlesssea.core.diag

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Journal centralisé des erreurs et diagnostics de l'application (spec §7 « ErrorManager »).
 *
 * - anneau mémoire (300 entrées) : ne grossit jamais indéfiniment ;
 * - **rien de sensible** n'est admis ici : appelants, PAS de mots de passe,
 *   tokens, cookies, clés API, contenus de pages. Défense en profondeur
 *   (ES-169) : chaque entrée est en outre expurgée à l'ingestion par
 *   [DiagnosticRedactor], et les exports le sont à nouveau ;
 * - lectures thread-safe depuis n'importe quel thread + StateFlow temps réel pour l'UI.
 */
object EsLog {

    data class Entry(
        val timestamp: Long,
        val category: String,      // Extension / WebView / Network / DNS / Download / Player / Update / Image / Metadata / Storage / Crash / Install
        val component: String,     // ex. « HlsEngine », « CaptchaActivity »…
        val message: String,       // court, lisible
        val details: String = "",
        val recoverable: Boolean = true,
    ) {
        fun format(): String {
            val ts = SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(Date(timestamp))
            return "[$ts] [$category/$component] $message" +
                if (details.isBlank()) "" else "\n    $details"
        }
    }

    private const val MAX_ENTRIES = 300
    private val lock = Any()
    private val entries = ArrayDeque<Entry>(MAX_ENTRIES)
    private val _entriesFlow = MutableStateFlow<List<Entry>>(emptyList())
    val entriesFlow: StateFlow<List<Entry>> = _entriesFlow.asStateFlow()

    /** Enregistre une erreur (catégories de la spec §7). */
    fun e(category: String, component: String, message: String, details: String = "", recoverable: Boolean = true) {
        if (message.isBlank()) return
        val snapshot = synchronized(lock) {
            entries.removeFirstOrNullIfFull()
            entries.addLast(
                Entry(
                    timestamp = System.currentTimeMillis(),
                    category = category,
                    component = component,
                    message = DiagnosticRedactor.redact(message).take(200),
                    details = DiagnosticRedactor.redact(details).take(4000),
                    recoverable = recoverable,
                ),
            )
            entries.toList().asReversed()
        }
        _entriesFlow.value = snapshot
    }

    /** Enregistre un avertissement récupérable (extension, parser, matériel). */
    fun w(category: String, component: String, message: String, details: String = "") =
        e(category = category, component = component, message = message, details = details, recoverable = true)

    /** Enregistre un événement diagnostic informatif. */
    fun i(category: String, component: String, message: String, details: String = "") =
        e(category = category, component = component, message = message, details = details, recoverable = true)

    /** Instantané (le plus récent en premier). */
    fun entries(): List<Entry> = synchronized(lock) { entries.toList().asReversed() }

    fun distinctCategories(): Set<String> = synchronized(lock) { entries.map { it.category }.toSet() }

    fun clear() {
        synchronized(lock) { entries.clear() }
        _entriesFlow.value = emptyList()
    }

    /** Export texte rapide (copier/partager), expurgé (ES-169). */
    fun export(): String = DiagnosticRedactor.redact(buildString {
        val current = entries()
        appendLine("EndlessSea — journal d'erreurs (${current.size} entrées)")
        appendLine("Exporté le ${SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.FRANCE).format(Date())}")
        appendLine()
        current.forEach { appendLine(it.format()) }
    })

    /** Export complet (.txt) incluant appareil, diagnostic d'installation, plantages et journaux. */
    fun exportReport(
        appVersion: String,
        deviceSummary: String,
        crashTrace: String? = null,
        installDiagnostics: String? = null,
    ): String = DiagnosticRedactor.redact(buildString {
        val current = entries()
        appendLine("============================================================")
        appendLine("ENDLESS SEA — RAPPORT DIAGNOSTIC COMPLET (.txt)")
        appendLine("Exporté le : ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())}")
        appendLine("Version app : $appVersion")
        appendLine("============================================================")
        appendLine()
        appendLine("--- APPAREIL & SYSTÈME ---")
        appendLine(deviceSummary.trim())
        if (!installDiagnostics.isNullOrBlank()) {
            appendLine()
            appendLine("--- DIAGNOSTIC INSTALLATION / SIGNATURE ---")
            appendLine(installDiagnostics.trim())
        }
        if (!crashTrace.isNullOrBlank()) {
            appendLine()
            appendLine("--- DERNIER PLANTAGE ENREGISTRÉ ---")
            appendLine(crashTrace.trim())
        }
        appendLine()
        appendLine("--- JOURNAL D'ÉVÉNEMENTS (${current.size} entrées) ---")
        if (current.isEmpty()) {
            appendLine("(Aucune entrée enregistrée)")
        } else {
            current.forEach { appendLine(it.format()) }
        }
    })

    private fun <T> ArrayDeque<T>.removeFirstOrNullIfFull() {
        if (size >= MAX_ENTRIES) removeFirstOrNull()
    }
}
