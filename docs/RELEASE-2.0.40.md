# Endless Sea 2.0.40 — « Aucun serveur trouvé » : dire pourquoi

## Le défaut

Quand une extension échouait, l'écran de la fiche affichait **« Aucun serveur
trouvé pour cet épisode »** et rien d'autre. L'exception réelle — par exemple
`cleanDisplayTitle is not defined`, une fonction absente du script livré —
partait dans le journal, invisible pour l'utilisateur. Résultat : un défaut
d'extension ressemblait exactement à un problème de réseau ou de site, et
« Relancer la recherche » ne changeait rien quand l'instance fautive était déjà
en mémoire ou que le disjoncteur « 3 échecs = 120 s » avait masqué la source.

## Le correctif

| Endroit | Changement |
|---|---|
| `DetailsState.linksErrorByEpisode` | la raison exacte de l'échec est mémorisée par épisode |
| `DetailsViewModel.loadLinks` | la raison (message de l'exception, sinon son type) est posée quand aucun lien n'est sorti, et effacée au succès ou sur relance ; elle est aussi écrite dans le journal (`Details` / `aucun lien pour …`) |
| `DetailsViewModel.reloadLinks` | « Relancer la recherche » jette l'instance en mémoire de l'extension (`registry.invalidate`) et remet le disjoncteur à zéro : un script corrigé entre-temps est réellement rechargé |
| `DetailsScreen` | l'écran reçoit `linksErrorByEpisode[épisode]` au lieu du message global |

Ce que l'utilisateur voit maintenant à la place du silence :

```
erreur de script : cleanDisplayTitle is not defined
[Relancer la recherche]
```

## Mesures faites côté extensions (même cause)

Deux copies de MovieBox étaient publiées ; la `0.1.0` appelait
`cleanDisplayTitle(...)`, absent du fichier. Corrigé et vérifié au harnais
(sonde `Range` + `ftyp`) :

| Cas | Avant | Après |
|---|---|---|
| MovieBox, 3 fiches | partiel | **3 fiches, 3 liens, 3 vérifiés** |
| fiche sans `?id=` | exception, 0 lien | **1 lien vérifié** |
| 14 sources à helper manquant | 4 vides | **9 vérifiées** (dont adkami) |

Canal Milly **v167** (131 vérifiées, MovieBox promu) et dépôt officiel **v269**
(MovieBox `0.2.1`) : à synchroniser depuis Extensions pour en profiter.

## Reste ouvert

- `SourceHealthMonitorTest.checkRotationBatch_…` reste instable (déjà relancé
  deux fois en CI) : à rendre déterministe.
- Les sources « en travaux » dont le catalogue est rendu côté navigateur
  (22 sur 40 au dernier balayage) ne peuvent pas être réparées côté app.
