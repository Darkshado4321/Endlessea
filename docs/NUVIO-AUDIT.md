# Audit fonctionnel de NuvioTV pour Endless Sea

## Périmètre et méthode

Référence inspectée : dépôt officiel `NuvioMedia/NuvioTV`, branche `dev`, clone local `/home/user/nuvio-reference`, révision `d7660428335a6bba6d0bc71e108226b3612d6b75` au moment de l’audit.

L’audit porte sur les idées, les frontières de modules, les états utilisateur et les stratégies de résilience. Nuvio est sous **GPL-3.0** : aucun code n’est copié dans Endless Sea. Toute intégration retenue doit être une réimplémentation indépendante, adaptée aux extensions et au lecteur d’Endless Sea.

## Cartographie de Nuvio

| Domaine | Modules représentatifs | Constats utiles |
|---|---|---|
| Accueil | `ui/screens/home/*`, `HomeCatalogPrefetcher`, `ModernHomeRows*`, `ContinueWatching*` | Présentations classique/moderne, rangées configurables, cache/prefetch, règles explicites de « continuer » et restauration du focus TV. |
| Détails | `ui/screens/detail/*`, `MetaDetailsViewModel`, `EpisodesSection`, `EpisodeOptionsOverlay` | Séparation nette entre héros, épisodes, actions, suivi, recommandations et état de session. |
| Sources | `ui/screens/stream/*`, `StreamProviderGrouping`, `StreamScreenViewModel`, `core/streams/StreamRankingEngine` | Regroupement par add-on/provider, sélection automatique, classement, reprise de progression et chien de garde au démarrage. |
| Lecteur | `ui/screens/player/*`, `PlayerRuntimeController*`, `AutoPlaySourceFallback`, `PlayerLoadingDiagnostics` | Contrôleur très découpé, repli de source borné, surveillance du premier frame, diagnostics, choix audio/sous-titres, mpv optionnel, chapitres et segments à sauter. |
| Profils | `domain/model/UserProfile`, `data/local/ProfileDataStore*`, `ui/screens/profile/*`, `core/profile/*` | Isolation par profil, sélection au démarrage, copie de réglages et nettoyage des données d’un profil supprimé. |
| Synchronisation | `core/sync/*`, services Trakt/Simkl, sources Supabase | Synchronisation séparée par domaine : progression, bibliothèque, add-ons, réglages, catalogues d’accueil et identifiants fournisseurs. |
| Réglages | `ui/screens/settings/*`, `PlayerSettingsDataStore`, `LayoutPreferenceDataStore` | Mode « essentiel », réglages avancés, recherche/structure, réglages par profil et réglages strictement locaux à l’appareil. |
| Sous-titres | `SubtitleRepository`, `SubtitleSelectionOverlay`, `PlayerSidecarSubtitles`, `audiosync/*` | Recherche distante, filtres langue/SDH, style, décalage et synchronisation audio automatique. |
| Sauts | `SkipIntroRepository`, `SkipIntroApi`, `ChapterSkipIntervals`, `SkipIntroButton` | Fusion de chapitres et fournisseurs IntroDB/AniSkip/Anime-Skip, avec ordre de repli. |
| Calendrier | `ui/screens/calendar/*`, `CalendarStore`, `SupabaseCalendarRemoteDataSource` | Agenda et mois, cache et synchronisation distante. |
| Connexion distante | `AuthQrSignInScreen`, logique QR dans `AccountViewModel` | QR pour simplifier une authentification autrement pénible à la télécommande. |

## Comparaison avec Endless Sea

### Déjà présent ou déjà meilleur adapté

- **Classement des flux** : `SourcePriorityEngine`, préférences audio/qualité/serveur et pénalité de santé récente.
- **Repli automatique** : `PlayerViewModel` bascule déjà vers le prochain lien après une erreur récupérable, conserve la position et réessaie les nouvelles sources arrivées tardivement.
- **Préchargement de l’épisode suivant** : `NextEpisodePreloadCache`, `HomeViewModel` et `DetailsViewModel`.
- **Sources groupées** : `PlaybackServerGroups` et les choix de serveurs sur la fiche.
- **Sous-titres** : recherche en ligne, piste externe persistante entre deux sources, traduction, style, double sous-titre et export sidecar.
- **Sauts** : marqueurs locaux et fournisseurs configurables déjà présents.
- **Accueil personnalisable** : sections, variantes, préférences et atelier d’interface.
- **Fiches rapides** : appui long indépendant de l’ouverture normale, déjà généralisé aux cartes principales.
- **Diagnostics techniques** : statistiques lecteur et journal `EsLog`; le manque principal est la présentation simple de l’état des serveurs dans le sélecteur.

