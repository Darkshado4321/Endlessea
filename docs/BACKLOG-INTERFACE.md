# Carnet d'améliorations — interface et fonctionnalités

Relevé du 11/12/2026. Chaque point est rattaché aux fichiers concernés pour
qu'il soit directement actionnable.

## Corrigé

| # | Demande | Fichier | État |
|---|---------|---------|------|
| 1 | Les barres flottantes masquent les messages | `details/DetailsScreen.kt:493` | **Fait** — le `SnackbarHost` était ancré exactement sous la barre d'onglets ; il remonte de 88 dp au-dessus d'elle et de la barre système |

## À faire — défauts (priorité haute)

| # | Demande | Fichiers | Difficulté | Note |
|---|---------|----------|-----------|------|
| 2 | Pas de bouton retour dans l'écran d'extension ni dans ses paramètres | `extensions/ExtensionsScreen.kt`, `ExtensionTestScreen.kt` | faible | geste retour probablement non câblé non plus |
| 3 | Le lecteur ne marche plus après un changement | `player/`, `details/ServerResolution.kt` | **à préciser** | quel réglage ? qualité, serveur, langue, lecteur externe ? |
| 4 | L'animation d'actualisation de l'accueil est ratée | `home/HomeScreen.kt` | faible | remplacer par un `PullToRefresh` Material 3 propre |
| 5 | L'estimation de taille échoue parfois | `details/DetailsEpisodesSection.kt`, `downloader/` | moyenne | vient sans doute d'un `Content-Length` absent sur HLS — à mesurer par segments |
| 6 | Bugs dans les paramètres d'extension | `extensions/ExtensionsScreen.kt` (992 l.), `ExtensionsViewModel.kt` (852 l.) | moyenne | **à préciser** : lesquels ? |

## À faire — interface (priorité moyenne)

| # | Demande | Fichiers | Difficulté |
|---|---------|----------|-----------|
| 7 | Refonte du parcours d'une extension (grille, filtres, en-tête) | `explore/CalmExploreScreen.kt`, `ExploreHubContent.kt` | élevée |
| 8 | Refonte de la recherche sur le modèle envoyé | `search/SearchScreen.kt`, `SearchDiscoverySection.kt` | élevée |
| 9 | Refonte de l'écran des paramètres d'extension | `extensions/ExtensionsScreen.kt` | élevée |
| 10 | Fusionner l'onglet « Plus » dans « Info » | `details/DetailsGlassComponents.kt:122` | faible |
| 11 | Retirer le sélecteur d'extension de l'onglet « Regarder » | `details/` | faible — **à préciser** |
| 12 | Améliorer la feuille de paramètres de la fiche | `details/DetailsParamsSheet.kt` | moyenne |

## À faire — fonctionnalités

| # | Demande | Dépendance | Difficulté |
|---|---------|-----------|-----------|
| 13 | Écran de casting : voir les personnages, entrer dessus, filmographie | `CharacterCredit` existe déjà (AniList le remplit pour Anime-Sama) ; écran à créer | moyenne |
| 14 | Choisir la liste à l'ajout, façon Aniyomi (catégories de bibliothèque) | `library/LibraryViewModel.kt`, base de données | moyenne |
| 15 | Porter les 23 extensions restantes en script | `tools/extensions-js/` | longue haleine |

## Idées tirées des applications citées

Relevées sur AnymeX, Dartotsu, Zangetsu et Aniyomi — à trier, pas à tout prendre.

**Qui apporterait le plus ici :**

- **AniSkip** — sauter générique de début, de fin et résumé, par horodatage
  communautaire. C'est la fonction la plus citée par les utilisateurs d'AnymeX.
- **Catégories de bibliothèque** (Aniyomi) — exactement la demande n° 14.
- **Page de personnage et de doubleur** (AnymeX, Dartotsu) — demande n° 13 ;
  AniList fournit déjà les données.
- **Agenda des sorties + notification de nouvel épisode** (Dartotsu) — un
  écran Agenda existe déjà (`explore/AgendaScreen.kt`), les notifications non.
- **Synchronisation multi-service** : AniList, MAL, Simkl, Kitsu. Un écran de
  suivi existe (`details/DetailsTrackerSheet.kt`) — à vérifier.
- **Recommandations et « ordre de visionnage »** (Chiaki, dans AnymeX).
- **Génériques AnimeThemes** — écouter l'opening depuis la fiche.
- **Thèmes personnalisables, effet verre dépoli, styles de carte** (Dartotsu) —
  en partie déjà présent.
- **Mode TV avec interface télécommande** (Zangetsu) — gros chantier.
- **Visionnage synchronisé à plusieurs** (AnymeX, Watchium) — gros chantier,
  serveur nécessaire.

**Ce que nous avons déjà et qu'eux n'ont pas** : le renifleur WebView,
le compteur d'usage par hôte, l'écran Diagnostics, le repli inter-extensions.
À ne pas sacrifier dans une refonte.

## Ordre proposé

1. Défauts rapides : n° 2, 4, 10 — visibles immédiatement, peu risqués
2. Défauts à diagnostiquer : n° 3, 5, 6 — dès que les précisions sont données
3. Fonctionnalités : n° 14 (catégories), puis n° 13 (casting)
4. Refontes d'interface : n° 7, 8, 9 — une par une, avec validation sur capture
5. AniSkip, notifications d'épisode
6. En fond : le portage des extensions restantes
