# Profils utilisateurs — conception avant écriture

Document de travail. Il décrit **ce qui existe déjà** dans le dépôt et **ce qu'il faut
ajouter**, avant toute ligne de code, conformément à la méthode « analyse → plan →
modifications progressives testées ».

## 1. État actuel (vérifié dans le dépôt)

- Base Room `EsDatabase` (`data/src/main/java/dev/endlesssea/data/db/EsDatabase.kt`),
  **version 10**, `exportSchema = true`, 15 entités.
- Migrations **manuelles et chaînées** `MIGRATION_1_2` … `MIGRATION_9_10`, déclarées dans
  `app/src/main/java/dev/endlesssea/app/di/AppModule.kt:38-139`. Aucune migration
  destructrice : la chaîne doit être prolongée, jamais cassée.
- Entités porteuses de données personnelles :
  `library`, `watch_history`, `search_history`, `download_tasks`,
  `tracker_accounts` / `tracker_links`, `skip_buttons`.
- Entités **communes** (ne doivent pas être cloisonnées) :
  `media`, `episodes`, `genres`, `categories`, `repos`, `extensions`, `skip_cache`.
- Préférences : `AppPrefs` adossé à un `SharedPreferences` unique — **aucune notion de
  profil**. C'est le second point de cloisonnement à traiter.
- Aucun écran, entité ou service de profil n'existe aujourd'hui.

## 1 bis. Faux départ déjà présent dans le dépôt (supprimé)

`core/profiles/UserProfileManager.kt` existait, avec son test. Il **n'était injecté
nulle part et n'était affiché par aucun écran** : liste de profils en
`MutableStateFlow`, donc perdue à chaque redémarrage, `pinProtected` réduit à un
booléen sans code, aucun cloisonnement de données. Le conserver en parallèle du
système persistant aurait créé deux sources de vérité sur la même notion.

Il a donc été supprimé, mais deux de ses idées sont reprises :

- `enabledExtensions` — les extensions autorisées peuvent différer d'un profil à
  l'autre (un profil enfant sans sources adultes) ;
- `themeId` — un thème par profil.

Ces deux réglages ne vont **pas** dans la table `profiles` : ce sont des
préférences, elles arriveront naturellement avec les préférences par profil
(étape 6) et n'exigeront alors aucune migration de schéma.

## 2. Modèle retenu

Une entité `profiles` et une colonne `profileId` sur les seules tables personnelles.

```
ProfileEntity(
  id: String            // uuid
  name: String
  avatarUri: String?
  accentColor: Long?    // teinte propre au profil, facultative
  pinHash: String?      // null = pas de code
  pinSalt: String?
  nsfwAllowed: Boolean  // le cloisonnement adulte suit le profil
  createdAt: Long
  position: Int
)
```

Profil par défaut `"default"` créé par la migration ; **toutes les lignes existantes lui
sont rattachées**, pour qu'une mise à jour ne fasse disparaître aucune donnée.

### Cloisonnement

| Table | Cloisonnée | Raison |
|---|---|---|
| `library` | oui | bibliothèque propre à chaque personne |
| `watch_history` | oui | reprise et « continuer à regarder » |
| `search_history` | oui | vie privée |
| `download_tasks` | oui | un téléchargement appartient à qui l'a lancé |
| `tracker_accounts`, `tracker_links` | oui | comptes AniList/MAL distincts |
| `skip_buttons` | oui | réglage personnel |
| `media`, `episodes` | non | cache de métadonnées partagé |
| `genres`, `categories` | non | taxonomie commune, déjà éditable |
| `repos`, `extensions` | non | sources installées à l'échelle de l'appareil |
| `skip_cache` | non | cache réseau partagé |

La clé primaire des tables cloisonnées devient composite (`profileId` + clé actuelle)
lorsqu'elle était un identifiant métier (`library.mediaId`, `watch_history.episodeId`),
sans quoi deux profils ne pourraient pas suivre le même épisode.

## 3. Migration 10 → 11

Chaque table cloisonnée est recréée (`CREATE TABLE … _new`, `INSERT … SELECT 'default'`,
`DROP`, `ALTER … RENAME`), car SQLite ne sait pas modifier une clé primaire en place.
Index sur `profileId` partout. Table `profiles` créée et amorcée avec la ligne
`default` nommée « Moi ».

## 4. Préférences par profil

`AppPrefs` ouvre aujourd'hui un `SharedPreferences` unique. Deux options :

1. **un fichier par profil** (`prefs_<profileId>`) — cloisonnement total, mais impose de
   reconstruire tous les `StateFlow` au changement de profil ;
