package dev.endlesssea.app.torrent

import android.content.Context
import dev.endlesssea.app.net.MobileData
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import java.io.File
import java.net.URL
import kotlin.concurrent.thread

/** Un torrent venant d'une extension n'est pas un catalogue : c'est un lien déjà choisi. */
object ExtensionTorrent {
    fun isTorrent(link: VideoLink): Boolean = isTorrent(link.url, link.streamType)

    fun isTorrent(url: String, type: StreamType = StreamType.DIRECT_FILE): Boolean {
        val clean = url.trim()
        return type == StreamType.TORRENT ||
            clean.startsWith("magnet:?", ignoreCase = true) ||
            clean.substringBefore('?').endsWith(".torrent", ignoreCase = true)
    }

    /** @return false si les données mobiles sont coupées dans Statistiques. */
    fun start(context: Context, url: String, title: String): Boolean {
        if (!MobileData.allowed(context)) return false
        val allowMobile = context.getSharedPreferences(MobileData.PREF_FILE, Context.MODE_PRIVATE)
            .getBoolean(MobileData.PREF_KEY, true)
        val clean = url.trim()
        when {
            clean.startsWith("magnet:", ignoreCase = true) ->
                TorrentService.start(context, clean, null, allowMobile)
            clean.startsWith("http://", true) || clean.startsWith("https://", true) -> {
                val app = context.applicationContext
                thread(name = "ext-torrent") {
                    runCatching {
                        val dest = File(app.getExternalFilesDir(null), "torrents/extension-${clean.hashCode()}.torrent")
                        dest.parentFile?.mkdirs()
                        dest.writeBytes(URL(clean).openStream().use { it.readBytes() })
                        TorrentService.start(app, null, dest.absolutePath, allowMobile)
                    }
                }
            }
            else -> TorrentService.start(context, null, clean, allowMobile)
        }
        return true
    }
}
