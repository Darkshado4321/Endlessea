@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package dev.endlesssea.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t

/**
 * Tranche 14, chantier I — socle beauté des écrans Recherche / Explorer /
 * Bibliothèque / Historique / Extensions (+ en-tête Paramètres).
 *
 * Code original, noms neutres, aucun nom d'autre application. Le système
 * global de boutons arrive par un autre chantier : ici, seulement des
 * composants locaux sobres sur Material 3, avec états sélectionné /
 * chargement / désactivé lisibles, cibles 48 dp et focus D-pad natif
 * (Surface/FilterChip cliquables = focusables, anneau système conservé).
 *
 * Règles du socle (rapport 14-E §0) :
 * - tokens uniques d'espacement et de rayon ci-dessous ;
 * - un seul en-tête d'écran, trois comportements effectifs ;
 * - verre réservé aux surfaces flottantes (en-tête flottant, feuilles) :
 *   le contenu posé utilise des surfaces tonales pleines, jamais deux
 *   verres emboîtés ;
 * - une seule rangée de filtres visible, le reste dans la feuille
 *   « Filtres » ; la navigation n'est jamais un chip de filtre (tuiles) ;
 * - états vide / chargement / erreur unifiés, sans logo répété ;
 * - squelettes de même silhouette que le contenu.
 *
 * Params document lus par les écrans (famille = explore/search/library/
 * history/extensions/settings) :
 * - `header_mode`: `fixe` | `retractable` | `flottant` (alias anglais
 *   acceptés) ; défaut par famille documenté dans chaque écran.
 * - `beauty`: variante beauté de l'écran (calme/dense/vitrine/liste/
 *   contenu/sources/etagere/statuts/dossiers/reprendre/journal/magasin/
 *   grille…) ; à défaut, dérivée de la variante existante de la famille,
 *   donc aucun réglage existant ne devient inerte.
 * - `density`: `compact|comfortable|spacious` (existant), combinée à la
 *   variante beauté pour la largeur de colonne ET l'écart de grille.
 */

/** Échelle d'espacement unique (dp) : 4/8/12/16/24/32. */
object EsSpace {
    const val XS = 4
    const val SM = 8
    const val MD = 12
    const val LG = 16
    const val XL = 24
    const val XXL = 32

    /** Marge latérale d'écran ; 20 dp dès 600 dp de largeur. */
    fun screenMarginDp(widthDp: Int): Int = if (widthDp >= 600) 20 else LG

    /** Dégagement bas unique pour la pilule de navigation flottante. */
    const val BOTTOM_NAV_CLEARANCE = 112
}

/** Rayons uniques (dp) : carte 20, tuile 16, chip 12, feuille 28. */
object EsRadius {
    const val CARD = 20
    const val TILE = 16
    const val CHIP = 12
    const val SHEET = 28
    const val PILL = 999
}

/** Comportement de l'en-tête d'écran unique. */
enum class EsHeaderMode { FIXED_COMPACT, COLLAPSING, FLOATING_GLASS }

/** Logique pure du socle beauté : testable sans Compose ni Android. */
object EsBeautyLogic {

    fun parseHeaderMode(raw: String?, default: EsHeaderMode): EsHeaderMode =
        when (raw?.trim()?.lowercase()?.replace('-', '_')) {
            "fixe", "fixed", "compact", "fixe_compact", "fixed_compact" ->
                EsHeaderMode.FIXED_COMPACT
            "retractable", "rétractable", "collapsing", "collapse", "grand_titre" ->
                EsHeaderMode.COLLAPSING
            "flottant", "floating", "verre", "glass", "flottant_verre", "floating_glass" ->
                EsHeaderMode.FLOATING_GLASS
            else -> default
        }

    /** Mode d'en-tête effectif : `header_mode`, sinon alias `header`/`en_tete`. */
    fun headerMode(params: Map<String, String>, default: EsHeaderMode): EsHeaderMode =
        parseHeaderMode(
            params["header_mode"] ?: params["header"] ?: params["en_tete"],
            default,
        )

