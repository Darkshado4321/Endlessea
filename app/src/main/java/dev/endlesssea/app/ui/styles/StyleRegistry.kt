package dev.endlesssea.app.ui.styles

/**
 * §personnalisation — mécanique **unique** de choix de style.
 *
 * Constat à l'origine de ce fichier : nous avions quatre mécaniques
 * différentes pour la même idée — `CARD_STYLES` (liste de chaînes),
 * `SectionSkins` (objets), `ThemeProvider.all` (lecteur), `carouselStyle`
 * (préférence libre). Chacune avec sa propre normalisation, ses propres
 * libellés, son propre écran de réglage.
 *
 * Patron en registre de définitions, qui décrit chaque style
 * par une **définition** plutôt que par une branche de `when`:
 *
 * ```
 * StyleDefinition(id, label, description, badge)
 * StyleRegistry(familyId, defaultId, styles)
 * ```
 *
 * Trois propriétés que cela apporte, et qui sont les conditions des §12 et
 * §13 du cahier des charges :
 *
 *  1. **Ajouter un style = ajouter une entrée.** Aucun code d'appel à
 *     modifier, donc les « plusieurs interfaces mélangeables » demandées
 *     restent tenables quand elles seront nombreuses.
 *  2. **[normalize] ne rend jamais une valeur invalide.** Un style supprimé
 *     d'une version à l'autre, ou un réglage corrompu, retombe sur le défaut
 *     au lieu de vider l'écran. C'est le rôle d'une normalisation, et le
 *     rôle que jouait déjà `migrateCardStyle` pour les seules cartes.
 *  3. **Chaque style porte une description.** Aujourd'hui l'utilisateur
 *     choisit un style à l'aveugle, sur son seul nom.
 */
data class StyleDefinition(
    /** Identifiant persisté. Ne doit jamais changer : il est écrit en préférences. */
    val id: String,
    /** Nom affiché, en français (la traduction passe par `t` à l'affichage). */
    val label: String,
    /** Une phrase décrivant ce que ce style change, affichée sous le nom. */
    val description: String = "",
    /** Mention courte facultative : « Nouveau », « Dense ». */
    val badge: String? = null,
)

/**
 * Une famille de styles : les cartes, les carrousels, les habillages du
 * lecteur, les mises en page de résultats de recherche…
 *
 * @param familyId identifiant de la famille, qui sert aussi de clé de
 *   préférence via [prefKey].
 * @param defaultId style appliqué par défaut et cible de repli.
 * @param styles styles proposés, dans l'ordre d'affichage.
 * @param aliases anciens identifiants à faire correspondre aux nouveaux,
 *   pour ne pas réinitialiser le réglage d'un utilisateur qui met à jour.
 */
class StyleRegistry(
    val familyId: String,
    val defaultId: String,
    val styles: List<StyleDefinition>,
    private val aliases: Map<String, String> = emptyMap(),
) {
    init {
        require(styles.isNotEmpty()) { "Une famille de styles ne peut pas être vide : $familyId" }
        require(styles.any { it.id == defaultId }) {
            "Le style par défaut « $defaultId » ne figure pas dans la famille $familyId"
        }
        require(styles.distinctBy { it.id }.size == styles.size) {
            "Identifiants de style en double dans la famille $familyId"
        }
    }

    val ids: List<String> get() = styles.map { it.id }

    /** Clé de préférence de cette famille. */
    fun prefKey(): String = "style_$familyId"

    /**
     * Ramène une valeur enregistrée à un identifiant valide.
     *
     * Accepte un ancien identifiant via [aliases]. Rend [defaultId] pour
     * `null`, une chaîne vide, ou un identifiant inconnu — **jamais** une
     * valeur que l'appelant ne saurait pas rendre.
     */
    fun normalize(stored: String?): String {
        val raw = stored?.trim().orEmpty()
        if (raw.isEmpty()) return defaultId
        if (styles.any { it.id == raw }) return raw
        val aliased = aliases[raw]
        if (aliased != null && styles.any { it.id == aliased }) return aliased
        return defaultId
    }

    /** Définition correspondant à une valeur enregistrée, toujours non nulle. */
    fun definition(stored: String?): StyleDefinition {
        val id = normalize(stored)
        return styles.first { it.id == id }
    }

    /** Vrai si [stored] est un identifiant actuel de la famille (hors alias). */
    fun isKnown(stored: String?): Boolean = stored?.trim() in ids

    /**
     * Cible d'alias pour un ancien identifiant, ou `null` si [stored] est
     * actuel ou inconnu. Sert aux rapports d'import (alias résolus listés
     * séparément des replis sur défaut).
     */
    fun aliasTarget(stored: String?): String? {
        val raw = stored?.trim().orEmpty()
        if (raw.isEmpty() || raw in ids) return null
        return aliases[raw]?.takeIf { it in ids }
    }

    /** Position d'une valeur enregistrée, utile aux sélecteurs par index. */
    fun indexOf(stored: String?): Int = ids.indexOf(normalize(stored))

    /** Style suivant, en bouclant — pour un bouton « style suivant ». */
    fun next(stored: String?): String = ids[(indexOf(stored) + 1) % ids.size]
}

