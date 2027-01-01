# État réel et plan — EndlessSea (23 décembre 2026)

Ce document remplace, comme source de vérité interne, les constats périmés de
`ETUDE-REFERENCES.md` et `BACKLOG-INTERFACE.md` (conservés comme historique).
L'audit complet du code 2.0.29, l'architecture UI cible et la matrice d'écarts
détaillée (phases P0–P8, décisions D1–D10) vivent dans le dépôt de travail :
`reports/01-references.md`, `02-code-audit.md`, `03-ui-architecture.md`,
`04-matrice-plan.md`. Journaux : `reports/06-tranche1.md`,
`07-tranche2.md`, `08-verification-code-references.md` (vérification dans le
code des références), `09-tranches3-4.md`. Tranches 5-6 (P7/P8 existant + restes + démarrage) :
`reports/10-parts/A-tv.md` à `F-audit.md`, intégration coordinateur
`G-integration.md`. **Rien n'a été compilé ni exécuté** dans
l'environnement de travail (pas de JDK) : tout l'état ci-dessous est statique
(lecture de code, grep, diffs), pas une validation.

## Périmètre permanent

- Anime, films et séries. **Sans manga ni novel** : aucune surface de lecture,
  aucun tracker manga, aucune catégorie « lecture ».
- Références prioritaires (via miyomi.app) : AniZen, Zangetsu, Nuvio,
  CloudStream, Stremio, Aniyomi, AnymeX, Dartotsu, Kotatsu Redo, DropSauce,
  sans s'y limiter. On réimplémente des **idées** avec code, textes et assets
  originaux ; on ne copie ni code ni assets des références.
- **Aucune release**, aucun tag, aucune publication tant que tout le chantier
  demandé n'est pas terminé.
- Aucun contenu/source/addon par défaut ajouté, aucune clé API embarquée,
  aucune télémétrie. Aucun réglage utilisateur 2.0.29 perdu sans migration.

## Déjà présent (ne pas réimplémenter, seulement compléter)

Vérifié dans le code 2.0.29 (rapports 02/03) : profils avec PIN, backup local
JSON chiffré avec fusion, recherche multi-sources avec tourniquet, cartes
paramétriques (`CardStyleSpec`), thème JSON, suivi de couleur de couverture,
limite de téléchargement adaptative par hôte, personnages/doubleurs cliquables,
agenda et alertes de sortie, double sous-titre, lecteur externe, cast, PiP,
IPTV M3U/EPG, torrent, fichiers locaux, renifleur WebView, captcha discret,
diagnostics, repli inter-extensions, skip multi-fournisseurs, trackers
anime/films/séries, rangées d'accueil ordonnables/masquables, registre de
styles (cartes, historique, carrousel, barre de navigation).

## Chantiers, dans l'ordre

1. **P0 Socle/confiance** : aucun réglage exposé sans moteur (brancher ou
   masquer), retrait des surfaces manga, captcha NSFW discret et groupé,
   backup couvrant les trois magasins (préférences, DataStore thème, profils)
   sans secrets dans l'auto-backup, accent « suivre la palette » conservé,
   validation d'import, test d'inventaire des réglages.
2. **P1 Modèle UI composable** : document d'interface versionné, config
   résolue immuable, registres par famille, presets mélangeables axe par axe,
   atelier avec aperçus réels, import/export de preset.
3. **P2 Surfaces UI** : variantes accueil/carrousel/fond/navigation/cartes/
   fiche/bibliothèque/explore/téléchargements, blocs d'accueil ordonnables.
4. **P3 Recherche et sources existantes** : pagination par source, en-têtes de
   groupe, suggestions locales, santé des sources. (Addons HTTP déclaratifs et
   `quickSearch` au contrat : **exclus** par la consigne « aucune nouvelle
   extension/source/addon/format », voir plus bas.)
5. **P4 Lecteur** : registre d'outils déclaratif, thèmes multipliés,
   sous-titres avancés, mini-lecteur.
6. **P5 Téléchargements** : file déclarative, auto-téléchargement opt-in,
   bornes par hôte sur les segments.
7. **P6 Bibliothèque, sync, profils** : profil = espace complet, sync par
   fichier/WebDAV de l'utilisateur chiffrée, widgets.
8. **P7 TV, accessibilité, performance** — fait en tranches 5-6 (TV/D-pad,
   grand écran, mouvement réduit, collectes lifecycle, images bornées,
   TalkBack là où sûr, démarrage/Baseline Profile déclaratif).
