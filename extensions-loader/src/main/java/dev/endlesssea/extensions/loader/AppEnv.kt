package dev.endlesssea.extensions.loader

/** Environnement global léger injecté par l'app (langue audio préférée). */
object AppEnv {
    /** "auto" ou un code de langue. "all" est transmis comme "auto". Visible via `app.pref_lang`. */
    @JvmField
    @Volatile
    var preferredAudioLang: String = "auto"

    @JvmField
    @Volatile
    var showNsfw: Boolean = false

    /**
     * Identifiants d'extensions que l'utilisateur a choisi de ne pas voir dans
     * le catalogue (accueil, Explorer, recherche). Elles restent installees et
     * actives : leurs extracteurs continuent de servir les autres sources, et
     * une fiche deja en bibliotheque continue de se lire. C'est un filtre
     * d'affichage, pas une desactivation.
     */
    @JvmField
    @Volatile
    var hiddenCatalogSources: Set<String> = emptySet()

    /**
     * Masquer les sources adultes du catalogue. Distinct de [showNsfw], qui
     * concerne la liste des depots : par defaut on ne masque rien, pour qu'une
     * mise a jour ne fasse jamais disparaitre une source deja installee.
     */
    @JvmField
    @Volatile
    var hideNsfwCatalog: Boolean = false
}
