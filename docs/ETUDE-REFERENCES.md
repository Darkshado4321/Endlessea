# Étude des applications de référence

> **Statut actualisé le 4 octobre 2026 — document historique, partiellement périmé.**
> L'audit actuel de CloudStream, Kototoro et AniZen est consigné dans
> `docs/CLOUDSTREAM-KOTOTORO-ANIZEN-AUDIT.md`, avec les révisions exactes et la
> comparaison anti-doublon. L'état réel du code et le plan en vigueur sont dans le dépôt de travail
> `reports/02-code-audit.md`, `reports/03-ui-architecture.md` et
> `reports/04-matrice-plan.md` (matrice d'écarts + phases P0–P8), résumés
> dans `docs/ETAT-ET-PLAN.md`. Plusieurs écarts listés ci-dessous sont déjà
> corrigés dans le code 2.0.29 ; ne pas les réimplémenter sans revérifier
> dans le code. Périmètre permanent : anime, films, séries, **sans manga**.
> Aucune release tant que l'ensemble du chantier n'est pas terminé.

Document de travail pour la refonte d'Endlessea. Il répond à la première
consigne du cahier des charges : **lire le code des autres applications** avant
d'écrire le nôtre.

Statut : **en cours**. Les sections marquées « lu » reposent sur une lecture
effective du code source cloné ; les autres sont encore à faire.

---

## 1. État des dépôts de référence

| Application | Dépôt | Technologie | Transposable ? | Lu |
|---|---|---|---|---|
| Kotatsu | `KotatsuApp/Kotatsu` | Kotlin / Android natif | **Directement** | ✅ captchas |
| Kotatsu Redo | `kotatsu-redo/kotatsu-redo` (branche `devel`) | Kotlin | **Directement** | ✅ survol |
| Kototoro | `Kototoro-app/Kototoro` (branche `devel`) | Kotlin / Compose | **Directement** | ✅ audit complet |
| Cloudstream | `recloudstream/cloudstream` | Kotlin | **Directement** | ✅ audit complet |
| Aniyomi | `aniyomiorg/aniyomi` | Kotlin | **Directement** | ✅ file de téléchargement |
| Nuvio | `tapframe/NuvioStreaming` | **Compose Multiplatform / Kotlin** | **Directement** | ✅ sections d'accueil |
| AniZen | `salmanbappi/AniZen` | Kotlin | **Directement** | ✅ reprise après échec réseau |
| AnymeX | `RyanYuuki/AnymeX` | Flutter | conceptuel | ✅ carrousels |
| Dartotsu | `aayush2622/Dartotsu` | Flutter | conceptuel | ✅ thèmes et cartes |
| Zangetsu | `Spyou/Zangetsu` | Flutter | conceptuel | ✅ personnages et doubleurs |
| Stremio | `Stremio/stremio-web`, `stremio-addon-sdk` | JS / React + protocole HTTP | conceptuel | ✅ lu — voir `ETUDE-STREMIO.md` |

**Correction d'un constat de cette étude.** J'ai d'abord écrit qu'AniZen
n'avait pas de code public : `AniZenApp/AniZen` ne contient qu'un `README`,
une icône et dix captures. **C'était une vitrine, pas le dépôt du code.** Le
code est publié sous `salmanbappi/AniZen`, en Kotlin, et a bien été lu.

Leçon retenue, applicable aux autres lectures : **un dépôt au nom évident
peut n'être qu'une page de présentation.** Conclure « pas de code public »
sur ce seul indice est prématuré.

Ce que sa lecture a apporté : une reprise après échec réseau de type AIMD —
le débit est **divisé par deux** à chaque échec, puis **augmenté de 1** après
une série de douze succès. C'est la référence retenue pour le §8. Ses
captures restent par ailleurs exploitables : accueil à barre de recherche
proéminente sans bouton de réglages, ce qui conforte le §6.

Correction d'un constat antérieur : **aucun de ces dépôts n'est indisponible**.
Seul `rebelonion/Dantotsu` reste inaccessible.

**Neuf des dix applications ont donc été lues dans leur code.** Il ne reste
que Stremio (`stremio-web`, JS/React).

Rappel méthodologique : les clones vivent dans `/tmp` et **ne survivent pas
d'une séance à l'autre**. Tout ce qui est appris doit atterrir ici.

---

## 2. Kotatsu — gestion des WebView et des captchas (cahier des charges §9)

Fichiers lus : `core/exceptions/resolve/CaptchaHandler.kt`,
`core/network/webview/`.

Le point important : Kotatsu **n'ouvre jamais une WebView au milieu de
l'écran**. Son enchaînement est le suivant.

1. **Tentative silencieuse d'abord.** `webViewExecutor.tryResolveCaptcha(exception, 20_000)`
   exécute la page dans une WebView **invisible** avec un délai de 20 s. Dans la
   majorité des cas la protection se résout seule et l'utilisateur ne voit rien.
2. **Échec ⇒ notification discrète, pas d'interruption.** Un canal dédié
   (`CHANNEL_ID = "captcha"`) en `IMPORTANCE_LOW`, explicitement
   `setVibrationEnabled(false)`, `setSound(null, null)`,
   `setLightsEnabled(false)`, `setDefaults(0)`, `setOnlyAlertOnce(true)`. La
   notification **propose** d'ouvrir la résolution, elle ne l'impose pas.
3. **Regroupement.** Une notification par source, plus une notification de
   synthèse (`setGroupSummary(true)`) quand plusieurs sources sont bloquées.
4. **Confidentialité.** Les sources NSFW passent en
   `VISIBILITY_SECRET` : rien ne s'affiche sur l'écran verrouillé.
5. **Rejet possible.** Un `setDeleteIntent` vers un `BroadcastReceiver`
   (`DiscardReceiver`) : balayer la notification abandonne proprement la source.
6. **Réglage par source.** `SourceSettings(context, it).isCaptchaNotificationsDisabled`
   permet de taire les notifications source par source, et une action de la
   notification ouvre directement les réglages du canal Android.
7. **Déduplication par état persistant.** `dao.setCfState(...)` mémorise en base
   l'état de protection de chaque source : pas de notification en rafale.

**À transposer chez nous.** Nous avons déjà `HeadlessStreamSniffer` (20 s) et
`getOrChallenge` → `CaptchaActivity`. C'est le point 2 qui nous manque :
aujourd'hui l'échec débouche sur une `CaptchaActivity` plein écran, vécue comme
une publicité intrusive. La cible : tentative silencieuse, puis notification
`IMPORTANCE_LOW` groupée, `VISIBILITY_SECRET` pour nos 12 extensions NSFW,
réglage par extension, et persistance de l'état de blocage.

---

## 3. Cloudstream — recherche multi-extensions (cahier des charges §6)

Fichier lu : `ui/search/SearchViewModel.kt`.

Mécanique retenue :

- `repos.amap { … }` : interrogation **parallèle** de toutes les sources
  actives, avec filtrage `providersActive` et un mode `quickSearch` réservé aux
  sources qui le déclarent (`hasQuickSearch`).
- **Résultats incrémentaux** : `_currentSearch.postValue(expandableSearches)`
  est appelé *dans* la boucle, à chaque source qui répond.
- **Deux vues du même résultat** : `_currentSearch` conserve la carte
  `source → résultats` (affichage **groupé par origine**) tandis que
  `bundleSearch()` produit une liste fusionnée.
- **Fusion en tourniquet** (`bundleSearch`) : on prend le 1ᵉʳ résultat de chaque
  source, puis le 2ᵉ de chaque source, etc. Les résultats les plus pertinents de
  *chaque* source remontent en tête, au lieu que la première source monopolise
  l'écran. **C'est l'idée la plus intéressante du fichier.**
- **Pagination par source** (`expandAndReturn`) : chaque source garde son propre
  `currentPage`/`hasNext` ; on peut déplier une source précise sans relancer
  toute la recherche. Un `lock: MutableSet<String>` évite les dépliages
  concurrents.
- **Annulation propre** : un compteur `currentSearchIndex` incrémenté à chaque
  frappe invalide les réponses tardives d'une recherche abandonnée.
- **Suggestions anti-rebond** : `delay(300)` avant l'appel, et pas de suggestion
  sous 2 caractères.

### Ce que nous avons déjà

Vérification faite dans `ui/search/SearchViewModel.kt` : **notre recherche est
déjà simultanée sur toutes les extensions**. Elle fait déjà, et parfois mieux :

- interrogation parallèle (`async` + `Dispatchers.IO`) de toutes les extensions
  de catalogue actives ;
- publication incrémentale des résultats au fil des réponses ;
- exclusion par extension (`prefs.searchExcluded`) et filtre source unique ;
- délai de garde de 8 s par source, là où Cloudstream n'en a pas ;
- tri par priorité de source (`sourceRank`), journalisation des erreurs par
  source, mesure d'usage, reprise après captcha, et recherche par lien collé.

**Le besoin exprimé au §6 est donc en grande partie déjà satisfait.** Ce qui
manque réellement :

1. **Le regroupement visuel par origine** : nous fusionnons tout dans une liste
   unique triée par priorité de source ; il n'existe pas de vue « groupée par
   extension » comme le `_currentSearch` de Cloudstream.
2. **La fusion en tourniquet** : notre tri par priorité laisse la source la
   mieux classée occuper tout le haut de l'écran.
3. **La pagination par source** : nous ne chargeons que la page 1 et il n'y a
   pas de « voir plus » par extension.
4. **L'annulation par compteur** : à vérifier, risque de résultats d'une
   recherche abandonnée.
5. **La recherche rapide** (`quickSearch`) : absente du contrat `.js`.

---

## 4. Nuvio — sections d'accueil configurables (cahier des charges §1)

**Correction d'un constat antérieur : Nuvio n'est pas une application React
Native.** C'est un projet **Compose Multiplatform en Kotlin**
(`composeApp/src/commonMain/kotlin/com/nuvio/app/`), avec MPVKit et
libass-android — exactement notre pile. Son code est **directement
transposable**, pas seulement conceptuellement. C'est la référence la plus
proche de nous sur l'accueil.

Fichiers lus : `features/home/HomeCatalogDefinitions.kt`,
`features/home/HomeCatalogSettingsRepository.kt`.

### Le modèle de données

Chaque rangée d'accueil est une **définition** dérivée des extensions
installées, et non une liste écrite en dur :

```
HomeCatalogDefinition(
    key = "<manifestId>:<type>:<catalogId>",   // identité stable
    defaultTitle, catalogName, addonName,       // titres et provenance
    type, catalogId, supportsPagination,        // capacités
    descriptorSignature,                        // empreinte de la config
    genre,                                      // genre imposé par le manifeste
)
```

À côté, une **préférence utilisateur** par rangée, sérialisée en JSON :

```
HomeCatalogSettingsItem(
    key, defaultTitle, addonName,
    customTitle = "",        // §1 : renommer une section
    enabled = true,          // §1 : masquer une section
    heroSourceEnabled = true,// la section alimente-t-elle le carrousel ?
    order = 0,               // §1 : ordre libre
    isPinnedToTop, canReorder, isCollection, collectionId, addonKey,
)
```

Les cinq points du §1 — **choix, ordre, ajout, suppression, masquage** — sont
donc couverts par `enabled` + `order` + `customTitle`, l'« ajout » venant de
l'installation d'une extension qui déclare de nouveaux catalogues.

### Les idées à retenir

1. **Séparer la définition de la préférence.** La définition est recalculée à
   chaque démarrage depuis les extensions ; la préférence est persistée par
   `key`. Désinstaller puis réinstaller une extension **ne perd pas** l'ordre
   ni les sections masquées.
2. **`descriptorSignature` / `cacheKey = "$key|$descriptorSignature"`.** Une
   empreinte de la configuration du catalogue : si le manifeste change, la clé
   de cache change et le contenu périmé est abandonné automatiquement. Élégant,
   et directement utile à notre `CatalogPageCache` (TTL de 90 s aujourd'hui,
   purement temporel, sans notion de changement de configuration).
3. **`signature` sur l'état d'interface** : une chaîne concaténant tous les
   réglages, qui sert à détecter un changement réel et éviter une
   recomposition ou une écriture inutile.
4. **`followAddonsOrder`** : un mode où l'ordre des sections suit celui des
   extensions, et où `canReorder` passe à `false`. Le réglage manuel est
   désactivé proprement au lieu d'être ignoré silencieusement.
5. **`supportsPagination` par catalogue** : le défilement infini n'est tenté
   que sur les catalogues qui le déclarent. C'est la base du §1
   « défilement infini façon Nuvio ».
6. **`HERO_SOURCE_SELECTION_LIMIT = 2`** : le carrousel ne se nourrit que de
   deux sections au maximum, pour rester rapide.

### Écart avec notre code

Nos rangées d'accueil viennent de `state.remoteRows` / `state.localRows`, sans
modèle de préférence par rangée : pas de renommage, pas d'ordre libre, pas de
masquage individuel. `SectionSkins.kt` ne gère que l'apparence, pas la
composition. **C'est le chantier principal du §1**, et il doit précéder les
travaux d'apparence, car il définit la structure que les thèmes habilleront.

---

## 5. Dartotsu — thèmes et cartes paramétriques (cahier des charges §12 et §3)

Fichiers lus : `lib/Core/ThemeManager/` (CustomJsonTheme, FollowCoverTheme,
GlassTheme, CardStyleController) et `lib/Model/CardStyle.dart`.

Flutter : transposition conceptuelle, mais les idées sont directement
applicables à Compose.

### 5.1 Thème décrit en JSON — `CustomJsonTheme`

Un fichier `theme.json` externe décrit **tout le `ColorScheme`** : `primary`,
`onPrimary`, `primaryContainer`, `secondary`, `tertiary`, `error`, `surface`,
`outline`, `inverseSurface`, `shadow`, `surfaceTint`, `scrim`… Chaque couleur
est lue avec un **repli sur le schéma par défaut** si elle manque ou est
illisible (`#RRGGBB` accepté, complété en `FFRRGGBB`).

Deux conséquences qui nous intéressent pour le §12 :

- un thème devient un **fichier partageable** : l'utilisateur peut exporter,
  importer, échanger ses thèmes sans que nous ayons à prévoir une interface
  pour chaque couleur ;
- un thème **partiel** reste valide. C'est ce qui rend l'« extrêmement
  personnalisable » tenable : on ne force personne à définir 30 couleurs.

Chez nous, la chaîne `buildScheme → baseScheme → applyAccentWithContrast →
lift → enforceAccessibilityContrast` produit le schéma par calcul, à partir
d'une couleur d'accent. L'import JSON viendrait **en amont**, comme source de
`baseScheme`, sans toucher à la garantie de contraste — à conserver
absolument, un thème importé ne doit pas rendre le texte illisible.

### 5.2 Thème suivant la couverture — `FollowCoverTheme`

Le thème de l'application suit les couleurs de l'affiche en cours de
consultation. Deux détails de conception valent d'être copiés :

1. **Une pile de propriétaires** (`_owners`), pas une variable globale. Chaque
   écran déclare sa couverture ; seul le **sommet de la pile** décide. En
   quittant un écran, le thème revient à celui de l'écran précédent au lieu de
   rester bloqué sur la dernière affiche vue.
2. **Un amortissement de 450 ms** (`_settle`) avant d'appliquer la nouvelle
   couleur. Sans lui, faire défiler une liste ferait clignoter toute
   l'interface. Un `now = true` permet l'application immédiate quand on
   dépile.

Réponse directe au §3 « thèmes appliqués aux fiches ».

### 5.3 Carte paramétrique — `CardStyle`

Là où nous avons **six styles figés** (`CARD_STYLES = portrait, exotic,
minimal_exotic, modern, list, cover`), Dartotsu décrit la carte par
**quatorze champs indépendants** :

```
preset, mode (normal | onCard | inCard), size (small | medium | large | custom),
customScale, aspect, radius, titleLines, compact,
progress (pill | bar | outside | none),
scoreCorner / airingCorner / unreadCorner (none | auto | 4 coins),
airingDot, unreadCounter
```

Le `preset` n'est qu'un **point de départ nommé** : l'utilisateur part de
« poster » puis modifie ce qu'il veut. C'est exactement la demande du §12
(« dimensions, espacements, dispositions, styles ») et c'est **plus riche que
notre `CardMetrics`**, qui ne porte qu'une largeur par style.

Détail d'implémentation à retenir : `CardStyleController.apply()` compare la
sérialisation avant d'écrire et n'incrémente `epoch` qu'en cas de changement
réel — même principe que la `signature` de Nuvio, pour éviter les
recompositions inutiles. Et un `reset()` ramène au préréglage.

### 5.4 `GlassTheme` comme extension de thème

Le verre est une **extension du thème** (`ThemeExtension`) avec un `lerp`,
donc il s'anime avec le reste quand on change de thème, au lieu de sauter.
Notre `GlassStyle` est un objet séparé du thème : à rapprocher.

---

## 6. Aniyomi — la file de téléchargement (cahier des charges §8)

Fichier lu : `data/download/anime/AnimeDownloader.kt`.

**Constat qui contredit frontalement le §8**, et il faut le dire clairement :
la référence la plus mature du domaine ne télécharge **qu'un épisode à la fois
par source**, et au plus **trois sources en parallèle** :

```kotlin
val activeDownloads = queue.asSequence()
    .filter { it.status.value <= State.DOWNLOADING.value }
    .groupBy { it.source }
    .toList().take(3)                    // 3 sources en parallèle
    .map { (_, downloads) -> downloads.first() }   // 1 téléchargement par source
```

Son réglage `numberOfDownloads()` vaut **1 par défaut**.

C'est un choix délibéré : ouvrir soixante connexions vers le même hôte fait
répondre 429, bannir l'adresse, ou simplement effondrer le débit par
connexion. Le total ne va pas plus vite — il va souvent moins vite, et il
casse la source pour tout le monde.

**Conséquence pour nous.** Notre plafond de 64 est désormais en place, mais il
faut le rendre *intelligent* plutôt que brut : 64 tâches **réparties entre
sources différentes** est raisonnable, 64 tâches **sur la même source** ne
l'est pas. La suite du §8 devrait donc introduire une limite par hôte
(par exemple 2 à 4), indépendante du total — c'est ce qui permet de tenir la
promesse « 64 simultanés » sans se faire bannir.

Autres idées à reprendre :

- **`supervisorScope` + `collectLatest`** : les tâches qui sortent de la liste
  active sont annulées, celles qui entrent sont lancées. La file est
  déclarative, pas impérative.
- **Reprise sur erreur** : le flux se suspend jusqu'à ce qu'un téléchargement
  passe en `ERROR`, puis recalcule la liste active. Une source morte ne bloque
  pas les autres.
- Les téléchargements terminés **restent dans la file** (filtrés à
  l'affichage), ce qui évite de perdre la trace d'un échec.

---

## 7. Zangetsu — personnages et doubleurs (cahier des charges §5)

Fichier lu : `lib/core/metadata/people_service.dart`.

Le §5 est **entièrement couvert** par un seul modèle unifié :

```
PersonProfile(name, nativeName, photo, description, subtitle,
              works: List<PersonWork>, related: List<PersonRef>)
PersonWork(title, romaji, cover, subtitle, malId, anilistId, isReading)
```

Le même type sert au **personnage** et au **doubleur** : `works` porte les
œuvres, `related` porte les liens croisés (pour un personnage : ses doubleurs ;
pour un doubleur : ses rôles). La **navigation croisée** demandée au §5 tombe
donc toute seule, sans écran spécifique de chaque côté.

Tout vient d'**une seule requête GraphQL AniList** par personne : nom complet
et natif, image, description, 25 œuvres triées par popularité, et les
doubleurs japonais joints aux œuvres. Un repli TMDB existe pour les personnes
hors catalogue anime.

**Avertissement laissé dans leur code, à ne pas reproduire** :

> *No type filter: a manga character's appearances ARE manga, and pinning this
> to ANIME left every reading character empty.*

Autrement dit : ne pas filtrer les œuvres par type, sous peine de vider la
fiche des personnages de manga. Chez nous, l'équivalent serait de filtrer sur
le type de l'extension d'origine — à éviter.

---

## 8. AnymeX — registre de styles de carrousel (cahier des charges §1, §12, §13)

Fichiers lus : `widgets/common/carousel/carousel_style_registry.dart`,
`themes/base_big_carousel.dart`.

Le patron est un **registre**, pas un `when` :

```
CarouselStyleDefinition(id, name, description, builder)
CarouselStyleRegistry.styles = [ classic, portrait, … ]
CarouselStyleRegistry.byIndex(i)      // avec normalizeIndex()
```

Trois qualités à reprendre telles quelles :

1. **Ajouter un style = ajouter une entrée.** Aucun code d'appel à modifier.
   C'est la condition pour tenir le §13 (« plusieurs interfaces inspirées des
   références, mélangeables ») sans que l'accueil devienne un `when` de
   quarante branches.
2. **`normalizeIndex()`** retombe sur le style 0 si l'index enregistré est hors
   bornes. Supprimer un style ne plante pas l'application des utilisateurs qui
   l'avaient choisi — notre `migrateCardStyle` joue déjà ce rôle pour les
   cartes, à généraliser.
3. **Chaque style porte une `description`** affichée dans les réglages. Choisir
   un style ne se fait pas à l'aveugle.

Une classe de base abstraite (`BaseBigCarousel`) porte le comportement commun
(contrôleur, nettoyage de la description, couleurs), les styles n'implémentant
que le rendu. À rapprocher de nos `PlayerTheme` et `SectionSkins`, qui suivent
déjà cet esprit mais sans registre unifié.

---

## 9. Kotatsu Redo — pont de thème (cahier des charges §12)

Survol de `main/ui/nav/ComposeThemeBridge.kt` et `FloatingNavTheme.kt`.

`composeColorSchemeFromTheme(context, isDark)` convertit le thème **XML** de
l'application en `ColorScheme` **Compose**. Kotatsu Redo migre progressivement
ses écrans vers Compose en gardant **une seule source de vérité** pour les
couleurs. Nous sommes déjà tout-Compose, donc l'enseignement est indirect :
c'est la confirmation qu'un thème doit avoir **une source unique**, et que les
surcouches (verre, navigation flottante) doivent la **dériver** plutôt que
redéfinir leurs couleurs — ce que nos 33 dégradés en dur dans 16 fichiers ne
respectent pas encore.

---

## 10. À lire ensuite

- **Nuvio** — défilement infini et gestion des sections d'accueil (§1).
- **AnymeX** — carrousels et cartes historiques (§1).
- **Kotatsu Redo** — variations d'interface et thèmes (§12).
- **Aniyomi / AniZen** — file de téléchargements et parallélisme (§8).
- **Cloudstream** — fiches, extracteurs, suggestions (§3, §7).

---

## 11. Constats sur notre propre code (vérifiés)

| Sujet | Constat | Cahier |
|---|---|---|
| Nom de dossier au lieu du nom du film | **corrigé** par `LocalTitleGuess` | §10 |
| Type « anime » pour un film isolé | **corrigé** dans `LocalMediaType.infer` | §10 |
| Recherche multi-extensions | **déjà en place**, manque le regroupement par origine | §6 |
| Téléchargements simultanés | **porté à 64**, avec plafond de connexions et paliers mémoire ; dispatcher OkHttp élargi | §8 |
| Section « Pour vous » | **retirée de l'accueil** ; écran Suggestions conservé pour le §7 | §1 |
| Bouton réglages de l'accueil | **remplacé par la recherche** ; réglages conservés dans le menu de section | §6 |
| Traitement d'image du lecteur | `LiveVideoSettings.kt`, `SharpenEffect.kt`, shaders mpv — **à auditer avant de conclure quoi que ce soit** | §2 |
| Composition des rangées d'accueil | **fait** : ordre, masquage, renommage persistés par clé stable | §1 |
| Styles de carte | six styles figés (`CARD_STYLES`) contre quatorze champs libres chez Dartotsu | §12 |
| Thèmes | calculés depuis un accent ; ni import JSON, ni suivi de couverture | §12, §3 |
