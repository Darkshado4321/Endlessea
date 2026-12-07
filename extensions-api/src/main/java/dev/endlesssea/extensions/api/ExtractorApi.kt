package dev.endlesssea.extensions.api

import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink

/**
 * Resolver for one video host (embed/iframe page → direct variants).
 * Extensions register shared extractors via [EsExtension.extractors]; the loader tries
 * every extractor whose [hosts] match an unknown player URL (docs/en/05 §7).
 */
abstract class ExtractorApi {

    abstract val name: String

    /** Canonical host, e.g. "https://streamhost.example". */
    abstract val mainUrl: String

    /** Extra domains this extractor handles. */
    open val hosts: List<String> get() = listOf(mainUrl)

    /** Higher priority runs first when multiple extensions provide extractors for the same host. */
    open val priority: Int get() = 0

    abstract val requiresReferer: Boolean

    /** Binary-safe host matcher ignoring www., ports, and schemes. */
    open fun matchesUrl(url: String): Boolean {
        val targetHost = normalizeHost(url) ?: return false
        return hosts.any { candidate ->
            val h = normalizeHost(candidate) ?: return@any false
            targetHost == h || targetHost.endsWith(".$h")
        }
    }

    /**
     * Resolve [url] into playable [VideoLink]s (emitting via [callback]) and optional
     * subtitles ([subtitleCallback]). Wrap every failure into SourceException subtypes.
     */
    abstract suspend fun getUrl(
        url: String,
        referer: String? = null,
        subtitleCallback: (SubtitleTrack) -> Unit = {},
        callback: (VideoLink) -> Unit = {},
    ): List<VideoLink>

    private companion object {
        fun normalizeHost(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val candidate = if ("://" in trimmed) trimmed else "https://$trimmed"
            val host = runCatching { java.net.URI(candidate).host }.getOrNull()
                ?: trimmed.substringAfter("://").substringBefore('/').substringBefore(':')
            return host.lowercase().removePrefix("www.").takeIf { it.isNotBlank() }
        }
    }
}