    private fun norm(raw: String?): String? =
        raw?.trim()?.lowercase()?.replace('-', '_')?.replace(' ', '_')
            ?.takeIf { it.isNotEmpty() }

    /**
     * Variante beauté effective. Un param `beauty` explicite gagne ; sinon
     * la variante existante de la famille est traduite (aucun choix déjà
     * fait par l'utilisateur ne change de sens) ; sinon le défaut calme
     * de la famille.
     */
    fun beautyVariant(
        family: String,
        existingChoice: String?,
        params: Map<String, String>,
    ): String {
        val explicit = norm(params["beauty"] ?: params["variante_beaute"] ?: params["presentation"])
        if (explicit != null) return normalizeBeauty(family, explicit)
        return when (family) {
            "search" -> when (norm(existingChoice)) {
                "grid" -> "grille"
                "list" -> "liste"
                "rows_by_source" -> "source"
                else -> "calme"
            }
            "explore" -> when (norm(existingChoice)) {
                "list" -> "liste"
                "rows_by_source" -> "rangees"
                "dense_grid" -> "dense"
                else -> "contenu"
            }
            "library" -> when (norm(existingChoice)) {
                "dense_grid" -> "dense"
                "list" -> "liste"
                "folders" -> "dossiers"
                else -> "etagere"
            }
            "history" -> "reprendre"
            "extensions" -> "magasin"
            "settings" -> "liste"
            else -> "calme"
        }
    }

    private fun normalizeBeauty(family: String, raw: String): String = when (raw) {
        "calm" -> "calme"
        "compact", "compacte" -> "dense"
        "showcase", "grandes_cartes" -> "vitrine"
        "list" -> "liste"
        "grid" -> if (family == "extensions") "grille" else "grille"
        "rows", "rangees", "rangées" -> "rangees"
        "content", "decouverte", "découverte" -> "contenu"
        "hub", "sources_installees" -> "sources"
        "shelf", "étagère", "etagère" -> "etagere"
        "status", "statut" -> "statuts"
        "folders", "dossier" -> "dossiers"
        "resume", "reprendre_lecture" -> "reprendre"
        "timeline", "journal_de_bord" -> "journal"
        "store", "boutique" -> "magasin"
        "genres", "genre" -> "genres"
        "par_source", "source_rows" -> "source"
        else -> raw
    }

    /** Facteur de largeur de colonne : variante beauté × densité, borné. */
    fun densityFactor(variant: String, density: String?): Float {
        val byVariant = when (variant) {
            "dense" -> 0.78f
            "vitrine" -> 1.22f
            "grille" -> 0.92f
            else -> 1f
        }
        val byDensity = when (norm(density)) {
            "compact", "dense" -> 0.78f
            "spacious", "large", "spacieux" -> 1.18f
            else -> 1f
        }
        return (byVariant * byDensity).coerceIn(0.62f, 1.45f)
    }

    /** Écart de grille unique, piloté par la même densité effective. */
    fun gridGapDp(variant: String, density: String?): Int = when {
        variant == "dense" || norm(density) in setOf("compact", "dense") -> 6
        variant == "vitrine" || norm(density) in setOf("spacious", "large", "spacieux") -> 12
        else -> 8
    }

    /** Hauteur d'en-tête visée (dp) : sert aux aperçus et aux tests. */
    fun headerHeightDp(mode: EsHeaderMode, collapsed: Boolean, variant: String): Int {
        val base = when (mode) {
            EsHeaderMode.FIXED_COMPACT -> 64
            EsHeaderMode.FLOATING_GLASS -> 64
            EsHeaderMode.COLLAPSING -> if (collapsed) 56 else 88
        }
        return if (variant == "dense") (base - 8).coerceAtLeast(48) else base
    }

