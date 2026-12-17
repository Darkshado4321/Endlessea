package dev.endlesssea.downloader

/**
 * Règles du gestionnaire de téléchargement intelligent :
 * - Limite manuelle de vitesse (KB/s, 0 = illimité)
 * - Autorisation Wi-Fi uniquement
 * - Seuil d'alerte avant saturation du stockage
 * - Auto-téléchargement de l'épisode suivant & nettoyage automatique
 * - Fenêtre horaire optionnelle de téléchargement programmé
 */
data class SmartDownloadConfig(
    val maxSpeedKbps: Int = 0,
    val wifiOnly: Boolean = true,
    val autoResumeOnRestart: Boolean = true,
    val autoDownloadNextEpisode: Boolean = false,
    val autoCleanupAfterDays: Int = 0, // 0 = désactivé
    val minFreeStorageBytes: Long = 1_073_741_824L, // 1 Go par défaut
    val scheduleStartHour: Int? = null, // 0..23
    val scheduleEndHour: Int? = null,   // 0..23
)

sealed interface DownloadAdmission {
    data object Allowed : DownloadAdmission
    data object BlockedNoWifi : DownloadAdmission
    data object OutsideScheduleWindow : DownloadAdmission
    data class LowStorage(val availableBytes: Long, val requiredBytes: Long) : DownloadAdmission
}

object SmartDownloadPolicy {
    fun checkAdmission(
        config: SmartDownloadConfig,
        isOnWifi: Boolean,
        availableBytes: Long,
        estimatedSizeBytes: Long,
        currentHourOfDay: Int,
    ): DownloadAdmission {
        if (config.wifiOnly && !isOnWifi) return DownloadAdmission.BlockedNoWifi

        val needed = estimatedSizeBytes.coerceAtLeast(0L) + config.minFreeStorageBytes.coerceAtLeast(0L)
        if (availableBytes < needed) {
            return DownloadAdmission.LowStorage(availableBytes = availableBytes, requiredBytes = needed)
        }

        val start = config.scheduleStartHour
        val end = config.scheduleEndHour
        if (start != null && end != null && start != end) {
            val h = currentHourOfDay.coerceIn(0, 23)
            val inWindow = if (start < end) {
                h in start until end
            } else {
                h >= start || h < end
            }
            if (!inWindow) return DownloadAdmission.OutsideScheduleWindow
        }

        return DownloadAdmission.Allowed
    }
}
