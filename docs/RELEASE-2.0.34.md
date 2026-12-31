# Endless Sea 2.0.34 — recherche, fiches locales et accueil

## Recherche

- Le changement de source invalide immédiatement la recherche précédente.
- Les résultats incrémentaux ou finaux encore renvoyés par une ancienne recherche « Toutes les sources » ne peuvent plus réapparaître après la sélection d’une extension.
- La même protection s’applique aux changements de requête et de filtres.

## Fichiers locaux

- Les métadonnées d’une fiche locale sont désormais modifiables : titre, affiche, synopsis, genres, année et type.
- Les changements sont persistés dans la médiathèque et immédiatement reflétés dans la fiche visible.
- L’enrichissement automatique ambigu par titre est désactivé pour les fichiers locaux afin d’éviter d’afficher une œuvre sans rapport.

## Historique

- Les cartes de l’historique restent horizontales avec tous les styles, y compris les rendus immersif et verre.
- Les informations, la progression et les actions restent disposées à droite de la vignette.

## Accueil et carrousel

- Le carrousel compact historique redevient le choix par défaut.
- Les cartes portrait et la grande carte centrale, légèrement agrandie, restent disponibles séparément.
- De grandes héro distinctes sont proposées : Cloudstream, Nuvio, Zangetsu, Vitrine et Vitrine épurée.
- Les grandes héro passent derrière la barre supérieure ; les styles compacts conservent la barre au-dessus du carrousel.
- Le bouton Ajouter de la héro continue d’ouvrir le sélecteur de catégories avant toute modification de la bibliothèque.

## Sélecteur de listes

- Le dialogue centré utilisé depuis la fiche et l’accueil est légèrement élargi pour rendre les catégories et actions plus confortables.

## Moteur d’extensions

- Les extensions JavaScript peuvent demander le DOM rendu d’une page construite côté client, avec repli automatique vers le HTTP natif si WebView est indisponible.
- Le pont de cookies devient bidirectionnel entre extensions, WebView et HTTP natif.
- Le pont cryptographique ajoute Base64 URL, chiffrement AES-CBC et attestations ECDSA P-256 avec génération de clés éphémères.
- Le rendu WebView est sérialisé, borné en durée et en taille, et conserve les interdictions d’accès aux fichiers et contenus locaux.

## Adaptation de l’interface

- Les réglages de parallélisme des téléchargements deviennent défilants sur les petits écrans et en mode paysage.
- Les choix de vitesse reviennent automatiquement à la ligne au lieu de déborder horizontalement.
- Les notes de mise à jour utilisent désormais une hauteur adaptée à l’écran et à la taille de police.