9. **P8 Existant seulement** — fait en tranches 5-6 dans les limites des
   consignes de Lea : IPTV/EPG, torrent, trackers, local et sniffing
   fiabilisés ; serveurs personnels/social/debrid/watch-party et tout ce
   qui supposerait une nouvelle extension/source/addon/format, un service
   hébergé, une clé embarquée ou du contenu par défaut restent **exclus**
   sans décision explicite contraire (matrice §5, D1–D10).

La tranche 1 (« Socle de confiance + modèle composable invisible ») couvre P0,
le modèle P1 en mode invisible et un aperçu minimal de galerie de presets,
sans nouveau visuel imposé.

## Consignes de Lea (23 décembre 2026, après tranche 1)

- Vérifier les fonctionnalités/interfaces dans le **code source** des autres
  applications, pas seulement leurs descriptions (fait : rapport de
  vérification hors projet, clones superficiels lecture seule).
- Permission de **supprimer/remplacer** du code mort, des doublons ou des
  mécanismes inefficaces/datés par un système plus performant **ou plus
  beau**, en migrant données et réglages quand c'est possible et en
  documentant chaque suppression importante.
- **Aucune nouvelle extension, source, addon ou format d'extension** au-delà
  de ce qui existe déjà dans EndlessSea : pas d'addons Stremio, pas de
  compatibilité multi-formats CloudStream/Aniyomi/Zangetsu, pas de nouvelles
  sources par défaut. Tout ce qui est déjà dans l'application peut en
  revanche être amélioré/refait. Les lignes de matrice supposant une
  nouvelle extension ou un nouveau format sont exclues par cette consigne
  (notamment les addons HTTP de P3 et le multi-formats).
- Pas de version intermédiaire à tester, aucune release avant la fin ;
  livrable final = code source complet avec l'application.

## Tranche 1 (P0 socle de confiance + modèle P1 invisible) — faite, statique

Réglages fantômes retirés de l'UI sans perte de valeurs stockées (serveurs/
partages, TorrServer, PlayerFlow qualité/API/tscale, `liquidGlassInHdr`,
presets shader), DHT/PEX branchés réellement, surfaces manga retirées
(trackers de lecture supprimés, 9 services restants, catégorie lecture
supprimée ; comptes anciens ignorés sans crash), captcha NSFW discret et
groupé, backup v3 couvrant les trois magasins avec validation
transactionnelle et aucun secret en clair/auto-backup, accent « suivre la
palette » réparé, navbar classic/dynamic/reference différenciées, carte
honorée partout avec cache, renommage/hero branchés (≤2 sources), thème
lecteur `epure` honorant la personnalisation, modèle composable invisible,
galerie de presets en aperçu réel, inventaire de réglages ES-001. Détail :
`reports/06-tranche1.md`.

## Tranche 2 (modèle consommé + surfaces P2)

Le modèle composable est désormais consommé par les surfaces : 15 familles
de styles (accueil, explore, recherche, téléchargements ajoutées),
variantes carrousel/fond/navigation/cartes/fiche/bibliothèque/explore/
recherche/téléchargements rendues, atelier d'interface avec aperçus,
import/export `.esui.json` validé avec rapport, document d'interface par
profil, fond personnalisé copié en local, blocs d'accueil ordonnables,
collections et recherches sauvegardées locales, échelle d'interface
85–115 %. Détail, diff et restes honnêtes : journal de tranche 2 hors
projet (rapports). Compilation/tests à exécuter dès qu'un JDK est
disponible : rien n'a été compilé dans l'environnement de la tranche.

## Tranches 3-4 (P3 recherche · P4 lecteur · P5 téléchargements · P6 bibliothèque/sync/profils · restes tranche 2) — faites, statiques

- **P3** : pagination par source réelle (plafond, anti-boucle, échec visible),
  en-têtes de groupe par extension, suggestions locales sans réseau, identité
  canonique locale, santé des sources (Wilson, latence, circuit-breaker,
  diagnostic expurgé, aucun envoi), alternatives entre sources **existantes**,
  recherches sauvegardées à filtres figés, liste noire locale. Contrat
  d'extension inchangé.
