# Endless Sea 2.0.26

## Épisodes en continu

Les sources qui ne servaient qu'un premier lot d'épisodes (sites à défilement
infini) peuvent désormais en livrer la suite. Un bouton **« Charger plus
d'épisodes »** apparaît sous la liste ; les épisodes obtenus sont **ajoutés**
à ceux déjà affichés, jamais substitués, et la fusion se fait par identifiant
pour qu'un chevauchement entre deux pages ne crée pas de doublon. Le bouton
disparaît de lui-même dès que la source n'a plus rien à rendre.

- `EsExtension.loadEpisodes(url, page)` : nouveau point d'entrée, **additif**
  et compatible avec les extensions déjà publiées (sans lui, aucune page
  supplémentaire n'existe). La page 1 reste celle de `load()`.
- Le moteur JS appelle la fonction `loadEpisodes` du script quand elle existe,
  et accepte un tableau d'épisodes ou `{ episodes, hasNextPage }`.
- Documentation et exemple ajoutés au guide d'écriture des extensions.

## Thème, interface et layout : étude d'AnymeX et Dartotsu

Lecture des sources publiques des deux applications et confrontation avec les
nôtres, consignée dans `docs/ETUDE-ANYMEX-DARTOTSU.md`.

Première correction qui en découle : **l'affiche des cartes garde un rapport
2:3 à toutes les tailles**. Sa largeur suivait le réglage de taille mais sa
hauteur restait figée à 156 dp, si bien que l'image s'étirait ou s'écrasait
dès qu'on changeait la taille des cartes.

## Correction

La recherche par lien collé reconnaît maintenant aussi les **sources
déclaratives** : leur domaine n'était pas exposé, seules les sources en
JavaScript étaient rattachées à leur site.
