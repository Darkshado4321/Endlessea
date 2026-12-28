# Audit de Dantotsu pour Endless Sea

## Référence et précautions

Référence inspectée : dépôt officiel actuel auto-hébergé `git.rebelonion.dev/rebelonion/Dantotsu`, branche `dev`, clone local `/home/user/dantotsu-reference`, révision `aad349c5281189073ac8a2b2f04ff6cf12deef19` au moment de l’audit.

Le projet actuel est une application Android Kotlin. L’ancien document `ETUDE-ANYMEX-DARTOTSU.md` décrit une référence appelée « Dartotsu » et des sources Flutter : il reste utile pour les choix visuels déjà intégrés, mais ne doit pas être présenté comme un audit du Dantotsu Android actuel.

Dantotsu utilise l’**Unabandon Public License**, qui incorpore GPL-3.0 et ajoute une obligation de publication publique. Aucun code n’est copié. Les idées retenues sont réimplémentées indépendamment dans l’architecture d’Endless Sea.

## Cartographie fonctionnelle

| Domaine | Modules représentatifs | Enseignements |
|---|---|---|
| Accueil | `home/HomeScreen`, `BigHomeScreen`, `HomeLayoutPrefs` | Accueil téléphone/grand écran, rangées configurables et préférences de disposition. |
| Fiches | `media/MediaDetailsActivity`, `MediaDetailsViewModel`, `EpisodeCards` | Fiche riche, épisodes, progression distante et actions regroupées. |
| Extensions | `settings/*Extensions*`, `extension/*`, `AniyomiAdapter` | Dépôts multiples, origine/signature, mise à jour globale, ordre des extensions, installation privée et filtres de langue. |
| Test d’extensions | `parsers/ExtensionTestItem` | Parcours mesuré recherche → fiche/épisodes → serveurs, chaque étape affichant succès, volume et durée. |
| Dépôts | `ExtensionRepoFetchHelper`, `ExtensionRepoMatching`, `ExtensionRepoMetaHelper` | Suivi du dépôt d’origine, clé de signature, dépôt indisponible distinct d’une extension réellement orpheline, fusion des miroirs partageant une clé. |
| Sélecteur de sources | `SelectorDialogFragment`, `selector/SourceRowClassifier`, `SourceRowSummarizer` | Résumé dense de résolution, codec, audio, langues et taille; règles de priorité explicites. |
| Lecteur | `MpvPlayerActivity`, `player/*`, `mpv/*` | mpv, préchargement du prochain épisode, saut AniSkip, sous-titres, gestes, capture et touches de télécommande. |
| Sous-titres | `OpenSubtitlesRestApi`, `StremioSubtitles`, `SubSourceSubtitles`, `WyzieSubtitles` | Agrégation de fournisseurs, langue préférée, forcés/signs, téléchargement et traduction. |
| Téléchargements | `download/video/*`, `AnimeDownloaderService` | Téléchargement HLS, DASH et plages HTTP, progression agrégée et pistes associées. |
| Hors ligne | `offline/*`, `download/*Offline*` | Surfaces dédiées et séparation anime/manga/roman. |
| Notifications | `notifications/*` | Planification AlarmManager/WorkManager, abonnements et nouveautés. |
| Calendrier | `media/CalendarActivity` | Diffusion à venir intégrée au suivi AniList. |
| Suivi social | `profile/*`, `home/status/*`, `forum/*` | Profil AniList, statistiques, activité, commentaires et histoires; domaine largement hors cible d’Endless Sea. |
| Lecture synchronisée | `together/SyncplayClient` | Session partagée distincte de la progression personnelle. |

## Comparaison avec Endless Sea

### Fonctions déjà présentes

- Dépôts multiples, catalogue, mise à jour globale et ordre de priorité.
- Vérification SHA-256 des paquets et empreinte de certificat pour les mises à jour.
- Filtre multilingue persistant sur catalogue, installations et Explorer.
- Diagnostic d’extension avec chargement, catalogue, recherche, fiche et liens.
- Détection des conflits entre dépôts et bilan des extensions sans origine.
- Téléchargements HLS/DASH/directs, reprises, contrôle d’intégrité et stockage SAF.
- Recherche en ligne de sous-titres, piste externe, traduction et préférences audio.
- Préchargement du prochain épisode, sauts intro/outro et calendrier.
- Interfaces téléphone/TV, rangées configurables et navigation à la télécommande.

