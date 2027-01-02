package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `lib/core/network/clearance/` — `challenge_triage.dart`: qui mène le
 * contrôle bot d'après ce que la page montre ; `captcha_solver.dart`:
 * type de captcha reconnu à la forme de la clé du site ; résolution une
 * fois par site, partagée entre les formats/sources, persistante) —
 * **contrôle bot partagé par site**.
 *
 * EndlessSea a déjà `captcha/` (politique, solveur WebView, notifications).
 * Ce module pur ajoute le partage : une résolution vaut pour toutes les
 * extensions natives qui tapent le même hôte, avec expiration explicite,
 * et le triage du type de contrôle pour choisir la bonne stratégie
 * (attendre, taper, demander à l'utilisateur) sans brûler de tentatives.
 */
object ControleBotPartage {

    // §optimisation-vitesse : Regex pré-compilés une fois (classification
    // du type de captcha d'après la clé du site).
    private val reTurnstilePrefix = Regex("""^[123]x""")
    private val reHcaptchaUuid = Regex("""^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$""")

    /** Qui mène le contrôle, d'après les marqueurs de la page. */
    enum class Controle {
        CLOUDFLARE,   // case à cocher possible
        ANUBIS,       // preuve de travail, se résout seul
        AWS_WAF,      // se résout seul dans le navigateur
        VERCEL,       // se résout seul dans le navigateur
        TURNSTILE,
        HCAPTCHA,
        RECAPTCHA,
        INCONNU,
    }

    /** Stratégie recommandée selon le contrôle et si quelqu'un attend. */
    enum class Strategie { ATTENDRE, TENTER_AUTO, DEMANDER_UTILISATEUR, ECHOUER_DISCRET }

    fun strategie(controle: Controle, utilisateurAttend: Boolean): Strategie = when (controle) {
        Controle.ANUBIS, Controle.AWS_WAF, Controle.VERCEL -> Strategie.ATTENDRE
        Controle.CLOUDFLARE, Controle.TURNSTILE -> Strategie.TENTER_AUTO
        Controle.HCAPTCHA, Controle.RECAPTCHA ->
            if (utilisateurAttend) Strategie.DEMANDER_UTILISATEUR else Strategie.ECHOUER_DISCRET
        Controle.INCONNU ->
            if (utilisateurAttend) Strategie.DEMANDER_UTILISATEUR else Strategie.ECHOUER_DISCRET
    }

    /**
     * Type de captcha d'après la forme de la clé du site : Turnstile
     * commence par `0x4` (clés de test `1x`–`3x`), hCaptcha est un UUID,
     * reCAPTCHA fait 40 caractères et commence par `6L`.
     */
    fun typeCaptcha(cleSite: String): Controle? {
        val cle = cleSite.trim()
        return when {
            cle.startsWith("0x4") || reTurnstilePrefix.containsMatchIn(cle) -> Controle.TURNSTILE
            reHcaptchaUuid
                .matches(cle) -> Controle.HCAPTCHA
            cle.length == 40 && cle.startsWith("6L") -> Controle.RECAPTCHA
            else -> null
        }
    }

    /** Triage depuis les marqueurs textuels d'une page de contrôle. */
    fun trierDepuisPage(html: String): Controle {
        val page = html.lowercase()
        return when {
            "challenges.cloudflare.com" in page || "cf-chl" in page || "just a moment" in page ->
                Controle.CLOUDFLARE
            "anubis" in page -> Controle.ANUBIS
            "awswaf" in page || "aws-waf" in page -> Controle.AWS_WAF
            "vercel security checkpoint" in page || "_vercel_challenge" in page -> Controle.VERCEL
            "turnstile" in page -> Controle.TURNSTILE
            "hcaptcha" in page -> Controle.HCAPTCHA
            "recaptcha" in page -> Controle.RECAPTCHA
            else -> Controle.INCONNU
        }
    }

    /** Hôte normalisé d'une URL (minuscules, sans port ni `www.`). */
    fun hoteDe(url: String): String? {
        val sansSchema = url.trim().substringAfter("://", url.trim())
        val hote = sansSchema.substringBefore('/').substringBefore('?')
            .substringBefore('#').substringAfter('@').substringBefore(':')
            .lowercase().removePrefix("www.").trimEnd('.')
        return hote.takeIf { it.contains('.') && it.none { c -> c.isWhitespace() } }
    }

    /**
     * Une résolution acquise pour un hôte, partagée entre sources.
     * [agentUtilisateur]: l'autorisation est liée à l'UA qui l'a obtenue ;
     * un UA différent doit re-résoudre plutôt que réutiliser à l'aveugle.
     */
    data class Resolution(
        val hote: String,
        val obtenueMs: Long,
        val expireMs: Long,
        val agentUtilisateur: String = "",
    ) {
        fun valide(maintenantMs: Long, agentUtilisateurActuel: String = ""): Boolean =
            maintenantMs < expireMs &&
                (agentUtilisateur.isEmpty() || agentUtilisateurActuel.isEmpty() ||
                    agentUtilisateur == agentUtilisateurActuel)
    }

    /** Durée de vie par défaut d'une résolution (30 min, prudente). */
    const val DUREE_DEFAUT_MS = 30L * 60 * 1000

    /**
     * Registre partagé : une résolution par hôte, purge des expirées,
     * consultation par URL. État immuable renvoyé à chaque écriture.
     */
    data class Registre(val resolutions: Map<String, Resolution> = emptyMap()) {

        fun enregistrer(urlOuHote: String, maintenantMs: Long, dureeMs: Long = DUREE_DEFAUT_MS, agentUtilisateur: String = ""): Registre {
            val hote = hoteDe(urlOuHote) ?: urlOuHote.lowercase()
            return copy(
                resolutions = resolutions + (hote to Resolution(
                    hote = hote,
                    obtenueMs = maintenantMs,
                    expireMs = maintenantMs + dureeMs.coerceAtLeast(0),
                    agentUtilisateur = agentUtilisateur,
                )),
            )
        }

        /** La résolution encore valide pour cette URL, ou `null`. */
        fun pour(url: String, maintenantMs: Long, agentUtilisateur: String = ""): Resolution? {
            val hote = hoteDe(url) ?: return null
            return resolutions[hote]?.takeIf { it.valide(maintenantMs, agentUtilisateur) }
        }

        fun purger(maintenantMs: Long): Registre =
            copy(resolutions = resolutions.filterValues { it.expireMs > maintenantMs })
    }
}
