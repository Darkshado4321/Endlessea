package dev.endlesssea.app.tracking

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

data class PendingTrackerOAuth(
    val service: String,
    val clientId: String,
    val clientSecret: String = "",
    val codeVerifier: String = "",
    val redirectUri: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class TrackerOAuthCallback(
    val service: String,
    val accessToken: String? = null,
    val code: String? = null,
    val error: String? = null,
    val rawUri: String = "",
)

data class TrackerOAuthResultEvent(
    val service: String?,
    val message: String,
    val isError: Boolean,
)

/**
 * Coordinates browser OAuth redirects (`endlesssea://auth/<service>`) and keeps
 * pending PKCE/OAuth session metadata across Activity switches.
 */
object TrackerOAuthCoordinator {
    const val REDIRECT_BASE = "endlesssea://auth"
    private const val PREFS_NAME = "tracker_oauth_pending"
    private const val SESSION_TTL_MS = 15 * 60 * 1000L

    private val _results = MutableSharedFlow<TrackerOAuthResultEvent>(replay = 0, extraBufferCapacity = 4)
    val results: SharedFlow<TrackerOAuthResultEvent> = _results.asSharedFlow()

    fun redirectUriFor(serviceId: String): String =
        "$REDIRECT_BASE/${serviceId.lowercase(Locale.ROOT)}"

    fun savePending(context: Context, pending: PendingTrackerOAuth) {
        val vault = dev.endlesssea.app.security.SecureTokenVault(context)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("service", pending.service.uppercase(Locale.ROOT))
            .putString("client_id", pending.clientId)
            .putString("client_secret", vault.encrypt(pending.clientSecret).orEmpty())
            .putString("code_verifier", vault.encrypt(pending.codeVerifier).orEmpty())
            .putString("redirect_uri", pending.redirectUri)
            .putLong("created_at", pending.createdAtMs)
            .apply()
    }

    fun loadPending(context: Context, nowMs: Long = System.currentTimeMillis()): PendingTrackerOAuth? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val service = prefs.getString("service", null)?.takeIf { it.isNotBlank() } ?: return null
        val created = prefs.getLong("created_at", 0L)
        if (created <= 0L || nowMs - created > SESSION_TTL_MS) {
            clearPending(context)
            return null
        }
        val vault = dev.endlesssea.app.security.SecureTokenVault(context)
        return PendingTrackerOAuth(
            service = service,
            clientId = prefs.getString("client_id", "").orEmpty(),
            clientSecret = vault.decrypt(prefs.getString("client_secret", "").orEmpty()).orEmpty(),
            codeVerifier = vault.decrypt(prefs.getString("code_verifier", "").orEmpty()).orEmpty(),
            redirectUri = prefs.getString("redirect_uri", "").orEmpty(),
            createdAtMs = created,
        )
    }

    fun clearPending(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun publishResult(service: String?, message: String, isError: Boolean) {
        _results.tryEmit(TrackerOAuthResultEvent(service, message, isError))
    }

    fun parseCallbackUri(rawUri: String): TrackerOAuthCallback? {
        val uri = runCatching { URI(rawUri.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("endlesssea", ignoreCase = true) ||
            !uri.host.equals("auth", ignoreCase = true)
        ) {
            return null
        }
        val segment = uri.path.orEmpty().trim('/').substringBefore('/').uppercase(Locale.ROOT)
        val service = when (segment) {
            "ANILIST", "MAL", "SHIKIMORI", "TRAKT", "SIMKL", "BANGUMI", "KITSU" -> segment
            else -> ""
        }
        val params = LinkedHashMap<String, String>()
        collectParams(uri.rawQuery, params)
        collectParams(uri.rawFragment, params)
        val error = params["error_description"] ?: params["error"]
        val token = params["access_token"]?.takeIf { it.isNotBlank() }
            ?: TrackerTokenParser.extractAccessToken(rawUri)?.takeIf { rawUri.contains("access_token=", ignoreCase = true) }
        val code = params["code"]?.takeIf { it.isNotBlank() }
            ?: TrackerTokenParser.extractAuthCode(rawUri)
        if (service.isBlank() && token == null && code == null && error == null) return null
        return TrackerOAuthCallback(
            service = service,
            accessToken = token,
            code = code,
            error = error,
            rawUri = rawUri,
        )
    }

    private fun collectParams(raw: String?, out: MutableMap<String, String>) {
        if (raw.isNullOrBlank()) return
        raw.split('&').forEach { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) return@forEach
            val key = decode(part.substring(0, idx))
            val value = decode(part.substring(idx + 1))
            if (key.isNotBlank()) out[key] = value
        }
    }

    private fun decode(value: String): String = runCatching {
        URLDecoder.decode(value, "UTF-8")
    }.getOrDefault(value)
}
