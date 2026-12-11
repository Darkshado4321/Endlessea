# Endless Sea 2.0.6 — passe interface

Version consacrée à l'interface et aux défauts signalés à l'usage.
`versionCode` 106.

## Lecteur — l'écran noir après un changement de réglage

Le défaut le plus gênant de cette liste. La chaîne d'effets GPU (filtres,
Anime4K, agrandissement, shaders) peut échouer **silencieusement** selon le
décodeur et le pilote de l'appareil : la lecture avance, le son sort, mais
aucune image n'arrive. Même un fichier local devenait noir ou se figeait, et
il fallait remettre à la main chaque réglage touché.

Le moteur pose maintenant un filet à deux mailles :

- **erreur déclarée** — un échec de traitement d'image retire les effets et
  relance la lecture à la bonne position ;
- **échec silencieux** — si la lecture tourne mais qu'aucune image n'est
  parvenue à l'écran au bout de 6 secondes, même traitement.

Dans les deux cas les réglages fautifs reviennent à zéro et un message le dit.
Un bouton **« Réinitialiser »** est ajouté en tête de la feuille Image.

## Fiche

- L'onglet **« Plus »** disparaît ; son contenu passe à la suite d'Info.
- Le **bandeau d'extension** quitte l'onglet « Regarder », où il repoussait la
  liste des épisodes.
- **Castings cliquables** : une tuile ouvre une fiche de personnage avec
  description, doubleur et « Apparaît dans » — les autres œuvres, chacune
  renvoyant vers une recherche dans vos extensions. Données AniList, sans
  compte ni clé.
- **Choix de la liste à l'ajout**, façon Aniyomi : « Ajouter à ma liste »
  demande désormais la ou les catégories de destination, parmi les vôtres.
- Les feuilles **Paramètres** et **Suivi** reprennent le style de la fiche
  (`FrostedDetailCard`, `DetailsGlassPalette`) au lieu des couleurs Material
  par défaut ; les puces ne sont plus coupées au bord de l'écran.
- Les **messages** ne passent plus sous la barre d'onglets, qui les rendait
  illisibles.

## Extensions

- **Bouton retour** et **accès aux réglages** dans l'écran d'une extension :
  ouvert directement sur une extension, cet écran était sans issue.
- **En-tête façon AnymeX** : pastille de retour ronde et gélule de recherche
  au nom de l'extension, à la place de la barre de titre et de la grosse carte
  de recherche qui mangeaient la moitié de l'écran.
- **Réglages d'extension** : la boîte défile (au-delà de quelques réglages les
  derniers étaient inatteignables), les options passent à la ligne au lieu de
  sortir de l'écran, et les saisies sont conservées jusqu'à « Enregistrer et
  fermer ».

## Recherche et accueil

- Section **« Tendances »** quand la recherche est vide.
- L'**animation d'actualisation** de l'accueil ne se déclenche plus sans geste
  et ne se fige plus sur la barre du haut.

## Téléchargement

L'**estimation de taille** abandonnait dès qu'un seul segment HLS ne déclarait
pas sa taille — fréquent chez les CDN — et affichait « Taille non annoncée ».
La durée reste lisible dans la playlist : elle sert maintenant de repli.