    /** Rétraction : seulement en mode rétractable, après un vrai défilement. */
    fun headerCollapsed(
        mode: EsHeaderMode,
        firstVisibleIndex: Int,
        firstVisibleOffsetPx: Int,
    ): Boolean = mode == EsHeaderMode.COLLAPSING &&
        (firstVisibleIndex > 0 || firstVisibleOffsetPx > 48)

    /**
     * Recherches récentes : au focus du champ par défaut (page vide
     * éditoriale sinon), `always`/`never` en param `recents`.
     */
    fun showRecents(
        params: Map<String, String>,
        fieldFocused: Boolean,
        queryBlank: Boolean,
        hasRecents: Boolean,
    ): Boolean {
        if (!queryBlank || !hasRecents) return false
        return when (norm(params["recents"] ?: params["recherches_recentes"])) {
            "always", "toujours" -> true
            "never", "jamais" -> false
            else -> fieldFocused
        }
    }

    /** Compte de filtres actifs pour le bouton « Filtres (n) ». */
    fun activeFilterCount(vararg counts: Int): Int =
        counts.sumOf { it.coerceAtLeast(0) }

    fun activeFilterCount(vararg flags: Boolean): Int = flags.count { it }

    /** Libellé du champ de filtre local : jamais « Rechercher » seul. */
    fun localFilterLabel(scope: String): String =
        if (scope.isBlank()) "Filtrer" else "Filtrer · $scope"

    /**
     * Sous-titre bibliothèque par onglet : clarifie les doublons
     * favoris / hors ligne / suivi sans retirer aucune entrée.
     * Onglets : 0 collection, 1 favoris, 2 hors ligne, 3 suivi.
     */
    fun libraryTabSubtitle(tab: Int, shownCount: Int): String = when (tab) {
        1 -> "$shownCount favoris · les mêmes que l'entrée Favoris"
        2 -> "$shownCount sur l'appareil · téléchargements et dossiers, sans réseau"
        3 -> "Suivi en ligne · même compte que Comptes & suivi"
        else -> "$shownCount titres · collection suivie et locale"
    }

    fun libraryTabLabel(tab: Int): String = when (tab) {
        1 -> "Favoris"
        2 -> "Hors ligne"
        3 -> "Suivi"
        else -> "Collection"
    }

    /** Groupe de statut bibliothèque (variante `statuts`), logique pure. */
    fun statusGroup(progress: Float?, unseenCount: Int?): String = when {
        progress != null && progress >= 0.9f -> "Terminés"
        (progress != null && progress > 0f) || (unseenCount ?: 0) > 0 -> "En cours"
        else -> "À voir"
    }

    val STATUS_GROUP_ORDER: List<String> = listOf("En cours", "À voir", "Terminés")

    /** Années regroupées par décennie : fini la rangée de 76 chips. */
    fun yearsByDecade(years: List<Int>): List<Pair<Int, List<Int>>> =
        years.groupBy { it / 10 * 10 }
            .entries.sortedByDescending { it.key }
            .map { it.key to it.value.sortedDescending() }

    /** La santé d'une source ne s'affiche que si elle a été testée. */
    fun showSourceHealth(tested: Boolean, params: Map<String, String>): Boolean =
        tested && norm(params["show_health"] ?: params["sante"]) !in setOf("off", "non", "false")

    fun boolParam(params: Map<String, String>, key: String, default: Boolean): Boolean =
        when (norm(params[key])) {
            "on", "oui", "true", "1" -> true
            "off", "non", "false", "0" -> false
            else -> default
        }
}

/**
 * En-tête d'écran unique. Titre toujours présent (on sait où on est),
 * sous-titre compteur, retour optionnel, actions à droite (2 max conseillées).
 * - [EsHeaderMode.FIXED_COMPACT]: surface tonale pleine, 64 dp ;
 * - [EsHeaderMode.COLLAPSING]: grand titre, puis barre compacte tonale
 *   quand [collapsed] (défilement) ;
 * - [EsHeaderMode.FLOATING_GLASS]: pilule verre détachée, fond visible
 *   dessous — seul usage du verre ici (surface flottante).
 */
