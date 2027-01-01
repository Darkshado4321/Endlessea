package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence Forked, code lu :
 * `packages/la référence-core/lib/services/download_manager/next_downloads.dart`,
 * `delete_after_reading.dart`, `download_retry.dart`) — **télécharger
 * d'avance, supprimer après visionnage, réessayer poliment**.
 *
 * Trois idées transposées du lecteur de chapitres au lecteur vidéo :
 *  1. *Download-ahead*: pendant qu'on regarde un épisode **téléchargé**,
 *     préparer les N suivants non vus (rien si l'épisode courant est en
 *     streaming : regarder en ligne ne dit pas qu'on veut la suite hors ligne).
 *  2. *Delete-after-watching*: supprimer le téléchargement situé K épisodes
 *     en arrière (garder une marge pour revenir en arrière), jamais un
 *     épisode marqué/signet, et seulement une fois le lecteur fermé.
 *  3. *Retry poli*: respecter `Retry-After` (secondes ou date HTTP) sur
 *     429/503, avec plafond d'essais plus généreux pour la limitation de
 *     débit que pour les autres erreurs, et backoff borné.
 *
 * Pur : aucun accès disque/réseau ici, l'appelant exécute les décisions.
 * Complète `downloads/AutoDownloadPlanner` sans le remplacer.
 */
object TelechargementAvance {

    // §optimisation-vitesse : Regex pré-compilés une fois (parsing de date).
    private val reDateParts = Regex("""[ ,:]+""")

    /** Un épisode dans l'ordre de visionnage. */
    data class Episode(
        val id: String,
        val vu: Boolean = false,
        val telecharge: Boolean = false,
        val enFile: Boolean = false,
        val marque: Boolean = false,
    )

    /**
     * Épisodes à télécharger d'avance pendant le visionnage de [courantId]:
     * les [nombre] prochains non vus après lui, ni déjà téléchargés ni en
     * file (ils ne consomment pas de place dans le lot). Liste vide si
     * l'épisode courant n'est pas lui-même téléchargé.
     */
    fun aTelechargerDavance(
        ordreVisionnage: List<Episode>,
        courantId: String,
        nombre: Int,
    ): List<Episode> {
        if (nombre <= 0) return emptyList()
        val index = ordreVisionnage.indexOfFirst { it.id == courantId }
        if (index < 0) return emptyList()
        if (!ordreVisionnage[index].telecharge) return emptyList()
        return ordreVisionnage.drop(index + 1)
            .filter { !it.vu && !it.telecharge && !it.enFile }
            .take(nombre)
    }

    /**
     * Prochains épisodes non vus à télécharger (bouton « télécharger la
     * suite »), téléchargés/en file exclus du compte.
     */
    fun prochainsNonVus(ordreVisionnage: List<Episode>, nombre: Int): List<Episode> {
        if (nombre <= 0) return emptyList()
        return ordreVisionnage
            .filter { !it.vu && !it.telecharge && !it.enFile }
            .take(nombre)
    }

    /**
     * Épisode téléchargé à supprimer après visionnage de [courantId]:
     * celui situé [marge] épisodes avant lui (0 = lui-même). `null` si
     * inexistant, non vu, non téléchargé, ou marqué (sauf
     * [supprimerMarques]). À n'appliquer qu'à la fermeture du lecteur :
     * supprimer pendant la lecture peut retirer le fichier encore ouvert.
     */
    fun aSupprimerApresVisionnage(
        ordreVisionnage: List<Episode>,
        courantId: String,
        marge: Int,
        supprimerMarques: Boolean = false,
    ): Episode? {
        val index = ordreVisionnage.indexOfFirst { it.id == courantId }
        if (index < 0) return null
        val cibleIndex = index - marge.coerceAtLeast(0)
        if (cibleIndex < 0) return null
        val cible = ordreVisionnage[cibleIndex]
        if (!cible.telecharge) return null
        if (marge > 0 && !cible.vu) return null
        if (cible.marque && !supprimerMarques) return null
        return cible
    }

    // --- Réessais polis ----------------------------------------------------

    /** Le serveur demande de ralentir (429/503) ; [attendreMs] si précisé. */
    data class LimitationDebit(val codeHttp: Int, val attendreMs: Long?)

    /**
     * Interprète un statut HTTP + en-tête `Retry-After` (secondes ou date
     * HTTP IMF-fixdate, ex. `Wed, 21 Oct 2015 07:28:00 GMT`).
     * `null` si le statut ne demande pas de ralentir.
     */
    fun limitationDebit(codeHttp: Int, retryAfter: String?, maintenantMs: Long): LimitationDebit? {
        if (codeHttp != 429 && codeHttp != 503) return null
        return LimitationDebit(codeHttp, analyserRetryAfter(retryAfter, maintenantMs))
    }

    /** Attente demandée en ms, ou `null` si absente/illisible. Jamais négative. */
    fun analyserRetryAfter(valeur: String?, maintenantMs: Long): Long? {
        val brut = valeur?.trim().orEmpty()
        if (brut.isEmpty()) return null
        brut.toLongOrNull()?.let { return (it.coerceAtLeast(0)) * 1000 }
        val dateMs = analyserDateHttp(brut) ?: return null
        return (dateMs - maintenantMs).coerceAtLeast(0)
    }

    private val MOIS = mapOf(
        "Jan" to 0, "Feb" to 1, "Mar" to 2, "Apr" to 3, "May" to 4, "Jun" to 5,
        "Jul" to 6, "Aug" to 7, "Sep" to 8, "Oct" to 9, "Nov" to 10, "Dec" to 11,
    )

    /** Date HTTP IMF-fixdate → epoch ms (UTC), sans dépendance Android. */
    fun analyserDateHttp(texte: String): Long? {
        // "Wed, 21 Oct 2015 07:28:00 GMT"
        val morceaux = texte.trim().removeSuffix("GMT").trim().split(reDateParts).filter { it.isNotEmpty() }
        if (morceaux.size < 7) return null
        val jour = morceaux[1].toIntOrNull() ?: return null
        val mois = MOIS[morceaux[2]] ?: return null
        val annee = morceaux[3].toIntOrNull() ?: return null
        val heure = morceaux[4].toIntOrNull() ?: return null
        val minute = morceaux[5].toIntOrNull() ?: return null
        val seconde = morceaux[6].toIntOrNull() ?: return null
        if (jour !in 1..31 || heure !in 0..23 || minute !in 0..59 || seconde !in 0..60) return null
        val jours = joursDepuisEpoch(annee, mois + 1, jour)
        return ((jours * 24 + heure) * 60 + minute) * 60_000 + seconde * 1000L
    }

    /** Algorithme civil → jours depuis 1970-01-01 (Howard Hinnant). */
    private fun joursDepuisEpoch(anneeBrute: Int, mois: Int, jour: Int): Long {
        val annee = if (mois <= 2) anneeBrute - 1 else anneeBrute
        val ere = Math.floorDiv(annee, 400)
        val anneeEre = annee - ere * 400
        val moisDecale = if (mois > 2) mois - 3 else mois + 9
        val jourAnnee = (153 * moisDecale + 2) / 5 + jour - 1
        val jourEre = anneeEre * 365 + anneeEre / 4 - anneeEre / 100 + jourAnnee
        return ere * 146097L + jourEre - 719468L
    }

    /**
     * Délai avant le prochain essai, ou `null` pour abandonner.
     * Limitation de débit : jusqu'à [MAX_ESSAIS_DEBIT] essais, en respectant
     * l'attente demandée (plafonnée). Autres erreurs : [MAX_ESSAIS] essais,
     * backoff exponentiel borné. [essai] commence à 1 (premier échec).
     */
    fun delaiReessaiMs(essai: Int, limitation: LimitationDebit?): Long? {
        if (essai < 1) return null
        return if (limitation != null) {
            if (essai > MAX_ESSAIS_DEBIT) null
            else (limitation.attendreMs ?: backoffMs(essai)).coerceIn(1_000, PLAFOND_ATTENTE_MS)
        } else {
            if (essai > MAX_ESSAIS) null else backoffMs(essai)
        }
    }

    private fun backoffMs(essai: Int): Long =
        (2_000L shl (essai - 1).coerceIn(0, 5)).coerceAtMost(PLAFOND_ATTENTE_MS)

    const val MAX_ESSAIS = 3
    const val MAX_ESSAIS_DEBIT = 6
    const val PLAFOND_ATTENTE_MS = 120_000L
}
