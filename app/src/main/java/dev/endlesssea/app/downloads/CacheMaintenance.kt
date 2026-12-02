package dev.endlesssea.app.downloads

import android.content.Context
import java.io.File

object CacheMaintenance {
    fun clearCaches(context: Context): String {
        var bytes = 0L
        var files = 0
        fun take(file: File) {
            if (!file.exists()) return
            if (file.isDirectory) file.walkBottomUp().forEach { child ->
                if (child.isFile) {
                    bytes += child.length()
                    files++
                }
                if (child != file) child.delete()
            } else {
                bytes += file.length()
                files++
                file.delete()
            }
        }
        context.cacheDir.listFiles().orEmpty().forEach(::take)
        context.externalCacheDir?.listFiles().orEmpty().forEach(::take)
        runCatching { android.webkit.WebView(context).clearCache(true) }
        return "$files fichier(s) de cache, ${formatBytes(bytes)}. Les vidéos téléchargées ne sont pas touchées."
    }

    fun clearIncompleteDownloads(context: Context): String {
        val root = File(context.getExternalFilesDir(null), "EndlessSea")
        val parts = root.walkTopDown().filter { it.isFile && it.name.endsWith(".part") }.toList()
        var bytes = 0L
        parts.forEach {
            bytes += it.length()
            it.delete()
        }
        return if (parts.isEmpty()) "Aucun téléchargement incomplet."
        else "${parts.size} fichier(s) incomplet(s) supprimé(s), ${formatBytes(bytes)}."
    }

    private fun formatBytes(value: Long): String {
        val units = listOf("o", "Ko", "Mo", "Go")
        var amount = value.toDouble()
        var unit = 0
        while (amount >= 1024 && unit < units.lastIndex) {
            amount /= 1024
            unit++
        }
        return if (unit == 0) "$value o" else "%.1f %s".format(amount, units[unit])
    }
}
