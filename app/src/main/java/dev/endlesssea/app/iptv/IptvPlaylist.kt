package dev.endlesssea.app.iptv

data class IptvChannel(val name: String, val url: String, val group: String = "")

/**
 * Listes M3U HTTP/HTTPS seulement. UDP, RTP et RTSP sont ignorés :
 * ils demanderaient une pile réseau que cette version ne porte pas.
 */
object IptvPlaylist {
    fun parse(text: String): List<IptvChannel> {
        val out = mutableListOf<IptvChannel>()
        var name = "Chaîne"
        var group = ""
        text.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                group = GROUP.find(line)?.groupValues?.getOrNull(1).orEmpty()
                name = line.substringAfterLast(',').trim().ifBlank { "Chaîne" }
            } else if (!line.startsWith("#") && playable(line)) {
                out += IptvChannel(name, line, group)
                name = "Chaîne"
                group = ""
            }
        }
        return out
    }

    fun playable(url: String): Boolean {
        val value = url.trim().lowercase()
        if (value.startsWith("udp://") || value.startsWith("rtp://") || value.startsWith("rtsp://")) return false
        return value.startsWith("http://") || value.startsWith("https://")
    }

    private val GROUP = Regex("""group-title="([^"]*)"""")
}
