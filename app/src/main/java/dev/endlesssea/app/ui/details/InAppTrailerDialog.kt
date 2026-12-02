package dev.endlesssea.app.ui.details

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/** Lecture de la bande-annonce dans une fenêtre de la fiche, pas dans un écran à part. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun InAppTrailerDialog(url: String, onDismiss: () -> Unit) {
    val embed = remember(url) { TrailerUrls.embed(url) }
    val direct = remember(url) { TrailerUrls.isDirect(url) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            shape = RoundedCornerShape(18.dp),
            color = Color.Black,
        ) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        dev.endlesssea.app.i18n.t("Bande-annonce"),
                        color = Color.White,
                        modifier = Modifier.weight(1f).padding(start = 14.dp),
                        maxLines = 1,
                        softWrap = false,
                    )
                    TextButton(onClick = onDismiss) { Text(dev.endlesssea.app.i18n.t("Fermer")) }
                }
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
                    if (direct) {
                        DirectTrailerPlayer(url)
                    } else {
                        EmbedTrailerView(if (embed != null) embed else url, embed != null)
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun DirectTrailerPlayer(url: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply { this.player = player }
        },
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
    )
}

@Composable
private fun EmbedTrailerView(url: String, embedded: Boolean) {
    val web = remember { arrayOfNulls<WebView>(1) }
    DisposableEffect(url) {
        onDispose {
            web[0]?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            web[0] = null
        }
    }
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                web[0] = this
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                setBackgroundColor(android.graphics.Color.BLACK)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val target = request.url?.toString().orEmpty()
                        return target.startsWith("intent:") || target.startsWith("market:") || target.startsWith("vnd.")
                    }
                }
                if (embedded) {
                    loadDataWithBaseURL(TrailerUrls.embedBase(url), TrailerUrls.embedDocument(url), "text/html", "utf-8", null)
                } else {
                    loadUrl(url)
                }
            }
        },
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
    )
}
