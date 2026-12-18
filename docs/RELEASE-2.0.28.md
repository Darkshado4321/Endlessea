# Endless Sea 2.0.28

## Le défilement revient dans l'écran Extensions

L'en-tête (cartes de dépôts, dépôt ouvert, rangées de filtres) était posé
**au-dessus** de la zone défilable, pas dedans. Sur un téléphone il mangeait
presque toute la hauteur et ne laissait qu'une bande minuscule — parfois
nulle — pour la liste, qui devenait impossible à parcourir.

L'écran entier ne forme plus qu'une seule liste : l'en-tête en est le premier
élément et défile avec le reste. Les marges horizontales passent de la liste
aux lignes, pour que les rangées de filtres gardent leur débord sur les bords.

## Tailles de cartes alignées sur la référence

Chaque style de carte a désormais **sa** largeur et **sa** hauteur d'affiche,
au lieu d'une largeur unique de 108 dp pour tous — nos cartes étaient
nettement plus étroites que la référence, d'où la différence visible à l'œil.

| Style | Largeur | Affiche | Bandeau |
|---|---|---|---|
| portrait | 140 dp | 162 dp | 64 dp |
| exotic | 125 dp | 187,5 dp | 68 dp |
| minimal exotic | 120 dp | 180 dp | 38 dp |
| modern | 120 dp | 180 dp | — |

Le bandeau sous l'affiche a maintenant une **hauteur fixe** : deux cartes
voisines gardent la même hauteur totale même quand un titre tient sur une
ligne et le voisin sur deux, et les rangées d'une grille cessent de se
décaler. Le titre peut occuper deux lignes.

## Moins de grain

Le lissage de dégradés ajoute volontairement un bruit pour casser les aplats.
Il était réglé à **32** par défaut, une valeur qui se voyait à l'œil nu et
rendait l'image granuleuse, surtout sur les fonds sombres et l'animation.
Défaut ramené à **8**. Le réglage reste ouvert jusqu'à 200 pour qui le veut.
