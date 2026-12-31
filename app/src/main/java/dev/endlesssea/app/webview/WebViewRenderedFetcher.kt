package dev.endlesssea.app.webview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.extensions.api.EsRequest
import dev.endlesssea.extensions.api.EsResponse
import dev.endlesssea.extensions.api.RenderedFetcher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray

/** Bounded, disposable WebView renderer exposed to JavaScript extensions. */
class WebViewRenderedFetcher(
    context: Context,
    private val userAgent: String,
) : RenderedFetcher {
    private val appContext = context.applicationContext
    private val renderer = Semaphore(1)

    override suspend fun render(request: EsRequest, waitMs: Long): EsResponse? {
        if (request.method != EsRequest.Method.GET || !request.url.isHttpUrl()) return null
        return renderer.withPermit { renderOnce(request, waitMs.coerceIn(MIN_WAIT_MS, MAX_WAIT_MS)) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun renderOnce(request: EsRequest, waitMs: Long): EsResponse? {
        val result = CompletableDeferred<EsResponse?>()
        var view: WebView? = null
        var finalUrl = request.url
        var statusCode = 200
        var extractionScheduled = false

        fun complete(response: EsResponse?) {
            if (!result.isCompleted) result.complete(response)
        }

        return try {
            withContext(Dispatchers.Main.immediate) {
                val cookieManager = CookieManager.getInstance().apply { setAcceptCookie(true) }
                view = WebView(appContext).also { webView ->
                    val settings: WebSettings = webView.settings
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    @Suppress("DEPRECATION")
                    settings.allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    settings.allowUniversalAccessFromFileURLs = false
                    settings.loadsImagesAutomatically = false
                    settings.blockNetworkImage = true
                    settings.mediaPlaybackRequiresUserGesture = true
                    settings.userAgentString = userAgent
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        cookieManager.setAcceptThirdPartyCookies(webView, true)
                    }
                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                            url?.takeIf { it.isHttpUrl() }?.let { finalUrl = it }
                        }

                        override fun onPageFinished(v: WebView?, url: String?) {
                            url?.takeIf { it.isHttpUrl() }?.let { finalUrl = it }
                            if (extractionScheduled) return
                            extractionScheduled = true
                            v?.postDelayed({
                                v.evaluateJavascript(READ_DOM_JS) { raw ->
                                    val html = decodeJavascriptString(raw).take(MAX_DOM_CHARS)
                                    val cookies = runCatching { cookieManager.getCookie(finalUrl) }.getOrNull().orEmpty()
                                    complete(
                                        EsResponse(
                                            code = statusCode,
                                            body = html,
                                            headers = if (cookies.isBlank()) emptyMap() else mapOf("cookie" to cookies),
                                            finalUrl = finalUrl,
                                        ),
                                    )
                                }
                            }, waitMs)
                        }

                        override fun onReceivedHttpError(
                            v: WebView?,
                            request: WebResourceRequest?,
                            response: WebResourceResponse?,
                        ) {
                            if (request?.isForMainFrame == true) statusCode = response?.statusCode ?: statusCode
                        }

                        override fun onRenderProcessGone(v: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                            EsLog.e(
                                "RenderedFetch",
                                "WebView",
                                "Processus WebView interrompu",
                                "crash=${detail?.didCrash() == true}",
                                recoverable = true,
                            )
                            complete(null)
                            return true
                        }
                    }
                    webView.loadUrl(request.url, request.headers)
                }
            }
            withTimeoutOrNull(waitMs + TIMEOUT_MARGIN_MS) { result.await() }
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            EsLog.e(
                "RenderedFetch",
                "WebView",
                "Échec du rendu ${request.url.take(80)}",
                error.javaClass.simpleName,
                recoverable = true,
            )
            null
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                runCatching {
                    view?.stopLoading()
                    view?.webViewClient = WebViewClient()
                    view?.destroy()
                }
                view = null
            }
        }
    }

    private fun decodeJavascriptString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching { JSONArray("[$raw]").getString(0) }.getOrDefault("")
    }

    private fun String.isHttpUrl(): Boolean = startsWith("https://", true) || startsWith("http://", true)

    private companion object {
        const val MIN_WAIT_MS = 500L
        const val MAX_WAIT_MS = 15_000L
        const val TIMEOUT_MARGIN_MS = 7_000L
        const val MAX_DOM_CHARS = 4_000_000
        const val READ_DOM_JS =
            "(function(){try{return document.documentElement.outerHTML||''}catch(e){return ''}})()"
    }
}