### Idées pertinentes à retenir

1. **Ne pas confondre installation locale et extension orpheline.** Dantotsu ne déclare orpheline qu’une extension réellement issue d’un dépôt disparu. Un paquet installé manuellement reste local, pas « cassé ».
2. **Résultats de test par étape.** Endless Sea résume encore plusieurs contrôles dans une seule phrase; une liste recherche/fiche/épisodes/liens avec durée rendrait le diagnostic actionnable.
3. **Provenance robuste.** Conserver dépôt exact, empreinte publiée et certificat installé; ne jamais choisir une mise à jour seulement par identifiant si les signatures divergent.
4. **Dépôt en panne ≠ extension retirée.** Garder le dernier état connu tant que le dépôt d’origine est temporairement inaccessible.
5. **Résumé de source dense mais hiérarchisé.** Résolution et langue doivent rester visibles; codec, taille et groupe peuvent être secondaires.
6. **Abonnements locaux aux nouveautés.** Utiliser le calendrier et la bibliothèque existants sans imposer un réseau social ni un compte AniList.
7. **Téléchargement de toutes les pistes choisies.** Vérifier systématiquement audio/sous-titres lors des téléchargements HLS/DASH.

## Intégration immédiate

Le bilan d’extensions d’Endless Sea distinguait mal deux cas :

- extension installée manuellement, sans dépôt d’origine;
- extension provenant d’un dépôt ensuite retiré.

La règle est maintenant indépendante et testable :

- une installation sans origine est considérée locale et valide;
- une extension actuellement listée est connue;
- une origine encore configurée est connue, même avec slash final ou anciens paramètres d’URL;
- seule une origine non configurée et non retrouvée dans les catalogues est signalée orpheline.

Cette intégration corrige un faux avertissement sans modifier le format des extensions ni leur sécurité d’installation.

## Priorités suivantes

### P0 — extensions et diagnostic

- Transformer le test d’extension en étapes visibles et chronométrées, avec arrêt clair au premier échec bloquant.
- Afficher séparément « dépôt temporairement inaccessible » et « retirée du dépôt ».
- Vérifier l’empreinte/certificat lors de la sélection d’une mise à jour venant de plusieurs dépôts.
- Ajouter un test de contrat du catalogue xHamster, actuellement le seul catalogue marqué « à enrichir » par l’audit stable.

### P1 — lecture et téléchargements

- Harmoniser le résumé des sources entre fiche et lecteur : serveur, qualité, langue, type, état récent.
- Auditer la conservation des pistes audio/sous-titres pour HLS et DASH téléchargés.
- Rendre le diagnostic de démarrage progressif : extraction, manifeste, préparation, premier frame.

### P2 — notifications

- Notification locale optionnelle des épisodes attendus à partir de la bibliothèque et du calendrier.
- Fréquence bornée, aucune collecte analytique, aucun abonnement implicite à un service tiers.

## Exclusions

- Pas de copie de code UPL/GPL.
- Pas d’ajout de manga, roman, forum, commentaires ou réseau social.
- Pas de source ou dépôt de contenu activé par défaut.
- Pas de migration vers mpv motivée uniquement par Dantotsu.
- Pas d’APK ni de release avant validation globale.

## Validation effectuée

Dépôt d’extensions stable :

- test Anime-Sama : réussi;
- test du pack extracteurs : réussi;
- test Beeg : réussi;
- audit des catalogues : 27 entrées, xHamster reste la seule entrée « à enrichir »;
- validation du dépôt : index v235, tailles et SHA-256 conformes.

Application : `git diff --check` réussi. Le contrat pur des quatre cas d’origine (locale, dépôt configuré, catalogue actuel, origine retirée) a également été rejoué dans le bac à sable. Le test JUnit correspondant est ajouté, mais son exécution Gradle reste bloquée avant compilation : seul Java 11 est disponible alors que le plugin Baseline Profile exige Java 17, et l’accès Maven échoue en TLS dans cet environnement.
