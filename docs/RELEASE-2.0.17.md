# Endless Sea 2.0.17

Quatre ajouts venus de demandes d'utilisateurs, et une correction d'affichage.

## Corrigé — la bande-annonce restait noire (on entendait le son)

Un `Dialog` Compose n'ouvre pas dans la fenêtre de l'Activity : il en crée une
seconde, avec son propre jeton de fenêtre. L'accélération matérielle déclarée
au niveau de l'application ne la suit pas toujours, et la vidéo HTML5 d'un
WebView comme la surface d'ExoPlayer en dépendent. Le décodage continuait —
d'où le son — mais l'image n'était jamais composée.

Deux corrections, dans `InAppTrailerDialog.kt` :

- le drapeau `FLAG_HARDWARE_ACCELERATED` est reposé explicitement sur la
  fenêtre du dialogue, atteinte par `DialogWindowProvider` ;
- la découpe en coins arrondis qui entourait la surface vidéo est retirée.
  Découper force Compose à composer le sous-arbre dans un tampon hors écran,
  que les surfaces vidéo ne traversent pas. L'arrondi reste porté par la carte
  qui entoure le lecteur, l'aspect ne change donc pas.

## Traduire les descriptions (désactivé par défaut)

Les synopsis servis par les extensions sont souvent en anglais seulement. Ils
peuvent désormais être traduits vers **la langue choisie dans l'application** —
les huit langues sont traitées de la même façon, pas seulement le français.

- La langue d'origine est détectée ; si elle est déjà celle de l'utilisateur,
  le texte n'est pas touché.
- L'original reste à un appui (« Traduit automatiquement · voir l'original ») :
  une traduction automatique se trompe, elle ne doit jamais effacer la source.
- Réglage dans « Interface », **désactivé par défaut** : c'est un appel réseau
  vers un service tiers.

## Rangées de l'accueil : compteur, au hasard, filtre

Chaque rangée porte maintenant le nombre de titres à droite de son nom, un
bouton **au hasard** qui ouvre un titre tiré de la rangée, et un bouton
**filtre** qui ouvre un champ de recherche local. Il n'est plus nécessaire de
passer par « Tout voir » puis de revenir.

## Badge VF / VOSTFR sur les cartes d'épisode

La langue était déjà déduite de chaque épisode, mais elle restait noyée dans la
ligne grise de métadonnées, entre la saison et la durée. Elle est désormais une
pastille au-dessus du titre. Aucune pastille n'est affichée quand rien n'est
reconnu : mieux vaut rien qu'une étiquette fausse.

## Saut de chapitre dans le lecteur

Quand la vidéo porte des chapitres, les boutons précédent/suivant sautent de
**chapitre** en chapitre ; l'**appui long** change d'épisode. Sans chapitre, le
comportement est inchangé. Passé 3 s dans un chapitre, « précédent » revient à
son début, comme dans tous les lecteurs audio.
