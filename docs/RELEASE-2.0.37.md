# Endless Sea 2.0.37 — les arcs de One Piece viennent de la source

## Le défaut

Sur une fiche **One Piece**, l'application ignorait les saisons fournies par
l'extension et regroupait les épisodes d'après une table d'arcs écrite en dur
dans `EpisodeSections.kt`. Cette table s'arrête à `Arc Egghead` (épisode 1086).

Mesuré sur `animesama`, qui fournit **26 sagas et 1375 épisodes** (export vérifié
hors application) :

| La source annonce | 2.0.36 affichait |
|---|---|
| `Saga 11 Egghead`, 74 ép. | `Arc Egghead` **113 ép.** (1086–1180) |
| `Saga 12 Elbaf`, 25 ép. | **aucun groupe** — avalé par Egghead |
| `Saga 10 Pays des Wa`, 222 ép. (878–1099) | `Arc Pays des Wa` **196 ép.** + `Arc Reverie` 12 ép. |
| `Films` 17, `Kai - Saga 1..11` 138, `Log` 21, `Heroines` 1 | fondus dans les premiers arcs : **45 couples (arc, numéro) en double** |

C'est le symptôme « il manque un arc » : aucun épisode n'était perdu, mais
Elbaf n'avait plus de groupe à lui.

## Le correctif

- **La source commande** : dès qu'une extension nomme ses sagas (≥ 3 noms), le
  regroupement suit ses noms et son ordre. `Saga 12 Elbaf` redevient un groupe.
- La table codée en dur ne sert plus que de **repli** pour les sources muettes,
  et couvre désormais Elbaf (`OnePieceArc(33, 1156, "Arc Elbaf")`).
- Le sélecteur d'arcs annonce le **nombre d'épisodes** de chaque groupe
  (`Saga 10 Pays des Wa · 222 ép.`), pour qu'un arc affiché par tranches de 25
  ne passe plus pour tronqué.

## Vérification

Rejeu complet hors application avec le vrai catalogue (1375 épisodes exportés
depuis l'extension) :

- avant : 32 groupes, Elbaf absent, Egghead 113 ép., 45 doublons de numéros ;
- après : **26 groupes = les 26 sagas de la source**, 1375 épisodes, Elbaf 25,
  Egghead 74, Pays des Wa 222, aucun groupe vide, somme 1375.

Tests : `EpisodeSectionsTest` 9/9, dont `onePieceFollowsTheNamedSagasOfTheProvider`
et `onePieceFallbackTableReachesElbaf` (nouveaux) et le test de repli existant.

## Divers

- Version 2.0.37 (code 137).
