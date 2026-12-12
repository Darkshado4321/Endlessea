# Endless Sea 2.0.14

Cinq demandes, cinq réponses.

## Retirer un titre de la bibliothèque

Il n'existait aucun moyen de le faire depuis la bibliothèque. Un appui long sur
une carte ouvrait déjà l'édition du titre et de l'affiche : le bouton
**Retirer** y est maintenant, avec une confirmation.

Le retrait ne touche que l'entrée de bibliothèque. Vos épisodes téléchargés et
votre progression de lecture restent en place — sortir une fiche d'une étagère
ne doit pas effacer ce que vous possédez.

## Le nom de l'extension passe à gauche, tout en bas

Il était centré. Il est désormais aligné à gauche, en bas de la fiche.

## Choisir ce que l'on importe

L'import de métadonnées remplaçait tout d'un bloc : on venait chercher un
synopsis et on y perdait l'affiche choisie. La fenêtre de confirmation présente
maintenant six cases — **Titre, Affiche, Bannière, Synopsis, Année, Genres** —
toutes cochées par défaut. Décochez ce que vous voulez garder.

## Sélection du serveur avant de lancer

La lecture partait sur le premier lien venu ; pour en essayer un autre il
fallait quitter puis revenir. Quand un épisode propose plusieurs serveurs, une
fenêtre les présente désormais avant de lancer, **classés selon votre priorité
de serveurs** (celle qui ne servait jusqu'ici qu'aux téléchargements), avec le
nombre de liens et les qualités disponibles.

La case **« Toujours utiliser ce serveur pour ce titre »** confirme un serveur
principal : la question n'est plus posée pour ce titre. Pour revenir en
arrière, *Réglages de la fiche* → **Oublier le serveur principal de ce titre**.

Un épisode qui n'a qu'un seul serveur se lance directement, sans rien demander.

## « Couleurs de l'image » ne voulait pas dire grand-chose

Vous aviez raison. Ce seul intitulé coiffait trois choses différentes : les
shaders, les réglages de couleur et les effets ajoutés par-dessus l'image. D'où
l'impression que le nom ne correspondait pas. La section est éclatée en trois :

- **Shaders (filtres d'image avancés)** — préréglages et import de `.glsl`
- **Couleurs de l'image** — luminosité, contraste, saturation, gamma, netteté
- **Effets ajoutés par-dessus l'image** — halo lumineux, coins assombris
