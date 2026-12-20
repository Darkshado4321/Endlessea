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

    /** Cartes de média. Reprend les six styles existants, descriptions ajoutées. */
    val CARDS = StyleRegistry(
        familyId = "card",
        defaultId = "portrait",
        styles = listOf(
            StyleDefinition("portrait", "Affiche", "Affiche verticale classique, titre en dessous."),
            StyleDefinition("exotic", "Exotique", "Coins très arrondis et ombre portée marquée."),
            StyleDefinition("minimal_exotic", "Exotique sobre", "Comme Exotique, sans l'ombre ni les badges."),
            StyleDefinition("modern", "Moderne", "Titre et note posés sur l'affiche, sur un voile."),
            StyleDefinition("list", "Liste", "Une ligne par titre, vignette à gauche.", badge = "Dense"),
            StyleDefinition("cover", "Couverture", "Grande image, texte minimal."),
        ),
        // Valeurs d'avant 0.12 encore presentes chez des utilisateurs :
        // reprises telles quelles de AppPrefPalettes.migrateCardStyle, pour
        // que les deux chemins ne divergent jamais.
        aliases = mapOf(
            "detail" to "portrait",
            "saikou" to "portrait",
            "poster" to "modern",
            "minimal" to "minimal_exotic",
        ),
    )

    /** Carrousel de tête de l'accueil. */
    val CAROUSEL = StyleRegistry(
        familyId = "carousel",
        defaultId = "classic",
        styles = listOf(
            StyleDefinition("classic", "Classique", "Bannière pleine largeur avec résumé compact.", badge = "AnymeX"),
            StyleDefinition("portrait", "Portrait", "Affiches verticales défilant côte à côte.", badge = "AnymeX"),
            StyleDefinition("affiches", "Aperçu", "Affiche centrale mise en avant, voisines entrevues."),
        ),
    )

    /** Toutes les familles connues, pour les écrans de réglage génériques. */
    val all: List<StyleRegistry> = listOf(CARDS, CAROUSEL)

    fun byId(familyId: String): StyleRegistry? = all.firstOrNull { it.familyId == familyId }
}
