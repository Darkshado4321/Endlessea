package dev.endlesssea.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Upsert suspend fun upsertAll(items: List<MediaEntity>)
    @Query("SELECT * FROM media WHERE id = :id") suspend fun byId(id: String): MediaEntity?
    /** Batch title resolution for large history lists ; callers should keep `ids` below SQLite's bind limit. */
    @Query("SELECT * FROM media WHERE id IN (:ids)") suspend fun byIds(ids: List<String>): List<MediaEntity>
    @Query("SELECT * FROM media WHERE titleKey LIKE '%' || :key || '%' LIMIT :limit")
    fun searchLocal(key: String, limit: Int = 50): Flow<List<MediaEntity>>
    @Query("SELECT * FROM media ORDER BY cachedAt DESC LIMIT :limit")
    fun recent(limit: Int = 20): Flow<List<MediaEntity>>

    /**
     * Observe metadata changes as well as library membership, without per-card SQL queries.
     * §profils : la jointure est filtrée, sinon la grille d'un profil afficherait
     * les titres d'un autre.
     */
    @Query(
        "SELECT media.* FROM media INNER JOIN library ON library.mediaId = media.id " +
            "WHERE library.profileId = :profileId ORDER BY library.addedAt DESC",
    )
    fun observeLibraryMedia(profileId: String): Flow<List<MediaEntity>>

    /** §métadonnées-éditées : écrase le titre/affiche perso d'une source téléchargée. */
    @Query("UPDATE media SET customTitle = :title, customCoverUri = :coverUri WHERE id = :id")
    suspend fun setCustomMeta(id: String, title: String?, coverUri: String?)
    @Query("SELECT * FROM media") suspend fun all(): List<MediaEntity>
    /**
     * §balayage-I : variante bornée de [all] pour les écrans (similaires
     * locaux) — le plafond est appliqué par SQLite, pas après avoir chargé
     * toute la table en mémoire. Ordre déterministe (plus récents d'abord).
     */
    @Query("SELECT * FROM media ORDER BY cachedAt DESC LIMIT :limit")
    suspend fun recentBounded(limit: Int): List<MediaEntity>
    /**
     * §balayage-I : candidats de migration de source, bornés. La clé
     * indexée [MediaEntity.titleKey] couvre le cas normal ; les fiches à
     * titre personnalisé sont incluses (leur titre affiché peut différer)
     * et le filtrage exact reste fait en Kotlin par l'appelant.
     */
    @Query(
        "SELECT * FROM media WHERE titleKey = :titleKey OR customTitle IS NOT NULL " +
            "ORDER BY (titleKey = :titleKey) DESC, cachedAt DESC LIMIT :limit",
    )
    suspend fun migrationCandidatesBounded(titleKey: String, limit: Int = 500): List<MediaEntity>
    @Query("DELETE FROM media") suspend fun deleteAll()
}

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM episodes WHERE id = :id") suspend fun byId(id: String): EpisodeEntity?
    @Upsert suspend fun upsertAll(items: List<EpisodeEntity>)
    /** §balayage-I : résolution en lot (évite N requêtes par tick d'écran). */
    @Query("SELECT * FROM episodes WHERE id IN (:ids)") suspend fun byIds(ids: List<String>): List<EpisodeEntity>
    @Query("SELECT * FROM episodes WHERE mediaId = :mediaId ORDER BY season, number")
    fun ofMedia(mediaId: String): Flow<List<EpisodeEntity>>
    @Query("SELECT * FROM episodes") suspend fun all(): List<EpisodeEntity>
    @Query("DELETE FROM episodes") suspend fun deleteAll()
}

