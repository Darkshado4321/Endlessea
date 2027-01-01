# Endless Sea 2.0.42 — « Recherche des serveurs… » ne peut plus tourner dans le vide

## Le défaut (rapporté sur appareil)

Sur la fiche d'un animé, la feuille « Télécharger — Épisode 1156 » restait
indéfiniment sur **« Recherche des serveurs… »**, pour toutes les extensions,
y compris les sources vérifiées. Aucun message, aucun lien.

## Cause

La 2.0.41 faisait, sur « Relancer la recherche », `registry.invalidate(...)`
avant de relancer. `invalidate` **ferme le moteur QuickJS** de l'extension. Or
la feuille de téléchargement appelle justement cette relance dès son ouverture
(`LaunchedEffect { if (links.isEmpty()) onReload() }`), c'est-à-dire pendant que
l'extraction initiale tourne encore dans ce moteur : la fermeture attend la fin
de l'évaluation, l'évaluation attend le pont HTTP, et la relance n'a jamais
lieu. D'où le témoin qui tourne sans fin.

## Correctif

| Endroit | Changement |
|---|---|
| `ExtensionRegistry.resetHealth(pkg)` | nouveau : remet le disjoncteur (« 3 échecs = 120 s ») à zéro **sans fermer** l'instance |
| `DetailsViewModel.reloadLinks` | utilise `resetHealth` au lieu de `invalidate` |
| `DetailsUiState.silenceLiens(...)` | filet de sécurité : si rien n'est sorti au bout de `35 s + 10 s`, le témoin s'éteint et la raison s'affiche (« Aucun serveur après 45 s — source muette ou moteur bloqué ») |
| `DetailsViewModel.armeFiletLiens` | ce filet est armé à chaque extraction, et ne touche pas une ligne qui a bougé entre-temps |

Conséquence : soit les liens arrivent, soit l'écran dit **pourquoi** — plus
jamais un témoin éternel.

## À faire côté extensions (rappel de la veille)

- Canal Milly **v167** et dépôt officiel **v269** : MovieBox réparé
  (`subjectId` retrouvé par la recherche du site) et 42 scripts à helper
  manquant corrigés. Appuyer sur « Synchroniser » dans Extensions.

## Reste ouvert

- Catalogue : une source rend la **même page pour toutes ses catégories**, d'où
  les rangées « Documentaires / Films / Séries » identiques sur l'accueil.
  Repérage en cours ; en attendant, décocher cette source dans Extensions
  suffit à retrouver un accueil varié.
- Les sources « en travaux » dont le catalogue est dessiné par le navigateur.
