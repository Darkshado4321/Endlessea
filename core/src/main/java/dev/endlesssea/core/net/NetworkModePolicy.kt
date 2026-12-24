package dev.endlesssea.core.net

import java.util.concurrent.ConcurrentLinkedDeque

data class ExtensionNetworkLogEntry(
    val extensionId: String,
    val host: String,
    val method: String,
    val statusCode: Int?,
    val blockedOffline: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Politique réseau globale d'Endless Sea :
 * - Mode hors ligne strict (bloque tout appel réseau sortant après téléchargement)
 * - Mode économie de données
 * - Journal des connexions effectuées par chaque extension (transparence & contrôle)
 */
object NetworkModePolicy {
    @Volatile
    var strictOfflineMode: Boolean = false

    @Volatile
    var dataSaverMode: Boolean = false

    private const val MAX_LOGS = 200
    private val logs = ConcurrentLinkedDeque<ExtensionNetworkLogEntry>()

    fun allowRequest(extensionId: String, host: String, method: String = "GET"): Boolean {
        // §chantier-M : même règle que l'intercepteur OkHttp — en
        // hors-ligne strict, le LAN domestique reste joignable. Avant, ce
        // garde-fou (jamais branché) bloquait aussi les hôtes locaux et
        // ignorait le réglage réel publié dans EsNet : deux vérités.
        if (StrictOffline.blocks(strictOfflineMode || EsNet.strictOffline, host)) {
            record(ExtensionNetworkLogEntry(extensionId, host, method, statusCode = null, blockedOffline = true))
            return false
        }
        return true
    }

    fun record(entry: ExtensionNetworkLogEntry) {
        logs.addFirst(entry)
        while (logs.size > MAX_LOGS) {
            logs.pollLast()
        }
    }

    fun historyFor(extensionId: String): List<ExtensionNetworkLogEntry> =
        logs.filter { it.extensionId == extensionId }

    fun allHistory(): List<ExtensionNetworkLogEntry> = logs.toList()

    fun clearHistory(extensionId: String? = null) {
        if (extensionId == null) logs.clear()
        else logs.removeAll { it.extensionId == extensionId }
    }
}