@Dao
interface LibraryDao {
    /**
     * §profils — tout ce que l'application affiche ou modifie est filtré par
     * profil. Les variantes `...Everywhere` ne servent qu'à la sauvegarde de
     * l'appareil entier ; leur nom doit rendre un appel depuis un écran suspect.
     */
    @Query("SELECT * FROM library WHERE profileId = :profileId ORDER BY addedAt DESC")
    fun observeAll(profileId: String): Flow<List<LibraryEntity>>
    @Upsert suspend fun upsert(entry: LibraryEntity)
    @Query("DELETE FROM library WHERE profileId = :profileId AND mediaId = :mediaId")
    suspend fun remove(profileId: String, mediaId: String)
    @Query("SELECT * FROM library WHERE profileId = :profileId AND category = :category ORDER BY addedAt DESC")
    fun observeByCategory(profileId: String, category: String): Flow<List<LibraryEntity>>
    @Query("SELECT * FROM library WHERE profileId = :profileId AND favorite = 1 ORDER BY addedAt DESC")
    fun observeFavorites(profileId: String): Flow<List<LibraryEntity>>
    @Query("SELECT EXISTS(SELECT 1 FROM library WHERE profileId = :profileId AND mediaId = :mediaId)")
    suspend fun contains(profileId: String, mediaId: String): Boolean
    @Query("SELECT * FROM library WHERE profileId = :profileId AND mediaId = :mediaId")
    suspend fun byMediaId(profileId: String, mediaId: String): LibraryEntity?
    /** Watchlist §29 : met à jour le statut de suivi d'un titre en bibliothèque. */
    @Query("UPDATE library SET status = :status WHERE profileId = :profileId AND mediaId = :mediaId")
    suspend fun setStatus(profileId: String, mediaId: String, status: String)
    @Query("SELECT * FROM library WHERE profileId = :profileId ORDER BY addedAt DESC")
    suspend fun all(profileId: String): List<LibraryEntity>
    @Query("SELECT * FROM library ORDER BY addedAt DESC")
    suspend fun allEverywhere(): List<LibraryEntity>
    @Upsert suspend fun upsertAll(entries: List<LibraryEntity>)
    @Query("DELETE FROM library WHERE profileId = :profileId") suspend fun deleteAll(profileId: String)
    @Query("DELETE FROM library") suspend fun deleteEverywhere()
}

@Dao
interface WatchHistoryDao {
    /**
     * §profils — reprise, progression et nettoyages sont filtrés par profil.
     * Les variantes `...Everywhere` sont réservées à la sauvegarde de l'appareil.
     */
    @Query("SELECT * FROM watch_history WHERE profileId = :profileId ORDER BY updatedAt DESC")
    fun observeAll(profileId: String): Flow<List<WatchHistoryEntity>>
    @Query("SELECT * FROM watch_history WHERE profileId = :profileId ORDER BY updatedAt DESC")
    suspend fun all(profileId: String): List<WatchHistoryEntity>
    @Query("SELECT * FROM watch_history ORDER BY updatedAt DESC")
    suspend fun allEverywhere(): List<WatchHistoryEntity>
    @Query("DELETE FROM watch_history WHERE profileId = :profileId AND episodeId = :id")
    suspend fun deleteEpisode(profileId: String, id: String)
    @Query("DELETE FROM watch_history WHERE profileId = :profileId AND mediaId = :id")
    suspend fun deleteMedia(profileId: String, id: String)
    @Query(
        "DELETE FROM watch_history WHERE profileId = :profileId AND " +
            "(watched = 1 OR (durationMs > 0 AND positionMs * 1.0 / durationMs >= 0.95))",
    )
    suspend fun deleteCompleted(profileId: String): Int
    @Query("DELETE FROM watch_history WHERE profileId = :profileId AND updatedAt < :before")
    suspend fun deleteOlderThan(profileId: String, before: Long): Int
    @Query("DELETE FROM watch_history WHERE profileId = :profileId") suspend fun deleteAll(profileId: String): Int
    @Query("DELETE FROM watch_history") suspend fun deleteEverywhere(): Int

