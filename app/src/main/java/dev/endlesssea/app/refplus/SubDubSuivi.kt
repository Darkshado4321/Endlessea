package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu : `common/modules/sections.js`,
 * `common/modules/anime/airingfeeds.js`) — suivi **sub et dub séparés**.
 *
 * la référence suit indépendamment les calendriers sous-titré et doublé d'une même
 * série, et son réglage « Prefer Dubs » retire une série de *Continue
 * Watching* tant que le prochain épisode doublé n'est pas sorti (avec repli
 * sub quand aucun dub n'existe, et fenêtre de deux semaines pour les séries
 * terminées/partielles). EndlessSea ne distinguait pas les deux calendriers :
 * un utilisateur « doublage d'abord » voyait la série réapparaître à chaque
 * sortie sub, puis devait vérifier lui-même si le dub suivait.
 *
 * Ici : logique pure, aucune donnée de contenu, aucun réseau. L'appelant
 * fournit les compteurs d'épisodes sortis en sub/dub (depuis les extensions
 * natives ou un tracker), la progression et les préférences ; ce fichier ne
 * décide que de l'affichage et des notifications. Aucun code de la référence copié :
 * seule l'idée (deux calendriers + masquage conditionnel) est reprise.
 */
object SubDubSuivi {

    /** Fenêtre pendant laquelle un dub récent garde la série visible même terminée. */
    const val FENETRE_RECENTE_MS: Long = 14L * 24 * 60 * 60 * 1000

    /** Étiquette audio d'une série ou d'un épisode, pour cartes et fiches. */
    enum class EtiquetteAudio { SUB, DUB, DUAL, INCONNU }

    /**
     * État sub/dub d'une série, réduit à ce que la décision demande.
     *
     * @param episodesSub épisodes sortis en version sous-titrée (0 si inconnu).
     * @param episodesDub épisodes sortis en version doublée (0 si aucun dub).
     * @param dubPartiel le dub existe mais ne couvre pas toute la série.
     * @param enCours la série est encore en diffusion.
     * @param dernierDubMs horodatage de la dernière sortie dub, si connu.
     */
    data class EtatSerie(
        val episodesSub: Int = 0,
        val episodesDub: Int = 0,
        val dubPartiel: Boolean = false,
        val enCours: Boolean = false,
        val dernierDubMs: Long? = null,
    ) {
        val aUnDub: Boolean get() = episodesDub > 0
        /** Écart sub − dub : combien d'épisodes le doublage a de retard. */
        val retardDub: Int get() = (episodesSub - episodesDub).coerceAtLeast(0)
    }

    /** Étiquette à afficher : DUAL seulement si les deux versions existent. */
    fun etiquette(etat: EtatSerie): EtiquetteAudio = when {
        etat.episodesSub > 0 && etat.episodesDub > 0 -> EtiquetteAudio.DUAL
        etat.episodesDub > 0 -> EtiquetteAudio.DUB
        etat.episodesSub > 0 -> EtiquetteAudio.SUB
        else -> EtiquetteAudio.INCONNU
    }

    /**
     * La série doit-elle apparaître dans *Continuer à regarder* ?
     *
     * Règles (transposées de la référence, adaptées) :
     *  - sans « préférer le dub », toujours visible si un épisode non vu existe ;
     *  - avec préférence dub et **aucun dub connu**, repli sub : visible,
     *    sinon la série disparaîtrait pour toujours ;
     *  - avec préférence dub et un dub : visible seulement s'il reste un
     *    épisode doublé non vu, ou si le dernier dub est récent (fenêtre de
     *    deux semaines) pour une série terminée/partielle — l'utilisateur
     *    vient peut-être de le manquer ;
     *  - progression déjà au-delà du dub mais pas du sub : masquée, c'est
     *    exactement l'attente que le réglage veut éviter d'afficher.
     */
    fun visibleDansContinuer(
        etat: EtatSerie,
        progression: Int,
        prefererDub: Boolean,
        maintenantMs: Long,
    ): Boolean {
        val resteSub = etat.episodesSub > progression
        val resteDub = etat.episodesDub > progression
        if (!resteSub && !resteDub) return false
        if (!prefererDub) return true
        if (!etat.aUnDub) return resteSub
        if (resteDub) return true
        // Plus de dub à voir : ne réafficher que si la sortie dub est fraîche
        // et que la série n'est pas simplement « en attente du prochain dub ».
        val dernier = etat.dernierDubMs ?: return false
        val recent = maintenantMs - dernier in 0..FENETRE_RECENTE_MS
        return recent && (!etat.enCours || etat.dubPartiel) && progression < etat.episodesDub
    }

    /** Quelle sortie mérite une notification, selon la préférence. */
    enum class Notification { AUCUNE, SUB, DUB }

    /**
     * Décide d'une notification pour une nouvelle sortie.
     *
     * [avant]/[apres] sont les états avant/après mise à jour des compteurs.
     * En mode préférence dub : on ne notifie que le dub, sauf repli sub si la
     * série n'a aucun dub (même règle que la référence). Les sorties en lot
     * (plusieurs épisodes d'un coup) ne produisent qu'une notification, la
     * plus « forte » (dub avant sub en mode dub, sinon sub).
     */
    fun notificationPour(avant: EtatSerie, apres: EtatSerie, prefererDub: Boolean): Notification {
        val nouveauSub = apres.episodesSub > avant.episodesSub
        val nouveauDub = apres.episodesDub > avant.episodesDub
        if (!nouveauSub && !nouveauDub) return Notification.AUCUNE
        if (!prefererDub) return if (nouveauSub) Notification.SUB else Notification.DUB
        if (nouveauDub) return Notification.DUB
        return if (!apres.aUnDub) Notification.SUB else Notification.AUCUNE
    }

    /**
     * Libellé court du retard de doublage, ex. « Dub : 3 ép. de retard »,
     * « Dub à jour », « Pas de dub connu ». `null` si rien à dire (aucun sub).
     */
    fun libelleRetard(etat: EtatSerie): String? = when {
        etat.episodesSub <= 0 -> null
        !etat.aUnDub -> "Pas de dub connu"
        etat.retardDub == 0 -> "Dub à jour"
        etat.retardDub == 1 -> "Dub : 1 ép. de retard"
        else -> "Dub : ${etat.retardDub} ép. de retard"
    }

    /**
     * Trie une liste « sorties récentes » en gardant sub et dub distincts :
     * à horodatage égal, le dub passe devant en mode préférence dub.
     * [cle] identifie la série ; un même épisode sorti en sub puis en dub
     * reste deux entrées (c'est le principe du double calendrier).
     */
    data class Sortie(val cleSerie: String, val episode: Int, val dub: Boolean, val horodatageMs: Long)

    fun trierSorties(sorties: List<Sortie>, prefererDub: Boolean): List<Sortie> =
        sorties.distinctBy { Triple(it.cleSerie, it.episode, it.dub) }
            .sortedWith(
                compareByDescending<Sortie> { it.horodatageMs }
                    .thenByDescending { if (prefererDub) it.dub else !it.dub }
                    .thenBy { it.cleSerie }
                    .thenByDescending { it.episode },
            )
}