- **P4** : registre d'outils lecteur déclaratif unique, 4 thèmes ajoutés
  (Minimal gestes, Pro, Liquide verre borné sans flou permanent, TV focus ;
  6 thèmes au total, honorant masqués/ordre/presets/seekbar/opacité/
  positions), positions seekbar/outils branchées, presets lecteur exportables
  `.esui.json`, progression du lecteur externe réintégrée, double sous-titre
  indépendant, AutoSync local borné et annulable (aucune IA cloud), import
  `.glsl` borné branché à la chaîne, mini-lecteur dans le lecteur, zones
  gestuelles, still-watching opt-in, `mpv.conf`/`input.conf` en liste blanche
  validés (application au moteur libmpv encore à brancher/vérifier), seuil
  « vu » réglable.
- **P5** : file déclarative dérivée de Room (priorités persistées, reprise
  après mort du processus), bornes par hôte sur chaque segment, limite de
  débit globale partagée, auto-téléchargement opt-in (Wi-Fi par défaut,
  plafond), suppression après visionnage (seuil + délai + annulable), actions
  de groupe et de notification, téléchargements par profil (migration Room
  15→16, schéma 16 à générer à la première compilation).
- **P6** : tris/vues par profil et catégorie, dossiers, verrou de catégorie,
  migration de source choisie avec aperçu et conflits présentés, trackers
  bidirectionnels sans écrasement silencieux (file hors ligne, pause
  scrobbling), profil = espace complet (plafond 8, cascade sans orphelins),
  backup profils/bibliothèque, import tiers lisibles (MAL XML, AniList JSON,
  Kotatsu JSON, JSON/CSV ; entrées de lecture ignorées et comptées, jamais
  importées ; `.tachibk` binaire refusé), sync SAF + WebDAV **de
  l'utilisateur** chiffrée avant envoi (identifiants au coffre AndroidKeyStore,
  HTTPS obligatoire, conflit présenté), bilan annuel local, widgets
  Reprendre/Nouveaux épisodes, Watch Next TV opt-in.
- **Restes tranche 2** : éditeurs de paramètres d'atelier avec aperçus réels,
  glisser-déposer blocs/rangées, similaires/relations de fiche depuis les
  données déjà requêtées (nœuds manga écartés, aucun nouvel appel réseau),
  collections vivantes locales, fond par section, navigation plafonnée avec
  accueil de secours, actions re-tap, suggestion adaptative jamais automatique.

Détail, exclusions et restes honnêtes : `reports/09-tranches3-4.md` et
`09-parts/`. Aucune nouvelle extension/source/addon/format/service, zéro
télémétrie, aucun contenu par défaut ajouté, sans manga.

## Tranches 5-6 (P7 TV/accessibilité/performance · P8 existant · restes 09 · démarrage · audit + intégration) — faites, statiques

- **P7 TV/grand écran** : détection TV, rail forcé sur TV, focus visible
  global en entrée directionnelle (anneau, mémoire de focus inter-écrans,
  `focusRestorer`), clavier TV en recherche, bannière + `LEANBACK_LAUNCHER`,
  overscan, `WindowSizeClass` généralisée (deux panneaux réglages en
  Expanded/TV, plafonds de largeur), mouvement réduit honoré (anneau sans
  zoom, auto-scroll et animations coupés).
- **P7 accessibilité/performance** : `collectAsStateWithLifecycle` partout
  hors lecteur (570 sites ; les 187 du lecteur restent en `collectAsState`,
  analysé : PiP = activité PAUSED, le seuil STARTED gèlerait l'interface
  flottante — voir commentaire dans `PlayerActivity`), images bornées à la
  taille d'affichage et loader partagé, cibles 48 dp et descriptions
  TalkBack corrigées là où sûr, contraste agenda relevé.
- **P8 existant seulement** : IPTV/EPG (erreurs visibles au lieu d'avalées,
  now/next à la minute, appariement chaîne↔EPG normalisé, parse XMLTV
  strict, bornes M3U/EPG/Xtream, doublons dédupliqués), torrent (reprise
  SHA-1 protégée du web-seed, dossiers par empreinte, marqueur de reprise,
  assemblage de pièces par intervalles, passkeys trackers préservées,
  magnet UDP/DHT/bornes corrigés, pairs non routables refusés), diagnostics
  expurgés, corps trackers bornés, scan local plafonné, sniffer borné.
  Aucun nouveau serveur/social/debrid/watch-party/Jellyfin/Plex/SMB.
- **Restes 09** : PiP système comme mini-lecteur de navigation (bouton
  Naviguer, Retour → PiP), découverte de nouveaux épisodes à la source +
  passe arrière-plan opt-in WorkManager, hors-ligne strict (intercepteur
  OkHttp, LAN autorisé, flux libmpv/WebView non coupés), accueil et accent
  par profil, widget Téléchargements (PIN = compteurs à zéro),
  glisser-déposer de la file, `bannerUrl` additif, raccourcis lanceur et
  deep links écrans.
