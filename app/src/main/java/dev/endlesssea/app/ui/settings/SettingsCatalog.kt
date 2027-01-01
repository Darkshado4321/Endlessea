package dev.endlesssea.app.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.Normalizer

/**
 * Catalogue unique des catégories de réglages (chantier I).
 *
 * Avant : deux hiérarchies concurrentes vivaient dans l'écran — les portes
 * « essentiel » (qui fusionnaient des catégories différentes sous un même
 * libellé, ex. « Extensions & Suivi » n'ouvrait que les extensions) et les
 * portes « avancé » du catalogue. Lea trouvait l'écran difficile : on ne
 * pouvait pas deviner où vivait un réglage.
 *
 * Maintenant : une seule liste de catégories, groupée en familles nommées,
 * chaque catégorie avec une icône propre et une description d'une ligne.
 * Le mode « simple » (clé historique `settings_essential_mode`, inchangée)
 * ne fait que filtrer cette même liste aux catégories du quotidien — il ne
 * renomme ni ne fusionne rien, et la recherche globale voit toujours tout.
 * Aucun réglage n'est déplacé de catégorie ni renommé en stockage : seuls
 * les libellés d'entrée changent.
 */
internal data class SettingsCategoryMeta(
    val id: String,
    val group: String,
    val title: String,
    val description: String,
    val keywords: String,
    val icon: ImageVector,
    /** Visible en mode simple (les réglages du quotidien). */
    val essential: Boolean = false,
    /** Sous-onglet ouvert par défaut quand on entre par la porte. */
    val defaultSubPart: String = "",
)

internal object SettingsCatalog {

    const val GROUP_DAILY = "Au quotidien"
    const val GROUP_LOOK = "Apparence"
    const val GROUP_SOURCES = "Sources & comptes"
    const val GROUP_DATA = "Données & appareil"
    const val GROUP_ABOUT = "À propos"

    /** Ordre d'affichage des familles : usage d'abord, système ensuite. */
    val groupOrder = listOf(
        GROUP_DAILY,
        GROUP_LOOK,
        GROUP_SOURCES,
        GROUP_DATA,
        GROUP_ABOUT,
    )

    val categories = listOf(
        SettingsCategoryMeta(
            id = "playback",
            group = GROUP_DAILY,
            title = "Lecteur vidéo",
            description = "Qualité, sous-titres, audio, gestes et saut d'intro",
            keywords = "lecteur video qualite sous-titres audio gestes intro hdr anime4k shaders vitesse mpv deband upscale hud theme",
            icon = Icons.Filled.PlayCircle,
            essential = true,
            defaultSubPart = "lecture",
        ),
        SettingsCategoryMeta(
            id = "downloads",
            group = GROUP_DAILY,
            title = "Téléchargements & réseau",
            description = "Dossier, Wi-Fi uniquement, planification, proxy et DNS",
            keywords = "telechargements reseau wifi stockage dossier batterie proxy dns torrent",
            icon = Icons.Filled.Download,
            essential = true,
            defaultSubPart = "downloads",
        ),
        SettingsCategoryMeta(
            id = "library",
            group = GROUP_DAILY,
            title = "Bibliothèque & historique",
            description = "Genres, reprise de lecture et contenu enregistré",
            keywords = "bibliotheque historique genres reprise statistiques fichiers locaux",
            icon = Icons.AutoMirrored.Filled.LibraryBooks,
            defaultSubPart = "library",
        ),
        SettingsCategoryMeta(
            id = "look",
            group = GROUP_LOOK,
            title = "Thème & couleurs",
            description = "Clair, sombre, AMOLED, accent, fond et police",
            keywords = "theme couleur ambiance accent police clair sombre amoled fond langue logo",
            icon = Icons.Filled.Palette,
            essential = true,
            defaultSubPart = "look",
        ),
        SettingsCategoryMeta(
            id = "interface",
            group = GROUP_LOOK,
            title = "Interface & disposition",
            description = "Presets, disposition et restauration de l'interface",
            keywords = "interface preset barre navigation cartes disposition restaurer défaut",
            icon = Icons.Filled.Dashboard,
            essential = true,
            defaultSubPart = "layout",
        ),
        SettingsCategoryMeta(
            id = "sources",
            group = GROUP_SOURCES,
            title = "Extensions & dépôts",
            description = "Sources installées, dépôts, priorité et mises à jour",
            keywords = "extensions depots sources catalogue priorite sante mise a jour",
            icon = Icons.Filled.Extension,
            essential = true,
            defaultSubPart = "sources",
        ),
        SettingsCategoryMeta(
            id = "trackers",
            group = GROUP_SOURCES,
            title = "Comptes & suivi",
            description = "AniList, MAL, Trakt… et synchronisation de la progression",
            keywords = "comptes suivi trackers synchronisation progression anilist mal trakt kitsu",
            icon = Icons.Filled.Person,
            defaultSubPart = "trackers",
        ),
        SettingsCategoryMeta(
            id = "data",
            group = GROUP_DATA,
            title = "Données & confidentialité",
            description = "Sauvegardes, code de verrouillage, cache et remise à zéro",
            keywords = "donnees confidentialite sauvegarde pin code cache reset captures 18+",
            icon = Icons.Filled.Lock,
            essential = true,
            defaultSubPart = "data",
        ),
        SettingsCategoryMeta(
            id = "about",
            group = GROUP_ABOUT,
            title = "À propos & diagnostic",
            description = "Version, mises à jour, journal d'erreurs et licences",
            keywords = "a propos version mise a jour journal log licence diagnostic",
            icon = Icons.Filled.Info,
            defaultSubPart = "about",
        ),
    )

