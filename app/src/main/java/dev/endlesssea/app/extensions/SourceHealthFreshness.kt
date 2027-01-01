package dev.endlesssea.app.extensions

/**
 * Un ancien contrôle ne doit pas continuer à certifier indéfiniment qu'une
 * source fonctionne. Le moniteur repasse quotidiennement par rotation ; après
 * sept jours sans résultat, l'état redevient donc inconnu jusqu'au prochain
 * contrôle.
 */
internal const val SOURCE_HEALTH_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1_000L

internal fun effectiveSourceHealthStatus(
    report: SourceHealthReport?,
    nowMs: Long = System.currentTimeMillis(),
): SourceHealthStatus {
    if (report == null) return SourceHealthStatus.UNKNOWN
    if (report.status == SourceHealthStatus.CHECKING) return SourceHealthStatus.CHECKING
    if (report.checkedAtMs <= 0L) return SourceHealthStatus.UNKNOWN
    val age = (nowMs - report.checkedAtMs).coerceAtLeast(0L)
    return if (age > SOURCE_HEALTH_MAX_AGE_MS) SourceHealthStatus.UNKNOWN else report.status
}

internal fun isSourceHealthStale(
    report: SourceHealthReport?,
    nowMs: Long = System.currentTimeMillis(),
): Boolean = report != null &&
    report.status != SourceHealthStatus.CHECKING &&
    effectiveSourceHealthStatus(report, nowMs) == SourceHealthStatus.UNKNOWN