- **Démarrage/robustesse/i18n** : Baseline Profile déclaratif
  (`profileinstaller`, module `:baselineprofile` prêt, aucun profil
  inventé, génération = appareil requis), init différées à l'idle,
  mode sans échec après plantages répétés, expurgation centrale
  journal/crash, parité FR/EN complète des chaînes (75 = 75) avec test.
- **Audit F + intégration G** : inventaire ES-001 resynchronisé (**zéro
  fantôme ouvert**, 32 consommés sondés, 23 retirés stockage-seul),
  positions lecteur et auto-téléchargement reconnus branchés, éditeur
  `mpv.conf`/`input.conf` retiré de l'UI (moteur libmpv jamais initialisé,
  valeurs conservées, parseur liste blanche prêt), `custom_script_buttons`
  sans accesseur mort, dépôt d'extensions historique amorcé une seule fois
  (liste vidée = retrait durable, migration par le drapeau existant), clés
  `player3_*`/`es_p6_*`/`dl_auto_background`/`dl_strict_offline` au
  registre de types du backup, filet secrets `_vault`/`_hash`,
  `PlayerUiPrefs.reload()` après restauration, flux doublons
  positions/conf supprimés (propriétaire unique), code mort
  `fromY`/`newerThanInstalled`/branche addons Stremio sous-titres retiré,
  mention SMB retirée des textes de recherche, **moteur d'expurgation
  unique** `core/diag/DiagnosticRedactor` (l'ancien `DiagRedact` app est
  supprimé, appels IPTV/torrent/sniffer migrés, `BoundedRead` déplacé en
  `core/net`).

Détail, exclusions et restes honnêtes : `reports/10-parts/A-tv.md` …
`G-integration.md`. Aucune nouvelle extension/source/addon/format/service,
zéro télémétrie, aucun contenu par défaut ajouté, sans manga, aucune
release (version toujours 2.0.29).

## Exclusions de Lea (permanentes sans décision contraire)

- Sans manga ni novel : aucune surface, catégorie, tracker ou import de
  lecture (les entrées de lecture des backups tiers sont ignorées et comptées).
- Aucune nouvelle extension, source, addon ou format d'extension : pas
  d'addons Stremio/HTTP déclaratifs, pas de compatibilité multi-formats
  CloudStream/Aniyomi/Zangetsu/Nuvio/Mangayomi, pas de bundle de parsers
  téléchargeable, pas de moteur d'extensions tiers isolé, pas de nouvelles
  sources par défaut, pas de `quickSearch` au contrat. Le système
  d'extensions existant peut être amélioré en interne.
- Aucune release, aucun tag, aucune publication, aucune version intermédiaire
  à tester tant que tout le travail demandé n'est pas terminé. La version
  reste 2.0.29 dans le code.
- Zéro télémétrie, aucune clé API embarquée, aucun contenu par défaut ajouté.
- Suppression/remplacement autorisés pour un système plus performant ou plus
  beau, en migrant données et réglages quand c'est possible.

## Livrable final

Quand **tout** le chantier sera terminé : le **code source complet avec
l'application**, pour que Lea teste l'ensemble une seule fois. Pas de livrable
intermédiaire.

## Zones à compiler en premier (dès qu'un JDK existe)

Rien n'a été compilé ni exécuté (pas de JDK) ; les tests écrits (234
fichiers) ne sont pas lancés. Première action :
`./gradlew :app:testDebugUnitTest :data:testDebugUnitTest
:core:testDebugUnitTest :player:testDebugUnitTest`, puis compilation
complète et `lintVitalRelease`. Relire/compiler en priorité, par tranche :

- **Socle/modèle (1-2)** : `@EntryPoint` Hilt (galerie, atelier, profil),
  DSL LazyColumn/grille, collects conditionnels des cartes, registre de
  styles/presets, `CaptchaNotifier`, signatures du backup v3.
- **Recherche/lecteur/téléchargements/bibliothèque (3-4)** : `EpureTheme`
  et les 4 thèmes lecteur, registre lecteur ↔ presets, migration Room
  15→16 et génération du schéma 16 (à committer alors), injection des
  nouveaux paramètres de ViewModels, `produceState`, widgets RemoteViews,
  sync WebDAV réelle, mini-lecteur, AutoSync.
