# Carnet d'améliorations — interface et fonctionnalités

Relevé du 11/12/2026. Chaque point est rattaché aux fichiers concernés pour
qu'il soit directement actionnable.

## Corrigé — commits `012b0ad` et `a7cab67` (compilation CI validée)

| # | Demande | Cause trouvée | Correctif |
|---|---------|---------------|-----------|
| 1 | Les barres flottantes masquent les messages | `SnackbarHost` ancré en `BottomCenter`, exactement sous la barre d'onglets qui se dessine par-dessus | remonté de 88 dp, au-dessus de la barre et de la zone système |
| 2 | Le lecteur ne marche plus après un changement | la chaîne d'effets GPU peut échouer selon le décodeur et le pilote : le son continue, aucune image n'arrive | le moteur détecte le cas (erreur de traitement d'image, **ou** aucune image au bout de 6 s alors que la lecture tourne), retire les effets seul, relance à la bonne position, remet les réglages à zéro et le dit. Bouton **« Réinitialiser »** ajouté en tête de la feuille Image |
| 3 | Pas de retour ni de réglages dans l'écran d'extension | le retour n'était câblé que si l'on venait du hub (`initialSource == "ALL"`) ; ouvert directement sur une extension, l'écran était sans issue | flèche de retour + geste retour système + accès aux réglages dans `EndlessSeaTopBar` |
| 4 | L'animation d'actualisation de l'accueil est ratée | l'indicateur suivait `state.loading`, vrai aussi pour les chargements de fond et au premier affichage : il surgissait sans geste et se figeait sur la barre du haut | ne répond plus qu'à un tirage, et se place sous la barre d'état |
| 9 | Onglet « Plus » sans intérêt | — | supprimé, son contenu passe à la suite d'Info |
| 10 | Extension dans « Regarder » | — | le bandeau quitte l'onglet, où il repoussait la liste des épisodes |

## À faire — défauts (priorité haute)

| # | Demande | Fichiers | Difficulté | Note |
|---|---------|----------|-----------|------|
| 5 | L'estimation de taille échoue parfois | `details/DetailsEpisodesSection.kt`, `downloader/` | moyenne | vient sans doute d'un `Content-Length` absent sur HLS — à mesurer par segments |
| 6 | Bugs dans les paramètres d'extension | `extensions/ExtensionsScreen.kt` (992 l.), `ExtensionsViewModel.kt` (852 l.) | moyenne | **à préciser** : lesquels ? |

## À faire — interface (priorité moyenne)

| # | Demande | Fichiers | Difficulté |
|---|---------|----------|-----------|
| 7 | Refonte du parcours d'une extension (grille, filtres, en-tête) | `explore/CalmExploreScreen.kt`, `ExploreHubContent.kt` | élevée |
| 8 | Refonte de la recherche sur le modèle envoyé | `search/SearchScreen.kt`, `SearchDiscoverySection.kt` | élevée |
| 9 | Refonte de l'écran des paramètres d'extension | `extensions/ExtensionsScreen.kt` | élevée |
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

1. ~~Défauts rapides~~ — **fait**, compilation CI validée sur `a7cab67`
2. Choix de la liste à l'ajout, façon Aniyomi (n° 14)
3. Écran de casting cliquable, façon AnymeX (n° 13)
4. Refontes d'interface sur le modèle AnymeX (n° 7, 8, 9) — une par une
5. Estimation de taille (n° 5) et bugs des réglages d'extension (n° 6)
6. AniSkip, notifications d'épisode
7. En fond : le portage des extensions restantes
