# Endless Sea 2.0.40 — Navigation plus claire et lecture plus fiable

Cette version rassemble la refonte de l’accueil, les améliorations de recherche et une résolution des serveurs beaucoup plus transparente.

## Accueil

- Le carrousel compact historique reste le style par défaut, sans bouton ajouté.
- Nouvelles présentations de bannière séparées : Vitrine, Vitrine épurée et variantes intégrées aux cartes.
- Nouveau rendu en verre directement appliqué au bas de la bannière.
- Mouvement adapté au cycle de vie de l’application et au réglage de réduction des animations.
- Cache du catalogue mieux expliqué, avec fraîcheur et provenance visibles.

## Recherche et catalogue

- Recherche globale mieux isolée lors d’un changement de source : les anciennes réponses ne peuvent plus remplacer les nouvelles.
- Normalisation multilingue améliorée, notamment pour les accents et les caractères Unicode décomposés.
- Historique, réglages, fiches locales et catalogue d’extensions utilisent le même comportement de recherche.
- Catalogue des extensions plus lisible, filtrable et utilisable pour gérer plusieurs sources.

## Serveurs et lecture

- Le panneau de serveurs apparaît dès le début de la recherche au lieu de laisser un chargement vide.
- Les serveurs annoncés par la source peuvent être choisis avant leur résolution complète.
- Progression en trois étapes : extraction, vérification des flux, serveur prêt.
- Temps écoulé et état de chaque flux affichés pendant la recherche.
- Les domaines d’origine permettent de différencier des lecteurs portant le même nom, sans afficher les URL, chemins ou jetons.
- Sondes réseau limitées à 5 secondes, avec quatre vérifications simultanées au maximum.
- Les échecs réseau inconclusifs restent tentables par le lecteur au lieu d’être rejetés trop tôt.
- Abyssplayer reste pris en charge par le lecteur intégré.
- Les vidéos Abyss peuvent maintenant être téléchargées avec reprise, contrôle d’espace et déchiffrement à la volée.

## Interface et accessibilité

- Les feuilles de serveurs, de téléchargement et de métadonnées s’adaptent aux écrans compacts.
- Défilement restauré lorsque le contenu ou la taille de police dépasse la hauteur disponible.
- Noms de serveurs affichés sur plusieurs lignes sans mots comprimés.
- Réglages et résultats mieux espacés et classés.
- Les arcs et saisons suivent les regroupements fournis par la source.

## APK optimisé

L’APK principal est une construction `release` :

- réduction et optimisation R8 activées ;
- ressources inutilisées supprimées ;
- bibliothèques MPV volumineuses téléchargées uniquement à la demande ;
- signature identique aux versions GitHub précédentes pour permettre une mise à jour directe ;
- somme SHA-256 fournie avec la release.