- **TV/accessibilité/performance (5-6)** : `EsFocusIndication`
  (DelegatingNode/ripple), `WindowSizeClass.calculateFromSize`,
  `focusRestorer`, deux panneaux réglages, `esComposable` NavGraph,
  signatures `collectAsStateWithLifecycle` (StateFlow et
  `initialValue`), `SafeAsyncImage` à arguments nommés.
- **P8 existant (5-6)** : `LinearProgressIndicator(progress = { })`,
  `FEATURE_PROCESS_DOCDECL`, destructuration regex, imports Compose
  IPTV/torrent, `DiagnosticRedactor`/`BoundedRead` déplacés en core.
- **Restes/démarrage (5-6)** : injection `AutoDownloadRunner`/
  `ProfileRepository`, EntryPoint worker, `ReorderableColumn`, BackHandler
  mini-lecteur, ressources widget/shortcuts, `SearchItem.bannerUrl`,
  plugin baselineprofile 1.3.3 + AGP, `DeferredInit`, mode sans échec,
  `StringsParityTest` (lit `res/` depuis le répertoire des tests).
- **Intégration G** : `RepoBootstrap.plan(seeded)`, inventaire ES-001
  (32 sondes), registre de types backup (clés `player3_*`/`es_p6_*`),
  `PlayerUiPrefs.reload`, suppressions (éditeur mpv.conf, flux doublons,
  code mort) — vérifier qu'aucune référence ne subsiste.

Validation appareil ensuite seulement, quand tout sera fini : parcours
télécommande complet, PiP navigable, passe arrière-plan réelle, widgets,
hors-ligne strict, mode sans échec, Baseline Profile sur appareil
(`:app:generateReleaseBaselineProfile`, macrobenchmarks démarrage).

## Restes connus (après intégration tranches 5-6)

- **Compilation/tests/appareil** : rien n'a été compilé ni exécuté ;
  schéma Room 16 à générer et committer à la première compilation ;
  Baseline Profile à générer sur appareil ; validation appareil complète
  à faire une seule fois, à la fin.
- **Lecteur** : 187 `collectAsState` conservés à dessein (PiP, voir
  ci-dessus) ; moteur libmpv jamais initialisé (lecture Media3) donc
  réglages image/mpv.conf sans effet — éditeur mpv.conf retiré, valeurs
  conservées ; mini-lecteur interne survivant sans PiP non fait (service
  moteur écarté) ; flux libmpv non coupé par l'hors-ligne strict.
- **Accessibilité** : parcours TalkBack réel, contraste par preset, RTL,
  échelle de texte, sémantique des sliders — appareil requis (ES-163
  complet, ES-171 tests Compose UI ouverts).
- **P8 bornes assumées** : pas de grille EPG complète ni cache disque
  (ES-185 exclu), pas d'annonce tracker stopped/completed, pas d'IPv6
  pairs, RFC1918 accepté pour les pairs (seed LAN), anciens dossiers
  torrent sans marqueur laissés intacts (reprise non réutilisée).
