# Plan de refonte modulaire — présentations au choix, profils, Glass

Document de travail. Il sert de référence entre les sessions : état réel du
code, ce qui existe déjà, ce qui manque, et l'ordre dans lequel attaquer.

## 1. Constats d'analyse (vérifiés dans le code, pas supposés)

### 1.1 Le Glass de Dartotsu est déjà en place

`ui/components/Glass.kt` porte exactement les constantes de
`lib/Widgets/Components/GlassSurface.dart` de Dartotsu :

| Dartotsu (`GlassStyle`) | Endless Sea (`Glass.kt`) |
|---|---|
| `sigma = 14.0` | `GLASS_BLUR_RADIUS = 14.dp` |
| `backdropSaturation = 1.45` | `SATURATION_LIFT = 1.45f` |
| `scrim` = surface α 0.30 → 0.58 | `SCRIM_TOP = 0.30f`, `SCRIM_BOTTOM = 0.58f` |

Le Glass demandé « en premier choix » est donc déjà celui qui tourne. Il
reste deux écarts réels avec Dartotsu, tous deux implémentables :

- **Arrière-plan dynamique** (`GlassBackgroundSource.dart`) : Dartotsu résout
  le fond dans l'ordre URL personnalisée → bannière du média courant → image
  de repli. Nous n'avons que l'image fixe (`bg_image`), pas le suivi de la
  bannière du titre en cours.
- **`GlassBackdrop`** : dégradé diagonal `primaryContainer` → `surface` →
  `secondaryContainer` sous le voile. Nous posons un voile sans ce fond coloré.

### 1.2 Quatre écrans complets ne sont appelés par personne

Trouvés par comptage des références externes à chaque composable :

| Composable | Fichier | Références |
|---|---|---|
| `LegacyLibraryScreen` | `ui/library/LibraryScreen.kt` (654 l.) | 0 → **branché** |
| `SimplePlayerSettingsScreen` | `ui/settings/SimplePlayerSettingsScreen.kt` | 0 |
| `CinemaPlayerHud` | `ui/player/…` | 0 |

Attention, piège de nommage : `CalmLibraryScreen.kt` contient le
`LibraryScreen` **actif**, et `CalmExploreScreen.kt` contient l'`ExploreScreen`
**actif**. Les noms de fichiers sont périmés, pas le code.

### 1.3 Ce qui n'existe pas du tout

- **Aucun système de profils utilisateurs.** Les seules occurrences de
  « profile » sont les profils d'énergie de téléchargement
  (`DownloadPowerProfile`) et les profils de décodeur. Tout est à créer :
  entité, DAO, cloisonnement de l'historique / favoris / préférences.
- **Aucun choix de présentation par section** avant ce chantier.
  `interfaceStyle` est global et ne touche que l'habillage.

## 2. Architecture retenue

```
ui/skins/SectionSkins.kt      registre : sections → présentations disponibles
AppPrefs.sectionSkins         Map<sectionId, skinId>, clé section_skin_<id>
<Section>ViewModel.<x>Skin    StateFlow dérivé, exposé au composable
<Section>Screen               aiguillage en tête, ViewModel partagé
```

Règles tenues :

1. **Aucune entrée de registre sans écran derrière.** Une section qui n'a
   qu'une présentation n'apparaît pas dans les réglages. C'est ce qui évite
   les boutons qui ne font rien.
2. **ViewModel partagé entre présentations.** Changer de présentation ne
   recharge aucune donnée et ne retire aucune fonctionnalité.
3. **Normalisation à la lecture.** Une valeur persistée devenue inconnue
   retombe sur le défaut au lieu d'afficher un écran vide.

## 3. État d'avancement

| Lot | État |
|---|---|
| Registre `SectionSkins` + préférence + réglage | **fait** |
| Bibliothèque : Étagère / Onglets classiques | **fait** |
| Détails : 2e présentation | à faire |
| Accueil : 2e présentation | à faire |
| Glass : fond dynamique suivant la bannière | à faire |
| Glass : `GlassBackdrop` diagonal de Dartotsu | à faire |
| Profils utilisateurs (entité, DAO, cloisonnement) | à faire |
| Recherche / Historique / Téléchargements | à faire |

## 4. Ordre d'attaque proposé

1. **Profils** — c'est la fondation qui conditionne le reste : les
   préférences d'affichage doivent être cloisonnées par profil, donc mieux
   vaut poser le cloisonnement avant de multiplier les préférences
   d'affichage. Entité Room + DAO + profil actif + bascule, puis rattachement
   de l'historique et des favoris.
2. **Détails** — la section où le choix de présentation a le plus de valeur
   visible, et où Nuvio / AnymeX / Zangetsu diffèrent le plus.
3. **Glass dynamique** — petit lot, fort effet, références déjà lues.
4. **Accueil**, puis les sections restantes.

## 5. Hors périmètre, explicitement

Aucune section Manga, aucun lecteur de manga, aucune gestion de manga.
