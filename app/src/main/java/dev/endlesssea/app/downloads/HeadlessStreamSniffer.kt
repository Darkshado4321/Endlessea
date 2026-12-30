package dev.endlesssea.app.downloads

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.core.net.HttpClients
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.util.Collections

/**
 * Résolveur headless basé sur un WebView hors écran pour capturer les flux vidéo réels
 * (.m3u8,.mpd,.mp4,.mkv,.webm) émis par des lecteurs JS/Cloudflare/embed difficiles.
 *
 * Améliorations principales :
 * - Bouclier anti-popups / redirections publicitaires (`shouldOverrideUrlLoading` + `window.open` neutralisé).
 * - Filtrage des clips promotionnels, bumpers, teasers et annonces VAST/preroll.
 * - Priorisation intelligente : attend brièvement qu'une playlist HLS/DASH arrive si un MP4 générique est vu en premier.
 * - Sondes JS multi-passages (JWPlayer, Video.js, Clappr, Plyr, `<video>`, XHR/fetch interceptés, auto-play et iframes imbriquées).
 * - Protection contre l'arrêt du processus de rendu (`onRenderProcessGone`) pour éviter tout crash.
 */
object HeadlessStreamSniffer {

    data class SniffedStream(
        val url: String,
        val streamKind: String,
        val headers: Map<String, String>,
    )

    private const val SNIFF_TIMEOUT_MS = 14_000L
    private const val MAX_CANDIDATES = 64
    private const val MAX_CANDIDATE_URL_CHARS = 4_096
    private const val HLS_UPGRADE_GRACE_MS = 450L
    private const val MAX_NESTED_IFRAME_HOPS = 2
    private val webViewSemaphore = Semaphore(permits = 1)