@Composable
fun EsScreenHeader(
    title: String,
    subtitle: String? = null,
    mode: EsHeaderMode = EsHeaderMode.FIXED_COMPACT,
    collapsed: Boolean = false,
    onBack: (() -> Unit)? = null,
    backDescription: String = "Retour",
    applyStatusBarPadding: Boolean = false,
    /** Faux si l'écran parent porte déjà la marge latérale. */
    inset: Boolean = true,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val expanded = mode == EsHeaderMode.COLLAPSING && !collapsed
    val content: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
        ) {
            if (onBack != null) {
                EsHeaderIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    description = t(backDescription),
                    onClick = onBack,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    t(title),
                    style = if (expanded) {
                        MaterialTheme.typography.headlineSmall
                    } else {
                        MaterialTheme.typography.titleLarge
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (!subtitle.isNullOrBlank() && !(mode == EsHeaderMode.COLLAPSING && collapsed)) {
                    Text(
                        t(subtitle),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            actions()
        }
    }
    val outer = modifier
        .fillMaxWidth()
        .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
    when (mode) {
        EsHeaderMode.FLOATING_GLASS -> GlassCard(
            modifier = outer.padding(
                horizontal = if (inset) EsSpace.LG.dp else 0.dp,
                vertical = EsSpace.SM.dp,
            ),
            cornerRadius = EsRadius.SHEET.dp,
            contentPadding = PaddingValues(horizontal = EsSpace.MD.dp, vertical = EsSpace.SM.dp),
        ) { content() }

        EsHeaderMode.COLLAPSING -> if (expanded) {
            Box(
                outer.padding(
                    start = if (inset) EsSpace.LG.dp else 0.dp,
                    end = if (inset) EsSpace.LG.dp else 0.dp,
                    top = EsSpace.MD.dp, bottom = EsSpace.SM.dp,
                ),
            ) { content() }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(EsRadius.CARD.dp),
                modifier = outer.padding(
                    horizontal = if (inset) EsSpace.LG.dp else 0.dp,
                    vertical = EsSpace.SM.dp,
                ),
            ) {
                Box(
                    Modifier.padding(
                        horizontal = EsSpace.MD.dp, vertical = EsSpace.SM.dp,
                    ),
                ) { content() }
            }
        }

        EsHeaderMode.FIXED_COMPACT -> Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(EsRadius.CARD.dp),
            modifier = outer.padding(
                horizontal = if (inset) EsSpace.LG.dp else 0.dp,
                vertical = EsSpace.SM.dp,
            ),
        ) {
            Box(
                Modifier.padding(horizontal = EsSpace.MD.dp, vertical = EsSpace.MD.dp),
            ) { content() }
        }
    }
}

/** Bouton icône d'en-tête : 48 dp, état sélectionné et chargement lisibles. */
@Composable
fun EsHeaderIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    loading: Boolean = false,
    enabled: Boolean = true,
    testTag: String? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = modifier
            .size(48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics {
                this.selected = selected
                stateDescription = when {
                    loading -> t("Chargement")
                    selected -> t("Sélectionné")
                    else -> ""
                }
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(icon, contentDescription = description, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Une seule rangée de filtres : bouton « Filtres (n) » fixe à gauche
 * (ouvre la feuille), puis les filtres rapides en défilement horizontal.
 * Le fondu de bord n'existe pas en Compose de base : le bouton fixe et
 * le défilement D-pad/tactile signalent la suite.
 */
@Composable
fun EsFilterBar(
    activeCount: Int,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier,
    filtersTestTag: String? = null,
    content: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
    ) {
        FilledTonalButton(
            onClick = onOpenFilters,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .then(if (filtersTestTag != null) Modifier.testTag(filtersTestTag) else Modifier)
                .semantics {
                    contentDescription = if (activeCount > 0) {
                        t("Filtres") + ", $activeCount " + t("actif(s)")
                    } else {
                        t("Filtres")
                    }
                },
            contentPadding = PaddingValues(horizontal = EsSpace.MD.dp, vertical = EsSpace.SM.dp),
        ) {
            Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (activeCount > 0) t("Filtres") + " ($activeCount)" else t("Filtres"),
                maxLines = 1, softWrap = false,
            )
        }
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
            content = content,
        )
    }
}