    @Upsert suspend fun upsert(entry: WatchHistoryEntity)
    @androidx.room.Transaction
    @Upsert suspend fun upsertAll(entries: List<WatchHistoryEntity>)
    @Query("SELECT * FROM watch_history WHERE profileId = :profileId AND episodeId = :id")
    suspend fun byEpisode(profileId: String, id: String): WatchHistoryEntity?
    /** "Continue watching": started, not finished (spec §10). */
    @Query(
        "SELECT * FROM watch_history WHERE profileId = :profileId AND watched = 0 AND positionMs > 0 " +
            "ORDER BY updatedAt DESC LIMIT :limit",
    )
    fun observeContinueWatching(profileId: String, limit: Int = 12): Flow<List<WatchHistoryEntity>>
    /** Progression de fiche : épisodes terminés d'un média (§fiche-immersive). */
    @Query("SELECT COUNT(*) FROM watch_history WHERE profileId = :profileId AND mediaId = :mediaId AND watched = 1")
    suspend fun watchedCount(profileId: String, mediaId: String): Int

    @Query("SELECT * FROM watch_history WHERE profileId = :profileId AND mediaId = :mediaId")
    fun observeForMedia(profileId: String, mediaId: String): Flow<List<WatchHistoryEntity>>

    /**
     * §bibliotheque-statuts (conversation 6) : état de visionnage de TOUTES les
     * fiches en une requête (évite N requêtes pour afficher les onglets
     * « En cours » / « Terminé » d'une grille de plusieurs centaines de titres).
     */
    @Query(
        "SELECT mediaId, " +
            "SUM(CASE WHEN watched = 1 THEN 1 ELSE 0 END) AS watchedCount, " +
            "COUNT(*) AS total FROM watch_history WHERE profileId = :profileId GROUP BY mediaId",
    )
    suspend fun statsAll(profileId: String): List<MediaWatchStat>

    /** Reprendre sur une fiche : dernier épisode commencé non terminé de ce média. */
    @Query(
        "SELECT * FROM watch_history WHERE profileId = :profileId AND mediaId = :mediaId " +
            "AND watched = 0 AND positionMs > 0 ORDER BY updatedAt DESC LIMIT 1",
    )
    suspend fun resumeForMedia(profileId: String, mediaId: String): WatchHistoryEntity?
}

/** État de visionnage d'une fiche (onglets « En cours » / « Terminé »). */
data class MediaWatchStat(val mediaId: String, val watchedCount: Int, val total: Int)

data class DownloadSegmentSnapshot(
    val taskId: String,
    val bytes: Long,
    val doneCount: Long,
    val totalCount: Long,
)

