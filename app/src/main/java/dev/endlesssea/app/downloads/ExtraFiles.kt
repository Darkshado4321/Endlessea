package dev.endlesssea.app.downloads

/** Une page la référence, Vimeo ou Dailymotion se lit dans l'app. Un média https part dans la file des épisodes. */
object ExtraFiles {
    private val DIRECT = setOf("mp4", "webm", "mkv", "m4v", "m3u8", "mpd", "ts")
    private val PAGE = listOf("youtube.com", "youtu.be", "vimeo.com", "dailymotion.com", "dai.ly")

    fun directUrl(url: String?): String? = mediaUrl(url)

    fun mediaUrl(url: String?): String? {
        val value = url?.trim().orEmpty()
        if (!value.startsWith("https://") && !value.startsWith("http://")) return null
        val host = runCatching { java.net.URI(value).host?.lowercase() }.getOrNull().orEmpty()
        if (PAGE.any { host == it || host.endsWith(".$it") }) return null
        val path = value.substringBefore('?').lowercase()
        val ext = path.substringAfterLast('.', "")
        if (ext in DIRECT || path.contains(".m3u8") || path.contains(".mpd")) return value
        if (host.contains("animethemes")) return value
        return null
    }

    fun streamType(url: String): String {
        val ext = url.substringBefore('?').substringAfterLast('.').lowercase()
        return when (ext) {
            "m3u8" -> "HLS"
            "mpd" -> "DASH"
            else -> "DIRECT_FILE"
        }
    }
}
