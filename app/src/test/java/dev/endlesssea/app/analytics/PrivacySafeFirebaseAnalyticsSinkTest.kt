package dev.endlesssea.app.analytics

import dev.endlesssea.core.analytics.ExtensionErrorCategory
import dev.endlesssea.core.analytics.ExtensionInstallEvent
import dev.endlesssea.core.analytics.ExtensionInstallSource
import dev.endlesssea.core.analytics.ExtensionUsageAction
import dev.endlesssea.core.analytics.ExtensionUsageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacySafeFirebaseAnalyticsSinkTest {

    @Test
    fun `sanitizeInstallParams strips URLs and only allows non-PII keys`() {
        val event = ExtensionInstallEvent(
            timestampMs = 42_000L,
            extensionKey = "https://private.host/repos/alpha_source.esx?auth=secret_token",
            source = ExtensionInstallSource.DIRECT_URL,
            success = false,
            errorCategory = ExtensionErrorCategory.NETWORK_OR_HTTP,
            durationMs = 315L,
        )
        val params = PrivacySafeFirebaseAnalyticsSink.sanitizeInstallParams(event)

        assertTrue(params.keys.all { it in PrivacySafeFirebaseAnalyticsSink.ALLOWED_PARAM_KEYS })
        assertEquals("alpha_source", params["extension_key"])
        assertEquals("direct_url", params["source"])
        assertEquals(0L, params["success"])
        assertEquals("network_or_http", params["error_category"])
        assertEquals(315L, params["duration_ms"])
        assertFalse(params.values.joinToString().contains("secret_token"))
        assertFalse(params.values.joinToString().contains("private.host"))
    }

    @Test
    fun `sanitizeUsageParams drops PII and maps action metrics cleanly`() {
        val event = ExtensionUsageEvent(
            timestampMs = 99_000L,
            extensionKey = "/data/user/0/dev.endlesssea.app/files/my_ext.json",
            action = ExtensionUsageAction.SEARCH,
            success = true,
            errorCategory = ExtensionErrorCategory.NONE,
            durationMs = 140L,
            resultCount = 18,
        )
        val params = PrivacySafeFirebaseAnalyticsSink.sanitizeUsageParams(event)

        assertTrue(params.keys.all { it in PrivacySafeFirebaseAnalyticsSink.ALLOWED_PARAM_KEYS })
        assertEquals("my_ext", params["extension_key"])
        assertEquals("search", params["action"])
        assertEquals(1L, params["success"])
        assertEquals(18L, params["result_count"])
        assertFalse(params.containsKey("query"))
        assertFalse(params.containsKey("title"))
        assertFalse(params.containsKey("url"))
        assertFalse(params.values.joinToString().contains("/data/user"))
    }
}