/**
 * Catalogue des familles de styles de l'application.
 *
 * Les familles y sont déclarées une fois, et tout écran de réglage peut les
 * présenter sans rien connaître de leur contenu.
 */
object StyleFamilies {

    /**
     * Cartes de média.
     *
     * Libellés et descriptions repris **mot pour mot** de l'ancien
     * `CARD_STYLE_OPTIONS` de `UiSettingsSection`. Les reformuler aurait
     * change le texte sous les yeux des utilisateurs et invalide les
     * traductions existantes, pour un gain nul.
     */
    val CARDS = StyleRegistry(
        familyId = "card",
        defaultId = "portrait",
        styles = listOf(
            StyleDefinition("portrait", "Portrait net", "Affiche verticale nette, note en pastille en bas à droite."),
            StyleDefinition("exotic", "Vitrine", "Carte bordée, halo coloré et bandeau d'action vif."),
            StyleDefinition("minimal_exotic", "Vitrine épurée", "Carte bordée, titre sur dégradé bas, sans bandeau."),
            StyleDefinition("modern", "Moderne", "Affiche pleine, titre en surimpression sur dégradé sombre."),
            StyleDefinition("list", "Liste", "Une rangée par titre, affiche miniature à gauche, titre complet.", badge = "Dense"),
            StyleDefinition("cover", "Affiches seules", "Planche d'affiches nues, sans aucun titre."),
            // Tranche 2 (P2, ES-052) : variantes rendues par les surfaces.
            StyleDefinition("landscape_rich", "Paysage riche", "Carte large, image paysage et métadonnées détaillées."),
            StyleDefinition("dense_library", "Bibliothèque dense", "Petites affiches serrées, titre court, pensée pour les grandes collections.", badge = "Dense"),
            StyleDefinition("m3_expressive", "Expressive M3", "Formes Material 3 expressives, coins généreux et hiérarchie marquée."),
            StyleDefinition("glass", "Verre", "Carte en verre translucide sur le fond de l'écran."),
            StyleDefinition("poster_meta", "Affiche + méta", "Affiche nette et bloc de métadonnées complet sous le titre."),
        ),
        // Valeurs d'avant 0.12 encore présentes chez des utilisateurs :
        // reprises à l'identique de AppPrefPalettes.migrateCardStyle, pour
        // que les deux chemins ne divergent jamais.
        aliases = mapOf(
            "detail" to "portrait",
            "saikou" to "portrait",
            "poster" to "modern",
            "minimal" to "minimal_exotic",
        ),
    )

    /**
     * Cartes de l'historique / « continuer à regarder » (chantier H).
     * Défaut `bootiful` inchangé = rendu actuel (accueil et écran
     * historique) : migration sans effet pour les réglages existants,
     * les variantes ajoutées sont purement additives. Chaque variante
     * est déclarée dans `HistoryCardSpec` (progression, reprise,
     * épisode/saison, temps restant, actions) et honorée par la même
     * carte partagée sur l'accueil et l'écran historique.
     */
    val HISTORY = StyleRegistry(
        familyId = "history",
        defaultId = "bootiful",
        styles = listOf(
            StyleDefinition("regular", "Classique", "Titre, progression et date, mise en page sobre."),
            StyleDefinition("frosted", "Verre dépoli", "Conteneur en verre translucide sur fond coloré doux."),
            StyleDefinition("bootiful", "Affiche immersive", "Mise en page immersive, l'affiche d'abord."),
            StyleDefinition(
                "resume_rich", "Reprise riche",
                "Vignette paysage, pastille saison/épisode, temps restant et bouton Reprendre visible.",
            ),
            StyleDefinition(
                "compact_line", "Ligne compacte",
                "Rangée dense : petite vignette, progression fine, temps restant, actions en icônes.",
                badge = "Dense",
            ),
            StyleDefinition(
                "poster_progress", "Affiche + progression",
                "Affiche verticale, barre de progression sous l'affiche, épisode et temps restant.",
            ),
            StyleDefinition(
                "minimal_text", "Texte minimal",
                "Sans image : titre, épisode, temps restant et progression fine.",
            ),
        ),
    )

