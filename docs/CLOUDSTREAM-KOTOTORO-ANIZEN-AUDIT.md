# Audit CloudStream, Kototoro et AniZen

> Audit traçable effectué le 4 octobre 2026. Il s'agit d'une lecture comparative : aucun code tiers n'est copié. Toute intégration dans Endless Sea est une réimplémentation indépendante, vérifiée contre l'existant avant développement.

## Révisions auditées

| Projet | Dépôt / branche | Révision |
|---|---|---|
| CloudStream | `recloudstream/cloudstream` / `master` | `dce18a3020423a996d538016a019fe54de27a2f2` |
| Kototoro | `Kototoro-app/Kototoro` / `devel` | `31700bfb0445fc54eaf2f4885e3b10cc133ea89e` |
| AniZen | `salmanbappi/AniZen` / `master` | `cab18fdbb0a226da3e704789d1e489aa9b6002aa` |

## Méthode

1. cartographie des modules, manifestes et modèles de données ;
2. lecture ciblée des chemins extensions, dépôts, recherche, lecteur, sous-titres, téléchargements, sauvegarde et synchronisation ;
3. recherche systématique de l'équivalent Endless Sea ;
4. classement : **déjà présent**, **à renforcer**, **hors périmètre** ou **candidat** ;
5. intégration uniquement lorsqu'un écart réel est confirmé.

## CloudStream

### Architecture et idées utiles

CloudStream sépare nettement les fournisseurs de catalogue, les générateurs de liens et les extracteurs. Ses dépôts distribuent des plugins sans source intégrée à l'application. Le projet offre aussi :

- profils de priorité pour sources, langues et qualités ;
- diagnostic exécutable des fournisseurs avec progression, filtre succès/échec, test unitaire d'une source et journaux regroupés ;
- recherche multi-fournisseurs incrémentale et pagination par fournisseur ;
- gestion riche des sous-titres ;
- sauvegarde/restauration, téléchargement, téléphone/TV et Chromecast.

Fichiers représentatifs lus :

- `ui/settings/testing/TestViewModel.kt` et `TestViewModel2.kt` ;
- `ui/search/SearchViewModel.kt` ;
- gestionnaires de plugins/dépôts et paquet `utils/` des extracteurs ;
- préférences de lecture, sous-titres et priorités.

### Comparaison Endless Sea

| Fonction | État Endless Sea | Décision |
|---|---|---|
| Dépôts et extensions externes | Présent : index, compatibilité, hash, certificats `.esx`, mises à jour et origine | Ne pas refaire |
| Diagnostic des sources | Présent : recherche, catalogue, fiche, liens, rotation quotidienne, liens hebdomadaires, statistiques et circuit-breaker | Renforcer la sémantique, pas créer un second outil |
| Priorité des sources | Présent : préférence, santé, latence et repli lecture | Ne pas refaire |
| Recherche incrémentale | Présente | Conserver ; la vue groupée/pagination par source reste un candidat UI |
| Cast/TV | Capacités déjà présentes mais profondeur à évaluer séparément | Audit ultérieur, pas de modification opportuniste |

### Écart corrigé pendant cet audit

Le diagnostic Endless Sea classait **DOWN** une source qui répondait correctement mais ne retournait aucun résultat pour la requête synthétique `a` et sa première rubrique. Cela pouvait incrémenter les pannes, ouvrir le circuit et écarter injustement une source de niche.

La classification devient **DEGRADED**, avec le détail « Source joignable · aucun résultat de test ». L'issue est neutre et ne compte plus comme panne. Timeout, exception réseau/parsing et échec réel restent distingués. Un test de non-régression vérifie que le compteur de pannes demeure nul.

## Kototoro

### Architecture et idées utiles

Kototoro vise l'interopérabilité Mihon/Aniyomi/IReader/Legado/TVBox/CloudStream. Son modèle sépare une œuvre logique stable de ses projections vers plusieurs sources. Il couvre aussi :

- regroupement et dédoublonnage des œuvres ;
- identité/projection persistantes, remplaçables quand une source change ;
- validation SHA-256 des certificats d'extensions et lecture de l'historique de signature Android ;
- santé des sources et gestion d'archives locales ;
- sauvegarde/WebDAV, espaces de bibliothèque et vidéo.

Fichiers représentatifs lus :

- `extensions/repo/ExtensionFingerprintTrust.kt` ;
- `extensions/repo/InstalledExtensionSignatureValidator.kt` ;
- `extensions/repo/ExtensionApkSignatures.kt` ;
- entités, DAO et projections dans les modules de données ;
- chemins sauvegarde/WebDAV et runtime multi-écosystèmes.

