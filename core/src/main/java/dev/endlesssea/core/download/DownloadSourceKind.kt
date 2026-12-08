package dev.endlesssea.core.download

/** Same classification for the download engine and the pre-download display. */
enum class DownloadSourceKind { DIRECT, HLS, DASH, EMBED, UNSUPPORTED }

private val DIRECT_VIDEO_EXTS = setOf("mp4", "mkv", "webm", "ts", "m4v", "avi", "mov", "flv")

fun downloadSourceKind(declared: String, url: String): DownloadSourceKind {
    val cleanUrl = url.trim()
    val path = cleanUrl.substringBefore('#').substringBefore('?').lowercase(java.util.Locale.ROOT)
    val ext = path.substringAfterLast('.', "")
    return when {
        declared == "DASH" || path.endsWith(".mpd") -> DownloadSourceKind.DASH
        declared == "HLS" || path.endsWith(".m3u8") -> DownloadSourceKind.HLS
        declared == "DIRECT_FILE" || ext in DIRECT_VIDEO_EXTS -> DownloadSourceKind.DIRECT
        cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true) ->
            DownloadSourceKind.EMBED
        else -> DownloadSourceKind.UNSUPPORTED
    }
}
