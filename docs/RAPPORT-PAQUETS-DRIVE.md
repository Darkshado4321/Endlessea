# Rapport fichier par fichier : pourquoi les paquets Drive ont été écartés

Ce rapport est celui que j'avais promis et jamais livré. Il porte sur les deux
paquets « drop-in » déposés sur Drive, confrontés aux fichiers du dépôt.

## Le constat qui commande tout

Ces paquets ne **complètent** pas le dépôt : ils **remplacent** des fichiers
entiers. Posés tels quels, ils retirent du code en service. Le tableau
ci-dessous donne, pour chaque fichier, ce qu'on perdrait.

| Fichier | Dépôt | Paquet | Verdict |
|---|---|---|---|
| `PlayerAudioEffects.kt` | **46 symboles** | 33 | **Rejeté** — 13 symboles disparaissent |
| `LiveVideoSettings.kt` | 13 | 9 | **Rejeté** — 4 réglages perdus |
| `LiveVideoEffect.kt` | 5 | **14** | **À fusionner** — le seul qui apporte vraiment |
| `SharpenEffect.kt` | — | renomme `FRAGMENT`/`VERTEX` | **Rejeté** — casse tous les appelants |
| Shaders racine | 7 uniformes fournis | **29 attendus** | **Rejeté** — ne peut pas s'exécuter |
| `DetailsGlassComponents.kt` | couleurs en dur | **mêmes** couleurs en dur | **Sans objet** — n'apporte rien |
| `DetailsHeroSection.kt` | couleurs en dur | **mêmes** couleurs en dur | **Sans objet** — n'apporte rien |

## Le détail, fichier par fichier

### `PlayerAudioEffects.kt` — rejeté

Le fichier du dépôt expose 46 symboles, celui du paquet 33. Treize s'évaporent.
C'est ici que vit `EqPreset` et ses **17 entrées** : le paquet en livre une
version appauvrie. C'est le cas le plus net de régression destructive, et la
raison pour laquelle « ne jamais remplacer `EqPreset` » est devenu une règle.

### `LiveVideoSettings.kt` — rejeté

13 symboles contre 9. Quatre réglages d'effet vidéo en direct disparaissent.
Même logique que ci-dessus, à plus petite échelle.

### `LiveVideoEffect.kt` — à fusionner, le seul cas positif

Le seul fichier où le paquet est plus riche : 14 symboles contre 5. Il y a du
bon à prendre — mais par **ajout manuel**, pas par écrasement, parce que les
cinq symboles existants sont appelés ailleurs.

### `SharpenEffect.kt` — rejeté

Le paquet renomme les constantes `FRAGMENT` et `VERTEX`. Tous les appelants du
dépôt référencent les anciens noms : la compilation casse immédiatement. Un
renommage n'a d'intérêt que s'il est propagé, ce que le paquet ne fait pas.

### Shaders racine — rejetés, incompatibles par construction

Le shader du paquet déclare **29 uniformes**. Le code Kotlin qui l'alimente
n'en fournit que **7**. Ce n'est pas un désaccord de style, c'est un programme
qui ne peut pas s'exécuter. Il manquerait 22 valeurs à câbler, et le paquet ne
dit pas lesquelles ni d'où elles viennent.

### `DetailsGlassComponents.kt` et `DetailsHeroSection.kt` — sans objet

C'est la déception de l'analyse. Ces deux fichiers étaient censés régler notre
problème de couleurs en dur. Mesuré : le paquet garde **exactement les mêmes**
couleurs en dur. Il ne corrige rien ; il déplace le problème.

Pour mémoire, les deux foyers encore en dur chez nous sont dans
`DetailsHeroSection.kt` : ligne 343 `Color(0xFF071E2C)` et ligne 610
`Color.Black.copy(0.44f)`.

## Conclusion

Sur sept éléments, **un seul** mérite d'être repris (`LiveVideoEffect.kt`), et
par fusion manuelle. Quatre sont destructifs ou cassent la compilation, deux
n'apportent rien.

Un paquet « drop-in » n'est pas anodin : celui-ci, appliqué sans examen, aurait
retiré 17 symboles en service et rendu le module `:player` incompilable.
