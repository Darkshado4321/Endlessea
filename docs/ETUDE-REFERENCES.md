# Étude des applications de référence

Document de travail pour la refonte d'Endlessea. Il répond à la première
consigne du cahier des charges : **lire le code des autres applications** avant
d'écrire le nôtre.

Statut : **en cours**. Les sections marquées « lu » reposent sur une lecture
effective du code source cloné ; les autres sont encore à faire.

---

## 1. État des dépôts de référence

| Application | Dépôt | Technologie | Transposable ? | Lu |
|---|---|---|---|---|
| Kotatsu | `KotatsuApp/Kotatsu` | Kotlin / Android natif | **Directement** | partiel |
| Kotatsu Redo | `kotatsu-redo/kotatsu-redo` (branche `devel` uniquement) | Kotlin | **Directement** | non |
| Cloudstream | `recloudstream/cloudstream` | Kotlin | **Directement** | partiel |
| Aniyomi | cloné | Kotlin | **Directement** | non |
| AniZen | cloné | Kotlin | **Directement** | non |
| Nuvio | `tapframe/NuvioStreaming` | **React Native** | conceptuel | non |
| AnymeX | Flutter | conceptuel | non |
| Dartotsu | Flutter | conceptuel | non |
| Stremio | web / addons | conceptuel | non |

Correction d'un constat antérieur : **aucun de ces dépôts n'est indisponible**.
Seul `rebelonion/Dantotsu` reste inaccessible.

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

## 4. À lire ensuite

- **Nuvio** — défilement infini et gestion des sections d'accueil (§1).
- **AnymeX** — carrousels et cartes historiques (§1).
- **Kotatsu Redo** — variations d'interface et thèmes (§12).
- **Aniyomi / AniZen** — file de téléchargements et parallélisme (§8).
- **Cloudstream** — fiches, extracteurs, suggestions (§3, §7).

---

## 5. Constats sur notre propre code (vérifiés)

| Sujet | Constat | Cahier |
|---|---|---|
| Nom de dossier au lieu du nom du film | **corrigé** par `LocalTitleGuess` | §10 |
| Type « anime » pour un film isolé | **corrigé** dans `LocalMediaType.infer` | §10 |
| Recherche multi-extensions | **déjà en place**, manque le regroupement par origine | §6 |
| Téléchargements simultanés | plafond **`coerceIn(1, 10)`** dans `AppPrefs`, interface n'offrant que **1 à 4** ; la cible est 64+ | §8 |
| Section « Pour vous » | existe : `Screen.ForYou`, route `<branch>/forYou`, 3 points d'entrée dans `NavGraph.kt` | §1 |
| Bouton réglages de l'accueil | `HomeTopBar.kt:122` | §6 |
| Traitement d'image du lecteur | `LiveVideoSettings.kt`, `SharpenEffect.kt`, shaders mpv — **à auditer avant de conclure quoi que ce soit** | §2 |
