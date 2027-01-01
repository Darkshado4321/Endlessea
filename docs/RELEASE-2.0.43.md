# Endless Sea 2.0.43 — serveurs qui répondent enfin, accueil sans rangées doublées

Cette version remplace la 2.0.42 (mêmes correctifs serveurs, plus l'accueil).

## 1. « Recherche des serveurs… » qui tournait dans le vide

La 2.0.41 appelait `registry.invalidate(...)` sur « Relancer la recherche ».
`invalidate` **ferme le moteur QuickJS** de l'extension — or la feuille de
téléchargement relance dès son ouverture, pendant que l'extraction initiale
tourne encore dans ce moteur. La fermeture attend l'évaluation, l'évaluation
attend le pont HTTP : la relance n'a jamais lieu, le témoin tourne sans fin.

| Correctif | Effet |
|---|---|
| `ExtensionRegistry.resetHealth(pkg)` | remet le disjoncteur à zéro **sans fermer** l'instance |
| `DetailsViewModel.reloadLinks` | utilise `resetHealth` |
| `DetailsUiState.silenceLiens(...)` + `armeFiletLiens` | au bout de 45 s sans rien, le témoin s'éteint et la raison s'affiche (« Aucun serveur après 45 s — source muette ou moteur bloqué ») |
| `linksErrorByEpisode` | la raison exacte de l'échec reste visible par épisode |

## 2. Accueil : la même rangée sous plusieurs titres

Les captures montraient « Documentaires », « Films » et « Séries » avec **les
mêmes seize fiches**. Les sites répondent souvent la même page pour `/films`,
`/series` et `/documentaires` ; l'accueil empilait donc la même rangée trois
fois.

`HomeViewModel.rowsFor` calcule désormais une signature (identifiants triés des
fiches) par rangée et **n'ajoute pas** une rangée dont le contenu est déjà celui
d'une autre rangée de la même source. Une source qui n'a qu'un seul catalogue
réel n'apparaît plus qu'une fois.

## 3. Extensions (rappel)

Canal Milly **v167** et dépôt officiel **v269** : MovieBox réparé, 42 scripts à
helper manquant corrigés. « Synchroniser » dans Extensions.

## Reste ouvert

- Une poignée de sites listent deux fois la même rubrique dans leur propre
  navigation (« Nouveautés » et « Populaires » vers la même adresse) : le
  dédoublonnage de l'accueil les masque, mais le catalogue de la source les
  garde.
- `animegg` ne rend plus de cartes (côté site) : à reprendre source par source.
