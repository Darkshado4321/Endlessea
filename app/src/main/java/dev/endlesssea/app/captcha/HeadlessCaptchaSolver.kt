package dev.endlesssea.app.captcha

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.endlesssea.core.diag.EsLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * §captcha — tente de passer un défi anti-bot dans une WebView **invisible**.
 *
 * Modèle la référence (`tryResolveCaptcha`) : beaucoup de protections (Cloudflare
 * « Un instant… » en tête) se résolvent toutes seules en quelques secondes,
 * par une redirection ou un cookie déposé par un script. Les afficher à
 * l'utilisateur est inutile dans ces cas-là — il voit une page apparaître
 * puis disparaître sans avoir rien fait.
 *
 * La WebView n'est jamais attachée à une fenêtre : elle est créée, chargée,
 * puis détruite. Le `CookieManager` étant partagé avec OkHttp et Coil, le
 * cookie obtenu profite immédiatement à l'appel qui avait échoué.
 *
 * Rendre `true` ne garantit pas que le défi soit passé : l'appelant rejoue
 * sa requête, et c'est elle qui tranche.
 */
object HeadlessCaptchaSolver {

    /**
     * Marqueurs d'une page encore bloquée. Si l'un d'eux subsiste à la fin
     * du chargement, la résolution invisible est considérée comme un échec
     * et l'appelant passera à la notification.
     */
    private val BLOCKED_MARKERS = listOf(
        "cf-browser-verification",
        "challenge-form",
        "cf_chl_",
        "turnstile",
        "g-recaptcha",
        "h-captcha",
        "__cf_chl",
    )

    /**
     * @return vrai si la page semble résolue dans le temps imparti.
     */
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun tryResolve(
        context: Context,
        pageUrl: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = CaptchaPolicy.HEADLESS_TIMEOUT_MS,
    ): Boolean {
        if (pageUrl.isBlank()) return false
        val done = CompletableDeferred<Boolean>()
        var view: WebView? = null

        val result = withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.Main.immediate) {
                val web = WebView(context.applicationContext)
                view = web
                // §sécurité : les flags d'accès fichier/contenu restaient à
                // leurs valeurs par défaut (true). La page de défi est
                // un site tiers : elle n'a rien à lire localement.
                web.settings.javaScriptEnabled = true
                web.settings.domStorageEnabled = true
                web.settings.allowFileAccess = false
                web.settings.allowContentAccess = false
                @Suppress("DEPRECATION")
                web.settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                web.settings.allowUniversalAccessFromFileURLs = false
                // Compatibilité avec les protections historiques qui servent encore
                // leur script de défi en HTTP depuis une page HTTPS. Le mode strict
                // bloquait ces sources avant même l'ouverture du CAPTCHA officiel.
                web.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                web.settings.userAgentString = dev.endlesssea.core.net.HttpClients.USER_AGENT
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

                web.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(v: WebView?, url: String?) {
                        // La page de defi se recharge elle-meme : on
                        // n'inspecte le contenu qu'une fois stabilisee.
                        v?.evaluateJavascript(
                            "(function(){return document.documentElement.outerHTML.slice(0,4000)})()",
                        ) { html ->
                            val blocked = BLOCKED_MARKERS.any { html.contains(it, ignoreCase = true) }
                            if (!blocked && !done.isCompleted) done.complete(true)
                        }
                    }
                }
                web.loadUrl(pageUrl, headers)
            }
            done.await()
        }

        withContext(Dispatchers.Main.immediate) {
            runCatching {
                view?.stopLoading()
                view?.destroy()
            }
        }
        if (result != true) {
            EsLog.e("Captcha", "headless", "Résolution invisible sans succès", pageUrl)
        }
        return result == true
    }
}