### Écarts pertinents

1. **Santé visible des sources** : Endless Sea pénalise déjà les serveurs récemment défaillants, mais ne l’expliquait pas dans « Qualité / Serveur ».
2. **Diagnostic de démarrage structuré** : Endless Sea expose une erreur finale, mais pas encore les étapes horodatées (résolution, préparation, manifeste, premier frame).
3. **Repli configurable** : le repli est automatique et illimité jusqu’à épuisement des liens; Nuvio expose activation, nombre maximal et délai de démarrage.
4. **Préférences de pistes** : préférences audio présentes; une politique persistante plus fine pour sous-titres (langue, forcés, SDH) serait utile.
5. **Profils isolés et synchronisés** : Endless Sea a des profils d’interface/transfert, pas encore un modèle utilisateur complet isolant progression, bibliothèque et réglages.
6. **Calendrier** : aucune surface équivalente complète identifiée dans Endless Sea.
7. **QR** : pertinent pour l’ajout d’un dépôt, l’import d’une configuration ou l’association à un compte, mais à concevoir avec jetons courts et expiration.
8. **Réglages essentiels/avancés** : l’interface Endless Sea est riche; un filtre simplifié réduirait la charge sans supprimer les options expertes.

## Priorités d’intégration

### P0 — local, faible risque

- Afficher dans le sélecteur la santé récente d’un serveur et expliquer sa rétrogradation.
- Enrichir l’erreur finale avec les serveurs tentés, sans révéler d’URL ni de jeton.
- Conserver une borne explicite et testée sur la boucle de repli.
- Présenter un état de chargement compréhensible : recherche, extraction, préparation, attente du premier frame.

### P1 — local, dépendances modérées

- Préférences persistantes de sous-titres : langues ordonnées, forcés, SDH, comportement « aucun ».
- Réglages « Essentiels / Avancés » reposant sur le catalogue de réglages existant.
- Regroupement homogène des sources par serveur et qualité dans la fiche et dans le lecteur.
- Historique local de succès/échecs plus durable que la mémoire du processus, avec expiration.

### P2 — nouveaux domaines

- Profils utilisateurs réellement isolés (progression, bibliothèque, langues, restrictions), puis export/import.
- Calendrier local alimenté par la bibliothèque et les métadonnées déjà disponibles.
- QR limité aux flux à forte friction : import/export ou association distante sécurisée.

### P3 — à différer

- Synchronisation multi-appareils : exige backend, identité, chiffrement, conflits et politique de confidentialité.
- Deuxième moteur mpv : coût de maintenance, taille, codecs, licences et duplication des chemins de récupération.
- Synchronisation automatique audio/sous-titres par reconnaissance vocale : calcul, modèles embarqués et complexité disproportionnée.

## Dépendances et critères de validation

- Toute logique de sélection/repli doit rester dans des fonctions testables, indépendantes de Compose.
- Ne jamais persister une URL de lecture signée; persister seulement identité média/épisode, préférences et métriques agrégées.
- Un échec de serveur doit expirer et ne jamais bloquer toutes les sources d’un épisode.
- Le repli doit préserver position, sous-titre choisi, pause volontaire et identité de l’épisode.
- Les diagnostics utilisateur ne doivent contenir ni en-têtes, ni cookies, ni jetons, ni URL complète.
- Les profils devront être migrables et chaque stockage devra expliciter s’il est global, par profil ou par appareil.

## Exclusions explicites

- Pas de copie de code GPL Nuvio.
- Pas de transposition de son architecture Android TV complète dans l’application mobile/TV Endless Sea.
- Pas d’attribution à l’amont officiel des fonctions seulement vues dans des forks.
- Pas d’APK ni de release avant validation globale du chantier.

## Première intégration retenue

La première amélioration indépendante est la **visibilité de la santé récente des serveurs** dans le sélecteur « Qualité / Serveur ». Elle réutilise la métrique qu’Endless Sea calculait déjà pour son classement, n’ajoute aucun stockage sensible et rend la sélection automatique explicable à l’utilisateur.

## Validation locale

- `git diff --check` : réussi.
- Tests ciblés demandés : `SourcePriorityEngineTest` et `ReliabilityCPlayerSheetsTest`.
- Configuration Gradle bloquée avant compilation : environnement limité à Java 11 alors que le plugin Baseline Profile requiert Java 17, puis échecs TLS `handshake_failure` vers Maven Central/Plugin Portal pour KSP, Hilt et d’autres artefacts. Il ne s’agit pas d’un échec de test ni d’une erreur Kotlin observée.
