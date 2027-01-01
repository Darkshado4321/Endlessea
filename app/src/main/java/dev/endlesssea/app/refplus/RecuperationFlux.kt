package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `shared/src/commonMain/kotlin/Recovery.kt` — classification de la réponse
 * d'un serveur de flux avant lecture : joignable / lent / page web / refusé,
 * seuils 7 s et 20 s, « revenir » vers un serveur lent qui a fini par
 * répondre ; `Ranking.kt` — délais de grâce avant de démarrer sur le flux
 * disponible) — **diagnostic et récupération de flux**.
 *
 * Sert la fiabilité du lecteur (priorité Lea) : au lieu d'un échec opaque,
 * classer *pourquoi* un serveur ne répond pas, décider quand basculer sur
 * le suivant et quand revenir vers un serveur lent mais vivant. Pur :
 * l'appelant fait les requêtes et applique les décisions.
 */
object RecuperationFlux {

    /** Ce que le serveur d'un flux a dit avant lecture. */
    enum class Portee(val libelle: String) {
        VERIFICATION("Vérification…"),
        JOIGNABLE("Joignable"),
        LENT("Lent à répondre"),
        SANS_REPONSE("Sans réponse"),
        DISPARU("Introuvable"),
        PAGE_WEB("Pas une vidéo"),
    }

    /** Au-delà, un serveur sans réponse est « lent » (résolveurs 7–12 s). */
    const val SEUIL_LENT_MS = 7_000L

    /** Attente totale avant d'abandonner un serveur. */
    const val ATTENTE_MAX_MS = 20_000L

    /** Délai accordé à un serveur lent « revenu » qui a fini par répondre. */
    const val ATTENTE_RETOUR_MS = 30_000L

    /** Grâce accordée aux autres flux une fois un flux jouable trouvé. */
    const val GRACE_MS = 2_500L

    /** Grâce accordée au flux préféré avant de démarrer sur un autre. */
    const val GRACE_PREFERE_MS = 8_000L

    /**
     * Classe une réponse HTTP : 2xx vidéo = joignable, 2xx HTML = page web
     * (lien mort déguisé), 404/410 = disparu, autre = sans réponse utile.
     * [typeContenu] est l'en-tête Content-Type, s'il est connu.
     */
    fun classer(codeHttp: Int, typeContenu: String?): Portee = when {
        codeHttp in 200..299 && typeContenu?.startsWith("text/html", ignoreCase = true) == true ->
            Portee.PAGE_WEB
        codeHttp in 200..299 || codeHttp == 206 -> Portee.JOIGNABLE
        codeHttp == 404 || codeHttp == 410 -> Portee.DISPARU
        codeHttp == 0 -> Portee.SANS_REPONSE
        else -> Portee.SANS_REPONSE
    }

    /** Portée pendant l'attente, selon le temps écoulé sans réponse. */
    fun porteeEnAttente(ecouleMs: Long, dejaAbandonnePourLenteur: Boolean = false): Portee = when {
        ecouleMs < SEUIL_LENT_MS -> Portee.VERIFICATION
        dejaAbandonnePourLenteur && ecouleMs < ATTENTE_RETOUR_MS -> Portee.LENT
        ecouleMs < ATTENTE_MAX_MS -> Portee.LENT
        else -> Portee.SANS_REPONSE
    }

    /**
     * Faut-il abandonner ce serveur maintenant ?
     * Un serveur déjà abandonné pour lenteur puis revenu a droit à
     * [ATTENTE_RETOUR_MS]; les autres à [ATTENTE_MAX_MS].
     */
    fun abandonner(ecouleMs: Long, dejaAbandonnePourLenteur: Boolean = false): Boolean =
        ecouleMs >= if (dejaAbandonnePourLenteur) ATTENTE_RETOUR_MS else ATTENTE_MAX_MS

    /**
     * Décision de démarrage quand plusieurs flux sont sondés en parallèle.
     *
     * @param preferePret le flux préféré (serveur/qualité choisis) est jouable.
     * @param autrePret un autre flux est jouable.
     * @param ecouleDepuisAutrePretMs temps depuis que cet autre flux est prêt.
     * @param ecouleTotalMs temps depuis le début de la résolution.
     */
    enum class Decision { ATTENDRE, DEMARRER_PREFERE, DEMARRER_AUTRE, ECHEC }

    fun decisionDemarrage(
        preferePret: Boolean,
        autrePret: Boolean,
        ecouleDepuisAutrePretMs: Long,
        ecouleTotalMs: Long,
        prefereDisparu: Boolean = false,
    ): Decision = when {
        preferePret -> Decision.DEMARRER_PREFERE
        autrePret && (prefereDisparu || ecouleTotalMs >= GRACE_PREFERE_MS ||
            ecouleDepuisAutrePretMs >= GRACE_MS) -> Decision.DEMARRER_AUTRE
        autrePret -> Decision.ATTENDRE
        ecouleTotalMs >= ATTENTE_MAX_MS -> Decision.ECHEC
        else -> Decision.ATTENDRE
    }

    /**
     * Message d'échec honnête pour l'utilisateur, selon la meilleure portée
     * observée parmi les serveurs essayés.
     */
    fun messageEchec(portees: Collection<Portee>): String = when {
        portees.isEmpty() -> "Aucun serveur proposé par la source."
        Portee.PAGE_WEB in portees && portees.all { it == Portee.PAGE_WEB } ->
            "La source renvoie une page web au lieu d'une vidéo (lien probablement mort)."
        Portee.DISPARU in portees && portees.all { it == Portee.DISPARU } ->
            "Les serveurs répondent « introuvable » : l'épisode n'y est plus."
        Portee.LENT in portees ->
            "Les serveurs sont très lents à répondre. Réessayez ou changez de serveur."
        else -> "Aucun serveur n'a répondu. Vérifiez la connexion ou changez de source."
    }
}
