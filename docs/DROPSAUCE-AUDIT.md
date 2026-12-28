# Audit de référence — DropSauce

Audit réalisé le 4 octobre 2026 à partir du dépôt public DropSauce 1.3.0, de son guide utilisateur et de son interface publiée. Ce document retient les mécanismes transposables à Endless Sea sans copier aveuglément une interface de lecture manga vers une application vidéo.

## Ce que DropSauce fait particulièrement bien

### Actions contextuelles et appuis longs

- Appui long sur une source : épingler, masquer, ouvrir ses réglages ou créer un raccourci d'accueil.
- Appui long et sélection multiple dans la bibliothèque.
- Appui long sur un onglet de catégorie pour déclencher une mise à jour ciblée ou le masquer.
- Appui long sur un chapitre pour proposer le téléchargement et les actions de lot.
- Grille de neuf zones du lecteur : action courte et action longue configurables séparément.

Conséquence pour Endless Sea : l'appui long doit toujours ouvrir plusieurs actions explicites, et non dupliquer l'ouverture de la fiche. La fiche rapide Endless Sea est le bon composant, mais elle doit être branchée sur toutes les variantes de cartes.

### Langues et sources

- Filtre global des sources par langue dans Explorer.
- Regroupement des variantes linguistiques d'une même source sous une seule entité logique.
- Choix persistant de la variante active : langue de l'application, puis anglais, puis première variante disponible.
- Nom de langue affiché dans son autonyme et compteur de sources par langue.
- Filtre distinct pour la langue des résultats de trackers.

Conséquence pour Endless Sea : distinguer trois concepts aujourd'hui partiellement mélangés : langue déclarée par l'extension, langue audio/sous-titres d'un média et ordre de préférence de lecture/téléchargement.

### Résilience des extensions

- Action « Solve » visible lorsqu'une source attend une vérification WebView.
- Effacement des cookies par source.
- DNS-over-HTTPS et proxy accessibles depuis le dépannage réseau.
- Migration d'un titre vers une source alternative et migration globale d'une extension.
- Journalisation détaillée exportable.
- Sources épinglables et masquables sans désinstallation.

Endless Sea possède déjà le moniteur de santé, le pont WebView, les extracteurs partagés et la recherche d'alternatives. Il reste à réunir ces fonctions dans une destination de dépannage par source plutôt qu'à les disperser.

### Téléchargements

- Sélection du titre entier, des prochains éléments non lus ou d'un nombre limité.
- Concurrence bornée globalement et par extension.
- File visible et action de résolution lorsqu'une vérification bloque.
- Filtre « présent sur l'appareil » dans la bibliothèque.
- Reconstruction de l'index des téléchargements.

Pour Endless Sea, la priorité immédiate reste de résoudre tous les embeds en flux HLS/DASH/fichier avant de déclarer un serveur non téléchargeable. Un embed HTTP n'est pas une preuve d'impossibilité de téléchargement.

### Interface et personnalisation utiles

- Options d'affichage propres à chaque écran : grille, couvertures seules, compact ou détaillé.
- Barre de navigation réordonnable, jusqu'à six destinations, libellés et bouton de reprise optionnels.
- Deux compositions de fiche, arrière-plan flouté optionnel et taille d'affichage propre à l'application.
- Choix de couleur, thème clair/sombre/noir et variantes d'icône.
- Actions du dock lecteur réordonnables.
- États vides et dépannage écrits en termes d'action utilisateur.

### Fonctions à étudier après stabilisation vidéo

- Sauvegarde périodique et synchronisation sélective.
- Incognito réellement transversal.
- Widgets de reprise, favoris et statistiques.
- Mise à jour ciblée par catégorie.
- Migration assistée lors de la disparition d'une source.

## Intégrations engagées dans Endless Sea

- La fiche rapide comporte déjà Lecture directe, À voir/Retirer et ouverture de la fiche complète.
- Cette fiche rapide est maintenant raccordée à toutes les variantes principales des rangées d'accueil : paysage, classement, mur, liste dense, éditorial, étagère, collections et affiches classiques.
- La fiche rapide est défilable pour les petites hauteurs et les grandes polices.
- L'ouverture normale de la carte reste distincte de l'appui long.
- Le filtre multilingue persistant des extensions est désormais visible et agit à la fois sur le catalogue d'extensions, les extensions installées et les sources chargées dans Explorer. Une extension sans langue déclarée reste visible afin de ne pas masquer une source sur une métadonnée absente.

## Garde-fous

- Ne pas transposer les concepts chapitre/page quand Endless Sea manipule saison, épisode, piste et serveur.
- Ne pas ajouter une seconde destination Paramètres à l'intérieur d'une extension.
- Ne pas remplacer les options existantes d'Endless Sea par une copie du style Material Expressive.
- Préserver les variantes UI configurables et appliquer les améliorations comme comportements communs.
