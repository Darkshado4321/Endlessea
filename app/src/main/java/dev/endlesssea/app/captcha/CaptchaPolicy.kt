package dev.endlesssea.app.captcha

/**
 * §captcha — décide **comment** traiter un défi anti-bot.
 *
 * Modèle repris de la référence, dont la règle tient en une phrase : on tente
 * toujours de résoudre le défi dans une WebView **invisible**, et on ne
 * dérange l'utilisateur que si cela échoue — par une notification discrète,
 * jamais par une activité qui surgit par-dessus ce qu'il regarde.
 *
 * Notre comportement actuel était l'inverse : `CaptchaCoordinator.solve`
 * lançait directement `CaptchaActivity` en plein écran. Déclenché pendant
 * une lecture ou une recherche de fond, le défi interrompait l'utilisateur
 * sans qu'il ait rien demandé.
 *
 * Cette classe ne contient que la décision, sans Android, pour qu'elle soit
 * vérifiable par des tests ordinaires. L'exécution vit dans
 * `HeadlessCaptchaSolver` et dans `CaptchaCoordinator`.
 */
object CaptchaPolicy {

    /** Délai laissé à la résolution invisible, comme les 20 s de la référence. */
    const val HEADLESS_TIMEOUT_MS = 20_000L

    /** Ce qu'il faut faire d'un défi. */
    enum class Action {
        /** Tenter la résolution invisible. */
        HEADLESS,

        /** Prévenir par une notification discrète, sans voler le premier plan. */
        NOTIFY,

        /** Ouvrir la page de vérification au premier plan. */
        FOREGROUND,

        /** Ne rien faire : la source est en sourdine, l'appel échouera. */
        IGNORE,
    }

    /**
     * Contexte d'un défi, tel que l'appelant le connaît.
     *
     * @param userInitiated vrai quand l'utilisateur attend un résultat à
     *   l'écran (il a tapé une recherche, ouvert une fiche). Faux pour une
     *   tâche de fond : mise à jour de catalogue, téléchargement.
     * @param headlessAttempted vrai au deuxième passage, après un échec de
     *   la résolution invisible.
     * @param sourceMuted l'utilisateur a désactivé les vérifications pour
     *   cette source.
     * @param autoOpenEnabled réglage global « ouvrir automatiquement la
     *   page de vérification ».
     */
    data class Context(
        val userInitiated: Boolean,
        val headlessAttempted: Boolean = false,
        val sourceMuted: Boolean = false,
        val autoOpenEnabled: Boolean = true,
    )

    /**
     * Décision.
     *
     * L'ordre des règles compte : la sourdine par source l'emporte sur
     * tout le reste, y compris sur une action lancée par l'utilisateur —
     * c'est le sens même du réglage.
     */
    fun decide(context: Context): Action = when {
        context.sourceMuted -> Action.IGNORE
        // Toujours essayer l'invisible en premier, y compris en tâche de fond :
        // c'est le seul chemin qui ne derange pas du tout.
        !context.headlessAttempted -> Action.HEADLESS
        // L'invisible a echoue. En tache de fond, on ne vole jamais le
        // premier plan : une notification, que l'utilisateur ouvrira s'il
        // le veut.
        !context.userInitiated -> Action.NOTIFY
        // L'utilisateur attend un resultat : on peut ouvrir la page, mais
        // seulement s'il n'a pas desactive l'ouverture automatique.
        context.autoOpenEnabled -> Action.FOREGROUND
        else -> Action.NOTIFY
    }

    /**
     * Visibilité de la notification sur l'écran verrouillé.
     *
     * la référence masque le contenu quand la source est adulte : le nom du site
     * ne doit pas s'afficher sur un écran verrouillé posé sur une table.
     */
    fun lockScreenVisibility(sourceIsNsfw: Boolean): Int =
        if (sourceIsNsfw) VISIBILITY_SECRET else VISIBILITY_PRIVATE

    /** Libellé de notification, sans jamais révéler l'adresse complète. */
    fun notificationText(host: String?, sourceIsNsfw: Boolean): String = when {
        sourceIsNsfw || host.isNullOrBlank() -> "Une source demande une vérification"
        else -> "« $host » demande une vérification"
    }

    // Repris de android.app.Notification, pour garder ce fichier sans
    // dependance Android et donc testable sans Robolectric.
    const val VISIBILITY_PRIVATE = 0
    const val VISIBILITY_SECRET = -1
}
