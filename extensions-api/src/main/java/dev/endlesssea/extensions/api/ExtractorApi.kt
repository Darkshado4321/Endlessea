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
    open fun matchesUrl(url: String): Boolean = matchSpecificity(url) > 0

    /**
     * §chantier-E — qualité de la correspondance d'hôte :
     * 3 = hôte exact, 2 = sous-domaine (ou motif `*.domaine`),
     * 1 = générique `*` (pack sans hôte revendiqué), 0 = aucun.
     *
     * Le registre trie là-dessus avant la priorité déclarée : avant, un pack
     * générique (souvent NSFW, priorité -100 mais « extension ») passait
     * devant les extracteurs intégrés nommés, et recevait donc des URL
     * d'embed qu'un extracteur dédié savait traiter.
     */
    open fun matchSpecificity(url: String): Int {
        val targetHost = normalizeHost(url) ?: return 0
        var best = 0
        for (candidate in hosts) {
            val raw = candidate.trim()
            if (raw == "*") {
                best = maxOf(best, 1)
                continue
            }
            val wildcard = raw.startsWith("*.")
            val h = normalizeHost(if (wildcard) raw.removePrefix("*.") else raw) ?: continue
            best = maxOf(
                best,
                when {
                    targetHost == h && !wildcard -> 3
                    targetHost.endsWith(".$h") -> 2
                    else -> 0
                },
            )
            if (best == 3) break
        }
        return best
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
            return host.lowercase().removePrefix("www.").trimEnd('.')
                .takeIf { it.isNotBlank() && it.none { c -> c.isWhitespace() } }
        }
    }
}
