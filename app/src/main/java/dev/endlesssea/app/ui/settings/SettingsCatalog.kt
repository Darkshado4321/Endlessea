package dev.endlesssea.app.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sync
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Catalogue des réglages, organisé en familles.
 *
 * §reglages-groupes — la page d'accueil des réglages alignait huit portes à la
 * suite, sans hiérarchie : il fallait toutes les lire pour trouver la bonne.
 * La référence principale regroupe ses catégories en quelques familles
 * nommées, chacune avec un titre, une description d'une ligne et une icône
 * teintée. On reprend cette organisation : le regroupement est la seule chose
 * qui rende une longue liste de réglages lisible.
 *
 * L'ordre des familles suit celui de la référence : ce qui touche au compte
 * d'abord, puis l'apparence, la lecture, et enfin le système.
 */
internal data class SettingsCategoryMeta(
    val id: String,
    val group: String,
    val title: String,
    val description: String,
    val keywords: String,
    val icon: ImageVector,
)

internal object SettingsCatalog {

    const val GROUP_ACCOUNTS = "Comptes & suivi"
    const val GROUP_LOOK = "Apparence & style"
    const val GROUP_MEDIA = "Médias & lecture"
    const val GROUP_SYSTEM = "Données, réseau & système"
    const val GROUP_ABOUT = "À propos"

    /** Ordre d'affichage des familles. */
    val groupOrder = listOf(
        GROUP_ACCOUNTS,
        GROUP_LOOK,
        GROUP_MEDIA,
        GROUP_SYSTEM,
        GROUP_ABOUT,
    )

    val categories = listOf(
        SettingsCategoryMeta(
            id = "trackers",
            group = GROUP_ACCOUNTS,
            title = "Comptes & suivi",
            description = "Services de suivi, synchronisation et progression",
            keywords = "comptes suivi trackers synchronisation progression",
            icon = Icons.Filled.Sync,
        ),
        SettingsCategoryMeta(
            id = "look",
            group = GROUP_LOOK,
            title = "Thème & couleurs",
            description = "Clair, sombre, AMOLED, ambiance, accent et police",
            keywords = "theme couleur ambiance accent police clair sombre amoled",
            icon = Icons.Filled.Dashboard,
        ),
        SettingsCategoryMeta(
            id = "interface",
            group = GROUP_LOOK,
            title = "Interface & disposition",
            description = "Barre de navigation, styles de cartes, verre et animations",
            keywords = "interface barre navigation cartes verre animation disposition",
            icon = Icons.Filled.Dashboard,
        ),
        SettingsCategoryMeta(
            id = "playback",
            group = GROUP_MEDIA,
            title = "Lecteur vidéo",
            description = "Qualité, sous-titres, audio, gestes et saut d'intro",
            keywords = "lecteur video qualite sous-titres audio gestes intro",
            icon = Icons.Filled.PlayCircle,
        ),
        SettingsCategoryMeta(
            id = "library",
            group = GROUP_MEDIA,
            title = "Bibliothèque & historique",
            description = "Genres, reprise de lecture et contenu enregistré",
            keywords = "bibliotheque historique genres reprise",
            icon = Icons.AutoMirrored.Filled.LibraryBooks,
        ),
        SettingsCategoryMeta(
            id = "sources",
            group = GROUP_SYSTEM,
            title = "Extensions & dépôts",
            description = "Catalogue d'extensions, dépôts et sources actives",
            keywords = "extensions depots sources catalogue",
            icon = Icons.Filled.Extension,
        ),
        SettingsCategoryMeta(
            id = "downloads",
            group = GROUP_SYSTEM,
            title = "Téléchargements & réseau",
            description = "Dossier, Wi-Fi uniquement, planification et batterie",
            keywords = "telechargements reseau wifi stockage dossier batterie",
            icon = Icons.Filled.Download,
        ),
        SettingsCategoryMeta(
            id = "data",
            group = GROUP_SYSTEM,
            title = "Données & confidentialité",
            description = "Sauvegardes, code de verrouillage, cache et remise à zéro",
            keywords = "donnees confidentialite sauvegarde pin cache reset",
            icon = Icons.Filled.Save,
        ),
        SettingsCategoryMeta(
            id = "about",
            group = GROUP_ABOUT,
            title = "À propos & diagnostic",
            description = "Version, mises à jour, journal d'erreurs et licences",
            keywords = "a propos version mise a jour journal log licence diagnostic",
            icon = Icons.Filled.Info,
        ),
    )

    /** Les catégories d'une famille, dans l'ordre de déclaration. */
    fun inGroup(group: String): List<SettingsCategoryMeta> =
        categories.filter { it.group == group }

    /**
     * Familles contenant au moins une catégorie retenue par [keep].
     * Sert à la recherche : une famille vide ne doit pas afficher son titre.
     */
    fun groupedMatching(keep: (SettingsCategoryMeta) -> Boolean): List<Pair<String, List<SettingsCategoryMeta>>> =
        groupOrder.mapNotNull { group ->
            val items = inGroup(group).filter(keep)
            if (items.isEmpty()) null else group to items
        }

    /**
     * Famille d'une categorie, par son identifiant de porte.
     *
     * §recherche-reglages : un resultat de recherche doit dire OU se trouve le
     * reglage, sinon l'utilisateur le modifie sans savoir d'ou il vient et ne
     * saura pas le retrouver. La reference affiche « page - section » sous
     * chaque resultat ; on affiche de meme « famille · categorie ».
     */
    fun groupForDoor(doorId: String): String? =
        categories.firstOrNull { it.id == doorId }?.group

    /** Titre lisible de la categorie, par son identifiant de porte. */
    fun titleForDoor(doorId: String): String? =
        categories.firstOrNull { it.id == doorId }?.title

    /** Chemin affichable d'un reglage : « famille · categorie ». */
    fun breadcrumb(doorId: String): String =
        listOfNotNull(groupForDoor(doorId), titleForDoor(doorId))
            .distinct()
            .joinToString(" · ")
            .ifBlank { doorId }
}
