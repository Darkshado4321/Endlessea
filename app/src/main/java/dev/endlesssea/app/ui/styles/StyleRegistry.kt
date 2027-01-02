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
 * Patron repris d'AnymeX (`CarouselStyleRegistry`), qui décrit chaque style
 * par une **définition** plutôt que par une branche de `when` :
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
 *     au lieu de vider l'écran. C'est le `normalizeIndex()` d'AnymeX, et le
 *     rôle que jouait déjà `migrateCardStyle` pour les seules cartes.
 *  3. **Chaque style porte une description.** Aujourd'hui l'utilisateur
 *     choisit un style à l'aveugle, sur son seul nom.
 */
data class StyleDefinition(
    /** Identifiant persisté. Ne doit jamais changer : il est écrit en préférences. */
    val id: String,
    /** Nom affiché, en français (la traduction passe par `t()` à l'affichage). */
    val label: String,
    /** Une phrase décrivant ce que ce style change, affichée sous le nom. */
    val description: String = "",
    /** Mention courte facultative : « Nouveau », « Dense », « Inspiré de… ». */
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

    /** Cartes de l'historique de lecture. */
    val HISTORY = StyleRegistry(
        familyId = "history",
        defaultId = "bootiful",
        styles = listOf(
            StyleDefinition("regular", "Classique", "Carte horizontale compacte, titre, progression et date."),
            StyleDefinition("frosted", "Verre dépoli", "Carte horizontale translucide, contraste renforcé et profondeur douce."),
            StyleDefinition("bootiful", "Affiche immersive", "Carte horizontale immersive, affiche et informations équilibrées."),
            StyleDefinition("cinematic", "Vitrine horizontale", "Visuel paysage, métadonnées compactes et progression immédiatement lisible."),
        ),
    )

    /** Carrousel de tête de l'accueil. */
    val CAROUSEL = StyleRegistry(
        familyId = "carousel",
        defaultId = "classic",
        styles = listOf(
            StyleDefinition("classic", "Classique", "Bannière pleine largeur, détails compacts et synopsis court."),
            StyleDefinition("portrait", "Portrait", "Cartes d'affiches verticales qui défilent."),
            StyleDefinition("affiches", "Affiches", "Une grande affiche au centre, la suivante dépasse sur le côté."),
            StyleDefinition("cinematic", "Cinématique", "Grande bannière d'arrière-plan, titre et actions en surimpression."),
            StyleDefinition("landscape", "Paysage", "Cartes larges au format paysage qui défilent."),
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
        defaultId = "classic",
        styles = listOf(
            StyleDefinition("classic", "Classique", "Pilule avec icône et libellé."),
            StyleDefinition("dynamic", "Pilule dynamique", "L'onglet actif s'étire avec son libellé, les autres restent en icône."),
            StyleDefinition("reference", "Pilule flottante", "Barre étroite centrée sur 85 % de la largeur, onglet actif nettement élargi, transition avec rebond."),
        ),
    )

    /** Toutes les familles connues, pour les écrans de réglage génériques. */
    val all: List<StyleRegistry> = listOf(CARDS, HISTORY, CAROUSEL, NAVBAR)

    fun byId(familyId: String): StyleRegistry? = all.firstOrNull { it.familyId == familyId }

    /**
     * Options au format attendu par `ChoiceDialog` : (id, libellé, description).
     */
    fun StyleRegistry.asChoiceOptions(): List<Triple<String, String, String>> =
        styles.map { Triple(it.id, it.label, it.description) }
}
