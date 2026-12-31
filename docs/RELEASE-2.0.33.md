# Endless Sea 2.0.33 — navigation, historique et lecture

## Téléchargements

- Les téléchargements sont autorisés par défaut sur tous les réseaux : le mode Wi-Fi uniquement est désactivé et les données mobiles sont autorisées.
- Téléchargements se trouve dans Explorer, avec une tuile dédiée et une entrée dans son menu.
- Téléchargements n’est plus proposé comme onglet de la barre principale ; une migration le retire des barres déjà configurées.

## Recherche

- Choisir une source relance réellement la requête avec cette source.
- Les anciens résultats sont retirés pendant le changement pour ne pas donner l’impression que le clic n’a aucun effet.
- Le changement de source fait désormais partie de la clé réactive de recherche ; il n’est plus neutralisé par la déduplication de requêtes identiques.
- L’entrée Recherche activée reste visible avec tous les styles de barre, y compris le style de référence.

## Accueil

- Le carrousel conserve une grande bannière héro, avec note, année, type, titre et actions.
- Une option permet de masquer entièrement le carrousel et la bannière sans supprimer la fonctionnalité.
- Les styles, préférences, aperçus réels et tests du carrousel sont conservés.
- Le bouton Ajouter ouvre le même sélecteur de catégories que la fiche détaillée.

## Historique

- Les cartes d’historique ont une présentation plus lisible, une vignette de remplacement cohérente et une action Reprendre mise en avant.
- L’aperçu des réglages utilise désormais le composant réel de l’écran Historique, au lieu d’une imitation dessinée séparément.

## Lecteurs

- Le menu Lecteur externe affiche les applications vidéo réellement installées sur l’appareil ; chaque choix lance directement ce moteur de lecture distinct.
- Le sélecteur système reste disponible en complément.
- Les en-têtes HTTP du flux sont transmis aux applications externes qui les prennent en charge.
- Les modes Media3 internes restent présentés comme des variantes de rendu, et non comme de faux moteurs indépendants.
- Le Mégasaut reste visible et configurable globalement et par titre.

## Interface du lecteur

- Une interface moderne reste disponible : titre et actions globales en haut, transport au centre, timeline et outils essentiels en bas.
- Commandes directes : épisode précédent/suivant, recul/avance configurables, lecture, serveurs et qualité, épisodes, sous-titres, audio, vitesse, cadrage, PiP et menu complet.
- Les boutons Ouvrir et Lire hors lecteur ont un rendu plus clair et plus tactile.

## Correctifs d’interface et lecture locale

- Les notes de mise à jour sont désormais défilables et les dialogues respectent le rendu verre.
- La détection des fichiers locaux accepte davantage de fournisseurs Android et ne retire plus prématurément un flux local encore lisible par Media3.

## Débit des téléchargements

- Le réglage équilibré par défaut passe de 4 à 8 segments par fichier et de 2 à 3 tâches simultanées.
- Les anciennes installations encore sur les anciennes valeurs par défaut sont migrées automatiquement, sans écraser les réglages personnalisés.
- Les playlists HLS terminées peuvent récupérer jusqu’à 8 segments en parallèle au lieu de 4.
- Les limites mémoire, le mode économie de données, le contrôle par source et le repli après refus des requêtes Range restent actifs.
