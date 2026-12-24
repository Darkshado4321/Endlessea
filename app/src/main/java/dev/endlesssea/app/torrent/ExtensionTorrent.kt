package dev.endlesssea.app.torrent

import android.content.Context
import dev.endlesssea.core.net.readBoundedBytes
import dev.endlesssea.app.net.MobileData
import dev.endlesssea.core.diag.EsLog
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

    /** @return false si le réseau Wi-Fi requis ou les données mobiles torrent sont bloqués. */
    fun start(context: Context, url: String, title: String): Boolean {
        // §chantier-M : même refus qu'au service, avant le moindre appel
        // (le.torrent distant était récupéré hors intercepteur).
        if (MobileData.strictOffline(context)) {
            TorrentHub.update(
                TorrentProgress(
                    error = "Mode hors-ligne strict : torrent non démarré. " +
                        "Désactivez-le dans Téléchargements pour reprendre.",
                ),
            )
            return false
        }
        if (!MobileData.allowed(context)) return false
        val sp = context.getSharedPreferences(MobileData.PREF_FILE, Context.MODE_PRIVATE)
        val allowMobile = sp.getBoolean(MobileData.PREF_KEY, false) &&
            sp.getBoolean("torrent_mobile_data", false)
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
                        // Borné comme parseTorrent (8 Mio) avec délais :
                        // avant, readBytes sans plafond ni timeout.
                        val connection = URL(clean).openConnection().apply {
                            connectTimeout = 15_000
                            readTimeout = 20_000
                        }
                        val bytes = connection.getInputStream().use {
                            readBoundedBytes(it, TorrentLimits.TORRENT_FILE_MAX_BYTES)
                        }
                        dest.writeBytes(bytes)
                        TorrentService.start(app, null, dest.absolutePath, allowMobile)
                    }.onFailure { err ->
                        // Échec visible au journal (expurgé : pas d'URL).
                        EsLog.w("Torrent", "ExtensionTorrent", "Fichier .torrent non récupéré", err.javaClass.simpleName)
                        TorrentHub.update(
                            TorrentProgress(error = "Fichier .torrent non récupéré (${err.javaClass.simpleName})."),
                        )
                    }
                }
            }
            else -> TorrentService.start(context, null, clean, allowMobile)
        }
        return true
    }
}
