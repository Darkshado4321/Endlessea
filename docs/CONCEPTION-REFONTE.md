# Conception unifiée de la refonte

Ce document est la **suite** de `ETUDE-REFERENCES.md`. L'étude dit ce que font
les autres ; celui-ci dit ce que **nous** faisons, une fois les références
croisées.

Il répond à la remarque de l'utilisateur : lire toutes les applications
*avant* d'intégrer, pour éviter un assemblage de morceaux disparates. C'est
aussi l'exigence du §13 du cahier des charges — « intégrer de façon
cohérente ».

---

## 1. Le motif commun aux neuf applications

En lisant neuf bases de code différentes, **le même motif revient partout**,
quelle que soit la technologie :

> Un élément d'interface n'est pas écrit en dur. Il est décrit par une
> **définition** (ce qui existe), modulé par une **préférence** (ce que
> l'utilisateur veut), et rendu par un **style choisi dans un registre**.

| Application | Définition | Préférence | Registre de styles |
|---|---|---|---|
| Nuvio | `HomeCatalogDefinition` | `HomeCatalogSettingsItem` | — |
| AnymeX | `Media` | index enregistré | `CarouselStyleRegistry` |
| Dartotsu | média | `CardStyle` (14 champs) | `preset` + `CardStyleController` |
| Cloudstream | `APIRepository` | `providersActive` | 5 mises en page de résultat |
| Aniyomi | `AnimeDownload` | `DownloadPreferences` | — |
| Zangetsu | `PersonProfile` | — | — |
| AniZen | tâche de téléchargement | débit adaptatif AIMD | — |

**C'est la colonne vertébrale de la refonte.** Les douze sections du cahier
des charges ne sont pas douze chantiers indépendants : ce sont douze
applications du même motif. Les traiter séparément produirait douze mécaniques
de réglage incompatibles ; les traiter ensemble produit une application
réellement personnalisable.

### Les trois règles qui en découlent

1. **Clé stable, préférence persistée à part.** La définition est recalculée à
   chaque démarrage depuis les extensions ; la préférence survit à la
   disparition temporaire de son objet. *(Nuvio)*
2. **Toute valeur enregistrée doit être normalisée à la lecture.** Un style
   supprimé, un index hors bornes, un JSON corrompu ne doivent jamais vider
   l'écran ni faire planter. *(AnymeX `normalizeIndex`, Dartotsu `_color` avec
   repli, notre `migrateCardStyle`)*
3. **Rien n'est irréversible.** Toute action de masquage s'accompagne d'un
   endroit pour revenir en arrière. *(appliqué au §1 : écran des sections
   masquées)*

---

## 2. Tension à arbitrer : les 64 téléchargements simultanés

Le §8 demande « jusqu'à 64 téléchargements simultanés ou plus ». La lecture
d'Aniyomi — la référence la plus mature sur ce point — montre l'inverse : **un
téléchargement par source, trois sources en parallèle**, réglage par défaut
à 1.

La raison n'est pas la timidité : soixante connexions vers un même hôte
déclenchent un 429, un bannissement d'adresse, ou un effondrement du débit par
connexion. Le total ne va pas plus vite.

**Proposition de compromis**, à valider :

- le plafond global reste **configurable jusqu'à 64** (déjà en place) ;
- s'y ajoute une **limite par hôte**, réglable, par défaut **3** ;
- l'ordonnanceur remplit donc les 64 créneaux **en diversifiant les sources**,
  exactement comme le `groupBy { it.source }` d'Aniyomi, mais sans se limiter
  à trois sources.

Résultat : 64 téléchargements réellement simultanés quand la file couvre
plusieurs sources, et un comportement sain quand elle n'en couvre qu'une.
C'est la seule manière de tenir la promesse sans casser les sources.

