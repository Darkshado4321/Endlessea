# EndlessSea 0.34.0 — Liens, reprise et langues

Cette version reprend `main` depuis la 0.33.0 : le lien partagé ouvre la fiche, la lecture continue après un épisode vu, et l'interface peut changer de langue.

## Liens et lecture

- Un lien `endlesssea://media/…` conserve l'identifiant complet, y compris les barres d'une adresse `https://…/anime/slug/`. Il ouvre la fiche au lieu de n'afficher qu'une consigne.
- Le partage n'ajoute plus la phrase « Ouvre ce lien dans EndlessSea ».
- Si l'épisode 1 est marqué vu, **Lire** lance l'épisode suivant, pas le premier. Une reprise en cours reste prioritaire.
- Une coche est visible sur la miniature d'un épisode vu.
- Un appui long sélectionne un épisode. Un appui entre deux épisodes éloignés sélectionne tout l'intervalle.
- Reprendre une fiche téléchargée lance le fichier sur l'appareil, au lieu d'ouvrir seulement l'affiche.

## Accueil et cartes

- Les affiches « ajoutés récemment » ne s'affichent plus.
- Le message « vos extensions ne proposent pas de catalogue à la une » est retiré.
- L'étiquette hors ligne est en haut de l'affiche, à côté de la langue, et n'est plus recouverte par la note ou le titre.
- Un catalogue d'extensions vide remet l'index FR déjà fourni, sans ressaisie.

## Fiche, programme et lecteur

- Le programme et les actualités viennent du suivi connecté. La fiche peut montrer une bande-annonce, ainsi que les openings et endings.
- VF et VOSTFR restent dans leurs propres sections, sans doubler la liste des saisons.
- Le compte d'épisodes ne se coupe plus au milieu d'un mot.
- Les blocs de métadonnées et de suivi sont des icônes, pour laisser la place à la lecture.
- « Tout télécharger » continue avec les autres épisodes même si un serveur n'est pas encore résolu.
- Le cadrage vidéo ne renvoie plus la lecture au début.
- L'accueil limite le travail des extensions lourdes pour rester utilisable.

## Langues

- Français, anglais, espagnol, portugais, allemand, italien, japonais et arabe pour la navigation, les boutons principaux et la bibliothèque.
- La langue des titres et synopsis TMDB suit ce choix.
- Une nouvelle installation demande la langue et le dossier de téléchargements. Le catalogue d'extensions n'est pas redemandé. Une installation déjà utilisée change la langue dans Paramètres.
- L'ambiance de couleur de l'application peut être changée.

## Installation

Télécharger **endless-sea-0.34.0-debug.apk**.

- Android 8.0 / API 26 minimum.
- `versionName = 0.34.0-debug` ; `versionCode = 34`.
- Identifiant : `dev.endlesssea.app.debug`.
- APK debug signé avec la clé debug fixe publique du dépôt ; la mise à jour peut s'installer par-dessus les versions debug précédentes de même signature.
- Vérifier l'archive avec `sha256sum -c SHA256SUMS.txt`.

## Limites

- Une partie des écrans reste en français : la langue choisie couvre la navigation, la lecture, la bibliothèque et le premier lancement.
- Les protections anti-bot restent interactives.
- Les domaines et lecteurs tiers peuvent changer sans préavis.