    /**
     * Carrousel de tête de l'accueil. Noms neutres décrivant la
     * disposition ; aucun nom d'autre application n'est affiché.
     * Les axes fins (auto-défilement, délai, actions, indicateurs,
     * nombre, hauteur, badges) sont des params de la famille.
     */
    val CAROUSEL = StyleRegistry(
        familyId = "carousel",
        defaultId = "classic",
        styles = listOf(
            StyleDefinition("classic", "Classique", "Bannière pleine largeur, détails compacts et synopsis court."),
            StyleDefinition("portrait", "Portrait", "Cartes d'affiches verticales qui défilent."),
            StyleDefinition("affiches", "Affiches", "Une grande affiche au centre, la suivante dépasse sur le côté."),
            StyleDefinition("cinematic", "Cinématique", "Grande bannière d'arrière-plan, titre et actions en surimpression."),
            StyleDefinition("landscape", "Paysage", "Cartes larges au format paysage qui défilent."),
            StyleDefinition("top10", "Top 10", "Dix titres numérotés en très grand, affiches en regard."),
            StyleDefinition("minimal", "Minimal", "Bannière discrète, titre seul, sans synopsis."),
            StyleDefinition("none", "Aucun", "Pas de carrousel : l'accueil commence par les rangées."),
            // Tranche 14 (chantier G).
            StyleDefinition("spotlight", "Projecteur", "Peu de titres à la une, segments de progression, bouton pause, défilement lent.", badge = "Nouveau"),
            StyleDefinition("shelf", "Étagère", "Affiches posées sur une étagère, titre sous chaque affiche.", badge = "Nouveau"),
            StyleDefinition("editorial_top", "Classement éditorial", "Rang numéroté et grande carte paysage, comme un classement de magazine.", badge = "Nouveau"),
            StyleDefinition("collections", "Collections", "Cartes mosaïque de quatre affiches, comme des coffrets.", badge = "Nouveau"),
            StyleDefinition("resume_next", "Reprendre / à suivre", "Cartes paysage avec progression et bouton lecture, pensées pour continuer.", badge = "Nouveau"),
            StyleDefinition("pinned_searches", "Recherches épinglées", "Cartes compactes façon recherches sauvegardées, loupe et titre.", badge = "Nouveau"),
            StyleDefinition("panorama", "Panorama", "Bandeau très large qui dépasse sur les côtés, titre en surimpression.", badge = "Nouveau"),
            StyleDefinition("hero_tv", "Hero TV", "Très grand hero lisible à distance, grandes actions, pensé télécommande.", badge = "Nouveau"),
            StyleDefinition("poster_wall", "Mur d'affiches", "Grille d'affiches serrées, presque sans texte.", badge = "Nouveau"),
            StyleDefinition("mosaic", "Mosaïque", "Tuiles de tailles variées qui défilent, grandes et petites affiches mêlées.", badge = "Nouveau"),
            StyleDefinition("genre_hubs", "Univers par genre", "Une grande carte par genre, affiche en fond et nom du genre en avant.", badge = "Nouveau"),
            StyleDefinition("queue_next", "File à suivre", "Liste numérotée compacte, comme une file d'attente de lecture.", badge = "Nouveau"),
            StyleDefinition("calendar_day", "Sorties du jour", "Cartes paysage avec pastille de sortie, pensées pour le programme.", badge = "Nouveau"),
            StyleDefinition("ambient", "Ambiant", "Grande image calme, titre discret, défilement très lent, aucune action.", badge = "Nouveau"),
        ),
    )