/** Feuille « Filtres » : groupes titrés, compteurs, réinitialisation. */
@Composable
fun EsFilterSheet(
    title: String = "Filtres",
    onDismiss: () -> Unit,
    onReset: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(
            topStart = EsRadius.SHEET.dp, topEnd = EsRadius.SHEET.dp,
        ),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = EsSpace.XL.dp, vertical = EsSpace.LG.dp),
            verticalArrangement = Arrangement.spacedBy(EsSpace.LG.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    t(title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (onReset != null) {
                    TextButton(onClick = onReset, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(t("Réinitialiser"), maxLines = 1)
                    }
                }
                EsHeaderIconButton(
                    icon = Icons.Filled.Close,
                    description = t("Fermer"),
                    onClick = onDismiss,
                )
            }
            content()
            Spacer(Modifier.height(EsSpace.SM.dp))
        }
    }
}

/** Groupe titré dans une feuille de filtres (séparateur « │ » interdit). */
@Composable
fun EsFilterGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp)) {
        Text(
            t(title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
            verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
        ) { content() }
    }
}

/** Chip de choix sobre : 48 dp, coche + fond quand sélectionné. */
@Composable
fun EsChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        leadingIcon = when {
            selected -> {
                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            }
            leadingIcon != null -> {
                { Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(16.dp)) }
            }
            else -> null
        },
        label = { Text(t(label), maxLines = 1, softWrap = false) },
    )
}

/**
 * Tuile de navigation : une destination n'est jamais un chip de filtre.
 * Surface tonale pleine (pas de verre posé), chevron, état sélectionné.
 */