### Comparaison Endless Sea

| Fonction | État Endless Sea | Décision |
|---|---|---|
| Vérification hash du paquet | Présente | Ne pas refaire |
| Épinglage du certificat | Présent pour `.esx`, amorcé à l'installation et exigé aux mises à jour | Ne pas refaire ; Android APK multi-écosystèmes hors format Endless Sea |
| Origine connue/orpheline | Présente dans `ExtensionsInsight.originKnown` | Ne pas refaire |
| Entité stable + projections source | Déjà présente dans `CanonicalIdentity`, `SourceMediaRef`/`CanonicalMediaGroup`, les alternatives et les clés canoniques de collections | Consolider l'existant, sans créer un troisième moteur ni lancer une migration Room prématurée |
| Import de formats tiers | Quelques compatibilités ciblées | Hors de cet incrément ; éviter une couche universelle prématurée |

### Conclusion Kototoro

L'apport le plus structurant est le couple **identité logique stable / projections de sources remplaçables**. La revérification a trouvé deux implémentations locales concurrentes : `core/identity/CanonicalIdentity`, déjà utilisée par les alternatives, et `data/identity/MediaIdentityResolver`, jusque-là isolée avec son propre fuzzy matcher. Ce dernier délègue désormais au moteur central : conflits d'identifiants, année et type ne sont plus fusionnés silencieusement, les suffixes de diffusion sont normalisés au même endroit, et la clé canonique peut provenir de n'importe quelle projection plutôt que du premier résultat reçu. Une migration Room globale reste à concevoir séparément avant de modifier favoris, historique ou synchronisation.

## AniZen

### Architecture et idées utiles

AniZen est un fork d'Anikku/Aniyomi avec des ajouts identifiés `ANZ`. Les points notables sont :

- lecteur mpv personnalisable et filtres Anime4K ;
- téléchargements segmentés/multi-parties avec reprise ;
- contrôle de parallélisme par hôte selon AIMD : échec → limite divisée par deux ; douze succès → +1 ;
- politique HTTP partagée et intégrations de suivi.

Fichiers représentatifs lus :

- `data/download/Downloader.kt`, notamment `HostConcurrencyController` ;
- configuration et composants du lecteur mpv ;
- gestion des parties/reprises de téléchargement ;
- `AGENTS.md` pour distinguer les ajouts AniZen de l'héritage du fork.

### Comparaison Endless Sea

| Fonction | État Endless Sea | Décision |
|---|---|---|
| Plafond global | Présent et configurable | Ne pas refaire |
| Plafonds par hôte et source | Déjà présents dans `DownloadQueue` et `DownloadManager` | Ne pas refaire |
| AIMD par hôte | Déjà présent dans `HostConcurrencyController`, même seuil de douze succès | Ne pas refaire |
| Bornes tâches × parties | Présentes dans `DownloadParallelism` | Ne pas refaire |
| mpv et réglages image | Présents ; l'audit image antérieur signale des limites d'effectivité | Traiter dans le chantier lecteur existant, pas dupliquer |
| Anime4K | Coût GPU/batterie et compatibilité matérielle à mesurer | Non retenu sans benchmark et garde-fous |

### Correction documentaire

`docs/CONCEPTION-REFONTE.md` indiquait encore que la limite par hôte restait à développer, alors que le code la possède déjà avec une limite par source et une adaptation AIMD. Cette mention est corrigée.

## Priorisation consolidée

1. **Corrigé maintenant :** faux négatif du diagnostic lorsqu'une source joignable renvoie zéro résultat de test.
2. **Consolidé sans doublon :** le modèle local d'identité stable et de projections réutilise maintenant `CanonicalIdentity`; une éventuelle persistance Room globale reste soumise à une cartographie de migration.
3. **Candidat UI :** vue de diagnostic filtrable/test individuel et recherche groupée/paginée par source, à intégrer aux écrans existants plutôt que créer des systèmes parallèles.
4. **À évaluer :** diagnostic vidéo/codec et profondeur TV/cast.
5. **Non retenu maintenant :** nouvelle implémentation AIMD, nouveau moteur de dépôts, seconde couche de priorités ou Anime4K sans benchmark.

## Validation de cet incrément

- test JVM mis à jour : une source vide mais joignable est `DEGRADED` et `failCount == 0` ;
- documentation de conception corrigée sur les limites hôte/source et AIMD ;
- contrôle de diff et validations locales à exécuter avant commit ;
- aucun APK ni aucune release produit.