    /**
     * Barre de navigation.
     *
     * `AppPrefs.setNavBarStyle` n'opérait **aucune** validation : n'importe
     * quelle chaîne était enregistrée telle quelle. Passer par le registre
     * ferme ce trou.
     */
    val NAVBAR = StyleRegistry(
        familyId = "navbar",
        // Tranche 1 (ES-042) : aligné sur le défaut réellement persisté par
        // AppPrefs ("reference") ; "classic" ici faisait retomber une valeur
        // inconnue sur un rendu différent du défaut de l'application.
        defaultId = "reference",
        styles = listOf(
            StyleDefinition("classic", "Classique", "Pilule avec icône et libellé."),
            StyleDefinition("dynamic", "Pilule dynamique", "L'onglet actif s'étire avec son libellé, les autres restent en icône."),
            StyleDefinition("reference", "Pilule flottante", "Barre étroite centrée sur 85 % de la largeur, onglet actif nettement élargi, transition avec rebond."),
            // Tranche 2 (P2, ES-042).
            StyleDefinition("docked_m3", "Barre M3 ancrée", "Barre Material 3 pleine largeur, ancrée en bas."),
            StyleDefinition("orb_pill", "Orbe + pilule", "Pilule de navigation et orbe de recherche séparée."),
            StyleDefinition("liquid_glass", "Verre liquide", "Pilule en verre liquide translucide sur le contenu."),
            StyleDefinition("top_bar", "Barre haute", "Navigation en haut de l'écran, rien en bas."),
            StyleDefinition("drawer", "Tiroir latéral", "Menu latéral coulissant, aucun onglet permanent."),
            StyleDefinition("rail", "Rail latéral", "Rail vertical d'icônes sur le côté, forcé même sur téléphone."),
        ),
    )

    /**
     * §es-021 : familles supplementaires. En tranche 1, limitees aux
     * variantes deja rendues par l'application 2.0.29 ; la tranche 2 (P2)
     * ajoute les variantes ci-dessous, rendues par les surfaces de la
     * meme tranche. Les identifiants historiques sont ceux deja persistés
     * par AppPrefs/SectionSkins et ne changent pas.
     */

    /** Habillage global (`style_interface`). */
    val SURFACE = StyleRegistry(
        familyId = "surface",
        defaultId = "endless_sea",
        styles = listOf(
            StyleDefinition("endless_sea", "Endless Sea", "Verre dépoli adaptatif, dégradés doux et barre flottante."),
            StyleDefinition("epure_m3", "Épuré M3", "Cartes Material Design 3 nettes sans effet verre ni halos."),
            StyleDefinition("minimal", "Minimal", "Surfaces plates, bordures légères et densité calme."),
            // Tranche 2 (P2).
            StyleDefinition("glass", "Verre", "Surfaces en verre translucide sur le fond choisi."),
            StyleDefinition("m3_expressive", "Expressive M3", "Material 3 expressif : formes et hiérarchie marquées."),
            StyleDefinition("amoled", "AMOLED", "Noir pur, surfaces quasi noires, halos éteints."),
            StyleDefinition("compact", "Compacte", "Densité resserrée, marges réduites, plus de contenu à l'écran.", badge = "Dense"),
        ),
    )

    /**
     * Fond d'ecran. Il n'a pas de cle unique en 2.0.29 : il se deduit de
     * `bg_image_uri` (image choisie, prioritaire), `glass_bg_follow_banner`
     * (banniere du dernier titre suivi) et du verre liquide. Les
     * identifiants ci-dessous nomment ces quatre rendus existants ; la
     * migration du modele composable fait la deduction, le miroir legacy
     * ne touche jamais a l'image choisie par l'utilisateur.
     */
    val BACKGROUND = StyleRegistry(
        familyId = "background",
        defaultId = "liquid",
        styles = listOf(
            StyleDefinition("liquid", "Liquide animé", "Dégradé liquide animé derrière l'interface."),
            StyleDefinition("image", "Image personnalisée", "Image choisie par l'utilisateur, assombrie et floutable."),
            StyleDefinition("banner", "Bannière suivie", "Bannière du dernier titre consulté comme fond."),
            StyleDefinition("plain", "Uni / thème", "Fond uni du thème, sans image ni liquide."),
            // Tranche 2 (P2, ES-039). Aucun flou plein écran permanent :
            // ces fonds sont des dégradés statiques ou bornés par palier.
            StyleDefinition("mesh", "Maille colorée", "Dégradé en maille de couleurs douces, statique."),
            StyleDefinition("cover_halo", "Halo de couverture", "Halo coloré tiré de l'affiche du titre courant."),
            StyleDefinition("profile_gradient", "Dégradé de profil", "Dégradé propre au profil actif."),
            StyleDefinition("amoled", "Noir AMOLED", "Noir pur, aucun halo ni dégradé."),
            StyleDefinition("aurora", "Aurore", "Voiles colorés lents façon aurore, bornés par palier qualité."),
        ),
    )

