package dev.endlesssea.extensions.loader.captcha

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.net.http.SslError
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.extensions.api.captcha.CaptchaContract

/**
 * Écran de vérification interactive (spec §3, docs/en/05 §4).
 *
 * Durcissements :
 *  - délai maximal par chargement (timeout 25 s) avec panneau « Réessayer » ;
 *  - détection des pages blanches/vides (évite de conclure `RESULT_SOLVED` sur une page vide) ;
 *  - préservation de l'état WebView lors d'une rotation d'écran (`onSaveInstanceState` + `configChanges`) ;
 *  - erreurs SSL : jamais ignorées d'office — dialogue explicite Annuler (défaut) / Continuer.
 */
class CaptchaActivity : Activity() {

    private var webView: WebView? = null
    private var progressBar: ProgressBar? = null
    private var errorPanel: View? = null
    private var errorText: TextView? = null
    private var retryButton: Button? = null
    private var pageUrl: String = ""
    private var requestHeaders: Map<String, String> = emptyMap()

    private val timeoutHandler = Handler(Looper.getMainLooper())
    private var activeLoadToken = 0
    private val timeoutRunnable = Runnable {
        EsLog.e(
            "WebView",
            "Captcha",
            "Délai de chargement dépassé (${LOAD_TIMEOUT_MS / 1000} s)",
            details = "hôte=${hostOf(pageUrl)}",
        )
        showError(
            "La page met trop de temps à répondre (timeout).\n\n" +
                "Vérifie ta connexion et appuie sur Réessayer.",
        )
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pageUrl = savedInstanceState?.getString(KEY_PAGE_URL)
            ?: intent.getStringExtra(CaptchaContract.EXTRA_PAGE_URL).orEmpty()
        requestHeaders = runCatching {
            val json = org.json.JSONObject(
                intent.getStringExtra(CaptchaContract.EXTRA_HEADERS_JSON).orEmpty().ifBlank { "{}" },
            )
            val rawHeaders = json.keys().asSequence().associateWith { key -> json.optString(key) }
                .filterValues { it.isNotBlank() }
                // Jamais de cookie/authorization transmis à la page de défi :
                // elle peut rediriger vers un tiers.
                .filterKeys {
                    !it.equals("Cookie", true) && !it.equals("User-Agent", true) &&
                        !it.equals("Authorization", true)
                }
            dev.endlesssea.extensions.api.captcha.CaptchaChallenge
                .sanitized(pageUrl, rawHeaders).headers
        }.getOrDefault(emptyMap())

        // §chantier-E : l'URL vient d'une extension. Seuls http(s) sont
        // chargeables — file:// ou javascript : n'ont rien à faire ici.
        if (!pageUrl.startsWith("https://", true) && !pageUrl.startsWith("http://", true)) {
            EsLog.e("WebView", "Captcha", "URL de vérification refusée (schéma non http(s))", "annulé")
            setResult(CaptchaContract.RESULT_CANCELLED)
            finish()
            return
        }

        CookieManager.getInstance().setAcceptCookie(true)

        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = true
        }
        progressBar = progress
        val web = WebView(this)
        webView = web
        val errText = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT)
            textSize = 16f
            gravity = Gravity.CENTER
        }
        errorText = errText
        val retryBtn = Button(this).apply {
            tag = "retry"
            text = "Réessayer"
            setOnClickListener {
                errorPanel?.visibility = View.GONE
                web.visibility = View.VISIBLE
                startLoad(pageUrl)
            }
        }
        retryButton = retryBtn
        val doneBtn = Button(this).apply {
            text = "✔ Terminé — retour à l'app"
            textSize = 14f
            setOnClickListener {
                CookieManager.getInstance().flush()
                setResult(CaptchaContract.RESULT_SOLVED)
                finish()
            }
        }
        val errPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            visibility = View.GONE
            addView(errText)
            addView(retryBtn)
        }
        errorPanel = errPanel
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(progress)
            addView(web, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(errPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(doneBtn)
        }

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = true
            userAgentString = dev.endlesssea.core.net.HttpClients.USER_AGENT
            // Durcissement : la page de défi est un site tiers.
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                val pb = progressBar ?: return
                if (newProgress in 1..99) {
                    pb.isIndeterminate = false
                    pb.progress = newProgress
                    pb.visibility = View.VISIBLE
                } else {
                    pb.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
                }
            }
        }
        web.webViewClient = object : WebViewClient() {

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                armTimeout()
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                cancelTimeout()
                if (url == "about:blank") {
                    showError("Page vide reçue (about:blank). Appuie sur Réessayer.")
                    return
                }
                val token = activeLoadToken
                view.evaluateJavascript(DOM_INSPECT_JS) { raw ->
                    if (token != activeLoadToken || isFinishing || isDestroyed) return@evaluateJavascript
                    val state = parseDomInspection(raw)
                    when {
                        state.isBlankPage -> {
                            EsLog.w("WebView", "Captcha", "Page vide détectée", "hôte=${hostOf(url)}")
                            showError("La page affichée est vide. Vérifie ta connexion puis appuie sur Réessayer.")
                        }
                        !state.hasChallenge -> {
                            CookieManager.getInstance().flush()
                            setResult(CaptchaContract.RESULT_SOLVED)
                            finish()
                        }
                    }
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame == true) {
                    cancelTimeout()
                    EsLog.e(
                        "WebView", "Captcha",
                        "Chargement échoué : ${error?.description ?: "?"}",
                        details = "hôte=${hostOf(request.url.toString())}",
                    )
                    showError(
                        "La page n'a pas pu être chargée.\n\n${error?.description ?: "Erreur réseau inconnue"}\n\n" +
                            "Vérifie ta connexion puis réessaie — ou annule et choisis une autre source.",
                    )
                }
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler?, error: SslError?) {
                handler ?: return
                cancelTimeout()
                EsLog.e(
                    "WebView", "Captcha", "Erreur SSL : ${error?.primaryError ?: "?"}",
                    details = "hôte=${hostOf(error?.url?.toString().orEmpty())}",
                )
                AlertDialog.Builder(this@CaptchaActivity)
                    .setTitle("Certificat non fiable")
                    .setMessage(
                        "La connexion vers cette source ne peut pas être vérifiée " +
                            "(${error?.primaryError?.let { sslErrorName(it) } ?: "erreur SSL"}).\n\n" +
                            "Continuer uniquement si tu comprends le risque.",
                    )
                    .setNegativeButton("Annuler") { _, _ ->
                        handler.cancel()
                        showError("Connexion interrompue : le certificat du site n'est pas fiable.")
                        retryButton?.visibility = View.GONE
                    }
                    .setPositiveButton("Continuer") { _, _ ->
                        armTimeout()
                        handler.proceed()
                    }
                    .setCancelable(false)
                    .show()
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                cancelTimeout()
                EsLog.e("WebView", "Captcha", "Moteur WebView arrêté par le système", recoverable = true)
                showError("Le navigateur intégré a redémarré. Appuie sur Réessayer.")
                return true
            }
        }

        setContentView(root)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        if (savedInstanceState != null && web.restoreState(savedInstanceState) != null) {
            // État WebView restauré après changement de configuration / rotation
        } else if (pageUrl.startsWith("http")) {
            startLoad(pageUrl)
        } else {
            showError("Adresse de vérification invalide.")
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PAGE_URL, pageUrl)
        webView?.saveState(outState)
    }

    private fun startLoad(url: String) {
        retryButton?.visibility = View.VISIBLE
        armTimeout()
        webView?.loadUrl(url, requestHeaders)
    }

    private fun armTimeout() {
        cancelTimeout()
        activeLoadToken++
        timeoutHandler.postDelayed(timeoutRunnable, LOAD_TIMEOUT_MS)
    }

    private fun cancelTimeout() {
        timeoutHandler.removeCallbacks(timeoutRunnable)
    }

    private fun showError(message: String) {
        cancelTimeout()
        errorText?.text = message
        webView?.visibility = View.GONE
        progressBar?.visibility = View.GONE
        errorPanel?.visibility = View.VISIBLE
    }

    override fun onBackPressed() {
        webView?.takeIf { it.visibility == View.VISIBLE && it.canGoBack() }?.goBack() ?: run {
            setResult(CaptchaContract.RESULT_CANCELLED)
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        cancelTimeout()
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    internal data class DomInspection(
        val isBlankPage: Boolean,
        val hasChallenge: Boolean,
    )

    private fun hostOf(url: String): String =
        runCatching { java.net.URI(url).host }.getOrNull()?.lowercase() ?: "inconnu"

    companion object {
        private const val KEY_PAGE_URL = "es_captcha_page_url"
        private const val LOAD_TIMEOUT_MS = 25_000L

        private const val DOM_INSPECT_JS = """(function(){
            var active = !!document.querySelector(
              '.cf-turnstile, #challenge-form, [id*=captcha], [class*=captcha], iframe[src*=turnstile], iframe[src*=challenge]'
            );
            var bodyText = ((document.body && document.body.innerText) || '').trim();
            var title = (document.title || '').trim();
            var children = document.body ? document.body.children.length : 0;
            return JSON.stringify({
              challenge: active,
              text: (title + ' ' + bodyText).slice(0, 3000).trim(),
              empty: (bodyText.length === 0 && children === 0)
            });
        })()"""

        val CHALLENGE_MARKERS = listOf(
            "verify you are human", "vérification anti-robot", "are you a robot",
            "cf-challenge", "just a moment", "captcha", "turnstile",
            "verifying your connection", "checking your browser", "vérification de sécurité",
        )

        internal fun parseDomInspection(rawEvalResult: String?): DomInspection {
            if (rawEvalResult.isNullOrBlank() || rawEvalResult == "null") {
                return DomInspection(isBlankPage = true, hasChallenge = true)
            }
            val unquoted = rawEvalResult.trim().let { raw ->
                if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length >= 2) {
                    runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull() ?: raw
                } else {
                    raw
                }
            }
            return runCatching {
                val obj = org.json.JSONObject(unquoted)
                val empty = obj.optBoolean("empty", false)
                val text = obj.optString("text", "").lowercase()
                val domFlag = obj.optBoolean("challenge", false)
                val markerFlag = CHALLENGE_MARKERS.any { it in text }
                DomInspection(
                    isBlankPage = empty || text.isBlank(),
                    hasChallenge = domFlag || markerFlag,
                )
            }.getOrElse {
                val normalized = unquoted.lowercase().trim()
                val blank = normalized.isBlank() || normalized == "\"\""
                val marker = CHALLENGE_MARKERS.any { it in normalized }
                DomInspection(isBlankPage = blank, hasChallenge = marker)
            }
        }

        private fun sslErrorName(code: Int) = when (code) {
            SslError.SSL_EXPIRED -> "certificat expiré"
            SslError.SSL_IDMISMATCH -> "nom de domaine incorrect"
            SslError.SSL_UNTRUSTED -> "autorité inconnue"
            SslError.SSL_NOTYETVALID -> "certificat pas encore valide"
            else -> "code $code"
        }
    }
}
