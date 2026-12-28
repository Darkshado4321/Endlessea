package dev.endlesssea.app

import android.content.Intent
import dev.endlesssea.app.captcha.CaptchaPolicy
import dev.endlesssea.app.captcha.HeadlessCaptchaSolver
import dev.endlesssea.extensions.api.captcha.CaptchaContract
import dev.endlesssea.extensions.api.error.SourceException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Coordonne les défis anti-bot (WebView) levés depuis n'importe quel ViewModel.
 *
 * Amélioration Phase 1 :
 * - L'ouverture automatique de la WebView au premier plan peut être bloquée ou soumise
 *   à confirmation utilisateur via [autoOpenEnabled] et [confirmHandler].
 * - Un seul WebView est ouvert à la fois. Après RESULT_SOLVED, l'appelant rejoue
 *   l'opération qui avait échoué ; le CookieManager Android est partagé avec OkHttp/Coil.
 */
object CaptchaCoordinator {
    private val gate = Mutex()

    @Volatile
    private var starter: ((Intent) -> Unit)? = null
    private var pending: CompletableDeferred<Boolean>? = null
    @Volatile private var lastChallenge: SourceException.CaptchaRequired? = null

    /** Permet à l'utilisateur de désactiver l'ouverture automatique intrusive de WebView. */
    @Volatile
    var autoOpenEnabled: Boolean = true

    /**
     * Callback optionnel appelé avant d'ouvrir la WebView lorsque l'utilisateur souhaite
     * confirmer manuellement son ouverture. Retourne true pour ouvrir, false pour annuler.
     */
    @Volatile
    var confirmHandler: (suspend (SourceException.CaptchaRequired) -> Boolean)? = null

    fun attach(start: (Intent) -> Unit) {
        starter = start
    }

    fun detach() {
        starter = null
        pending?.complete(false)
        pending = null
    }

    fun onResult(solved: Boolean) {
        pending?.complete(solved)
    }

    /**
     * Contexte applicatif, pour la resolution invisible. Pose au demarrage.
     */
    @Volatile
    var appContext: android.content.Context? = null

    /**
     * Vrai quand l'utilisateur attend un resultat a l'ecran. Les taches de
     * fond passent false : elles ne doivent jamais voler le premier plan.
     */
    @Volatile
    var userInitiatedProvider: () -> Boolean = { true }

    /**
     * Sources mises en sourdine pour les verifications.
     *
     * Alimente par `AppPrefs.captchaMutedHosts` depuis `MainActivity`.
     * Avant cela, ce champ restait vide en permanence et rendait
     * inatteignable la regle la plus prioritaire de `CaptchaPolicy`.
     */
    @Volatile
    var mutedSources: Set<String> = emptySet()

    /** Notification discrete, posee par l'application au demarrage. */
    @Volatile
    var notifier: ((SourceException.CaptchaRequired) -> Unit)? = null

    /** Ouvre explicitement le dernier défi, sans politique automatique ni tentative invisible. */
    fun openLastChallengeManually(): Boolean {
        val challenge = lastChallenge ?: return false
        val launch = starter ?: return false
        launch(Intent().apply {
            setClassName("dev.endlesssea.app", "dev.endlesssea.extensions.loader.captcha.CaptchaActivity")
            putExtra(CaptchaContract.EXTRA_PAGE_URL, challenge.pageUrl)
            putExtra(CaptchaContract.EXTRA_HEADERS_JSON, JSONObject(challenge.headers).toString())
        })
        return true
    }

    fun hasPendingManualChallenge(): Boolean = lastChallenge != null

    suspend fun solve(challenge: SourceException.CaptchaRequired): Boolean = gate.withLock {
        lastChallenge = challenge
        // §captcha : modele la référence — on tente d'abord la resolution
        // invisible. Beaucoup de protections se passent toutes seules, et
        // afficher une page que l'utilisateur n'a pas demandee est le
        // comportement que cette section du cahier demande de supprimer.
        val host = runCatching { java.net.URI(challenge.pageUrl).host }.getOrNull()
        // Comparaison par frontiere de point : mettre « site.com » en
        // sourdine couvre « cdn.site.com » (meme site pour l'utilisateur,
        // et les defis viennent souvent d'un sous-domaine technique) sans
        // couvrir « monsite.com », qui est un autre site.
        val muted = dev.endlesssea.app.captcha.CaptchaMuteList.isMuted(host, mutedSources)
        var action = CaptchaPolicy.decide(
            CaptchaPolicy.Context(
                userInitiated = runCatching { userInitiatedProvider() }.getOrDefault(true),
                headlessAttempted = false,
                sourceMuted = muted,
                autoOpenEnabled = autoOpenEnabled,
            ),
        )
        if (action == CaptchaPolicy.Action.IGNORE) return@withLock false
        if (action == CaptchaPolicy.Action.HEADLESS) {
            val ctx = appContext
            if (ctx != null) {
                val solvedQuietly = runCatching {
                    HeadlessCaptchaSolver.tryResolve(ctx, challenge.pageUrl, challenge.headers)
                }.getOrDefault(false)
                if (solvedQuietly) return@withLock true
            }
            action = CaptchaPolicy.decide(
                CaptchaPolicy.Context(
                    userInitiated = runCatching { userInitiatedProvider() }.getOrDefault(true),
                    headlessAttempted = true,
                    sourceMuted = muted,
                    autoOpenEnabled = autoOpenEnabled,
                ),
            )
        }
        if (action == CaptchaPolicy.Action.NOTIFY) {
            // On previent sans rien ouvrir : l'appel echoue, l'utilisateur
            // decide s'il veut s'en occuper.
            runCatching { notifier?.invoke(challenge) }
            return@withLock false
        }

        val launch = starter ?: return@withLock false
        val confirm = confirmHandler
        if (confirm != null) {
            val allowed = runCatching { confirm(challenge) }.getOrDefault(false)
            if (!allowed) return@withLock false
        } else if (!autoOpenEnabled) {
            return@withLock false
        }

        val result = CompletableDeferred<Boolean>()
        pending = result
        withContext(Dispatchers.Main.immediate) {
            launch(
                Intent().apply {
                    setClassName(
                        "dev.endlesssea.app",
                        "dev.endlesssea.extensions.loader.captcha.CaptchaActivity",
                    )
                    putExtra(CaptchaContract.EXTRA_PAGE_URL, challenge.pageUrl)
                    putExtra(CaptchaContract.EXTRA_HEADERS_JSON, JSONObject(challenge.headers).toString())
                }
            )
        }
        val solved = withTimeoutOrNull(5 * 60_000L) { result.await() } == true
        if (pending === result) pending = null
        solved
    }
}

/** Exécute une opération d'extension et la rejoue après au plus deux vérifications humaines. */
suspend fun <T> withCaptchaRetry(block: suspend () -> T): T {
    var attempts = 0
    while (true) {
        try {
            return block()
        } catch (challenge: SourceException.CaptchaRequired) {
            attempts++
            if (attempts > 2 || !CaptchaCoordinator.solve(challenge)) throw challenge
        }
    }
}