    /**
     * Fiche titre (`section_skin_details`, voir SectionSkins). Noms
     * neutres ; les axes fins (en-tête, fond, actions, infos,
     * similaires, onglets, alignement, taille d'affiche,
     * anti-spoiler épisodes) sont des params mélangeables.
     */
    val DETAILS = StyleRegistry(
        familyId = "details",
        defaultId = "ambiance",
        styles = listOf(
            StyleDefinition("ambiance", "Ambiance", "Bannière floutée sur toute la page, halos tirés de l'affiche."),
            StyleDefinition("banniere", "Bannière nette", "Bannière nette en haut, à hauteur fixe, fondue vers le fond."),
            StyleDefinition("bleed", "Pleine page", "Haute bannière nette fondue vers le fond, affiche et titre centrés par-dessus."),
            StyleDefinition("framed_halo", "Halo encadré", "Affiche encadrée entourée d'un halo tiré de ses couleurs, sans image de fond."),
            StyleDefinition("classic", "Classique", "En-tête classique : affiche à gauche, informations à droite, bandeau tonal."),
            StyleDefinition("no_background", "Sans fond", "Fond uni du thème et en-tête texte seul, sans affiche : lisibilité maximale."),
            // Tranche 14 (chantier G).
            StyleDefinition("poster_rich", "Affiche riche", "Grande affiche et colonne riche : note, genres, statut et métadonnées en avant.", badge = "Nouveau"),
            StyleDefinition("tabs_overview", "Onglets aperçu", "Onglets Aperçu / Épisodes en haut de la fiche, en-tête net sur bannière.", badge = "Nouveau"),
            StyleDefinition("cinematic_logo", "Cinématique titre", "Bannière plein cadre, titre en très grand comme un logo, grandes actions.", badge = "Nouveau"),
            StyleDefinition("editorial", "Éditoriale", "Fiche magazine : surtitre, grand titre, filet, infos en texte éditorial.", badge = "Nouveau"),
            StyleDefinition("compact_list", "Compacte liste", "Petite affiche, infos en liste dense, actions en icônes libellées.", badge = "Nouveau"),
            StyleDefinition("glass_card", "Carte verre", "En-tête dans une carte en verre translucide sur fond flouté.", badge = "Nouveau"),
            StyleDefinition("tv_wide", "TV large", "Fiche large lisible à distance, deux volets et grandes actions télécommande.", badge = "Nouveau"),
            StyleDefinition("relations_first", "Relations d'abord", "Similaires et relations en tête des extras, avant bande-annonce et personnages.", badge = "Nouveau"),
            StyleDefinition("episodes_first", "Épisodes d'abord", "Un seul défilement : les épisodes juste après les actions, les infos ensuite.", badge = "Nouveau"),
            StyleDefinition("library_sober", "Bibliothèque sobre", "Sans image de fond, infos à plat, actions empilées, comme une fiche de bibliothèque.", badge = "Nouveau"),
            StyleDefinition("two_blocks", "Deux blocs", "Deux blocs stables en un défilement : vue d'ensemble puis épisodes, sans onglets.", badge = "Nouveau"),
            StyleDefinition("side_panel", "Panneau latéral", "Sur grand écran, infos en panneau latéral et épisodes à côté ; liste sobre sur téléphone.", badge = "Nouveau"),
            StyleDefinition("gallery", "Galerie d'images", "Bannière et affiche en galerie sélectionnable, similaires en grille.", badge = "Nouveau"),
        ),
    )

    /** Bibliothèque (`section_skin_library`, voir SectionSkins). */
    val LIBRARY = StyleRegistry(
        familyId = "library",
        defaultId = "shelf",
        styles = listOf(
            StyleDefinition("shelf", "Étagère", "Destinations en haut, grille d'affiches dense."),
            StyleDefinition("tabs", "Onglets classiques", "Une rangée d'onglets par catégorie."),
            // Tranche 2 (P2, ES-060).
            StyleDefinition("dense_grid", "Grille dense", "Grille d'affiches serrée, maximum de titres visibles.", badge = "Dense"),
            StyleDefinition("list", "Liste", "Une rangée par titre, métadonnées complètes."),
            StyleDefinition("folders", "Dossiers", "Catégories présentées en dossiers repliables."),
        ),
    )

