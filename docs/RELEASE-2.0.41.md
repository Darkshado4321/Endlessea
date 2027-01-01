# Endless Sea 2.0.41 — « Aucun serveur trouvé » dit pourquoi (et 2.0.40 réunie)

## Ce que contient cette version

La 2.0.40 publiée (refonte de l'accueil, recherche, résolution des serveurs plus
transparente) était partie d'une branche jamais fusionnée : `main` était resté
sur la 2.0.39. La 2.0.41 **réunit les deux** — la 2.0.40 telle qu'elle a été
publiée, plus le correctif ci-dessous — et devient la ligne officielle.

## Le défaut corrigé ici

Quand une extension échouait, l'écran de la fiche pouvait afficher
**« Aucun serveur trouvé pour cet épisode »** sans autre explication, et
« Relancer la recherche » ne changeait rien si l'instance fautive était déjà en
mémoire ou si le disjoncteur « 3 échecs = 120 s » avait masqué la source.

| Endroit | Changement |
|---|---|
| `DetailsState.linksErrorByEpisode` | la raison exacte de l'échec est mémorisée **par épisode** (et non plus seulement dans un message global qui se fait écraser) |
| `DetailsViewModel.loadLinks` | la raison (message de l'exception, sinon son type) est posée quand aucun lien n'est sorti, effacée dès qu'un lien revient ou sur relance ; elle part aussi au journal (`Details` / `aucun lien pour …`) |
| `DetailsViewModel.reloadLinks` | « Relancer la recherche » jette l'instance en mémoire de l'extension (`registry.invalidate`) et remet le disjoncteur à zéro : un script corrigé entre-temps est réellement rechargé |
| `DetailsScreen` | l'écran reçoit `linksErrorByEpisode[épisode]` en priorité |

Exemple de ce qui s'affiche maintenant au lieu du silence :

```
erreur de script : cleanDisplayTitle is not defined
[Relancer la recherche]
```

## Le même défaut côté extensions (même cause, corrigé hier)

Deux copies de MovieBox étaient publiées ; la `0.1.0` appelait
`cleanDisplayTitle(...)`, absent du fichier livré. Dès qu'une fiche arrivait
sans `?id=`, l'appel d'API ne pouvait pas être construit, le moteur basculait
sur le chemin générique et l'exception tuait `load()` : zéro épisode, zéro
serveur.

| Cas (harnais `essai_multi`, sonde `Range` + `ftyp`) | Avant | Après |
|---|---|---|
| MovieBox, 3 fiches / 2 payloads | partiel | **3 fiches, 3 liens, 3 vérifiés** |
| fiche **sans** `?id=` | exception, 0 lien | **1 lien vérifié** |
| 14 sources à helper manquant (`isChallenge`, `attrOf`) | 4 vides | **9 vérifiées**, dont `adkami` |

Publié : canal Milly **v167** (131 vérifiées, MovieBox promu) et dépôt officiel
**v269** (MovieBox `0.2.1`). Un appui sur « Synchroniser » dans Extensions
suffit pour en profiter.

## Reste ouvert

- `SourceHealthMonitorTest.checkRotationBatch_…` reste instable en CI (relancé
  deux fois) : à rendre déterministe.
- 22 sources « en travaux » sur 40 rendent leur catalogue côté navigateur :
  impossible à réparer côté application.
- Byse (signature ECDSA P-256 + captcha) : inchangé.
