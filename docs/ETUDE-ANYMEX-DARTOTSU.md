# Étude du thème, de l'interface et du layout d'AnymeX et Dartotsu

Lecture des sources publiques des deux applications (Flutter), et confrontation
avec les nôtres (Compose). **Ce sont elles la référence** : quand nos choix
divergent, c'est nous qui changeons, pas l'inverse.

Ce document relève ce qui est **mesurable** dans leur code. Leurs palettes
nommées et leurs fichiers de thème sont leur propre travail : on n'en recopie
rien. On reprend la **structure** et les **proportions**, qui relèvent de la
mise en page, et on les réalise avec nos propres valeurs.

## 1. Ce qu'on a lu

| Source | Chemin lu | Ce qu'il porte |
|---|---|---|
| Dartotsu | `CONSISTENCY.md` | les règles d'uniformité de l'interface, imposées par un script |
| Dartotsu | `lib/Core/ThemeManager/AppTheme.dart` | un `enum` de 14 thèmes, résolu par `themeFor(brightness)` |
| Dartotsu | `lib/Widgets/Components/ThemedContainer.dart` | le conteneur unique : rayon 28, marge interne 8, ombre très douce |
| Dartotsu | `lib/Widgets/Components/GlassSurface.dart` | le « verre » : flou 14, saturation 1,45, voile 0,30 → 0,58 |
| Dartotsu | `lib/Model/CardStyle.dart` | la carte d'affiche, entièrement paramétrée |
| Dartotsu | `lib/Core/ThemeManager/CardStyleController.dart` | le style de carte est un réglage persistant global |
| AnymeX | `pubspec.yaml`, notes de version 3.1.9 | couleur dynamique, thème M3, réglages d'interface |

## 2. Les cinq enseignements, et ce qu'on en fait

### 2.1 La carte d'affiche a un rapport d'image explicite — **corrigé**

Leur carte porte un champ `aspect` (1,5 par défaut : une affiche 2:3), un
`radius`, un nombre de lignes de titre et une taille choisie parmi
petite / moyenne / grande / libre.

**Notre défaut, mesuré** : dans `MediaCard.kt`, la largeur suivait le réglage
de taille (`108 dp × cardScale`) mais la hauteur de l'affiche était **figée à
156 dp**, en quatre endroits. Dès que l'utilisateur agrandissait ou réduisait
les cartes, l'affiche s'étirait ou s'écrasait.

**Fait** : la hauteur devient `largeur × 1,5`. Le rapport 2:3 tient désormais à
toutes les tailles.

### 2.2 Le style de carte est un réglage global, pas une option par écran

Chez eux un contrôleur unique porte le style, et *toutes* les affiches de
l'application le lisent. Nous avons déjà ça (`UiTuning.cardStyle`, quatre
styles) : **conforme**, rien à changer.

### 2.3 Leurs modes de carte sont trois, les nôtres quatre — compatibles

Leurs modes : titre **sous** l'affiche, titre **sur** l'affiche, et affiche
**dans** une carte qui se prolonge sous l'image pour porter le titre sur la
même surface. Nos quatre styles couvrent les deux premiers ; le troisième
(« dans la carte ») n'existe pas chez nous. **À ajouter plus tard**, c'est une
vraie différence de layout.

### 2.4 Le « verre » : leurs valeurs sont plus sobres que les nôtres

Leur verre tient en trois nombres : flou 14, saturation du fond 1,45, voile
dégradé de 0,30 à 0,58 d'opacité. Pas de réglage utilisateur.

Notre `Glass.kt` est **plus riche** : voile calibré par luminance, reflet
spéculaire, bord lumineux 1 dp, teinte réglable, quatre styles d'interface,
et un garde-fou de contraste pour que le texte reste lisible en clair comme en
AMOLED. **On garde le nôtre** : leur version serait une régression de
lisibilité. Enseignement retenu quand même : leur saturation du fond (1,45)
donne du relief au verre, ce que nous n'exploitons pas.

### 2.5 La règle qui nous manque vraiment : l'uniformité imposée par un outil

Le point le plus fort de Dartotsu n'est pas une couleur, c'est `CONSISTENCY.md`
plus un script qui **échoue** quand quelqu'un écrit une boîte de dialogue à la
main au lieu d'utiliser le composant commun, ou une marge gauche/droite
physique au lieu d'une marge début/fin.

C'est exactement notre faiblesse connue : **deux foyers de couleurs en dur**,
**16 fichiers et 33 dégradés** disséminés, **8 boîtes de dialogue à plafond
fixe**. Eux n'ont pas ce problème parce qu'une machine le leur interdit.

**Conclusion la plus utile de cette étude** : notre prochain chantier de thème
ne devrait pas être une nouvelle palette, mais un contrôle automatique du même
genre, qui refuse les couleurs en dur hors du thème.

## 3. Reste à faire, dans l'ordre d'intérêt

1. Mode de carte « dans la carte » (§2.3).
2. **Fait** — contrôle automatique d'uniformité dans la CI et purge des couleurs brutes des deux composants centraux de la fiche (§2.5).
3. Saturation du fond derrière le verre (§2.4).
