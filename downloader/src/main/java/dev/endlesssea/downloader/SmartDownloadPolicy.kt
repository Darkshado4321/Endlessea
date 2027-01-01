package dev.endlesssea.downloader

/**
 * §tranche15 — admission d'un téléchargement, **branchée dans le moteur**
 * (avant, cette politique n'avait aucun appelant : un squelette).
 * Chaque champ vient d'un réglage réel de l'application, relu à chaque
 * tâche par le fournisseur injecté dans `DownloadManager` :
 * - [maxSpeedKbps] : plafond global déjà appliqué par le seau partagé ;
 * - [wifiOnly] : Wi-Fi uniquement (données mobiles bloquées) ;
 * - [minFreeStorageBytes] : réserve gardée libre après le fichier ;
 * - [quotaBytes] : quota total des téléchargements terminés + en file
 *   (0 = désactivé) — avant, le quota ne produisait que des propositions
 *   de suppression, rien n'empêchait de le dépasser ;
 * - fenêtre horaire optionnelle (heures creuses).
 * Un refus n'est jamais un échec définitif : la tâche est mise en pause
 * avec une raison sentinelle (`wifi_wait`, `off_peak_wait`,
 * `storage_wait`, `quota_wait`) et repart quand la contrainte se lève.
 */
data class SmartDownloadConfig(
    val maxSpeedKbps: Int = 0,
    val wifiOnly: Boolean = true,
    val autoResumeOnRestart: Boolean = true,
    val autoDownloadNextEpisode: Boolean = false,
    val autoCleanupAfterDays: Int = 0, // 0 = désactivé
    val minFreeStorageBytes: Long = 128L * 1024L * 1024L,
    val scheduleStartHour: Int? = null, // 0..23
    val scheduleEndHour: Int? = null,   // 0..23
    /** Quota total terminé + en attente, en octets (0 = désactivé). */
    val quotaBytes: Long = 0L,
)

sealed interface DownloadAdmission {
    data object Allowed : DownloadAdmission
    data object BlockedNoWifi : DownloadAdmission
    data object OutsideScheduleWindow : DownloadAdmission
    data class LowStorage(val availableBytes: Long, val requiredBytes: Long) : DownloadAdmission
    data class QuotaReached(val usedBytes: Long, val quotaBytes: Long) : DownloadAdmission

    /** Raison sentinelle persistée dans la tâche en pause, ou null si admis. */
    val pauseReason: String?
        get() = when (this) {
            Allowed -> null
            BlockedNoWifi -> "wifi_wait"
            OutsideScheduleWindow -> "off_peak_wait"
            is LowStorage -> "storage_wait"
            is QuotaReached -> "quota_wait"
        }
}

object SmartDownloadPolicy {
    /**
     * @param availableBytes espace libre réel, -1 = inconnu (pas de refus
     *   sur une mesure absente).
     * @param estimatedSizeBytes taille estimée du fichier (0 = inconnue :
     *   seule la réserve est exigée).
     * @param usedQuotaBytes octets déjà occupés par les terminés et les
     *   autres tâches en file (hors celle-ci).
     */
    fun checkAdmission(
        config: SmartDownloadConfig,
        isOnWifi: Boolean,
        availableBytes: Long,
        estimatedSizeBytes: Long,
        currentHourOfDay: Int,
        usedQuotaBytes: Long = 0L,
    ): DownloadAdmission {
        if (config.wifiOnly && !isOnWifi) return DownloadAdmission.BlockedNoWifi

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

        if (config.quotaBytes > 0L) {
            val projected = usedQuotaBytes.coerceAtLeast(0L) +
                estimatedSizeBytes.coerceAtLeast(0L)
            if (projected > config.quotaBytes) {
                return DownloadAdmission.QuotaReached(
                    usedBytes = projected,
                    quotaBytes = config.quotaBytes,
                )
            }
        }

        if (availableBytes >= 0L) {
            val needed = estimatedSizeBytes.coerceAtLeast(0L) +
                config.minFreeStorageBytes.coerceAtLeast(0L)
            if (availableBytes < needed) {
                return DownloadAdmission.LowStorage(
                    availableBytes = availableBytes,
                    requiredBytes = needed,
                )
            }
        }

        return DownloadAdmission.Allowed
    }

    /**
     * Estimation prudente d'une taille inconnue, par qualité déclarée.
     * Sert à l'admission (quota/stockage) des flux HLS/DASH dont la
     * taille n'est connue qu'après résolution du manifeste : mieux vaut
     * une estimation annoncée qu'un 0 qui laisse tout passer.
     */
    fun estimateBytesForQuality(quality: String): Long {
        val q = quality.lowercase()
        return when {
            "2160" in q || "4k" in q -> 2_500_000_000L
            "1440" in q -> 1_400_000_000L
            "1080" in q -> 900_000_000L
            "720" in q -> 500_000_000L
            "480" in q -> 280_000_000L
            "360" in q -> 180_000_000L
            else -> 600_000_000L
        }
    }
}
