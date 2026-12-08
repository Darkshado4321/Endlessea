package dev.endlesssea.app.downloads

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream

/**
 * Résolveur headless basé sur un WebView hors écran pour capturer les flux vidéo réels
 * (.m3u8, .mpd, .mp4, .mkv, .webm) émis par des lecteurs JS/Cloudflare/embed difficiles.
 */
object HeadlessStreamSniffer {

    data class SniffedStream(
        val url: String,
        val streamKind: String,
        val headers: Map<String, String>,
    )

    private const val SNIFF_TIMEOUT_MS = 12_000L
    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val blockedAdHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "popads.net",
        "popcash.net",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.net",
        "adnxs.com",
        "propellerads.com",
        "mc.yandex.ru",
    )

    private val ignoredExtensions = setOf(
        "js", "css", "png", "jpg", "jpeg", "gif", "webp", "svg", "ico",
        "woff", "woff2", "ttf", "vtt", "srt", "ass", "json", "map",
    )

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun sniff(
        context: Context,
        pageUrl: String,
        initialHeaders: Map<String, String> = emptyMap(),
        timeoutMs: Long = SNIFF_TIMEOUT_MS,
    ): SniffedStream? {
        if (!pageUrl.startsWith("http://", true) && !pageUrl.startsWith("https://", true)) {
            return null
        }
        val deferred = CompletableDeferred<SniffedStream?>()
        var webView: WebView? = null
        return try {
            withContext(Dispatchers.Main) {
                val view = WebView(context.applicationContext)
                webView = view
                val settings: WebSettings = view.settings
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.loadsImagesAutomatically = false
                settings.blockNetworkImage = true
                settings.userAgentString = initialHeaders.entries
                    .firstOrNull { it.key.equals("User-Agent", true) }
                    ?.value
                    ?.takeIf { it.isNotBlank() }
                    ?: BROWSER_USER_AGENT

                val effectiveUa = settings.userAgentString ?: BROWSER_USER_AGENT
                val cookieManager = runCatching { CookieManager.getInstance() }.getOrNull()
                runCatching { cookieManager?.setAcceptCookie(true) }

                view.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString() ?: return null
                        if (isBlockedAdHost(reqUrl)) {
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                        detectStreamKind(reqUrl)?.let { kind ->
                            if (!deferred.isCompleted) {
                                val cookies = runCatching { cookieManager?.getCookie(reqUrl) }.getOrNull().orEmpty()
                                val origin = originOf(pageUrl)
                                val headers = buildMap {
                                    putAll(initialHeaders)
                                    put("User-Agent", effectiveUa)
                                    putIfAbsent("Referer", pageUrl)
                                    if (origin != null) putIfAbsent("Origin", origin)
                                    if (cookies.isNotBlank()) put("Cookie", cookies)
                                }
                                deferred.complete(SniffedStream(reqUrl, kind, headers))
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (deferred.isCompleted) return
                        view?.evaluateJavascript(
                            """
                            (function() {
                              try {
                                var vids = document.querySelectorAll('video, video source');
                                for (var i = 0; i < vids.length; i++) {
                                  var s = vids[i].currentSrc || vids[i].src;
                                  if (s && s.indexOf('http') === 0) return s;
                                }
                                var btn = document.querySelector('[class*="play"], [id*="play"], button, .vjs-big-play-button, .jw-display-icon-container');
                                if (btn) btn.click();
                              } catch (e) {}
                              return '';
                            })();
                            """.trimIndent(),
                        ) { raw ->
                            val clean = raw?.trim()?.trim('"').orEmpty()
                            val kind = detectStreamKind(clean)
                            if (kind != null && !deferred.isCompleted) {
                                val cookies = runCatching { cookieManager?.getCookie(clean) }.getOrNull().orEmpty()
                                val origin = originOf(pageUrl)
                                val headers = buildMap {
                                    putAll(initialHeaders)
                                    put("User-Agent", effectiveUa)
                                    putIfAbsent("Referer", pageUrl)
                                    if (origin != null) putIfAbsent("Origin", origin)
                                    if (cookies.isNotBlank()) put("Cookie", cookies)
                                }
                                deferred.complete(SniffedStream(clean, kind, headers))
                            }
                        }
                    }
                }

                view.loadUrl(pageUrl, initialHeaders)
            }
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } catch (_: Throwable) {
            null
        } finally {
            withContext(NonCancellable + Dispatchers.Main) {
                runCatching {
                    webView?.stopLoading()
                    webView?.clearHistory()
                    webView?.removeAllViews()
                    webView?.destroy()
                }
            }
        }
    }

    internal fun detectStreamKind(rawUrl: String): String? {
        if (!rawUrl.startsWith("http://", true) && !rawUrl.startsWith("https://", true)) return null
        val lower = rawUrl.lowercase()
        val path = lower.substringBefore('?').substringBefore('#')
        val ext = path.substringAfterLast('.', "")
        if (ext in ignoredExtensions) return null
        if (lower.contains("vast") || lower.contains("doubleclick") || lower.contains("preroll")) return null
        return when {
            path.endsWith(".m3u8") || lower.contains("format=m3u8") || lower.contains("mime=application/x-mpegurl") -> "HLS"
            path.endsWith(".mpd") || lower.contains("format=mpd") || lower.contains("mime=application/dash+xml") -> "DASH"
            path.endsWith(".mp4") || path.endsWith(".mkv") || path.endsWith(".webm") ||
                path.endsWith(".m4v") || path.endsWith(".mov") ||
                lower.contains("mime=video%2f") || lower.contains("mime=video/") -> "DIRECT_FILE"
            else -> null
        }
    }

    private fun isBlockedAdHost(rawUrl: String): Boolean {
        val host = runCatching { Uri.parse(rawUrl).host?.lowercase().orEmpty() }.getOrDefault("")
        if (host.isBlank()) return false
        return blockedAdHosts.any { ad -> host == ad || host.endsWith(".$ad") }
    }

    private fun originOf(url: String): String? = runCatching {
        val uri = Uri.parse(url)
        val scheme = uri.scheme ?: return@runCatching null
        val host = uri.host ?: return@runCatching null
        "$scheme://$host"
    }.getOrNull()
}