    /** Habillage du lecteur (`player_theme`, voir ThemeProvider). */
    val PLAYER = StyleRegistry(
        familyId = "player",
        defaultId = "cinema",
        styles = listOf(
            StyleDefinition("cinema", "Essentiel", "Capsules en verre, dock d'outils complet."),
            StyleDefinition("epure", "Épuré", "Icônes nues, voile discret, même personnalisation."),
            // Tranche 3 (P4, ES-092).
            StyleDefinition("minimal_gestes", "Minimal gestes", "Presque rien à l'écran, les gestes font le reste."),
            StyleDefinition("pro", "Pro", "Outils libellés, accès direct aux réglages avancés."),
            StyleDefinition("liquide_verre", "Liquide verre", "Pastilles translucides bornées, aucun flou permanent."),
            StyleDefinition("tv_focus", "TV focus", "Grands éléments focalisables au D-pad."),
            // Tranche 14 (chantier J), enregistrés en intégration M :
            // rendus par ThemeProvider, aperçus PlayerThemePreviews.
            StyleDefinition("cinematique", "Cinématique", "Grand bouton lecture plein teinté par l'affiche, dock capsule en verre, voile profond.", badge = "Nouveau"),
            StyleDefinition("minimal", "Minimal", "Icônes nues, petit bouton lecture, dock compact forcé.", badge = "Nouveau"),
            StyleDefinition("gestes", "Gestes", "Centre lecture seule, titre masqué, dock compact de secours : les gestes font le reste.", badge = "Nouveau"),
        ),
        // Anciens habillages retires : meme repli que migratePlayerTheme.
        aliases = mapOf(
            "default" to "cinema", "zen" to "cinema", "orbit" to "cinema",
            "compactbar" to "cinema", "neonframe" to "cinema",
            "split" to "cinema", "floating" to "cinema",
        ),
    )

    /** Animations d'interface (`enable_animation`). */
    val MOTION = StyleRegistry(
        familyId = "motion",
        defaultId = "enabled",
        styles = listOf(
            StyleDefinition("enabled", "Animations activées", "Transitions et défilements animés."),
            StyleDefinition("disabled", "Animations réduites", "Aucune animation d'interface superflue."),
        ),
    )

    /** Police d'interface (`font_id`, aussi référencée par le thème). */
    val TYPOGRAPHY = StyleRegistry(
        familyId = "typography",
        defaultId = "system",
        styles = listOf(
            StyleDefinition("system", "Système", "Police par défaut de l'appareil."),
            StyleDefinition("outfit", "Outfit", "Géométrique et ronde."),
            StyleDefinition("rubik", "Rubik", "Légèrement arrondie, très lisible."),
            StyleDefinition("lora", "Lora", "Serif éditoriale."),
        ),
    )

    /**
     * Accueil. Défaut `standard` = rendu actuel vérifié : `LazyColumn`
     * de rangées sous le carrousel (HomeScreen). Aucune clé legacy :
     * famille absente d'un ancien document = défaut. Le style de
     * rangée (`row_style`) et l'espacement sont des params effectifs.
     */
    val HOME = StyleRegistry(
        familyId = "home",
        defaultId = "standard",
        styles = listOf(
            StyleDefinition("standard", "Standard", "Carrousel puis rangées de catalogues, comme aujourd'hui."),
            StyleDefinition("cinematic", "Cinématique", "Accueil centré sur une grande bannière, rangées en dessous."),
            StyleDefinition("compact", "Compact", "Rangées resserrées, plus de titres sans défiler.", badge = "Dense"),
            StyleDefinition("board", "Tableau", "Collections et reprises d'abord, en blocs ordonnables, sans hero."),
            StyleDefinition("minimal", "Minimal", "Peu de blocs, titres seuls, calme visuel."),
            // Tranche 14 (chantier G).
            StyleDefinition("personal", "Personnel d'abord", "Reprendre, collections et recherches épinglées avant le catalogue.", badge = "Nouveau"),
            StyleDefinition("calm", "Calme", "Très peu de blocs, grandes respirations, hero ambiant discret.", badge = "Nouveau"),
            StyleDefinition("library_first", "Bibliothèque d'abord", "Aucun hero : reprise et collections en étagères, catalogue ensuite.", badge = "Nouveau"),
            StyleDefinition("editorial_home", "Éditorial", "Projecteur à la une et rangées éditoriales espacées.", badge = "Nouveau"),
            StyleDefinition("tv_home", "Salon TV", "Grand hero et rangées paysage lisibles à distance.", badge = "Nouveau"),
            StyleDefinition("dense_wall", "Mur dense", "Mur d'affiches et rangées en grille serrée, maximum de titres.", badge = "Dense"),
            StyleDefinition("discovery", "Découverte", "Mosaïque, nouveautés et pour vous avant le catalogue complet.", badge = "Nouveau"),
            StyleDefinition("agenda", "Programme", "Calendrier et sorties du jour d'abord, puis reprendre et rangées.", badge = "Nouveau"),
        ),
    )

