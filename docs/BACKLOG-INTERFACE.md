# Carnet d'améliorations — interface et fonctionnalités

> **Statut actualisé le 4 octobre 2026 — document historique, partiellement périmé.**
> L'état réel du code et le plan en vigueur sont dans le dépôt de travail
> `reports/02-code-audit.md`, `reports/03-ui-architecture.md` et
> `reports/04-matrice-plan.md` (matrice d'écarts + phases P0–P8), résumés
> dans `docs/ETAT-ET-PLAN.md`. Plusieurs écarts listés ci-dessous sont déjà
> corrigés dans le code 2.0.29 ; ne pas les réimplémenter sans revérifier
> dans le code. Périmètre permanent : anime, films, séries, **sans manga**.
> Aucune release tant que l'ensemble du chantier n'est pas terminé.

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
| 5 | L'estimation de taille échoue parfois | la mesure HLS échantillonne des segments et interroge leur taille ; **il suffisait d'un seul segment sans `Content-Length`** — courant chez les CDN — pour que tout le calcul renonce et affiche « Taille non annoncée » | la durée, elle, est toujours lisible dans la playlist : `playlistDurationSeconds()` sert de repli pour estimer à partir du débit. Commit `144d375` |
| 12 | Réglages d'extension : interface rejetée + bugs | trois défauts réels trouvés : **aucun défilement** (au-delà de quelques réglages les derniers étaient inatteignables), **options de liste dans une `Row` sans défilement** (elles sortaient de l'écran), **une sauvegarde par champ** et fermeture silencieuse perdant les saisies | boîte qui défile, options qui passent à la ligne, suivi des saisies, « Enregistrer et fermer » / « Abandonner », en-tête sur deux lignes, cas « aucun réglage » explicite. Commit `1b83af9` |
| 8 | Recherche sans « Trending now » | — | section **« Tendances »** (AniList) au-dessus de l'historique quand la recherche est vide ; échec silencieux. Commit `19f83b7` |
| 7 | En-tête du parcours d'extension, façon AnymeX | barre de titre + grosse carte de recherche mangeaient la moitié de l'écran avant la première affiche | pastille de retour ronde + gélule de recherche au nom de l'extension. Les puces suivent **les vraies catégories de l'extension**, pas une liste figée. Filtres, actualiser et réglages rejoignent la rangée. Commit `c0aa45a` |

## Corrigé — paramètres de la fiche

La dernière entrée ouverte a été refermée après revérification du composant réel :

- validation visible de l'année, du nombre d'épisodes, de la durée, de la note,
  du statut et du JSON d'identifiants avant écriture ;
- un JSON invalide n'est plus transformé silencieusement en objet vide ;
- fermeture avec modifications non appliquées et réinitialisation protégées par
  une confirmation ;
- bouton « Appliquer » désactivé tant qu'un champ est invalide ;
- tests purs des entrées valides, bornes et objets JSON imbriqués refusés.

## À faire — défauts (priorité haute)

| # | Demande | Fichiers | Difficulté | Note |
|---|---------|----------|-----------|------|

## À faire — interface (priorité moyenne)

| # | Demande | Fichiers | Difficulté |
|---|---------|----------|-----------|
| — | Aucun point restant dans la liste initiale | — | — |

## À faire — fonctionnalités

| # | Demande | Dépendance | Difficulté |
|---|---------|-----------|-----------|
| — | Aucun portage restant : les 26 catalogues publiés ont leur source dans `tools/extensions-js/sources/` | — | — |

## Idées tirées des applications citées

Relevées sur AnymeX, Dartotsu, Zangetsu et Aniyomi — à trier, pas à tout prendre.

**Qui apporterait le plus ici :**

- ~~**AniSkip**~~ — **déjà présent** (`PlayerViewModel`, chaîne TheIntroDB →
  IntroDB → AniSkip). Vérifié, rien à faire.
- ~~**Agenda + notifications de sortie**~~ — **déjà présent** aussi
  (`explore/AgendaScreen.kt` et `airing/AiringAlerts.kt`).
- ~~**Synchronisation multi-service**~~ — **vérifiée** : AniList, MAL, Simkl et
  Kitsu sont enregistrés dans `TrackerRegistry`, disposent de services dédiés,
  renouvellement de jetons, capacités, file hors ligne/conflits et écran
  `DetailsTrackerSheet`. L'application couvre également Shikimori, Trakt,
  Bangumi, TMDB et la liste locale.
- ~~**Recommandations et « ordre de visionnage »**~~ — **déjà présents** dans `DetailsSimilar` et la fiche : relations AniList, recommandations et ordre précédent → titre courant → suite → histoires liées, sans envoyer le titre consulté à Chiaki.
- ~~**Génériques AnimeThemes**~~ — **déjà présent** (`downloads/ExtraFiles.kt`).
- **Thèmes personnalisables, effet verre dépoli, styles de carte** (Dartotsu) —
  en partie déjà présent.
- ~~**Mode TV avec interface télécommande**~~ — **déjà intégré** : rail TV,
  focus directionnel visible et restauré, clavier TV, bannière Leanback,
  overscan, tailles Expanded/TV et mouvement réduit.
- **Visionnage synchronisé à plusieurs** (AnymeX, Watchium) — non retenu dans
  le périmètre actuel : il impose un serveur et une politique de comptes.

**Ce que nous avons déjà et qu'eux n'ont pas** : le renifleur WebView,
le compteur d'usage par hôte, l'écran Diagnostics, le repli inter-extensions.
À ne pas sacrifier dans une refonte.

## Ordre proposé

1. ~~Défauts rapides~~ — **fait**, compilation CI validée sur `a7cab67`
2. ~~Choix de la liste à l'ajout~~ et ~~en-tête d'extension~~ — **fait**, CI validée sur `c0aa45a`
3. ~~Écran de casting~~ et ~~tendances dans la recherche~~ — **fait**, CI validée sur `19f83b7`
4. ~~Réglages d'extension~~ et ~~estimation de taille~~ — **fait**, CI validée
   sur `144d375` et `1b83af9`
5. ~~Réglages de la fiche~~ — **fait** : validation et protections contre la perte de saisie
6. ~~Estimation de taille et bugs des réglages d'extension~~ — **fait**
7. ~~AniSkip et notifications d'épisode~~ — déjà présents, vérifiés
8. ~~Portage des extensions restantes~~ — **fait** : 26/26 catalogues, runtime partagé synchronisé et contrat `source-set.mjs`
