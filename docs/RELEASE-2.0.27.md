# Endless Sea 2.0.27

## Le verre devient réellement translucide

Notre « verre » posait un voile de 0,70 à 0,90 d'opacité : il *simulait* le
flou en cachant le fond, si bien que le résultat était une surface opaque
teintée plutôt que du verre.

Le voile passe à un dégradé en deux arrêtes, **0,30 en haut, 0,58 en bas** :
le fond se voit vraiment, et le bas reste assez dense pour que le texte posé
dessus tienne. Une légère remontée de relief compense l'absence de filtre de
saturation sur l'arrière-plan, et le reflet spéculaire est conservé, c'est lui
qui donne l'arête de verre.

Le réglage d'opacité du verre ne fait désormais qu'**ajouter** de l'opacité :
qui veut plus de contraste le remonte, personne ne se retrouve avec moins.
Les styles « épuré M3 » et « minimal » gardent leur surface pleine.

Le rayon de flou du décor est unifié à 14 dp, là où la plateforme sait le
faire (Android 12 et au-delà).

## Rapport sur les paquets Drive

`docs/RAPPORT-PAQUETS-DRIVE.md` : l'examen fichier par fichier des deux
paquets « drop-in » déposés sur Drive, avec ce que chacun ferait perdre.
Sur sept éléments, un seul mérite d'être repris, et par fusion manuelle.
