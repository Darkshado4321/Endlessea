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
| 13 | Choisir la liste à l'ajout, façon Aniyomi | « Ajouter à ma liste » rangeait le titre d'office dans une catégorie déduite de son type, sans jamais demander | boîte **« Définir la catégorie »** : cases à cocher sur **vos propres catégories** (ANIME, MOVIES, Weekly, Completed…), plusieurs possibles pour un même titre, « Modifier » en crée une sans quitter la boîte. Commit `c0aa45a` |
| 6 | Castings visibles mais non cliquables | — ; au passage `DetailsMetadataSections` s'est révélé être **du code mort**, le vrai affichage se faisait dans l'onglet extras | une tuile ouvre une feuille : photo, nom original, doubleur, description, et **« Apparaît dans »** — les autres œuvres du personnage, chacune renvoyant vers une recherche dans vos extensions. Données AniList, sans compte ni clé. Homonymes départagés par l'œuvre d'origine. Commit `19f83b7` |
| 8 | Recherche sans « Trending now » | — | section **« Tendances »** (AniList) au-dessus de l'historique quand la recherche est vide ; échec silencieux. Commit `19f83b7` |
| 7 | En-tête du parcours d'extension, façon AnymeX | barre de titre + grosse carte de recherche mangeaient la moitié de l'écran avant la première affiche | pastille de retour ronde + gélule de recherche au nom de l'extension. Les puces suivent **les vraies catégories de l'extension**, pas une liste figée. Filtres, actualiser et réglages rejoignent la rangée. Commit `c0aa45a` |

## À faire — défauts (priorité haute)

| # | Demande | Fichiers | Difficulté | Note |
|---|---------|----------|-----------|------|
| 5 | L'estimation de taille échoue parfois | `details/DetailsEpisodesSection.kt`, `downloader/` | moyenne | vient sans doute d'un `Content-Length` absent sur HLS — à mesurer par segments |
| 6 | Bugs dans les paramètres d'extension | `extensions/ExtensionsScreen.kt` (992 l.), `ExtensionsViewModel.kt` (852 l.) | moyenne | **à préciser** : lesquels ? |

## À faire — interface (priorité moyenne)

| # | Demande | Fichiers | Difficulté |
|---|---------|----------|-----------|
| 9 | Refonte de l'écran des paramètres d'extension | `extensions/ExtensionsScreen.kt` | élevée |
| 12 | Améliorer la feuille de paramètres de la fiche | `details/DetailsParamsSheet.kt` | moyenne |

## À faire — fonctionnalités

| # | Demande | Dépendance | Difficulté |
|---|---------|-----------|-----------|
| 15 | Porter les 23 extensions restantes en script | `tools/extensions-js/` | longue haleine |

## Idées tirées des applications citées

Relevées sur AnymeX, Dartotsu, Zangetsu et Aniyomi — à trier, pas à tout prendre.

**Qui apporterait le plus ici :**

- **AniSkip** — sauter générique de début, de fin et résumé, par horodatage
  communautaire. C'est la fonction la plus citée par les utilisateurs d'AnymeX.
- **Catégories de bibliothèque** (Aniyomi) — exactement la demande n° 14.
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
2. ~~Choix de la liste à l'ajout~~ et ~~en-tête d'extension~~ — **fait**, CI validée sur `c0aa45a`
3. ~~Écran de casting~~ et ~~tendances dans la recherche~~ — **fait**, CI validée sur `19f83b7`
4. Réglages d'extension (n° 9) et réglages de la fiche (n° 12)
5. Estimation de taille (n° 5) et bugs des réglages d'extension (n° 6)
6. AniSkip, notifications d'épisode
7. En fond : le portage des extensions restantes