    private val blockedAdHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "googletagmanager.com",
        "google-analytics.com",
        "connect.facebook.net",
        "popads.net",
        "popcash.net",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.net",
        "adnxs.com",
        "propellerads.com",
        "adsterra.com",
        "hilltopads.net",
        "monetag.com",
        "onclickads.net",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "criteo.com",
        "pubmatic.com",
        "openx.net",
        "rubiconproject.com",
        "histats.com",
        "clarity.ms",
        "mc.yandex.ru",
        "yandex.ru",
    )

    private val ignoredExtensions = setOf(
        "js", "css", "png", "jpg", "jpeg", "gif", "webp", "svg", "ico",
        "woff", "woff2", "ttf", "otf", "eot", "vtt", "srt", "ass", "ssa",
        "json", "map", "xml", "txt", "wasm", "ts", "m4s",
    )

    private val decoyKeywords = listOf(
        "vast", "doubleclick", "preroll", "midroll", "postroll",
        "/ads/", "/ad/", "ad_break", "adserver", "advert",
        "banner", "promo", "bumper", "blank.mp4", "empty.mp4",
        "thumbnail", "thumb_", "preview", "sprite",
    )

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun sniff(
        context: Context,
        pageUrl: String,
        initialHeaders: Map<String, String> = emptyMap(),
        timeoutMs: Long = SNIFF_TIMEOUT_MS,
    ): SniffedStream? {
        if (!isHttpUrl(pageUrl)) return null
        return webViewSemaphore.withPermit {
            // Délai borné quel que soit l'appelant.
            sniffSingleInstance(context, pageUrl, initialHeaders, timeoutMs.coerceIn(1_000L, 30_000L))
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun sniffSingleInstance(
        context: Context,
        pageUrl: String,
        initialHeaders: Map<String, String>,
        timeoutMs: Long,
    ): SniffedStream? {

        val deferred = CompletableDeferred<SniffedStream?>()
        var webView: WebView? = null
        val mainHandler = Handler(Looper.getMainLooper())
        val captured = Collections.synchronizedList(mutableListOf<SniffedStream>())
        val seenUrls = Collections.synchronizedSet(HashSet<String>())
        var nestedHops = 0
        var delayedFinalizePosted = false
        val scheduledRunnables = mutableListOf<Runnable>()

        fun finalizeBest() {
            val winner = chooseBestStream(captured.toList())
            if (winner != null && !deferred.isCompleted) {
                deferred.complete(winner)
            }
        }

        fun recordCandidate(
            candidateUrl: String,
            effectivePageUrl: String,
            effectiveUa: String,
            cookieManager: CookieManager?,
        ) {
            if (deferred.isCompleted) return
            // Une page hostile peut générer des URL en boucle : plafond
            // de candidats et de longueur, sinon mémoire sans borne.
            if (captured.size >= MAX_CANDIDATES || candidateUrl.length > MAX_CANDIDATE_URL_CHARS) return
            val kind = detectStreamKind(candidateUrl) ?: return
            if (!seenUrls.add(candidateUrl)) return
            val cookies = runCatching { cookieManager?.getCookie(candidateUrl) }.getOrNull().orEmpty()
            val headers = buildResultHeaders(
                pageUrl = effectivePageUrl,
                initialHeaders = initialHeaders,
                effectiveUserAgent = effectiveUa,
                cookies = cookies,
            )
            val entry = SniffedStream(url = candidateUrl, streamKind = kind, headers = headers)
            captured += entry

            if (kind == "HLS" || kind == "DASH") {
                deferred.complete(entry)
            } else if (!delayedFinalizePosted) {
                delayedFinalizePosted = true
                val r = Runnable { finalizeBest() }
                scheduledRunnables += r
                mainHandler.postDelayed(r, HLS_UPGRADE_GRACE_MS)
            }
        }

        return try {
            withContext(Dispatchers.Main) {
                val view = WebView(context.applicationContext)
                webView = view
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val isLowRamOrLegacy = (am?.isLowRamDevice == true) || Build.VERSION.SDK_INT <= Build.VERSION_CODES.O_MR1
                val settings: WebSettings = view.settings
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                // §sécurité : désactivation explicite de l'accès fichier/contenu
                // (anciennes valeurs par défaut = true). La page analysée est
                // un site tiers ; elle n'a rien à lire sur l'appareil.
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = false
                settings.mediaPlaybackRequiresUserGesture = false
                settings.loadsImagesAutomatically = false
                settings.blockNetworkImage = true
                settings.setSupportMultipleWindows(false)
                settings.javaScriptCanOpenWindowsAutomatically = false
                @Suppress("DEPRECATION")
                settings.setGeolocationEnabled(false)
                settings.cacheMode = if (isLowRamOrLegacy) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                val customUa = initialHeaders.entries
                    .firstOrNull { it.key.equals("User-Agent", true) }
                    ?.value
                    ?.takeIf { it.isNotBlank() }
                    ?: HttpClients.USER_AGENT
                settings.userAgentString = customUa

                val cookieManager = runCatching { CookieManager.getInstance() }.getOrNull()
                runCatching {
                    cookieManager?.setAcceptCookie(true)
                    cookieManager?.setAcceptThirdPartyCookies(view, true)
                }

                var currentPageUrl = pageUrl

                fun runDomAndPlayerProbe(targetView: WebView?) {
                    if (deferred.isCompleted || targetView == null) return
                    targetView.evaluateJavascript(PLAYER_PROBE_JS) { raw ->
                        if (deferred.isCompleted || raw.isNullOrBlank() || raw == "null") return@evaluateJavascript
                        val parsed = parseProbeResult(raw)
                        for (streamUrl in parsed.streams) {
                            recordCandidate(streamUrl, currentPageUrl, customUa, cookieManager)
                        }
                        if (!deferred.isCompleted && nestedHops < MAX_NESTED_IFRAME_HOPS) {
                            val iframeUrl = parsed.iframeUrl
                            if (!iframeUrl.isNullOrBlank() && isHttpUrl(iframeUrl) && !isBlockedAdHost(iframeUrl) && iframeUrl != currentPageUrl) {
                                nestedHops++
                                val prevReferer = currentPageUrl
                                currentPageUrl = iframeUrl
                                val hopHeaders = buildMap {
                                    putAll(initialHeaders)
                                    put("Referer", prevReferer)
                                }
                                targetView.loadUrl(iframeUrl, hopHeaders)
                            }
                        }
                    }
                }

                view.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val target = request?.url?.toString() ?: return true
                        if (!isHttpUrl(target)) return true
                        if (isBlockedAdHost(target)) return true
                        detectStreamKind(target)?.let {
                            recordCandidate(target, currentPageUrl, customUa, cookieManager)
                            return true
                        }
                        // Block popup-window style cross-domain ad redirects from top-level clicks
                        val isTopFrame = request.isForMainFrame
                        if (isTopFrame && !isLikelySameHostOrRedirect(currentPageUrl, target)) {
                            return true
                        }
                        return false
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString() ?: return null
                        if (isBlockedAdHost(reqUrl)) {
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                        if (detectStreamKind(reqUrl) != null) {
                            val reqReferer = request.requestHeaders?.entries
                                ?.firstOrNull { it.key.equals("Referer", true) }
                                ?.value
                                ?: currentPageUrl
                            recordCandidate(reqUrl, reqReferer, customUa, cookieManager)
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        if (!url.isNullOrBlank() && isHttpUrl(url)) {
                            currentPageUrl = url
                        }
                        view?.evaluateJavascript(NETWORK_HOOK_JS, null)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (!url.isNullOrBlank() && isHttpUrl(url)) {
                            currentPageUrl = url
                        }
                        if (deferred.isCompleted) return
                        view?.evaluateJavascript(NETWORK_HOOK_JS, null)
                        runDomAndPlayerProbe(view)
                        for (delayMs in longArrayOf(900L, 2_200L)) {
                            val r = Runnable { runDomAndPlayerProbe(view) }
                            scheduledRunnables += r
                            mainHandler.postDelayed(r, delayMs)
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?,
                    ): Boolean {
                        EsLog.e("Sniffer", "HeadlessStreamSniffer", "WebView renderer crash récupéré", recoverable = true)
                        if (!deferred.isCompleted) {
                            deferred.complete(chooseBestStream(captured.toList()))
                        }
                        return true
                    }
                }

                view.loadUrl(pageUrl, initialHeaders)
            }
            val resolved = withTimeoutOrNull(timeoutMs) { deferred.await() } ?: chooseBestStream(captured.toList())
            if (resolved == null) {
                // Hôte seulement : le chemin peut porter un jeton.
                EsLog.w("Sniffer", "HeadlessStreamSniffer", "Aucun flux détecté (timeout ou embed vide)", safeLogUrl(pageUrl))
            }
            resolved
        } catch (t: Throwable) {
            EsLog.e("Sniffer", "HeadlessStreamSniffer", "Sniffing échoué", t.javaClass.simpleName, recoverable = true)
            chooseBestStream(captured.toList())
        } finally {
            withContext(NonCancellable + Dispatchers.Main) {
                scheduledRunnables.forEach { mainHandler.removeCallbacks(it) }
                runCatching {
                    webView?.stopLoading()
                    webView?.loadUrl("about:blank")
                    webView?.clearHistory()
                    webView?.clearCache(true)
                    webView?.removeAllViews()
                    webView?.destroy()
                    webView = null
                }
            }
        }
    }

    internal data class ProbeOutput(
        val streams: List<String> = emptyList(),
        val iframeUrl: String? = null,
    )

    internal fun parseProbeResult(rawEvalResult: String): ProbeOutput {
        // evaluateJavascript wraps string responses as JSON-encoded string or JSON object
        val unquoted = rawEvalResult.trim().let { raw ->
            if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length >= 2) {
                runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull() ?: raw
            } else {
                raw
            }
        }
        return runCatching {
            val obj = org.json.JSONObject(unquoted)
            val arr: JSONArray? = obj.optJSONArray("streams")
            val streams = buildList {
                if (arr != null) {
                    for (i in 0 until minOf(arr.length(), MAX_CANDIDATES)) {
                        val item = arr.optString(i).trim()
                        if (item.length <= MAX_CANDIDATE_URL_CHARS && isHttpUrl(item)) add(item)
                    }
                }
            }
            val iframe = obj.optString("iframe").trim().takeIf { isHttpUrl(it) }
            ProbeOutput(streams = streams.distinct(), iframeUrl = iframe)
        }.getOrDefault(ProbeOutput())
    }

    internal fun chooseBestStream(candidates: List<SniffedStream>): SniffedStream? {
        if (candidates.isEmpty()) return null
        return candidates.maxByOrNull { stream ->
            when (stream.streamKind) {
                "HLS" -> if ("master" in stream.url.lowercase()) 400 else 300
                "DASH" -> 250
                else -> 100
            }
        }
    }

    internal fun buildResultHeaders(
        pageUrl: String,
        initialHeaders: Map<String, String>,
        effectiveUserAgent: String,
        cookies: String,
    ): Map<String, String> {
        val origin = originOf(pageUrl)
        return buildMap {
            putAll(initialHeaders)
            put("User-Agent", effectiveUserAgent)
            if (keys.none { it.equals("Referer", true) }) {
                put("Referer", pageUrl)
            }
            if (origin != null && keys.none { it.equals("Origin", true) }) {
                put("Origin", origin)
            }
            if (cookies.isNotBlank()) {
                put("Cookie", cookies)
            }
        }
    }

    internal fun detectStreamKind(rawUrl: String): String? {
        if (!isHttpUrl(rawUrl)) return null
        val lower = rawUrl.lowercase()
        val path = lower.substringBefore('?').substringBefore('#')
        val ext = path.substringAfterLast('.', "")
        if (ext in ignoredExtensions) return null
        if (decoyKeywords.any { it in lower }) return null
        return when {
            path.endsWith(".m3u8") ||
                lower.contains("format=m3u8") ||
                lower.contains("mime=application/x-mpegurl") ||
                lower.contains("mime=application/vnd.apple.mpegurl") -> "HLS"
            path.endsWith(".mpd") ||
                lower.contains("format=mpd") ||
                lower.contains("mime=application/dash+xml") -> "DASH"
            path.endsWith(".mp4") ||
                path.endsWith(".mkv") ||
                path.endsWith(".webm") ||
                path.endsWith(".m4v") ||
                path.endsWith(".mov") ||
                lower.contains("mime=video%2f") ||
                lower.contains("mime=video/") -> "DIRECT_FILE"
            else -> null
        }
    }

    internal fun isBlockedAdHost(rawUrl: String): Boolean {
        val host = extractHost(rawUrl) ?: return false
        return blockedAdHosts.any { ad -> host == ad || host.endsWith(".$ad") }
    }

    internal fun isLikelySameHostOrRedirect(currentPageUrl: String, targetUrl: String): Boolean {
        val cur = extractHost(currentPageUrl) ?: return true
        val tgt = extractHost(targetUrl) ?: return true
        return cur == tgt || cur.endsWith(".$tgt") || tgt.endsWith(".$cur") ||
            baseDomain(cur) == baseDomain(tgt)
    }

    private fun extractHost(rawUrl: String): String? = runCatching {
        Uri.parse(rawUrl).host?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
    }.getOrNull() ?: runCatching {
        java.net.URI(rawUrl).host?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun baseDomain(host: String): String {
        val parts = host.split('.')
        return if (parts.size >= 2) parts.takeLast(2).joinToString(".") else host
    }

    private fun originOf(url: String): String? = runCatching {
        val uri = java.net.URI(url)
        val scheme = uri.scheme ?: return@runCatching null
        val host = uri.host ?: return@runCatching null
        "$scheme://$host"
    }.getOrNull()

    private fun safeLogUrl(url: String): String = runCatching {
        val parsed = android.net.Uri.parse(url)
        val host = parsed.host.orEmpty()
        if (host.isBlank()) "adresse distante" else parsed.scheme.orEmpty() + "://" + host
    }.getOrDefault("adresse distante")

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("http://", true) || url.startsWith("https://", true)

    private const val NETWORK_HOOK_JS = """
        (function() {
          if (window.__esHooked) return;
          window.__esHooked = true;
          window.__esCaptured = [];
          window.open = function() { return null; };
          function rec(u) {
            if (typeof u === 'string' && (u.indexOf('http') === 0 || u.indexOf('//') === 0)) {
              if (u.indexOf('.m3u8') !== -1 || u.indexOf('.mpd') !== -1 || u.indexOf('.mp4') !== -1 || u.indexOf('.webm') !== -1) {
                window.__esCaptured.push(u.indexOf('//') === 0 ? (location.protocol + u) : u);
              }
            }
          }
          try {
            var origFetch = window.fetch;
            if (typeof origFetch === 'function') {
              window.fetch = function(input) {
                try { rec(typeof input === 'string' ? input : (input && input.url)); } catch (e) {}
                return origFetch.apply(this, arguments);
              };
            }
          } catch (e) {}
          try {
            var origOpen = XMLHttpRequest.prototype.open;
            XMLHttpRequest.prototype.open = function(method, url) {
              try { rec(url); } catch (e) {}
              return origOpen.apply(this, arguments);
            };
          } catch (e) {}
        })();
    """

    private const val PLAYER_PROBE_JS = """
        (function() {
          var out = [];
          function add(u) {
            if (!u || typeof u !== 'string') return;
            var s = u.trim();
            if (s.indexOf('//') === 0) s = location.protocol + s;
            if (s.indexOf('http://') === 0 || s.indexOf('https://') === 0) out.push(s);
          }
          try {
            if (Array.isArray(window.__esCaptured)) {
              for (var k = 0; k < window.__esCaptured.length; k++) add(window.__esCaptured[k]);
            }
            var vids = document.querySelectorAll('video, video source, source');
            for (var i = 0; i < vids.length; i++) {
              add(vids[i].currentSrc || vids[i].src || vids[i].getAttribute('src'));
            }
            if (typeof window.jwplayer === 'function') {
              var pl = window.jwplayer().getPlaylist && window.jwplayer().getPlaylist();
              if (Array.isArray(pl)) {
                pl.forEach(function(item) {
                  if (item && item.file) add(item.file);
                  if (item && Array.isArray(item.sources)) item.sources.forEach(function(s){ if (s && s.file) add(s.file); });
                });
              }
            }
            if (window.videojs && typeof window.videojs.getPlayers === 'function') {
              var players = window.videojs.getPlayers();
              for (var p in players) {
                if (players[p] && typeof players[p].currentSrc === 'function') add(players[p].currentSrc());
              }
            }
            var btn = document.querySelector('.vjs-big-play-button, .jw-display-icon-container, .plyr__control--overlaid, [aria-label*="play" i], [class*="play-btn" i], [class*="play" i], [id*="play" i]');
            if (btn && typeof btn.click === 'function') btn.click();
          } catch (e) {}
          var iframeUrl = '';
          try {
            var iframes = document.querySelectorAll('iframe[src]');
            for (var j = 0; j < iframes.length; j++) {
              var src = iframes[j].src || iframes[j].getAttribute('src') || '';
              if (src && src.indexOf('http') === 0 && src.indexOf('google') === -1 && src.indexOf('facebook') === -1 && src.indexOf('captcha') === -1) {
                iframeUrl = src;
                break;
              }
            }
          } catch (e) {}
          return JSON.stringify({ streams: out, iframe: iframeUrl });
        })();
    """
}
