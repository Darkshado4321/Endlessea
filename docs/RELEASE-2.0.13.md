# Endless Sea 2.0.13

Mise au propre de la fiche et des réglages du lecteur, d'après vos retours.

## La fiche n'affiche plus que ce qui existe

Avant, les emplacements vides étaient remplis par des valeurs creuses :
« Non noté », « ?? » pour le nombre d'épisodes, « MEDIA » comme format. C'est
trompeur : cela ressemble à une réponse, alors que la donnée est simplement
absente. Ces lignes disparaissent maintenant quand l'information n'existe pas.

## Une animation d'attente pendant le chargement

Les bandes-annonces et les génériques arrivent après le reste de la fiche.
Pendant ce temps, un bloc gris animé occupe la place, au lieu d'un vide qui
laissait croire qu'il n'y avait rien. Même chose pour la note et le synopsis
tant que la fiche se charge.

## Le bloc épisodes quitte l'onglet Info

Le renvoi « Voir tous les épisodes » faisait doublon avec l'onglet Regarder :
il est supprimé.

## Le nom de l'extension passe tout en bas

Il occupait la première ligne de la carte « Informations ». Il est désormais
seul, en petit, tout en bas de la fiche — toujours cliquable pour ouvrir
l'extension. La carte « Informations » ne s'affiche plus que si elle a
réellement quelque chose à montrer (année, statut, suivi).

## Les réglages vidéo portent enfin des noms compréhensibles

Les intitulés reprenaient le vocabulaire des shaders, qui ne dit rien du
résultat visible. Ils décrivent maintenant ce que le réglage fait, le terme
technique restant en sous-titre :

| Avant | Maintenant |
|---|---|
| Anti-banding & HDR | Dégradés et plage de couleurs |
| Seuil deband | Force du lissage des dégradés |
| Grain anti-banding | Grain ajouté au lissage |
| Boost SDR → HDR | Étirer le SDR vers le HDR |
| Tone Mapping hdr-toys | Ramener le HDR sur écran normal |
| Inverse Tone Mapping | Simuler du HDR sur une source normale |
| Upscaling Anime4K & Résolution | Agrandissement de l'image (Anime4K) |
| Anime4K cible 4K | Agrandir jusqu'en 4K |
| Netteté CAS | Netteté de l'agrandissement |
| Shaders & Couleurs | Couleurs de l'image |
| Netteté filtre | Netteté des contours |
| Bloom | Halo lumineux (bloom) |
| Vignette | Coins assombris (vignette) |

## Note sur XalaFlix

Les épisodes manquants ne viennent pas de l'application : l'API de Purstream
elle-même ne renvoie qu'une saison de 52 épisodes pour Naruto, par exemple.
Rien à corriger de notre côté — d'autres titres, comme Breaking Bad, sont bien
complets (62 épisodes sur 5 saisons).
