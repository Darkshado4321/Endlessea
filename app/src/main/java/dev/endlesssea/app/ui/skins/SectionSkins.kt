package dev.endlesssea.app.ui.skins

/**
 * Registre des présentations disponibles, section par section.
 *
 * §presentations-modulaires : l'application n'avait qu'un style d'interface
 * global (`endless_sea` / `epure_m3` / `minimal`) qui n'agissait que sur
 * l'habillage — barre de navigation, verre, bordures. Impossible de choisir
 * une présentation d'accueil et une autre de bibliothèque. Ce registre rend
 * le choix indépendant pour chaque section.
 *
 * Règle de ce fichier : **on n'inscrit ici qu'une présentation réellement
 * implémentée**. Une entrée de catalogue sans écran derrière produit un
 * réglage qui ne fait rien, ce que l'on refuse explicitement. Les sections
 * qui n'ont encore qu'une seule présentation n'apparaissent donc pas dans
 * [sections] tant qu'une deuxième n'existe pas.
 */
object SectionSkins {

    /** Identifiants de section, stables : ils servent de clé de préférence. */
    const val SECTION_LIBRARY = "library"
    const val SECTION_DETAILS = "details"

    /**
     * Une présentation possible pour une section.
     *
     * @param id clé persistée.
     * @param title libellé affiché dans les réglages.
     * @param description ce qui change concrètement à l'écran.
     * @param inspiration référence dont la présentation s'inspire, affichée
     *   telle quelle à l'utilisateur pour qu'il sache ce qu'il choisit.
     */
    data class Skin(
        val id: String,
        val title: String,
        val description: String,
        val inspiration: String,
    )

    data class Section(
        val id: String,
        val title: String,
        val description: String,
        val skins: List<Skin>,
    ) {
        val defaultSkin: String get() = skins.first().id

        fun normalize(value: String?): String =
            skins.firstOrNull { it.id == value }?.id ?: defaultSkin
    }

    val sections: List<Section> = listOf(
        Section(
            id = SECTION_LIBRARY,
            title = "Bibliothèque",
            description = "Organisation des titres suivis, catégories et filtres",
            skins = listOf(
                Skin(
                    id = "shelf",
                    title = "Étagère",
                    description = "Destinations en haut, grille d'affiches dense, " +
                        "sections « Reprendre » et « Récemment ajoutés ».",
                    inspiration = "AnymeX",
                ),
                Skin(
                    id = "tabs",
                    title = "Onglets classiques",
                    description = "Une rangée d'onglets par catégorie, catégories " +
                        "personnelles au même niveau que les natives.",
                    inspiration = "Aniyomi / CloudStream",
                ),
            ),
        ),
        Section(
            id = SECTION_DETAILS,
            title = "Page de détails",
            description = "En-tête de la fiche : affiche, bannière et titre",
            skins = listOf(
                Skin(
                    id = "ambiance",
                    title = "Ambiance",
                    description = "Bannière floutée sur toute la page, halos colorés " +
                        "tirés de l'affiche. La fiche baigne dans les couleurs du titre.",
                    inspiration = "Endless Sea",
                ),
                Skin(
                    id = "banniere",
                    title = "Bannière nette",
                    description = "Bannière nette en haut, à hauteur fixe, fondue " +
                        "vers le fond de page. Le reste de la fiche reste lisible.",
                    inspiration = "Zangetsu",
                ),
            ),
        ),
    )

    fun section(id: String): Section? = sections.firstOrNull { it.id == id }

    /** Clé de préférence d'une section. */
    fun prefKey(sectionId: String): String = "section_skin_$sectionId"
}
