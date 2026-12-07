package dev.endlesssea.core.analytics

import kotlinx.serialization.Serializable

@Serializable
enum class ExtensionInstallSource(val label: String) {
    REPOSITORY("Dépôt"),
    LOCAL_FILE("Fichier local"),
    AUTO_UPDATE("Mise à jour auto"),
    DIRECT_URL("Lien direct"),
}

@Serializable
enum class ExtensionUsageAction(val label: String) {
    INSTALL("Installation"),
    UPDATE("Mise à jour"),
    SEARCH("Recherche"),
    CATALOG("Catalogue"),
    EXTRACTION("Extraction"),
}

@Serializable
enum class ExtensionErrorCategory(val label: String, val advice: String) {
    NONE("Aucune erreur", ""),
    NETWORK_OR_HTTP("Réseau / HTTP", "Vérifiez la connexion, le DNS (DoH) ou la disponibilité du dépôt."),
    CHECKSUM_MISMATCH("Empreinte SHA-256 invalide", "Le paquet téléchargé ne correspond pas à l'index. Resynchronisez le dépôt."),
    SIGNATURE_OR_CERT("Signature / Certificat", "La signature du paquet a changé ; désinstallez puis réinstallez si la source est sûre."),
    INVALID_PACKAGE_OR_MANIFEST("Paquet ou manifeste invalide", "Vérifiez le format .esx/.json et son manifeste extension.json."),
    API_VERSION_INCOMPATIBLE("Version d'API incompatible", "Cette extension cible une autre version d'Endless Sea."),
    IO_OR_STORAGE("Stockage / Ecriture", "Vérifiez l'espace libre et les autorisations de stockage."),
    CLASS_LOAD_FAILURE("Échec de chargement DEX/JSON", "Impossible d'instancier le point d'entrée de l'extension."),
    UNKNOWN("Erreur inconnue", "Consultez le journal technique pour plus de détails."),
}

/**
 * Privacy-preserving install/update telemetry event.
 * Stores NO URLs, NO file paths, NO device IDs, and NO raw exception stacks.
 */
@Serializable
data class ExtensionInstallEvent(
    val timestampMs: Long,
    val extensionKey: String,
    val source: ExtensionInstallSource,
    val success: Boolean,
    val errorCategory: ExtensionErrorCategory = ExtensionErrorCategory.NONE,
    val durationMs: Long = 0L,
)

/**
 * Privacy-preserving runtime usage event for extensions (search, catalog, stream extraction).
 * Stores NO search queries, NO media titles, NO URLs, and NO user/device identifiers.
 */
@Serializable
data class ExtensionUsageEvent(
    val timestampMs: Long,
    val extensionKey: String,
    val action: ExtensionUsageAction,
    val success: Boolean,
    val errorCategory: ExtensionErrorCategory = ExtensionErrorCategory.NONE,
    val durationMs: Long = 0L,
    val resultCount: Int = 0,
)

@Serializable
data class ExtensionUsageBreakdown(
    val extensionKey: String,
    val calls: Int,
    val successes: Int,
    val failures: Int,
    val averageDurationMs: Long,
    val successRatePercent: Float,
)

@Serializable
data class ExtensionUsageStats(
    val totalUsageCalls: Int = 0,
    val searchCalls: Int = 0,
    val catalogCalls: Int = 0,
    val extractionCalls: Int = 0,
    val averageUsageDurationMs: Long = 0L,
    val topUsedExtensions: List<ExtensionUsageBreakdown> = emptyList(),
    val recentUsageEvents: List<ExtensionUsageEvent> = emptyList(),
)

@Serializable
data class SourceReliabilityStats(
    val attempts: Int = 0,
    val successes: Int = 0,
    val failures: Int = 0,
    val successRatePercent: Float = 0f,
)

@Serializable
data class ExtensionReliabilityItem(
    val extensionKey: String,
    val attempts: Int,
    val successes: Int,
    val failures: Int,
    val successRatePercent: Float,
    val lastErrorCategory: ExtensionErrorCategory,
)

@Serializable
data class ExtensionAnalyticsSummary(
    val optInEnabled: Boolean = false,
    val totalAttempts: Int = 0,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val successRatePercent: Float = 0f,
    val averageDurationMs: Long = 0L,
    val errorCounts: Map<ExtensionErrorCategory, Int> = emptyMap(),
    val perSource: Map<ExtensionInstallSource, SourceReliabilityStats> = emptyMap(),
    val topFailingExtensions: List<ExtensionReliabilityItem> = emptyList(),
    val recentEvents: List<ExtensionInstallEvent> = emptyList(),
    val usageStats: ExtensionUsageStats = ExtensionUsageStats(),
)

@Serializable
data class PersistedAnalyticsState(
    val optInEnabled: Boolean = false,
    val events: List<ExtensionInstallEvent> = emptyList(),
    val usageEvents: List<ExtensionUsageEvent> = emptyList(),
)

@Serializable
data class AnonymizedAnalyticsExport(
    val privacyMode: String = "local_opt_in_only_no_pii",
    val generatedAtMs: Long,
    val totalAttempts: Int,
    val successCount: Int,
    val failureCount: Int,
    val successRatePercent: Float,
    val averageDurationMs: Long,
    val errorCounts: Map<ExtensionErrorCategory, Int>,
    val perSource: Map<ExtensionInstallSource, SourceReliabilityStats>,
    val usageStats: ExtensionUsageStats = ExtensionUsageStats(),
)