    fun category(id: String): SettingsCategoryMeta? =
        categories.firstOrNull { it.id == id }

    /** Les catégories d'une famille, dans l'ordre de déclaration. */
    fun inGroup(group: String): List<SettingsCategoryMeta> =
        categories.filter { it.group == group }

    /**
     * Familles à afficher pour un mode et une requête donnés (logique pure).
     *
     * - requête vide + mode simple : seules les catégories [essential];
     * - requête vide + mode complet : tout ;
     * - requête non vide : le mode est ignoré (la recherche voit tout, sinon
     *   un réglage « caché » par le mode simple serait introuvable), et seules
     *   les catégories dont le titre, la description ou les mots-clés
     *   contiennent tous les mots de la requête restent.
     */
    fun groupedVisible(
        essentialOnly: Boolean,
        query: String,
    ): List<Pair<String, List<SettingsCategoryMeta>>> {
        val tokens = settingsTokens(query)
        return groupOrder.mapNotNull { group ->
            val items = inGroup(group).filter { cat ->
                when {
                    tokens.isNotEmpty() -> {
                        val haystack = normalizeSettingsText(
                            "${cat.title} ${cat.description} ${cat.keywords} ${cat.group}",
                        )
                        tokens.all { it in haystack }
                    }
                    essentialOnly -> cat.essential
                    else -> true
                }
            }
            if (items.isEmpty()) null else group to items
        }
    }

    /** Familles contenant au moins une catégorie retenue par [keep]. */
    fun groupedMatching(keep: (SettingsCategoryMeta) -> Boolean): List<Pair<String, List<SettingsCategoryMeta>>> =
        groupOrder.mapNotNull { group ->
            val items = inGroup(group).filter(keep)
            if (items.isEmpty()) null else group to items
        }

    /** Famille d'une catégorie, par son identifiant de porte. */
    fun groupForDoor(doorId: String): String? = category(doorId)?.group

    /** Titre lisible de la catégorie, par son identifiant de porte. */
    fun titleForDoor(doorId: String): String? = category(doorId)?.title

    /** Chemin affichable d'un réglage : « famille · catégorie ». */
    fun breadcrumb(doorId: String): String =
        listOfNotNull(groupForDoor(doorId), titleForDoor(doorId))
            .distinct()
            .joinToString(" · ")
            .ifBlank { doorId }
}

/**
 * Normalisation partagée recherche/catalogue : sans accents, minuscules,
 * traits d'union retirés (« Wi-Fi » se cherche « wifi », « sous-titres »
 * se cherche « soustitres » ou « sous titres » par sous-chaînes).
 */
internal fun normalizeSettingsText(raw: String): String =
    Normalizer.normalize(raw, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .replace("-", "")

/** Mots d'une requête, normalisés ; vide si la requête est blanche. */
internal fun settingsTokens(query: String): List<String> =
    normalizeSettingsText(query).trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
