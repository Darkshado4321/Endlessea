package dev.endlesssea.app.local

/**
 * An offline copy replaces a source only for the exact episode identity
 * and while readable. A `.part` file is a download still in progress :
 * readable bytes, but an incomplete episode — never a playback source.
 * Blank URIs are skipped without probing storage.
 */
internal fun <T> readableDownload(
    candidates: List<T>, episodeId: String,
    id: (T) -> String?, uri: (T) -> String, readable: (String) -> Boolean,
): T? = candidates.firstOrNull { candidate ->
    if (id(candidate) != episodeId) return@firstOrNull false
    val target = uri(candidate)
    target.isNotBlank() && !DownloadLocator.isPartial(target) && readable(target)
}