**Déjà fait** : plafond 64, produit tâches × segments borné à 128 connexions,
paliers mémoire, dispatcher OkHttp élargi à 64 requêtes par hôte.
**Déjà fait également** : limite configurable par hôte **et par source** dans
`DownloadQueue`/`DownloadManager`, avec adaptation AIMD indépendante par hôte
(`HostConcurrencyController` : division par deux après échec, +1 après douze
succès) et réglages centralisés dans `DownloadParallelism`. **Reste** : la
poursuite de la recherche de résolutions après le lancement d'un téléchargement
(première phrase du §8).

---

## 3. Architecture cible, par brique

### 3.1 `StyleRegistry` — une seule mécanique pour tous les styles

Patron AnymeX généralisé. Aujourd'hui nous avons **quatre mécaniques
différentes** : `CARD_STYLES` (liste de chaînes), `SectionSkins` (objets),
`ThemeProvider.all` (lecteur), `carouselStyle` (préférence libre). Cible :

```
StyleDefinition(id, label, description, preview, builder)
StyleRegistry<T>(id, defaultStyleId, styles)
  .normalize(storedId)   // retombe sur le défaut si inconnu
  .byId(id)
```

Un seul écran de réglage sait alors présenter **n'importe quelle** famille de
styles, avec libellé, description et aperçu. Condition pour le §12 et le §13.

### 3.2 Thème : une source unique, trois sources d'entrée

```
       import JSON (Dartotsu)  ─┐
       couleur d'accent        ─┼─► baseScheme ─► applyAccentWithContrast
       couverture (FollowCover)─┘                 ─► lift
                                                  ─► enforceAccessibilityContrast
```

Les trois entrées convergent vers **la même chaîne existante**, dont la
garantie de contraste est conservée : un thème importé ne doit jamais rendre
le texte illisible. Les surcouches (verre, navigation, cartes) **dérivent** de
ce schéma au lieu de définir leurs couleurs — ce que les 33 dégradés en dur
dans 16 fichiers ne respectent pas encore.

