package dev.endlesssea.app.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import dev.endlesssea.core.analytics.ExtensionErrorClassifier
import dev.endlesssea.core.analytics.ExtensionInstallEvent
import dev.endlesssea.core.analytics.ExtensionUsageEvent
import dev.endlesssea.core.analytics.ExternalAnalyticsSink
import java.util.EnumMap

/**
 * Privacy-preserving Firebase Analytics bridge for extension diagnostics and usage stats.
 *
 * - Strictly gated behind user opt-in ([setConsent]).
 * - Ad storage, ad user data, ad personalization, and AdID are permanently denied.
 * - Only allowlisted, sanitized parameters are emitted: zero URLs, queries, titles, paths, or IDs.
 * - Safely degrades to a no-op if Firebase has not been initialized (e.g., unit tests or builds without google-services.json).
 */
class PrivacySafeFirebaseAnalyticsSink(
    private val context: Context,
) : ExternalAnalyticsSink {

    @Volatile
    private var consentGranted: Boolean = false

    private fun analyticsOrNull(): FirebaseAnalytics? = runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) return null
        FirebaseAnalytics.getInstance(context)
    }.getOrNull()

    override fun setConsent(enabled: Boolean) {
        consentGranted = enabled
        val fb = analyticsOrNull() ?: return
        runCatching {
            fb.setAnalyticsCollectionEnabled(enabled)
            val consentMap = EnumMap<FirebaseAnalytics.ConsentType, FirebaseAnalytics.ConsentStatus>(
                FirebaseAnalytics.ConsentType::class.java,
            ).apply {
                put(
                    FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE,
                    if (enabled) FirebaseAnalytics.ConsentStatus.GRANTED else FirebaseAnalytics.ConsentStatus.DENIED,
                )
                put(FirebaseAnalytics.ConsentType.AD_STORAGE, FirebaseAnalytics.ConsentStatus.DENIED)
                put(FirebaseAnalytics.ConsentType.AD_USER_DATA, FirebaseAnalytics.ConsentStatus.DENIED)
                put(FirebaseAnalytics.ConsentType.AD_PERSONALIZATION, FirebaseAnalytics.ConsentStatus.DENIED)
            }
            fb.setConsent(consentMap)
        }
    }

    override fun onInstallEvent(event: ExtensionInstallEvent) {
        if (!consentGranted) return
        val fb = analyticsOrNull() ?: return
        val params = sanitizeInstallParams(event)
        runCatching { fb.logEvent(EVENT_EXTENSION_INSTALL, params.toBundle()) }
    }

    override fun onUsageEvent(event: ExtensionUsageEvent) {
        if (!consentGranted) return
        val fb = analyticsOrNull() ?: return
        val params = sanitizeUsageParams(event)
        runCatching { fb.logEvent(EVENT_EXTENSION_USAGE, params.toBundle()) }
    }

    override fun onReset() {
        val fb = analyticsOrNull() ?: return
        runCatching { fb.resetAnalyticsData() }
    }

    companion object {
        const val EVENT_EXTENSION_INSTALL = "ext_install"
        const val EVENT_EXTENSION_USAGE = "ext_usage"

        val ALLOWED_PARAM_KEYS: Set<String> = setOf(
            "extension_key",
            "source",
            "action",
            "success",
            "error_category",
            "duration_ms",
            "result_count",
        )

        fun sanitizeInstallParams(event: ExtensionInstallEvent): Map<String, Any> = mapOf(
            "extension_key" to ExtensionErrorClassifier.sanitizeExtensionKey(event.extensionKey),
            "source" to event.source.name.lowercase(),
            "success" to if (event.success) 1L else 0L,
            "error_category" to event.errorCategory.name.lowercase(),
            "duration_ms" to event.durationMs.coerceAtLeast(0L),
        )

        fun sanitizeUsageParams(event: ExtensionUsageEvent): Map<String, Any> = mapOf(
            "extension_key" to ExtensionErrorClassifier.sanitizeExtensionKey(event.extensionKey),
            "action" to event.action.name.lowercase(),
            "success" to if (event.success) 1L else 0L,
            "error_category" to event.errorCategory.name.lowercase(),
            "duration_ms" to event.durationMs.coerceAtLeast(0L),
            "result_count" to event.resultCount.coerceAtLeast(0).toLong(),
        )

        private fun Map<String, Any>.toBundle(): Bundle = Bundle().apply {
            forEach { (key, value) ->
                if (key !in ALLOWED_PARAM_KEYS) return@forEach
                when (value) {
                    is String -> putString(key, value.take(64))
                    is Long -> putLong(key, value)
                    is Int -> putLong(key, value.toLong())
                    is Boolean -> putLong(key, if (value) 1L else 0L)
                }
            }
        }
    }
}
