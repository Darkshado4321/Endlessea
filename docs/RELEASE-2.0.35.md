# Endless Sea 2.0.35 — minuteurs pour les extensions, sources françaises débloquées

## Extensions

- Les extensions disposent enfin d'une horloge : `setTimeout`, `clearTimeout`,
  `setInterval` et `clearInterval` existent dans le bac à sable. QuickJS n'en
  fournit aucune, et l'application n'en exposait aucune : toute extension qui
  attend un rendu (`await new Promise(r => setTimeout(r, 100))`) mourait sur un
  `ReferenceError` et la source paraissait cassée alors que son catalogue était
  complet.
- Le délai demandé est un **vrai** délai : il est pris en compte côté hôte
  (coroutine annulable, plafonnée à 30 s), et non simulé par des tours de boucle.
- `setInterval` est refusé explicitement : une boucle infinie dans le bac à sable
  d'une extension n'est jamais nécessaire et consommerait la batterie.
- `queueMicrotask` est fourni s'il manque.

## Effet mesuré

Huit extensions officielles de sites français rendaient un catalogue complet
(18 à 60 cartes, recherche fonctionnelle) et **aucun flux** : `frembed`,
`frenchstream`, `hdss`, `movix`, `vostfree`, `cpasmieux`, `xalaflix`, `missav`.
C'était la signature exacte d'un `ReferenceError` à l'ouverture de fiche, pas
d'un site mort. Elles n'ont pas besoin d'être réécrites : elles ont besoin de
cette horloge.

## Divers

- Version 2.0.35 (code 135).
