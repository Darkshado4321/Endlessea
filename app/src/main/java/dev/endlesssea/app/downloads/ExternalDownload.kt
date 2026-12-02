package dev.endlesssea.app.downloads

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment

/** Téléchargement par le gestionnaire du système, ou ouverture dans une autre application. */
object ExternalDownload {
    fun canHandle(url: String): Boolean = url.startsWith("http://") || url.startsWith("https://")

    fun system(context: Context, url: String, name: String, headers: Map<String, String> = emptyMap()): Boolean {
        if (!canHandle(url)) return false
        return runCatching {
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(name.ifBlank { "Vidéo" })
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, safeName(name))
            headers.forEach { (key, value) ->
                if (key.isNotBlank() && value.isNotBlank() && !key.equals("host", true)) {
                    request.addRequestHeader(key, value)
                }
            }
            manager.enqueue(request)
            true
        }.getOrDefault(false)
    }

    fun openElsewhere(context: Context, url: String): Boolean {
        if (!canHandle(url)) return false
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        }.getOrDefault(false)
    }

    private fun safeName(name: String): String {
        val cleaned = name.replace(Regex("""[^\w.\- ]"""), "_").take(80).ifBlank { "video" }
        return if (cleaned.contains('.')) cleaned else "$cleaned.mp4"
    }
}