@Dao
interface DownloadsDao {
    @Upsert suspend fun upsert(task: DownloadTaskEntity)
    @Query("UPDATE download_tasks SET status = :status, error = :error, updatedAt = :at WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, error: String? = null, at: Long = System.currentTimeMillis())
    @Query("SELECT * FROM download_tasks ORDER BY priority DESC, createdAt ASC")
    fun observeAllOrdered(): Flow<List<DownloadTaskEntity>>
    @Query("SELECT * FROM download_tasks WHERE profileId = :profileId ORDER BY priority DESC, createdAt ASC")
    fun observeAllOrderedForProfile(profileId: String): Flow<List<DownloadTaskEntity>>
    @Query("DELETE FROM download_tasks WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: String): Int
    @Query("SELECT * FROM download_tasks WHERE status IN ('QUEUED','PROBING','DOWNLOADING','PAUSED')")
    fun observeActive(): Flow<List<DownloadTaskEntity>>
    @Query("SELECT * FROM download_tasks WHERE status IN ('QUEUED','PROBING','DOWNLOADING') ORDER BY priority DESC, createdAt ASC")
    suspend fun schedulable(): List<DownloadTaskEntity>
    @Query("SELECT * FROM download_tasks WHERE status = 'PAUSED' OR status = 'FAILED'")
    suspend fun stalled(): List<DownloadTaskEntity>
    @Query("SELECT * FROM download_tasks WHERE id = :id") suspend fun byId(id: String): DownloadTaskEntity?
    /** Médias ayant au moins un fichier téléchargé (filtre « Sur l'appareil » de la bibliothèque). */
    @Query("SELECT DISTINCT mediaId FROM download_tasks WHERE status = 'COMPLETED' AND mediaId IS NOT NULL")
    suspend fun completedMediaIds(): List<String>
    @Query("SELECT EXISTS(SELECT 1 FROM download_tasks WHERE episodeId = :episodeId AND quality = :quality AND status = 'COMPLETED')")
    suspend fun alreadyDownloaded(episodeId: String, quality: String): Boolean
    @Query("UPDATE download_tasks SET priority = :p WHERE id = :id") suspend fun setPriority(id: String, p: Int)
    /** §nettoyage : noms de fichiers encore utiles (file + pause) — le reste est orphelin. */
    @Query("SELECT fileName FROM download_tasks WHERE status IN ('QUEUED','PROBING','DOWNLOADING','PAUSED')")
    suspend fun activeFileNames(): List<String>
    /** §integrite : mémorise l'empreinte SHA-256 calculée après téléchargement. */
    @Query("UPDATE download_tasks SET sha256 = :hash WHERE id = :id") suspend fun setHash(id: String, hash: String?)
    /** §nettoyage : tâches terminées plus vieilles que:before (purge automatique). */
    @Query("SELECT * FROM download_tasks WHERE status = 'COMPLETED' AND updatedAt < :before")
    suspend fun completedOlderThan(before: Long): List<DownloadTaskEntity>
    /** §hors-ligne : fichiers téléchargés d'un média (fiche « Sur l'appareil »). */
    @Query("SELECT * FROM download_tasks WHERE mediaId = :mediaId AND status = 'COMPLETED'")
    suspend fun completedForMedia(mediaId: String): List<DownloadTaskEntity>

    /**
     * §telecharges-bibliotheque (conversation 7) : TOUS les fichiers terminés,
     * y compris un épisode isolé sans fiche — la bibliothèque les regroupe.
     */
    @Query("SELECT * FROM download_tasks WHERE status = 'COMPLETED' ORDER BY updatedAt DESC")
    fun observeCompleted(): Flow<List<DownloadTaskEntity>>
    /** §deplacer-téléchargement : réoriente une tâche vers un nouveau targetUri (carte SD…). */
    @Query("UPDATE download_tasks SET targetUri = :targetUri, displayPath = :displayPath, updatedAt = :at WHERE id = :id")
    suspend fun setTarget(id: String, targetUri: String, displayPath: String, at: Long = System.currentTimeMillis())
    @Query("UPDATE download_tasks SET url = :url, headersJson = :headersJson, etag = NULL, error = NULL, updatedAt = :at WHERE id = :id")
    suspend fun updateSourceLink(id: String, url: String, headersJson: String, at: Long = System.currentTimeMillis())
    @Query("UPDATE download_tasks SET url = :url, server = :server, quality = :quality, streamType = :streamType, headersJson = :headersJson, etag = NULL, totalBytes = 0, error = NULL, updatedAt = :at WHERE id = :id")
    suspend fun updateSourceAndMetadata(
        id: String,
        url: String,
        server: String,
        quality: String,
        streamType: String,
        headersJson: String,
        at: Long = System.currentTimeMillis(),
    )
    @Query("SELECT * FROM download_tasks WHERE scheduledAtEpochMs IS NOT NULL AND scheduledAtEpochMs <= :now AND status IN ('QUEUED','PAUSED') ORDER BY priority DESC, createdAt ASC")
    suspend fun dueScheduledTasks(now: Long = System.currentTimeMillis()): List<DownloadTaskEntity>
    @Query("SELECT * FROM download_tasks WHERE scheduledAtEpochMs IS NOT NULL AND status = 'PAUSED' ORDER BY scheduledAtEpochMs ASC")
    suspend fun scheduledTasks(): List<DownloadTaskEntity>
    @Query("UPDATE download_tasks SET scheduledAtEpochMs = :triggerAt, status = 'PAUSED', error = 'off_peak_wait', updatedAt = :at WHERE id = :id")
    suspend fun markScheduled(id: String, triggerAt: Long, at: Long = System.currentTimeMillis())
    @Query("UPDATE download_tasks SET scheduledAtEpochMs = NULL, status = 'QUEUED', error = NULL, updatedAt = :at WHERE id = :id")
    suspend fun clearScheduleAndQueue(id: String, at: Long = System.currentTimeMillis())
    @Query("DELETE FROM download_tasks WHERE id = :id") suspend fun delete(id: String)

    @Upsert suspend fun upsertSegments(segments: List<DownloadSegmentEntity>)
    @Query("SELECT * FROM download_segments WHERE taskId = :taskId ORDER BY idx")
    suspend fun segments(taskId: String): List<DownloadSegmentEntity>
    @Query("SELECT * FROM download_segments ORDER BY taskId, idx")
    fun observeAllSegments(): Flow<List<DownloadSegmentEntity>>
    @Query(
        "SELECT taskId, SUM(downloadedBytes) AS bytes, " +
            "SUM(CASE WHEN done = 1 THEN 1 ELSE 0 END) AS doneCount, COUNT(*) AS totalCount " +
            "FROM download_segments GROUP BY taskId",
    )
    fun observeSegmentSnapshots(): Flow<List<DownloadSegmentSnapshot>>
    @Query("UPDATE download_segments SET downloadedBytes = :bytes, done = :done WHERE taskId = :taskId AND idx = :idx")
    suspend fun checkpoint(taskId: String, idx: Int, bytes: Long, done: Boolean)
    @Query("UPDATE download_segments SET downloadedBytes = 0, done = 0 WHERE taskId = :taskId")
    suspend fun resetSegments(taskId: String)
}

/** §megaskip — cache des segments + boutons de saut personnalisés. */
@Dao
interface SkipDao {
    @Query("SELECT * FROM skip_cache WHERE cacheKey = :key")
    suspend fun cached(key: String): SkipCacheEntity?

    @Query("SELECT * FROM skip_cache WHERE mediaKey = :mediaKey AND season = :season AND episode = :episode")
    suspend fun cachedFor(mediaKey: String, season: Int, episode: Int): List<SkipCacheEntity>

    @Upsert suspend fun put(entity: SkipCacheEntity)

    @Query("DELETE FROM skip_cache WHERE fetchedAt < :before")
    suspend fun purgeOlderThan(before: Long)

    @Query("DELETE FROM skip_cache")
    suspend fun clear()

    @Query("SELECT * FROM skip_buttons WHERE profileId = :profileId ORDER BY position, id")
    fun observeButtons(profileId: String): Flow<List<SkipButtonEntity>>

    @Query("SELECT * FROM skip_buttons WHERE profileId = :profileId AND enabled = 1 ORDER BY position, id")
    suspend fun enabledButtons(profileId: String): List<SkipButtonEntity>

    @Upsert suspend fun upsertButton(button: SkipButtonEntity): Long

    /** La suppression vérifie le profil : un identifiant deviné ne suffit pas. */
    @Query("DELETE FROM skip_buttons WHERE id = :id AND profileId = :profileId")
    suspend fun deleteButton(profileId: String, id: Long)

    @Query("SELECT * FROM skip_buttons ORDER BY position, id")
    suspend fun allButtons(): List<SkipButtonEntity>

    @Upsert suspend fun upsertButtons(buttons: List<SkipButtonEntity>)

    @Query("DELETE FROM skip_buttons")
    suspend fun deleteAllButtons()
}

@Dao
interface GenreDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(items: List<GenreEntity>)
    @Upsert suspend fun upsert(genre: GenreEntity)
    @Upsert suspend fun upsertAll(items: List<GenreEntity>)
    @Query("SELECT * FROM genres ORDER BY position") suspend fun all(): List<GenreEntity>
    @Query("SELECT * FROM genres WHERE visible = 1 ORDER BY position") fun observeVisible(): Flow<List<GenreEntity>>
    @Query("SELECT * FROM genres ORDER BY position") fun observeAll(): Flow<List<GenreEntity>>
    @Query("UPDATE genres SET position = :position WHERE id = :id") suspend fun reorder(id: Long, position: Int)
    @Query("UPDATE genres SET name = :name WHERE id = :id") suspend fun rename(id: Long, name: String)
    @Query("UPDATE genres SET visible = :visible WHERE id = :id") suspend fun setVisible(id: Long, visible: Boolean)
    @Query("DELETE FROM genres WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM genres") suspend fun deleteAll()
}

@Dao
interface RepoDao {
    @Upsert suspend fun upsert(repo: RepoEntity)
    @Upsert suspend fun upsertAll(repos: List<RepoEntity>)
    @Query("SELECT * FROM repos ORDER BY addedAt") fun observeAll(): Flow<List<RepoEntity>>
    @Query("SELECT * FROM repos ORDER BY addedAt") suspend fun all(): List<RepoEntity>
    @Query("SELECT * FROM repos WHERE enabled = 1") suspend fun enabled(): List<RepoEntity>
    @Query("UPDATE repos SET enabled = :enabled WHERE url = :url") suspend fun setEnabled(url: String, enabled: Boolean)
    @Query("DELETE FROM repos WHERE url = :url") suspend fun delete(url: String)
    @Query("DELETE FROM repos") suspend fun deleteAll()
}

@Dao
interface ExtensionDao {
    @Upsert suspend fun upsert(extension: ExtensionEntity)
    @Upsert suspend fun upsertAll(extensions: List<ExtensionEntity>)
    @Query("SELECT * FROM extensions ORDER BY name") fun observeInstalled(): Flow<List<ExtensionEntity>>
    @Query("SELECT * FROM extensions ORDER BY name") suspend fun all(): List<ExtensionEntity>
    @Query("SELECT * FROM extensions WHERE status = 'ENABLED'") suspend fun enabled(): List<ExtensionEntity>
    @Query("SELECT * FROM extensions WHERE pkg = :pkg") suspend fun byId(pkg: String): ExtensionEntity?
    @Query("UPDATE extensions SET status = :status WHERE pkg = :pkg") suspend fun setStatus(pkg: String, status: String)
    @Query("UPDATE extensions SET lastError = :error WHERE pkg = :pkg") suspend fun logError(pkg: String, error: String?)
    @Query("DELETE FROM extensions WHERE pkg = :pkg") suspend fun delete(pkg: String)
    @Query("DELETE FROM extensions") suspend fun deleteAll()
}

@Dao
interface SearchHistoryDao {
    /**
     * §profils — toutes les lectures et suppressions « utilisateur » sont
     * filtrées par profil. Les méthodes sans filtre existent uniquement pour la
     * sauvegarde / restauration, qui porte sur l'appareil entier : leur nom le
     * dit (`...Everywhere`) pour qu'un appel depuis un écran saute aux yeux.
     */
    @Query("SELECT * FROM search_history WHERE profileId = :profileId ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(profileId: String, limit: Int = 25): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history WHERE profileId = :profileId ORDER BY timestamp DESC")
    suspend fun all(profileId: String): List<SearchHistoryEntity>

    @Query("SELECT * FROM search_history ORDER BY timestamp DESC")
    suspend fun allEverywhere(): List<SearchHistoryEntity>

    @Upsert
    suspend fun upsert(entry: SearchHistoryEntity)

    @Upsert
    suspend fun upsertAll(entries: List<SearchHistoryEntity>)

    @Query("DELETE FROM search_history WHERE profileId = :profileId AND query = :query")
    suspend fun deleteQuery(profileId: String, query: String)

    @Query("DELETE FROM search_history WHERE profileId = :profileId")
    suspend fun clearAll(profileId: String)

    @Query("DELETE FROM search_history")
    suspend fun clearEverywhere()
}