2. **préfixe de clé** — plus simple, mais la liste des clés à préfixer est longue et une
   omission est un fuite silencieuse.

Option retenue : **(1)**, avec un `ProfileScope` qui recrée `AppPrefs` à la bascule. Les
réglages véritablement globaux (dépôts d'extensions, dossier de téléchargement, langue
d'interface) restent dans un fichier `prefs_device` partagé, liste explicite et courte.

## 5. Code PIN

- Hachage **PBKDF2-HMAC-SHA256**, 120 000 itérations, sel de 16 octets par profil, via
  `javax.crypto.SecretKeyFactory` (pas de dépendance nouvelle).
- Le PIN **ne protège que l'entrée dans le profil** : il n'est pas une clé de
  chiffrement, et la documentation utilisateur doit le dire sans ambiguïté — un accès
  physique à l'appareil déverrouillé contourne tout verrou applicatif.
- Verrouillage progressif après 5 échecs (attente de 30 s, doublée à chaque échec),
  compteur en mémoire **et** persisté, sinon un redémarrage le remet à zéro.

## 6. Ordre d'exécution

1. Entité + DAO + migration 10→11, sans aucun écran : la base compile et les tests
   existants passent, l'application reste strictement identique (profil unique).
2. `ProfileRepository` + profil actif observable, lecture seule côté UI.
3. Filtrage effectif des requêtes par profil actif (le point risqué : chaque DAO
   personnel doit être repris, une requête oubliée = fuite entre profils).
4. Écran de sélection au démarrage, création/édition, avatar, couleur.
5. PIN et verrouillage.
6. Préférences par profil (`ProfileScope`).

Chaque étape est poussée séparément et validée par la CI avant la suivante.

## 6 bis. Avancement réel

| Étape | État | Commit |
|---|---|---|
| 1. Table `profiles`, DAO, migration 10→11 | fait, CI verte | `1d1d990` |
| — suppression du faux départ `UserProfileManager` | fait, CI verte | `0dad44a` |
| 2. `ProfileRepository`, profil actif, PIN haché | fait, CI verte | `33d5027` / `0dad44a` |
| 3a. `search_history` cloisonné (migration 11→12) | fait, CI verte | `a5c6bc2` |
| 3b. `library` + jointure `observeLibraryMedia` (migration 12→13) | fait, CI verte | `6d8adea` |
| 3c. `watch_history` (migration 13→14) | fait, CI verte | `f6eb751` |
| 3e. `skip_buttons` (migration 14→15, simple ALTER) | poussé, CI en cours | `13c4948` |
| 3d. `download_tasks` (22 requêtes) | à faire — **attention** : le moteur de téléchargement doit continuer à voir **toutes** les tâches ; seules les requêtes d'affichage se filtrent | |
| 3f. `tracker_accounts` / `tracker_links` | à faire | |
| 4. Écrans (sélection, création, avatar, couleur) | à faire | |
| 5. Verrouillage par code | à faire | |
| 6. Préférences par profil (`prefs_<profileId>`) | à faire | |

**L'interface n'arrive qu'après le cloisonnement complet.** Tant qu'aucun écran ne
permet de créer un second profil, un cloisonnement partiel ne trompe personne ;
l'inverse — un sélecteur de profils qui ne cloisonne rien — serait une
fonctionnalité fictive, ce que le cadrage interdit.

Le motif appliqué à `search_history` sert de gabarit pour les tables suivantes :
clé primaire composite, migration par recréation de table avec recopie au profil
par défaut, méthodes DAO filtrées pour l'application et méthodes `...Everywhere`
réservées à la sauvegarde, `profileId` conservé dans le JSON de sauvegarde, et un
test qui vérifie qu'un profil ne voit ni n'efface les données de l'autre.

## 7. Risques identifiés

- **Le fusionneur de sauvegardes indexait par `mediaId` / `episodeId` seuls.** Corrigé
  en `(profileId, mediaId)` et `(profileId, episodeId)` : sans cela, restaurer une
  sauvegarde contenant deux profils ayant le même titre en écrasait un avec l'autre.
  Ce bug ne se voyait pas à la compilation.
- **Une requête DAO oubliée** laisse fuiter les données d'un profil vers un autre. Parade :
  un test qui énumère les méthodes des DAO personnels et vérifie la présence de
  `profileId` dans leur requête.
- **Migration non testée** = perte de bibliothèque chez l'utilisateur. Parade : test de
  migration Room (`MigrationTestHelper`) 10→11 avec données.
- Le changement de clé primaire casse les `ForeignKey` existantes sur `download_segments` ;
  à vérifier avant écriture.
