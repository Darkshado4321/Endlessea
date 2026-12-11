# Endless Sea 2.0.7 — trois défauts signalés à l'usage

Version de correction, à la suite des essais de la 2.0.6 sur appareil.

## Le filet des effets vidéo se refermait sur une lecture saine

Le défaut le plus trompeur. La 2.0.6 ajoutait un garde-fou : si les effets GPU
ne produisent aucune image au bout de 6 secondes, ils sont retirés. La preuve
qu'une image était bien arrivée reposait sur l'événement
`onRenderedFirstFrame`.

Or cet événement n'est émis qu'au **démarrage ou au redémarrage du moteur de
rendu**. Activer un effet en cours de lecture ne le déclenche pas. Résultat :
le garde-fou n'entendait rien, concluait à un échec, et coupait des effets qui
fonctionnaient — « Effets vidéo désactivés : votre appareil les a refusés »
alors que l'appareil n'avait rien refusé. Les réglages étaient remis à zéro
dans la foulée, rendant Anime4K et les filtres impossibles à utiliser.

Trois changements :

- la preuve de rendu est prise sur le **compteur d'images réellement traitées**
  (`onVideoFrameProcessingOffset`), émis en continu pendant la lecture ;
- quand la lecture est en pause ou en mise en tampon au moment du contrôle,
  le garde-fou **attend un tour de plus** (jusqu'à trois) au lieu de conclure ;
- le message porte désormais le **motif exact**. « refusés par l'appareil
  (ERROR_…) » désigne une vraie erreur du décodeur ; « aucune image rendue »
  désigne une chaîne GL muette. Les deux n'ont ni la même cause ni le même
  remède.

## Une catégorie créée restait introuvable

Les catégories personnelles n'étaient ajoutées à la barre d'onglets que
lorsque la bibliothèque était en **mode fichiers**. Créée depuis la collection
— là où le bouton « Nouvelle catégorie » est proposé — la catégorie était bien
enregistrée, mais aucun onglet ne la montrait.

Elles apparaissent maintenant dans les deux modes.

Second volet du même défaut : le panneau d'une catégorie ne listait que des
**fichiers locaux**. Un titre rangé depuis sa fiche, par « Ajouter à ma
liste », est enregistré sous son identifiant de média et n'apparaissait donc
nulle part. Le panneau montre à présent les deux, et dit explicitement quand la
catégorie est vide.

## Les fichiers locaux apparaissaient deux fois

Sur la fiche d'un dossier de vidéos locales, la liste des épisodes **est** déjà
celle des fichiers du dossier. La carte « Sur l'appareil », héritée de l'onglet
« Plus », les répétait juste en dessous. Elle est masquée sur les fiches
locales et conservée là où elle a un sens : les fiches distantes dont certains
épisodes ont été téléchargés.
