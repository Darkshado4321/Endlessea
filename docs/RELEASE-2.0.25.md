# Endless Sea 2.0.25

## Lecteur

- **Une seule rangée sous la barre de progression.** La position et la durée
  remontent sur la ligne de la barre elle-même ; il ne reste en dessous que le
  dock d'outils. Le basculement durée / temps restant au toucher et l'heure de
  fin estimée sont conservés.
- **La barre s'efface quand un panneau est ouvert.** Réglages, pistes,
  épisodes, qualité, vitesse : l'habillage disparaît au lieu de rester visible
  derrière la feuille.
- **Qualité réelle des fichiers « sur l'appareil ».** Une lecture locale ou un
  téléchargement s'affichait « — ? » faute de qualité déclarée. La définition
  est désormais retrouvée : hauteur réellement décodée pour la piste en cours,
  sinon mention de définition présente dans le nom du fichier.

## Recherche

- **Coller un lien ouvre la fiche.** Une adresse collée dans la recherche est
  confiée à l'extension qui sert ce domaine, qui rend directement la fiche du
  film. Si aucune source active ne couvre le domaine, la recherche texte
  habituelle reprend la main.

## Extensions

- Le manifeste expose désormais `sourceUrl` à l'application (`ExtensionInfo`),
  ce qui permet de rattacher un lien à sa source. Champ additif.