    /**
     * Explorer (tranche 2, P2, ES-062). Défaut `grid` = rendu actuel
     * vérifié : grille d'affiches (`LazyVerticalGrid`, CalmExploreScreen).
     */
    val EXPLORE = StyleRegistry(
        familyId = "explore",
        defaultId = "grid",
        styles = listOf(
            StyleDefinition("grid", "Grille", "Grille d'affiches, comme aujourd'hui."),
            StyleDefinition("list", "Liste", "Une rangée par titre, métadonnées complètes."),
            StyleDefinition("rows_by_source", "Rangées par source", "Une rangée horizontale par source/catalogue."),
            StyleDefinition("dense_grid", "Grille dense", "Grille serrée, maximum de titres visibles.", badge = "Dense"),
        ),
    )

    /**
     * Recherche (tranche 2, P2, ES-062/071). Défaut `grouped` = rendu
     * actuel vérifié : résultats ordonnés par groupe de source
     * (`SearchOrdering.Mode.GROUPED`) dans la grille de SearchScreen.
     */
    val SEARCH = StyleRegistry(
        familyId = "search",
        defaultId = "grouped",
        styles = listOf(
            StyleDefinition("grouped", "Groupée par source", "Résultats regroupés par source, comme aujourd'hui."),
            StyleDefinition("grid", "Grille", "Grille unique, toutes sources mélangées par pertinence."),
            StyleDefinition("list", "Liste", "Une rangée par résultat, métadonnées complètes."),
            StyleDefinition("rows_by_source", "Rangées par source", "Une rangée horizontale par source."),
        ),
    )

    /**
     * Téléchargements (tranche 2, P2, ES-063). Défaut `cards` = rendu
     * actuel vérifié : cartes dédiées en liste verticale
     * (`DownloadCard`, DownloadsScreen).
     */
    val DOWNLOADS = StyleRegistry(
        familyId = "downloads",
        defaultId = "cards",
        styles = listOf(
            StyleDefinition("cards", "Cartes", "Une carte par téléchargement, comme aujourd'hui."),
            StyleDefinition("dense_list", "Liste dense", "Rangées compactes, état et taille en un coup d'œil.", badge = "Dense"),
            StyleDefinition("grouped_title", "Groupé par titre", "Épisodes regroupés sous leur titre."),
            StyleDefinition("grouped_season", "Groupé par saison", "Épisodes regroupés par titre puis par saison."),
            StyleDefinition("grouped_profile", "Groupé par profil", "Téléchargements regroupés par profil propriétaire."),
            StyleDefinition("poster_grid", "Grille d'affiches", "Affiches terminées et en cours en grille, état sous chaque affiche.", badge = "Affiches"),
            StyleDefinition("queue_offline", "File et hors-ligne", "Deux sections : la file d'abord, puis les fichiers prêts hors ligne."),
        ),
    )

    /** Toutes les familles connues, pour les écrans de réglage génériques. */
    val all: List<StyleRegistry> = listOf(
        SURFACE, BACKGROUND, NAVBAR, CAROUSEL, HOME, CARDS, HISTORY,
        DETAILS, LIBRARY, EXPLORE, SEARCH, DOWNLOADS, PLAYER, MOTION,
        TYPOGRAPHY,
    )

    fun byId(familyId: String): StyleRegistry? = all.firstOrNull { it.familyId == familyId }

    /**
     * Options au format attendu par `ChoiceDialog`: (id, libellé, description).
     */
    fun StyleRegistry.asChoiceOptions(): List<Triple<String, String, String>> =
        styles.map { Triple(it.id, it.label, it.description) }
}
