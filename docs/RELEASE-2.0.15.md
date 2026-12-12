# Endless Sea 2.0.15

Les deux défauts restants repérés dans vos journaux, plus trois trouvés en
chemin.

## Les rubriques ne se chargent plus deux fois

Vos journaux montraient le même GET répété à une seconde d'intervalle :

```
23:31:35  movix  …/movie/top_rated…
23:31:36  movix  …/movie/top_rated…
```

L'accueil et l'explorateur demandaient chacun de leur côté les mêmes rubriques
aux mêmes extensions, sans se concerter. Du réseau et de la batterie dépensés
pour rien, et deux fois plus de risques de se faire limiter par les sites.

Les deux écrans passent maintenant par une mémoire courte commune : une requête
déjà en cours est partagée plutôt que relancée, et un résultat de moins de
90 secondes est resservi. « Tirer pour rafraîchir » et le bouton *Rafraîchir*
vident cette mémoire — ils doivent vraiment aller rechercher.

## La recherche de mise à jour ne répond plus 404

`UpdateChecker` interrogeait `j97970293-lang/endlesssea`, l'ancien compte, qui
n'existe plus. Il pointe désormais sur `Darkshado4321/Endlessea`.

## Il allait vous proposer le mauvais fichier

En corrigeant ci-dessus, j'ai vu que la mise à jour prenait le **premier**
`.apk` de la publication. Or chaque version en publie deux, et c'est
`endless-sea-x.y.z-debug.apk` (37 Mo) qui arrive en premier. La mise à jour
automatique vous aurait installé la version de débogage au lieu de la version
normale (12 Mo). Le choix écarte maintenant explicitement les fichiers
« debug ».

## Deux autres adresses mortes

- Le catalogue d'extensions par défaut pointait sur
  `endlesssea-plugins-fr` (404) : une installation neuve démarrait avec un
  catalogue vide, sans explication.
- Le « dépôt de démonstration » pointait sur un chemin supprimé (404).

Les deux visent maintenant `Darkshado4321/endlesssea-extensions`, celui qui
sert réellement vos extensions.
