# Audit Zangetsu et AnymeX pour Endless Sea

## Références

- Zangetsu officiel : `Spyou/Zangetsu`, branche `main`, clone `/home/user/zangetsu-reference`, révision `42c4dec26a9bed505c351eef071f3af7b0615ae2`.
- AnymeX officiel : `RyanYuuki/AnymeX`, branche `main`, clone `/home/user/anymex-reference`, révision `e08e8282c90a24da91f0cd0ab51c79629803ac13`.

Zangetsu est sous GPL-3.0. AnymeX est sous MIT. L’étude porte sur les modèles fonctionnels et les stratégies de fiabilité; aucun code n’est copié.

## Zangetsu

### Architecture utile

| Domaine | Modules représentatifs | Idée pertinente |
|---|---|---|
| Sources | `features/sources/*`, `core/repository/*` | Hubs distincts CloudStream/Aniyomi/Mihon/Mangayomi/Stremio, réglages, langues et mises à jour. |
| Santé | `core/playback/source_health_store.dart`, `source_health_screen.dart` | Santé de recherche séparée de la capacité réelle à produire une vidéo. |
| Recherche | `features/search/*`, `features/home/search_*` | Recherche multi-source, filtres mémorisés, recommandations TV annulables et clavier télécommande. |
| Sélection vidéo | `core/playback/source_selection.dart`, `zmode/source_score_store.dart` | Classement par qualité/audio et score de source. |
| Repli | `features/player/playback_failover.dart`, `player_engine_fallback.dart` | Collecte courte de miroirs tardifs, conservation des liens déjà reçus et changement de moteur borné. |
| Lecteur | `features/player/*` | Lecteur natif et mpv, repli logiciel codec, sous-titres, aperçu de recherche, mini-lecteur et TV. |
| Profils | `core/profiles/*`, `features/profiles/*` | Sources et verrouillage par profil, avatar et isolation des données locales. |
| Télécommande | `features/companion/*` | Téléphone comme télécommande TV, clavier et sélection de sources. |
| Sauvegarde | `core/backup/*`, `stremio_backup*` | Sauvegarde segmentée bibliothèque/réglages/sources/notifications. |
| Téléchargement | `core/download/*` | Journal HLS, reprise par segment, fusion WebVTT et import de dossier. |
| Suivi | `core/tracker/*` | AniList/MAL/Simkl et relais chiffré séparé du lecteur. |

### Enseignement principal retenu

Zangetsu ne condamne pas une source parce que le même titre a échoué plusieurs fois. Sa santé de lecture compte des **titres distincts**, avec expiration, et un succès efface les preuves de panne. Cela évite qu’un épisode absent ou un lien ponctuellement expiré fasse passer tout un serveur pour mort.

Endless Sea avait déjà une pénalité temporaire par serveur, mais chaque nouvelle tentative du même épisode l’augmentait. La logique est maintenant corrigée : lorsqu’une identité média/épisode est disponible, elle ne compte qu’une fois pendant la fenêtre de santé; un autre épisode reste une preuve distincte. Les appels sans identité conservent le comportement historique.

### Autres pistes

- séparer explicitement santé de recherche, santé d’extraction et santé de lecture;
- conserver les miroirs arrivant tardivement pendant une fenêtre très courte sans bloquer le premier flux;
- rendre le repli de moteur strictement borné et limité aux erreurs de codec/moteur;
- associer les sources activées au profil lorsque les profils Endless Sea seront complètement cloisonnés;
- télécommande TV : à différer, car elle exige découverte locale, authentification et modèle de menace.

## AnymeX

### Architecture utile

| Domaine | Modules représentatifs | Idée pertinente |
|---|---|---|
| Multi-service | `controllers/services/*`, `Service/profile/*` | Capacités explicites par service; l’interface masque les actions non prises en charge. |
| Synchronisation | `controllers/sync/*` | WebDAV, Gist et synchronisation cloud séparés du modèle local. |
| Sauvegardes | `backup_restore/*` | Détection et import de sauvegardes Tachiyomi/Aniyomi/Kotatsu. |
| Ordre de visionnage | `watch_order_util.dart`, `watch_order_page.dart` | Recherche d’une franchise puis chronologie navigable. |
| Recommandations | `anime/misc/recommendation.dart`, `community/*recommendations*` | Recommandations personnalisées et communautaires. |
| Lecteur | `anime/watch/*` | Registre de thèmes du lecteur, chapitres, commentaires, aperçu de recherche et Watchium. |
| Styles | `carousel_style_registry.dart`, registres lecteur/indicateur/lecteur manga | Registres avec valeurs de repli plutôt que branches dispersées. |
| Extensions | `screens/extensions/*` | Tests d’extension, filtres et gestionnaire de plugins. |
| Téléchargements | `downloads/*` | Choix du serveur, recherche et suivi de pistes. |
| Watchium | `controllers/watchium/*`, `screens/watchium/*` | Visionnage partagé, dépendant d’un serveur/session. |

