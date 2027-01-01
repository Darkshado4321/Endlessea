package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `data/account/SyncGuard.kt` — une sync qui retirerait beaucoup attend la
 * décision de la personne, avec compteurs et premiers noms ;
 * `data/account/DeviceSettings.kt` — réglages d'appareil qui ne syncent
 * jamais : look, langue, stockage, verrouillage, sync elle-même ;
 * `data/account/SyncMerge.kt` — parties synchronisables par interrupteur) —
 * **garde-fous de synchronisation**.
 *
 * Protège les données de Lea : avant d'appliquer une fusion (sync ou
 * restauration) qui ferait disparaître une part importante de la
 * bibliothèque ou décocherait beaucoup d'épisodes vus, on s'arrête et on
 * demande, sauvegarde préalable à l'appui. Et certains réglages restent
 * à l'appareil, quoi qu'il arrive.
 */
object GardeSync {

    /** Ce qu'une fusion retirerait, pour l'écran de confirmation. */
    data class GrosChangement(
        val titresRetires: Int,
        val titresBibliotheque: Int,
        val episodesDevus: Int,
        /** Premiers noms concernés, pour reconnaître l'ampleur. */
        val noms: List<String>,
    )

    const val NOMS_MONTRES = 8

    /**
     * Détecte un gros changement entre l'état local et l'état fusionné.
     *
     * @param bibliothequeLocale ids en bibliothèque ici.
     * @param bibliothequeFusionnee ids en bibliothèque après fusion.
     * @param vusLocaux épisodes vus ici, par titre (compteur).
     * @param vusFusionnes épisodes vus après fusion, par titre.
     * @param noms nom affichable par id.
     *
     * Seuils (repris de la référence, adaptés aux épisodes) : ≥100 titres retirés
     * ou ≥10 représentant au moins le quart de la bibliothèque ; ≥500
     * épisodes dé-vus ou ≥100 représentant au moins le quart des vus.
     * Une petite bibliothèque ne bloque jamais.
     */
    fun grosChangement(
        bibliothequeLocale: Set<String>,
        bibliothequeFusionnee: Set<String>,
        vusLocaux: Map<String, Int> = emptyMap(),
        vusFusionnes: Map<String, Int> = emptyMap(),
        noms: Map<String, String> = emptyMap(),
    ): GrosChangement? {
        val retires = bibliothequeLocale - bibliothequeFusionnee
        val totalVus = vusLocaux.values.sum()
        val devus = vusLocaux.entries.sumOf { (id, vus) ->
            (vus - (vusFusionnes[id] ?: 0)).coerceAtLeast(0)
        }
        val beaucoupRetires = retires.size >= 100 ||
            (retires.size >= 10 && retires.size * 4 >= bibliothequeLocale.size)
        val beaucoupDevus = devus >= 500 || (devus >= 100 && devus * 4 >= totalVus)
        if (!beaucoupRetires && !beaucoupDevus) return null
        return GrosChangement(
            titresRetires = retires.size,
            titresBibliotheque = bibliothequeLocale.size,
            episodesDevus = devus,
            noms = retires.sorted().take(NOMS_MONTRES).map { noms[it] ?: it },
        )
    }

    /** Décision de l'utilisateur face à un gros changement. */
    enum class Decision { GARDER_LE_MIEN, LAISSER_PASSER_APRES_SAUVEGARDE }

    // --- Réglages d'appareil, jamais synchronisés ---------------------------

    /**
     * Préfixes de clés de réglages propres à l'appareil : apparence,
     * disposition, langue, cache/stockage, téléchargements, sécurité/
     * verrouillage, mises à jour, sauvegardes, session, contrôles, profil
     * local, et la sync elle-même. Tout le reste peut syncer si
     * l'utilisateur l'a activé.
     */
    private val PREFIXES_APPAREIL = listOf(
        "app.", "layout.", "theme.", "cache.", "debug.", "downloads.",
        "security.", "appupdate.", "backup.", "session.", "controls.",
        "profile.", "sync.", "device.",
    )

    private val NOMS_APPAREIL = setOf(
        "themeMode", "onboarding.done", "settings.seen", "lastUpdateCheck",
        "lastSourceCheck", "library.update.background",
    )

    /** Ce réglage doit-il rester sur cet appareil ? */
    fun estReglageAppareil(cle: String): Boolean =
        cle in NOMS_APPAREIL || PREFIXES_APPAREIL.any { cle.startsWith(it) }

    /** Filtre une carte de réglages avant envoi en sync. */
    fun <V> filtrerPourSync(reglages: Map<String, V>): Map<String, V> =
        reglages.filterKeys { !estReglageAppareil(it) }

    // --- Parties synchronisables -------------------------------------------

    /** Interrupteurs « ce qui synce » ; la bibliothèque synce toujours. */
    data class Parties(
        val progression: Boolean = true,
        val categories: Boolean = true,
        val reglages: Boolean = false,
        val sources: Boolean = true,
        val listes: Boolean = true,
    )
}
