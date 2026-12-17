# Endless Sea 2.0.24

Suite du rapport de test sur appareil. Quatre défauts de fond, dont deux qui
rendaient des réglages entiers inopérants.

## L'onglet ne rend plus le mauvais écran

Depuis l'accueil : ouvrir Paramètres, aller sur Bibliothèque, revenir sur
Accueil — et c'est Paramètres qui s'affichait.

Les écrans **Paramètres, Extensions, Trackers, Agenda, Historique, Statistiques
et Diagnostics** étaient ouverts *à l'intérieur* de l'onglet courant. Comme chaque
onglet sauvegarde sa pile de navigation quand on le quitte, l'accueil mémorisait
Paramètres et vous le rendait au retour. Ces écrans sont désormais traités comme
des destinations globales : quitter l'onglet les abandonne. Le vrai contenu d'un
onglet — une fiche en cours de lecture, un dossier ouvert, une source explorée —
continue d'être restauré exactement comme avant.

## La fiche suit enfin le thème

Le fond de la fiche était peint avec des couleurs écrites en dur
(`Color(0xFF0A1720)`, un bleu ardoise, et un dégradé figé), et toute sa
bibliothèque de cartes « verre » reposait sur une palette constante de huit
teintes. Résultat : changer de palette ne changeait rien à la fiche, et le mode
AMOLED y restait bleu-gris au lieu d'être noir.

Chaque teinte dérive maintenant du thème actif, à opacités identiques pour ne rien
changer à l'aspect translucide. La fiche devient réellement noire en AMOLED et
prend la couleur de la palette choisie.

## Barre du lecteur réorganisée

**Paramètres** quitte le coin supérieur droit et **Épisodes** cesse d'être collé à
gauche : tous deux deviennent de vrais outils de la barre du bas, placés entre
**Minuterie** et **Cadrage**. Ils sont donc déplaçables et masquables comme les
autres, depuis « Personnaliser le HUD ». La rangée d'outils est maintenant centrée
tant qu'elle tient à l'écran, et ne défile qu'au-delà.

Au passage, un défaut plus discret est corrigé : lorsqu'une mise à jour ajoutait un
outil, celui-ci atterrissait en fin de barre chez les personnes ayant déjà
personnalisé leur ordre, jamais à la place prévue. Les nouveaux outils s'insèrent
désormais à leur position voulue, sans défaire l'ordre personnalisé.

## À savoir sur la signature

Les APK sont signés avec la clé de débogage publique du dépôt, pour que les mises à
jour s'installent par-dessus la version précédente. Cette clé n'est pas un secret :
n'installez que des APK venant de la page des versions officielle, et vérifiez
l'empreinte publiée dans `SHA256SUMS.txt`.