### Comparaison avec Endless Sea

- Le registre de styles de carrousel a déjà inspiré `StyleRegistry`, `SectionSkins` et les thèmes du lecteur.
- L’ordre de visionnage est déjà présent dans `DetailsSimilar`: relations AniList déjà chargées, ordre précédent → titre courant → suite → histoires liées, sans appel réseau supplémentaire.
- L’implémentation AnymeX interroge Chiaki avec le titre. Endless Sea garde volontairement sa méthode locale/relations publiques : moins exhaustive, mais aucun titre consulté n’est envoyé à un nouveau service tiers et aucun appariement n’est inventé.
- Les recommandations et relations, le calendrier, AniSkip, AnimeThemes et plusieurs services de suivi existent déjà.
- Watchium n’est pas retenu à court terme : serveur, identité de session, sécurité réseau et synchronisation fine sont nécessaires.
- Le modèle « capacités par tracker » reste pertinent pour éviter d’afficher des actions que Kitsu, MAL, Simkl ou AniList ne supportent pas de la même manière.

## Première intégration commune

La santé des serveurs d’Endless Sea a été rendue plus juste :

1. une panne peut recevoir une clé de preuve média/épisode;
2. répéter le même épisode ne gonfle pas le score;
3. un épisode distinct ajoute une preuve;
4. un succès efface score et preuves;
5. les preuves expirent avec la fenêtre de santé existante;
6. les téléchargements, la lecture et les téléchargements par lot transmettent l’identité quand elle est connue.

Un test JVM vérifie les répétitions, les épisodes distincts et la remise à zéro après succès. L’erreur finale de repli liste aussi désormais jusqu’à quatre **noms de serveurs essayés**, dédupliqués, sans jamais inclure URL, en-tête ou jeton; un second test verrouille cette confidentialité.

## Priorités consolidées

### P0

- Finaliser les diagnostics de démarrage par étapes : extraction, manifeste, préparation, premier frame.
- Séparer les métriques extension/catalogue des métriques serveur/lecture.
- Continuer les contrats du dépôt d’extensions et enrichir xHamster sans requêtes réseau fragiles dans la CI.
- Afficher les serveurs tentés dans l’erreur finale sans URL ni jeton.

### P1

- Persister avec expiration les preuves agrégées de santé, sans stocker d’URL signée.
- Préférences sous-titres plus fines : langues ordonnées, forcés, SDH et désactivation.
- Capacités explicites des services de suivi et actions masquées lorsqu’elles sont indisponibles.
- Profils : sources, langues, bibliothèque et progression réellement cloisonnées.

### P2

- Collecte bornée des miroirs tardifs après le premier résultat.
- Sauvegarde/import plus modulaire avec aperçu des changements.
- Notifications locales des sorties à partir de la bibliothèque et du calendrier.

### Différé ou exclu

- Télécommande TV tant que l’authentification locale et le modèle de menace ne sont pas définis.
- Watch party sans architecture serveur validée.
- Manga, roman, commentaires et réseau social.
- Copie de code GPL ou transposition complète de Flutter vers Compose.
- APK ou release avant validation globale.

## Validation locale

- `git diff --check` : réussi.
- Contrat pur des preuves distinctes rejoué dans le bac à sable : répétition d’un épisode = une preuve, nouvel épisode = preuve supplémentaire, succès = remise à zéro.
- Tests JUnit ajoutés pour la santé et pour le résumé confidentiel des serveurs tentés.
- Leur exécution Gradle reste bloquée avant compilation par l’environnement Java 11/TLS déjà consigné; aucun échec Kotlin ou JUnit n’a été observé.
- Les validations du dépôt d’extensions (Anime-Sama, extracteurs, Beeg, xHamster et index v235) restent réussies.