- **Décisions à Lea** : signature release avec la clé de debug publique
  (documentée au README) à re-décider avant le livrable ; parcours
  Baseline Profile au-delà du démarrage (scroll/fiche) sans contenu par
  défaut ; généralisation i18n (`stringResource` suit la locale système,
  pas la langue choisie dans l'app).
- **Choix documentés** : configuration de sync (`es_sync_p6`) non
  sauvegardée (URI SAF d'appareil + mot de passe au coffre : à
  reconfigurer après restauration) ; presets d'interface n'utilisant pas
  encore les 4 thèmes lecteur ni `grouped_profile`.
Détail avec preuves fichier:ligne : `reports/10-parts/F-audit.md` et
`G-integration.md`.

## Demandes Lea intégrées en fin de tranche (previews, historique, Paramètres/Extensions)

- **Previews partout** : chaque variante des 15 familles a un mini-rendu
  dans l'atelier et les presets, avant/après côte à côte, badges
  actuel/défaut/modifié, résumé des axes qui vont changer avant
  application d'un preset (application axe par axe ou tout appliquer).
- **Cartes historique/reprise** : 4 variantes additives (`resume_rich`,
  `compact_line`, `poster_progress`, `minimal_text`, défaut inchangé),
  carte partagée honorée accueil + historique, aperçus dédiés.
- **Paramètres refaits** : une seule liste, 9 catégories en 5 familles,
  mode Simple/Complet, recherche globale classée avec chemin et mentions
  aperçu/secret, aucun réglage perdu.
- **Extensions refaites** : onglets Installées/Catalogue/Dépôts, santé,
  priorité, version, dépôt et langues lisibles, tris/filtres, états
  vides expliqués. Extensions existantes seulement.
Détail : `reports/10-parts/H-previews-historique.md` et
`I-parametres-extensions.md`. Zones à compiler ajoutées : atelier
avant/après, `HistoryResumeCard`, `SettingsScreen`, `ExtensionsScreen`.

## Chantier 12 (A–M) — intégration finale, 23 décembre 2026

Références élargies par Lea, vérifiées dans leur code officiel (rapports
`reports/12-parts/F..K.md`) : nouvelles apps anime/multi (Shiru, SkyStream,
Kototoro, Sumizuri, Mangayomi Forked, StreamLah, VyseTV), manga/romans
transposables sans manga dans l'app (Mihon, Komikku, Tsundoku, Yokai,
TachiyomiSY/J2K, LNReader, IReader, Kotatsu), média/lecteur/TV (Jellyfin,
Findroid, mpv-android, Next/Just Player, LibreTube, Nova), catalogues
**FMHY, Wotaku, EverythingMoe** comme découverte seulement (Animetail,
Tatakai, AniVu/PodAura, Venera, Miru, SmartTube vérifiés dans leur code),
fonctions **inédites** autorisées, et apps **hors streaming** (OuterTune,
AntennaPod, Immich, Aves, Fossify, Material Files, Read You, Feeder,
Tasks.org, Joplin…). Aucun format d'extension étranger, aucun contenu par
défaut nouveau, zéro télémétrie.

Branchés au chantier L (opt-in, défaut désactivé, aperçu quand visuel) :
boussole de reprise + budget temps, souvenirs, objectif hebdomadaire,
catégories dynamiques, série de visionnage, bouclier anti-spoiler gradué,
confiance expliquée des sources, rangée « Pour vous » bibliothèque
expliquée, recherche locale à opérateurs, code d'apparence + ADN,
serveur personnel Jellyfin (adresse/clé + test réel ; lecture serveur pas
encore branchée, dit dans l'UI), focus audio lecteur, MIME effectif /
expiration / `derive()` côté lecteur, certificat d'extension persisté dès
l'installation, état du disjoncteur et raisons d'index affichés dans
Extensions, `logo_scale` branché au rendu avec curseur + aperçu.
Le reste des logiques pures F–K reste non branché et documenté dans
`reports/12-parts/L-integration.md` (migration Room, transport, écrans
dédiés ou doublons), sans réglage fantôme exposé.

**Fonctionnement sans streaming/réseau** (demande Lea) : bibliothèque
locale, téléchargements, historique, favoris, recherche locale, lecteur
local, personnalisation et réglages sont utilisables hors ligne ; les
cartes opt-in ci-dessus sont 100 % locales ; aucun appel réseau n'est
imposé par l'intégration L (le test serveur personnel ne part que sur
toucher explicite). Le chantier M a fermé les contournements du
hors-ligne strict (torrent, IPTV/EPG, WebDAV, paquets d'extension, flux
distants), supprimé les appels automatiques imposés sans réseau, borné
les attentes (accueil/explorer), ajouté la recherche locale « Sur cet
appareil » et des états vides honnêtes partout
(`reports/12-parts/M-sans-streaming-hors-ligne.md`).

**Dépôt FR historique** : `RepoBootstrap` amorce une fois, à l'installation
fraîche seulement, le dépôt `Darkshado4321/endlesssea-extensions` ; une
liste vidée par l'utilisateur est respectée durablement. Conservé tel
quel au chantier L : le retirer sans migration casserait les utilisateurs
existants qui en dépendent. Migration proposée (décision Lea) : ne plus
amorcer sur installation fraîche, garder le dépôt déjà présent chez les
existants, et proposer son retrait explicite dans Extensions.

Restes honnêtes : rien n'a été compilé ni testé à l'exécution (consigne) ;
première compilation = KSP/AAPT/R8, schéma Room 16, zones à risque listées
dans les rapports 12-A..L ; validation appareil unique à la fin ; aucune
release, version inchangée (2.0.29).

## Tranche 13 (23 déc. 2026)
Comparaison vraie par domaine + amélioration maximale + matériaux liquides/glass + audit textes + audit exhaustif « voit tout » : voir rapports externes 13-comparaison-max.md et 13-parts/A–J. Sans compilation, aucune release, version 2.0.29/129 inchangée.
