package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `lib/data/live_tv/live_guide.dart` — maintenant/ensuite par chaîne,
 * chargeur de guide : lignes visibles seulement, délai de séjour avant
 * requête, concurrence bornée car les portails limitent, réponses gardées
 * pour la session, requêtes des lignes défilées abandonnées ;
 * `lib/data/live_tv/live_smart_channels.dart` — règles de chaînes
 * intelligentes par mots-clés, agrégées playlists + favoris, dédoublonnées ;
 * `lib/dpad/focus_memory_tracker.dart`, `input_mode_tracker.dart` — mémoire
 * de focus et mode d'entrée clavier/pointeur) — **guide IPTV et focus TV**.
 *
 * Pour l'IPTV **de l'utilisateur** déjà présent (`iptv/`) : aucun canal,
 * aucune playlist par défaut. Pur : l'appelant fait les requêtes EPG.
 */
object IptvGuide {

    // §optimisation-vitesse : Regex pré-compilés une fois (identifiant de règle).
    private val reGuideId = Regex("""[^a-z0-9]+""")

    /** Un programme du guide. */
    data class Programme(
        val titre: String,
        val debutMs: Long,
        val finMs: Long,
    )

    /** Maintenant / ensuite d'une chaîne, et avancement du programme actuel. */
    data class MaintenantEnsuite(
        val maintenant: Programme?,
        val ensuite: Programme?,
    ) {
        /** Fraction écoulée du programme actuel, 0..1. */
        fun avancement(maintenantMs: Long): Double {
            val actuel = maintenant ?: return 0.0
            val duree = actuel.finMs - actuel.debutMs
            if (duree <= 0) return 0.0
            return ((maintenantMs - actuel.debutMs).toDouble() / duree).coerceIn(0.0, 1.0)
        }

        /** Le guide tenu est-il épuisé (plus rien de connu à venir) ? */
        fun epuise(maintenantMs: Long): Boolean =
            ensuite == null && (maintenant == null || maintenant.finMs <= maintenantMs)
    }

    /** Choisit maintenant/ensuite dans un guide trié par début. */
    fun maintenantEnsuite(guide: List<Programme>, maintenantMs: Long): MaintenantEnsuite {
        val tries = guide.sortedBy { it.debutMs }
        val actuel = tries.lastOrNull { it.debutMs <= maintenantMs && maintenantMs < it.finMs }
        val suivant = tries.firstOrNull { it.debutMs > maintenantMs }
        return MaintenantEnsuite(actuel, suivant)
    }

    // --- Planification du chargement du guide -------------------------------

    /** Requêtes EPG simultanées max : les portails limitent vite. */
    const val CONCURRENCE_GUIDE = 3

    /** Une ligne doit rester visible ce temps avant que sa requête parte. */
    const val SEJOUR_MIN_MS = 350L

    /** Guide détaillé d'une chaîne gardé ce temps. */
    const val CACHE_DETAIL_MS = 10L * 60 * 1000

    /**
     * Quelles lignes charger maintenant : visibles depuis au moins
     * [SEJOUR_MIN_MS], sans guide en session, plus récentes d'abord,
     * bornées par la concurrence restante. Les lignes défilées avant leur
     * tour sont simplement absentes de [visiblesDepuisMs]: abandonnées.
     */
    fun aCharger(
        visiblesDepuisMs: Map<String, Long>,
        dejaEnSession: Set<String>,
        enCours: Int,
        maintenantMs: Long,
    ): List<String> {
        val places = (CONCURRENCE_GUIDE - enCours).coerceAtLeast(0)
        if (places == 0) return emptyList()
        return visiblesDepuisMs.entries
            .filter { (chaine, depuis) ->
                chaine !in dejaEnSession && maintenantMs - depuis >= SEJOUR_MIN_MS
            }
            .sortedByDescending { it.value }
            .take(places)
            .map { it.key }
    }

    // --- Chaînes intelligentes ----------------------------------------------

    /** Règle de chaîne intelligente : mots-clés de l'utilisateur. */
    data class RegleChaine(val id: String, val libelle: String, val motsCles: List<String>)

    /** Une chaîne candidate (playlist de l'utilisateur ou favori). */
    data class Chaine(
        val nom: String,
        val url: String,
        val groupe: String = "",
        val favorite: Boolean = false,
    )

    /**
     * Chaînes correspondant à la règle, favoris d'abord, dédoublonnées par
     * URL. Correspondance sur nom + groupe, pliée (accents/casse), tous les
     * mots-clés requis — une règle « sport fr » ne ramène pas tout le sport.
     */
    fun chainesCorrespondantes(regle: RegleChaine, chaines: List<Chaine>): List<Chaine> {
        val mots = regle.motsCles.map { RechercheUniverselle.plier(it) }.filter { it.isNotEmpty() }
        if (mots.isEmpty()) return emptyList()
        val vues = HashSet<String>()
        return chaines
            .sortedByDescending { it.favorite }
            .filter { chaine ->
                val foin = RechercheUniverselle.plier(chaine.nom + " " + chaine.groupe)
                mots.all { it in foin } && vues.add(chaine.url)
            }
    }

    /** Identifiant stable d'une règle depuis son libellé. */
    fun idRegle(libelle: String): String =
        RechercheUniverselle.plier(libelle).replace(reGuideId, "-").trim('-')

    // --- Focus TV ------------------------------------------------------------

    /**
     * Mémoire de focus par écran : dernier élément focalisé, restauration
     * avec repli, élagage des clés disparues. État immuable.
     */
    data class MemoireFocus(val dernierParEcran: Map<String, String> = emptyMap()) {
        fun noter(ecran: String, cle: String): MemoireFocus =
            copy(dernierParEcran = dernierParEcran + (ecran to cle))

        /** Clé à refocaliser : la mémorisée si elle existe encore, sinon le repli. */
        fun aRestaurer(ecran: String, clesValides: Set<String>, repli: String?): String? {
            val memorisee = dernierParEcran[ecran]
            return if (memorisee != null && memorisee in clesValides) memorisee else repli
        }

        fun elaguer(ecran: String, clesValides: Set<String>): MemoireFocus {
            val memorisee = dernierParEcran[ecran]
            return if (memorisee == null || memorisee in clesValides) this
            else copy(dernierParEcran = dernierParEcran - ecran)
        }
    }

    /** Mode d'entrée : les effets de focus ne se montrent qu'au clavier/D-pad. */
    enum class ModeEntree { CLAVIER, POINTEUR }

    fun montrerFocus(mode: ModeEntree, focalise: Boolean): Boolean =
        focalise && mode == ModeEntree.CLAVIER
}