Du suivi de couverture, reprendre les deux finesses de Dartotsu : **pile de
propriétaires** (le thème revient à l'écran précédent) et **amortissement de
450 ms** (sinon le défilement fait clignoter l'interface).

### 3.3 Carte : paramétrique plutôt qu'énumérée

Remplacer les six styles figés par un `CardStyle` à la Dartotsu, dont les six
styles actuels deviennent des **préréglages**. `migrateCardStyle` sert alors
de pont : chaque ancien identifiant se traduit en un jeu de champs.

### 3.4 Recherche : regrouper sans ralentir

Notre moteur est déjà multi-extensions et parallèle. Il manque la **vue
groupée par origine** et la **fusion en tourniquet** de Cloudstream (1ᵉʳ
résultat de chaque source, puis 2ᵉ de chaque), plus la pagination par source
et l'annulation par compteur de génération.

### 3.5 Personnes : un seul modèle pour personnages et doubleurs

`PersonProfile(name, nativeName, photo, description, works[], related[])` de
Zangetsu, qui rend la navigation croisée du §5 automatique. Ne pas filtrer les
œuvres par type.

### 3.6 Captchas : silencieux d'abord, discret ensuite

Chaîne Kotatsu : tentative invisible (20 s) → notification `IMPORTANCE_LOW`
sans son ni vibration, groupée par source, `VISIBILITY_SECRET` pour nos 12
extensions NSFW, rejetable, désactivable par extension, état persisté pour ne
pas notifier en rafale. **Jamais d'activité plein écran non sollicitée.**

---

## 4. Ordre d'exécution proposé

Le §14 impose de corriger avant d'ajouter, et les dépendances techniques
imposent le reste.

| Rang | Chantier | Pourquoi à ce rang | État |
|---|---|---|---|
| 1 | §10 nom du film / dossier | bug signalé | **fait** |
| 2 | §8 plafond 64 | bug de réglage | **fait** |
| 3 | §1 « Pour vous », §6 bouton recherche | demandes directes | **fait** |
| 4 | §1 sections configurables | structure que tout le reste habille | **fait** |
| 5 | §9 captchas discrets | bug perçu, indépendant | **fait** (`bb142fe`) |
| 6 | §8 limite par hôte + résolutions en continu | complète le §8 | **fait** (`732d2f3`) |
| 7 | `StyleRegistry` | **prérequis** du §12 et du §13 | **fait** (`95eb899`, `96f3f72`) |
| 8 | §12 import JSON de thème | dépend du 7 | **fait** (`548c5c1`) ; suivi de couverture non fait |
| 9 | §12 carte paramétrique | dépend du 7 | **fait** (`34358c3`) |
| 10 | §2 audit du traitement d'image | à auditer avant de conclure | **fait** (`f133caa`) — chaîne mpv inopérante, voir `AUDIT-IMAGE.md` ; réglages désactivés (`99524de`) |
| 11 | §6 tourniquet des sources, §7 suggestions | interface, dépend du 7 | **fait** (`d7ab651`, `7867933`) |
| 12 | §5 personnages et doubleurs | brique neuve, indépendante | **fait** (`694dd2e`) |
| 13 | §3 thème suivant l'affiche | dépend du 7 | **fait** (`52bc531`) |
| 13 | §4 tranches d'épisodes | dépend du 8 | **fait** (`424eda8`) |
| 13 | §11 musique — repli des génériques | dépend du 8 | **fait** (`302f497`) |

**Les treize rangs sont traités.** Ce qui reste n'est plus du cahier des
charges mais de la dette repérée en chemin, listée ci-dessous.

### Ce qui reste, et pourquoi

| Sujet | État | Pourquoi ce n'est pas fait |
|---|---|---|
| Activer le chemin libmpv | en attente | Conditionné à un essai sur appareil : la chaîne mpv est aujourd'hui inopérante (`AUDIT-IMAGE.md`), et ses réglages sont grisés en attendant. |
| UI de réordonnancement des sections (§1) | **fait** | L'éditeur de l'accueil permet de monter, descendre, masquer, réafficher et réinitialiser les rangées réellement fournies par les extensions. |
| Alimenter `mutedSources` (§9) | **fait** | Liste persistée, normalisée, configurable dans Réseau et propagée en direct à `CaptchaCoordinator`. |
| Suivi de couverture dans le §12 | **fait** | La fiche commune — y compris les dossiers locaux — déclare et retire sa couverture via `CoverThemeController`; l'ancienne fiche locale séparée est obsolète et sans appelant. |
| Lire Stremio | **fait** | Étude du protocole distant, du routage par capacités, des identifiants canoniques et des indications de flux dans `ETUDE-STREMIO.md`. |

Note de méthode, valable pour la suite : **plusieurs de ces sections
existaient déjà en partie.** Le §11 était complet à 90 %, le §4 avait son
découpage mais de fausses étiquettes, le §3 avait un extracteur de couleur
qui ne servait qu'à un halo. Chercher l'existant avant de construire a
évité trois reconstructions inutiles, et a déplacé le travail là où le
défaut était réellement.

**Le rang 7 est le point de bascule** : tant que les styles ne passent pas par
un registre unique, chaque section ajoutée créera sa propre mécanique de
réglage, et le §12 deviendra impossible à tenir proprement.

---

## 5. Ce que le cahier des charges ne dit pas, et qui mérite d'être fait

Hors des quatorze points, relevé pendant la lecture :

- **Empreinte de configuration sur le cache** (Nuvio) — **fait** :
  `CatalogPageCache` inclut maintenant une empreinte SHA-256 stable des réglages
  de l'extension. Un changement de domaine, langue ou filtre ne ressert plus
  l'ancien catalogue pendant le TTL de 90 s.
- **Signature d'état** (Nuvio, Dartotsu) : comparer avant d'écrire et de
  recomposer. Gain direct sur la fluidité exigée au §14.
- **Description et aperçu pour chaque style** (AnymeX) : choisir un style sans
  le voir est la principale faiblesse de nos réglages actuels.
- **Les téléchargements terminés restent dans la file** (Aniyomi), filtrés à
  l'affichage : on ne perd plus la trace d'un échec.
- **Réglage par source** (Kotatsu) : au-delà des captchas, le principe mérite
  d'être généralisé — chaque extension pourrait porter ses propres
  préférences.
