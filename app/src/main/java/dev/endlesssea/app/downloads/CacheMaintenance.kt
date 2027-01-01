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

    /**
     * §max13d audit : sans la liste des tâches actives, impossible de
     * distinguer un.part orphelin d'une pause reprenable. L'ancien
     * appel avec ensemble vide supprimait TOUTES les reprises en pause.
     * On refuse donc ici ; le nettoyage sûr vit dans l'écran
     * Téléchargements, qui fournit les noms actifs (tidy/tidyTempFiles).
     */
    fun clearIncompleteDownloads(context: Context): String =
        "Nettoyage non lancé ici : il supprimerait aussi les " +
            "téléchargements en pause reprenables. Utilise le nettoyage " +
            "de l'écran Téléchargements, qui protège les tâches actives."

    fun clearOrphanIncompleteDownloads(context: Context, activeFileNames: Set<String>): String {
        val normalizedActive = activeFileNames
            .flatMap { name -> listOf(name, name.removeSuffix(".part"), "${name.removeSuffix(".part")}.part") }
            .toSet()
        val roots = listOfNotNull(
            File(context.filesDir, ".tmp"),
            context.getExternalFilesDir(null)?.let { File(it, "EndlessSea") },
        )
        var bytes = 0L
        var removed = 0
        roots.filter { it.exists() }.forEach { root ->
            root.walkTopDown().filter { it.isFile && it.name.endsWith(".part") }.forEach { file ->
                if (file.name !in normalizedActive && file.name.removeSuffix(".part") !in normalizedActive) {
                    bytes += file.length()
                    if (file.delete()) removed++
                }
            }
        }
        return if (removed == 0) "Aucun fichier temporaire orphelin."
        else "$removed fichier(s) temporaire(s) supprimé(s) · ${formatBytes(bytes)} libérés."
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