@Composable
fun EsNavTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    selected: Boolean = false,
    compact: Boolean = false,
    vertical: Boolean = false,
    loading: Boolean = false,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = RoundedCornerShape(EsRadius.TILE.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 56.dp else 72.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = listOfNotNull(label, subtitle).joinToString(". ")
            },
    ) {
        if (vertical) {
            Column(
                Modifier.padding(EsSpace.MD.dp),
                verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                }
                Text(
                    t(label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        t(subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Row(
                Modifier.padding(horizontal = EsSpace.LG.dp, vertical = EsSpace.MD.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EsSpace.MD.dp),
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        t(label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            t(subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Champ de filtre local, libellé « Filtrer · portée » : on ne le confond
 * plus avec la recherche globale. Effacement 48 dp.
 */
@Composable
fun EsLocalFilterField(
    value: String,
    onValueChange: (String) -> Unit,
    scope: String,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    clearTestTag: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        singleLine = true,
        label = { Text(t(EsBeautyLogic.localFilterLabel(scope)), maxLines = 1) },
        placeholder = { Text(t("Titre, mot-clé…"), maxLines = 1) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier
                        .size(48.dp)
                        .then(if (clearTestTag != null) Modifier.testTag(clearTestTag) else Modifier),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = t("Effacer le filtre"))
                }
            }
        },
        shape = RoundedCornerShape(EsRadius.TILE.dp),
    )
}

/** État vide unifié : icône + titre + cause + actions, sans logo répété. */
@Composable
fun EsEmptyBlock(
    title: String,
    message: String,
    icon: ImageVector = Icons.Filled.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = EsSpace.XL.dp, vertical = EsSpace.LG.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(EsRadius.CARD.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(EsSpace.XL.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(EsSpace.MD.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Text(
                    t(title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    t(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (actionLabel != null && onAction != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp)) {
                        Button(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(t(actionLabel), maxLines = 1)
                        }
                        if (secondaryActionLabel != null && onSecondaryAction != null) {
                            OutlinedButton(
                                onClick = onSecondaryAction,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(t(secondaryActionLabel), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Erreur = bandeau fin réessayable, jamais une carte pleine page. */
@Composable
fun EsErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    isError: Boolean = true,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTestTag: String? = null,
) {
    Surface(
        shape = RoundedCornerShape(EsRadius.TILE.dp),
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            Modifier.padding(start = EsSpace.MD.dp, end = EsSpace.SM.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
        ) {
            Icon(
                Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp),
            )
            Text(
                t(message),
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .then(
                            if (actionTestTag != null) Modifier.testTag(actionTestTag)
                            else Modifier,
                        ),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(t(actionLabel), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

/** Squelette de grille affiches : même silhouette que le contenu. */
@Composable
fun EsSkeletonGrid(
    modifier: Modifier = Modifier,
    columns: Int = 3,
    rows: Int = 2,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = EsSpace.LG.dp, vertical = EsSpace.SM.dp)
            .progressSemantics()
            .semantics { contentDescription = t("Chargement…") },
        verticalArrangement = Arrangement.spacedBy(EsSpace.MD.dp),
    ) {
        repeat(rows.coerceIn(1, 4)) {
            Row(horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp)) {
                repeat(columns.coerceIn(1, 6)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(EsRadius.TILE.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                        )
                        Box(
                            Modifier
                                .fillMaxWidth(0.85f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                        )
                        Box(
                            Modifier
                                .fillMaxWidth(0.55f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                        )
                    }
                }
            }
        }
    }
}

/** Squelette de liste : lignes affiche + texte. */
@Composable
fun EsSkeletonList(
    modifier: Modifier = Modifier,
    rows: Int = 4,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = EsSpace.LG.dp, vertical = EsSpace.SM.dp)
            .progressSemantics()
            .semantics { contentDescription = t("Chargement…") },
        verticalArrangement = Arrangement.spacedBy(EsSpace.MD.dp),
    ) {
        repeat(rows.coerceIn(1, 8)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EsSpace.MD.dp),
            ) {
                Box(
                    Modifier
                        .size(width = 48.dp, height = 72.dp)
                        .clip(RoundedCornerShape(EsRadius.CHIP.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                )
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.8f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(0.5f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    )
                }
            }
        }
    }
}

/**
 * Affiche typographique pour les tendances quand la source ne fournit
 * que des titres (aucune URL d'affiche) : rang + titre, dégradé du thème,
 * jamais une fausse affiche. Tappable, 48 dp minimum par construction.
 */
@Composable
fun EsTrendPosterTile(
    title: String,
    rank: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val containers = listOf(
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
    )
    val (bg, fg) = containers[(rank - 1).coerceAtLeast(0) % containers.size]
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(EsRadius.TILE.dp),
        color = bg,
        contentColor = fg,
        modifier = modifier
            .width(112.dp)
            .aspectRatio(2f / 3f)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics {
                role = Role.Button
                contentDescription = "$rank. $title"
            },
    ) {
        Box(
            Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(bg, MaterialTheme.colorScheme.surfaceContainerHigh),
                    ),
                )
                .padding(EsSpace.MD.dp),
        ) {
            Text(
                "$rank",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = fg.copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.TopStart),
            )
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
    }
}

/**
 * Carte posée tonale pleine (règle verre : le contenu posé n'est pas en
 * verre). Même signature que la carte verre pour migrer sans restructurer.
 */
@Composable
fun EsTonalCard(
    modifier: Modifier = Modifier,
    cornerRadius: androidx.compose.ui.unit.Dp = EsRadius.CARD.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    selected: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = modifier.semantics { this.selected = selected },
    ) {
        Box(Modifier.padding(contentPadding), content = content)
    }
}
