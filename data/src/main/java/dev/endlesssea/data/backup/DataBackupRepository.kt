package dev.endlesssea.data.backup

import androidx.room.withTransaction
import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.data.db.EsDatabase
import dev.endlesssea.data.db.ExtensionEntity
import dev.endlesssea.data.db.GenreEntity
import dev.endlesssea.data.db.LibraryEntity
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.data.db.RepoEntity
import dev.endlesssea.data.db.SearchHistoryEntity
import dev.endlesssea.data.db.SkipButtonEntity
import dev.endlesssea.data.db.TrackerLinkEntity
import dev.endlesssea.data.db.WatchHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupExportOptions(
    val includeRepos: Boolean = true,
    val includeExtensions: Boolean = true,
    val includeSkipButtons: Boolean = true,
    val includePreferences: Boolean = true,
    val extensionSettings: Map<String, Map<String, String>> = emptyMap(),
)

data class BackupPreview(
    val version: Int,
    val exportedAtMs: Long,
    val mediaCount: Int,
    val episodeCount: Int,
    val libraryCount: Int,
    val historyCount: Int,
    val genreCount: Int,
    val repoCount: Int,
    val extensionCount: Int,
    val trackerLinkCount: Int,
    val searchHistoryCount: Int,
    val skipButtonCount: Int,
    val prefsCount: Int,
    val sourceLinesOnly: Int = 0,
    val extensionSettingsCount: Int = 0,
    val encrypted: Boolean = false,
) {
    val totalRecords: Int
        get() = libraryCount + historyCount + repoCount + extensionCount +
            trackerLinkCount + genreCount + searchHistoryCount + skipButtonCount + sourceLinesOnly + extensionSettingsCount
}

class DataBackupRepository(
    private val db: EsDatabase,
) {

    companion object {
        const val CURRENT_VERSION = 2
        const val FORMAT_TAG = "endless_sea_backup"
        const val MAX_BACKUP_BYTES = 20L * 1024L * 1024L
    }

    suspend fun exportJson(
        portablePrefs: Map<String, Any?> = emptyMap(),
        options: BackupExportOptions = BackupExportOptions(),
        password: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val media = db.mediaDao().all()
        val episodes = db.episodeDao().all()
        val library = db.libraryDao().allEverywhere()
        val history = db.watchHistoryDao().allEverywhere()
        val genres = db.genreDao().all()
        val repos = if (options.includeRepos) db.repoDao().all() else emptyList()
        val extensions = if (options.includeExtensions) db.extensionDao().all() else emptyList()
        val trackerLinks = db.trackerDao().allLinks()
        val searchHistory = db.searchHistoryDao().allEverywhere()
        val skipButtons = if (options.includeSkipButtons) db.skipDao().allButtons() else emptyList()

        val root = JSONObject().apply {
            put("format", FORMAT_TAG)
            put("version", CURRENT_VERSION)
            put("exportedAtMs", System.currentTimeMillis())
            put("media", JSONArray(media.map(::mediaToJson)))
            put("episodes", JSONArray(episodes.map(::episodeToJson)))
            put("library", JSONArray(library.map(::libraryToJson)))
            put("watchHistory", JSONArray(history.map(::historyToJson)))
            put("genres", JSONArray(genres.map(::genreToJson)))
            put("repos", JSONArray(repos.map(::repoToJson)))
            put("extensions", JSONArray(extensions.map(::extensionToJson)))
            if (options.includeExtensions && options.extensionSettings.isNotEmpty()) {
                put("extensionSettings", encodeExtensionSettings(options.extensionSettings))
            }
            put("trackerLinks", JSONArray(trackerLinks.map(::trackerLinkToJson)))
            put("searchHistory", JSONArray(searchHistory.map(::searchToJson)))
            put("skipButtons", JSONArray(skipButtons.map(::skipButtonToJson)))
            put("preferences", if (options.includePreferences) encodePrefs(portablePrefs) else JSONObject())
        }
        val plain = root.toString(2)
        val pwd = password?.trim()?.takeIf { it.isNotEmpty() }
        if (pwd != null) PortableBackupCrypto.encryptJson(plain, pwd) else plain
    }

    fun inspectBackup(rawInput: String, password: String? = null): Result<BackupPreview> = runCatching {
        val trimmed = rawInput.trim()
        require(trimmed.isNotEmpty()) { "Fichier vide" }
        require(trimmed.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
            "Sauvegarde trop volumineuse (> 20 Mio)"
        }
        if (trimmed.startsWith("{")) {
            val wasEncrypted = PortableBackupCrypto.isEncryptedEnvelope(trimmed)
            val resolvedJson = if (wasEncrypted) {
                PortableBackupCrypto.decryptJson(trimmed, password)
            } else {
                trimmed
            }
            val root = JSONObject(resolvedJson)
            val parsed = parseJsonBundle(root)
            parsed.preview.copy(encrypted = wasEncrypted)
        } else {
            val urls = parsePlainRepoLines(trimmed)
            require(urls.isNotEmpty()) { "Aucune sauvegarde JSON ni adresse source valide trouvée" }
            BackupPreview(
                version = 1,
                exportedAtMs = 0L,
                mediaCount = 0,
                episodeCount = 0,
                libraryCount = 0,
                historyCount = 0,
                genreCount = 0,
                repoCount = urls.size,
                extensionCount = 0,
                trackerLinkCount = 0,
                searchHistoryCount = 0,
                skipButtonCount = 0,
                prefsCount = 0,
                sourceLinesOnly = urls.size,
            )
        }
    }

    suspend fun restore(
        rawInput: String,
        merge: Boolean,
        password: String? = null,
        onRestoreExtensionSettings: (settings: Map<String, Map<String, String>>, merge: Boolean) -> Unit = { _, _ -> },
        onRestorePrefs: (values: Map<String, Any?>, merge: Boolean) -> Unit = { _, _ -> },
    ): Result<BackupPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawInput.trim()
            require(trimmed.isNotEmpty()) { "Fichier vide" }
            require(trimmed.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
                "Sauvegarde trop volumineuse (> 20 Mio)"
            }
            if (!trimmed.startsWith("{")) {
                val urls = parsePlainRepoLines(trimmed)
                require(urls.isNotEmpty()) { "Aucune sauvegarde JSON ni adresse source valide trouvée" }
                val entities = urls.map { url ->
                    RepoEntity(
                        url = url,
                        name = url.substringAfter("://").substringBefore('/').ifBlank { url },
                        enabled = true,
                    )
                }
                db.withTransaction {
                    if (!merge) db.repoDao().deleteAll()
                    db.repoDao().upsertAll(entities)
                }
                return@runCatching BackupPreview(
                    version = 1,
                    exportedAtMs = 0L,
                    mediaCount = 0,
                    episodeCount = 0,
                    libraryCount = 0,
                    historyCount = 0,
                    genreCount = 0,
                    repoCount = entities.size,
                    extensionCount = 0,
                    trackerLinkCount = 0,
                    searchHistoryCount = 0,
                    skipButtonCount = 0,
                    prefsCount = 0,
                    sourceLinesOnly = entities.size,
                )
            }

            val wasEncrypted = PortableBackupCrypto.isEncryptedEnvelope(trimmed)
            val resolvedJson = if (wasEncrypted) {
                PortableBackupCrypto.decryptJson(trimmed, password)
            } else {
                trimmed
            }
            val root = JSONObject(resolvedJson)
            val bundle = parseJsonBundle(root)

            db.withTransaction {
                if (!merge) {
                    db.episodeDao().deleteAll()
                    db.mediaDao().deleteAll()
                    db.libraryDao().deleteEverywhere()
                    db.watchHistoryDao().deleteEverywhere()
                    db.genreDao().deleteAll()
                    db.repoDao().deleteAll()
                    db.extensionDao().deleteAll()
                    db.trackerDao().deleteAllLinks()
                    db.searchHistoryDao().clearEverywhere()
                    db.skipDao().deleteAllButtons()

                    if (bundle.media.isNotEmpty()) {
                        db.mediaDao().upsertAll(bundle.media)
                    }
                    if (bundle.episodes.isNotEmpty()) {
                        val knownMediaIds = db.mediaDao().all().mapTo(hashSetOf()) { it.id }
                        val validEpisodes = bundle.episodes.filter { it.mediaId in knownMediaIds }
                        if (validEpisodes.isNotEmpty()) db.episodeDao().upsertAll(validEpisodes)
                    }
                    if (bundle.library.isNotEmpty()) db.libraryDao().upsertAll(bundle.library)
                    if (bundle.watchHistory.isNotEmpty()) db.watchHistoryDao().upsertAll(bundle.watchHistory)
                    if (bundle.trackerLinks.isNotEmpty()) db.trackerDao().upsertLinks(bundle.trackerLinks)
                } else {
                    val plan = CrossSourceBackupMerger.plan(
                        existingMedia = db.mediaDao().all(),
                        existingLibrary = db.libraryDao().allEverywhere(),
                        existingHistory = db.watchHistoryDao().allEverywhere(),
                        existingLinks = db.trackerDao().allLinks(),
                        incomingMedia = bundle.media,
                        incomingEpisodes = bundle.episodes,
                        incomingLibrary = bundle.library,
                        incomingHistory = bundle.watchHistory,
                        incomingLinks = bundle.trackerLinks,
                    )
                    if (plan.mergedMedia.isNotEmpty()) {
                        db.mediaDao().upsertAll(plan.mergedMedia)
                    }
                    if (plan.mergedEpisodes.isNotEmpty()) {
                        val knownMediaIds = db.mediaDao().all().mapTo(hashSetOf()) { it.id }
                        val validEpisodes = plan.mergedEpisodes.filter { it.mediaId in knownMediaIds }
                        if (validEpisodes.isNotEmpty()) db.episodeDao().upsertAll(validEpisodes)
                    }
                    if (plan.mergedLibrary.isNotEmpty()) {
                        db.libraryDao().upsertAll(plan.mergedLibrary)
                    }
                    if (plan.mergedHistory.isNotEmpty()) {
                        db.watchHistoryDao().upsertAll(plan.mergedHistory)
                    }
                    if (plan.mergedTrackerLinks.isNotEmpty()) {
                        db.trackerDao().upsertLinks(plan.mergedTrackerLinks)
                    }
                }

                if (bundle.genres.isNotEmpty()) {
                    val normalizedGenres = if (merge) {
                        val existingNames = db.genreDao().all().map { it.name.lowercase() }.toSet()
                        bundle.genres.filter { it.name.lowercase() !in existingNames }.map { it.copy(id = 0L) }
                    } else {
                        bundle.genres
                    }
                    if (normalizedGenres.isNotEmpty()) db.genreDao().upsertAll(normalizedGenres)
                } else if (!merge) {
                    db.genreDao().insertAll(EsDatabase.SEED_GENRES)
                }

                if (bundle.repos.isNotEmpty()) {
                    db.repoDao().upsertAll(bundle.repos)
                }

                if (bundle.extensions.isNotEmpty()) {
                    db.extensionDao().upsertAll(bundle.extensions)
                }

                if (bundle.searchHistory.isNotEmpty()) {
                    db.searchHistoryDao().upsertAll(bundle.searchHistory)
                }

                if (bundle.skipButtons.isNotEmpty()) {
                    val buttons = if (merge) {
                        val existingLabels = db.skipDao().allButtons().map { it.label.lowercase() }.toSet()
                        bundle.skipButtons.filter { it.label.lowercase() !in existingLabels }.map { it.copy(id = 0L) }
                    } else {
                        bundle.skipButtons
                    }
                    if (buttons.isNotEmpty()) db.skipDao().upsertButtons(buttons)
                }
            }

            if (bundle.extensionSettings.isNotEmpty()) {
                onRestoreExtensionSettings(bundle.extensionSettings, merge)
            }
            if (bundle.prefs.isNotEmpty() || !merge) {
                onRestorePrefs(bundle.prefs, merge)
            }

            bundle.preview.copy(encrypted = wasEncrypted)
        }
    }

    private data class ParsedBundle(
        val preview: BackupPreview,
        val media: List<MediaEntity>,
        val episodes: List<EpisodeEntity>,
        val library: List<LibraryEntity>,
        val watchHistory: List<WatchHistoryEntity>,
        val genres: List<GenreEntity>,
        val repos: List<RepoEntity>,
        val extensions: List<ExtensionEntity>,
        val extensionSettings: Map<String, Map<String, String>>,
        val trackerLinks: List<TrackerLinkEntity>,
        val searchHistory: List<SearchHistoryEntity>,
        val skipButtons: List<SkipButtonEntity>,
        val prefs: Map<String, Any?>,
    )

    private fun parseJsonBundle(root: JSONObject): ParsedBundle {
        val hasKnownSection = listOf(
            "format", "media", "episodes", "library", "watchHistory", "watch_history",
            "history", "genres", "repos", "extensions", "extensionSettings", "trackerLinks", "tracker_links",
            "searchHistory", "skipButtons", "preferences", "prefs",
        ).any { root.has(it) }
        require(hasKnownSection) { "Format JSON non reconnu comme sauvegarde Endless Sea" }

        val media = arrayOrEmpty(root, "media").mapNotNull(::jsonToMedia)
        val episodes = arrayOrEmpty(root, "episodes").mapNotNull(::jsonToEpisode)
        val library = arrayOrEmpty(root, "library").mapNotNull(::jsonToLibrary)
        val history = (arrayOrEmpty(root, "watchHistory") +
            arrayOrEmpty(root, "watch_history") +
            arrayOrEmpty(root, "history")).mapNotNull(::jsonToHistory).distinctBy { it.episodeId }
        val genres = arrayOrEmpty(root, "genres").mapNotNull(::jsonToGenre)
        val repos = arrayOrEmpty(root, "repos").mapNotNull(::jsonToRepo)
        val extensions = arrayOrEmpty(root, "extensions").mapNotNull(::jsonToExtension)
        val extSettings = decodeExtensionSettings(root.optJSONObject("extensionSettings"))
        val trackerLinks = (arrayOrEmpty(root, "trackerLinks") + arrayOrEmpty(root, "tracker_links"))
            .mapNotNull(::jsonToTrackerLink)
        val searchHistory = (arrayOrEmpty(root, "searchHistory") + arrayOrEmpty(root, "search_history"))
            .mapNotNull(::jsonToSearchHistory)
        val skipButtons = (arrayOrEmpty(root, "skipButtons") + arrayOrEmpty(root, "skip_buttons"))
            .mapNotNull(::jsonToSkipButton)
        val prefsObj = root.optJSONObject("preferences") ?: root.optJSONObject("prefs")
        val prefs = decodePrefs(prefsObj)

        val preview = BackupPreview(
            version = root.optInt("version", 1),
            exportedAtMs = root.optLong("exportedAtMs", root.optLong("exported_at", 0L)),
            mediaCount = media.size,
            episodeCount = episodes.size,
            libraryCount = library.size,
            historyCount = history.size,
            genreCount = genres.size,
            repoCount = repos.size,
            extensionCount = extensions.size,
            trackerLinkCount = trackerLinks.size,
            searchHistoryCount = searchHistory.size,
            skipButtonCount = skipButtons.size,
            prefsCount = prefs.size,
            extensionSettingsCount = extSettings.values.sumOf { it.size },
        )
        return ParsedBundle(
            preview = preview,
            media = media,
            episodes = episodes,
            library = library,
            watchHistory = history,
            genres = genres,
            repos = repos,
            extensions = extensions,
            extensionSettings = extSettings,
            trackerLinks = trackerLinks,
            searchHistory = searchHistory,
            skipButtons = skipButtons,
            prefs = prefs,
        )
    }

    private fun parsePlainRepoLines(raw: String): List<String> =
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()
            .toList()

    private fun arrayOrEmpty(obj: JSONObject, key: String): List<JSONObject> {
        val arr = obj.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    private fun mediaToJson(e: MediaEntity) = JSONObject().apply {
        put("id", e.id)
        put("extensionId", e.extensionId)
        put("type", e.type)
        put("title", e.title)
        put("titleKey", e.titleKey)
        put("altTitlesJson", e.altTitlesJson)
        put("synopsis", e.synopsis)
        put("posterUrl", e.posterUrl)
        put("bannerUrl", e.bannerUrl)
        put("year", e.year)
        put("status", e.status)
        put("rating", e.rating)
        put("genresJson", e.genresJson)
        put("languagesJson", e.languagesJson)
        put("studiosJson", e.studiosJson)
        put("episodeCount", e.episodeCount)
        put("durationMin", e.durationMin)
        put("externalIdsJson", e.externalIdsJson)
        put("customTitle", e.customTitle)
        put("customCoverUri", e.customCoverUri)
        put("cachedAt", e.cachedAt)
    }

    private fun jsonToMedia(o: JSONObject): MediaEntity? {
        val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
        val title = o.optString("title").takeIf { it.isNotBlank() } ?: return null
        return MediaEntity(
            id = id,
            extensionId = o.optString("extensionId", id.substringBefore(':', "")),
            type = o.optString("type", "ANIME"),
            title = title,
            titleKey = o.optString("titleKey", title.lowercase()),
            altTitlesJson = o.optString("altTitlesJson", "[]"),
            synopsis = o.optNullableString("synopsis"),
            posterUrl = o.optNullableString("posterUrl"),
            bannerUrl = o.optNullableString("bannerUrl"),
            year = if (o.has("year") && !o.isNull("year")) o.optInt("year") else null,
            status = o.optNullableString("status"),
            rating = if (o.has("rating") && !o.isNull("rating")) o.optDouble("rating") else null,
            genresJson = o.optString("genresJson", "[]"),
            languagesJson = o.optString("languagesJson", "[]"),
            studiosJson = o.optString("studiosJson", "[]"),
            episodeCount = if (o.has("episodeCount") && !o.isNull("episodeCount")) o.optInt("episodeCount") else null,
            durationMin = if (o.has("durationMin") && !o.isNull("durationMin")) o.optInt("durationMin") else null,
            externalIdsJson = o.optString("externalIdsJson", "{}"),
            customTitle = o.optNullableString("customTitle"),
            customCoverUri = o.optNullableString("customCoverUri"),
            cachedAt = o.optLong("cachedAt", System.currentTimeMillis()),
        )
    }

    private fun episodeToJson(e: EpisodeEntity) = JSONObject().apply {
        put("id", e.id)
        put("mediaId", e.mediaId)
        put("season", e.season)
        put("number", e.number.toDouble())
        put("title", e.title)
        put("thumbnailUrl", e.thumbnailUrl)
        put("durationMs", e.durationMs)
        put("airDate", e.airDate)
        put("data", e.data)
    }

    private fun jsonToEpisode(o: JSONObject): EpisodeEntity? {
        val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
        val mediaId = o.optString("mediaId").takeIf { it.isNotBlank() } ?: return null
        return EpisodeEntity(
            id = id,
            mediaId = mediaId,
            season = if (o.has("season") && !o.isNull("season")) o.optInt("season") else null,
            number = o.optDouble("number", 1.0).toFloat(),
            title = o.optNullableString("title"),
            thumbnailUrl = o.optNullableString("thumbnailUrl"),
            durationMs = if (o.has("durationMs") && !o.isNull("durationMs")) o.optLong("durationMs") else null,
            airDate = o.optNullableString("airDate"),
            data = o.optString("data", ""),
        )
    }

    private fun libraryToJson(e: LibraryEntity) = JSONObject().apply {
        put("mediaId", e.mediaId)
        put("category", e.category)
        put("favorite", e.favorite)
        put("addedAt", e.addedAt)
        put("customGenresJson", e.customGenresJson)
        put("sortOverride", e.sortOverride)
        put("status", e.status)
        // §profils : conserver le propriétaire, sinon une restauration verserait
        // la bibliothèque de tous les profils dans le profil par défaut.
        put("profileId", e.profileId)
    }

    private fun jsonToLibrary(o: JSONObject): LibraryEntity? {
        val mediaId = o.optString("mediaId").takeIf { it.isNotBlank() } ?: return null
        return LibraryEntity(
            mediaId = mediaId,
            category = o.optString("category", "ANIME"),
            favorite = o.optBoolean("favorite", false),
            addedAt = o.optLong("addedAt", System.currentTimeMillis()),
            customGenresJson = o.optNullableString("customGenresJson"),
            sortOverride = o.optNullableString("sortOverride"),
            status = o.optString("status", "NONE"),
            // Sauvegarde antérieure aux profils : tout revient au profil par défaut.
            profileId = o.optString("profileId").takeIf { it.isNotBlank() } ?: "default",
        )
    }

    private fun historyToJson(e: WatchHistoryEntity) = JSONObject().apply {
        put("episodeId", e.episodeId)
        put("mediaId", e.mediaId)
        put("positionMs", e.positionMs)
        put("durationMs", e.durationMs)
        put("watched", e.watched)
        put("updatedAt", e.updatedAt)
        put("profileId", e.profileId)
    }

    private fun jsonToHistory(o: JSONObject): WatchHistoryEntity? {
        val episodeId = o.optString("episodeId").takeIf { it.isNotBlank() } ?: return null
        val mediaId = o.optString("mediaId").takeIf { it.isNotBlank() } ?: return null
        return WatchHistoryEntity(
            episodeId = episodeId,
            mediaId = mediaId,
            positionMs = o.optLong("positionMs", 0L),
            durationMs = o.optLong("durationMs", 0L),
            watched = o.optBoolean("watched", false),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            profileId = o.optString("profileId").takeIf { it.isNotBlank() } ?: "default",
        )
    }

    private fun genreToJson(e: GenreEntity) = JSONObject().apply {
        put("id", e.id)
        put("name", e.name)
        put("visible", e.visible)
        put("position", e.position)
        put("builtin", e.builtin)
    }

    private fun jsonToGenre(o: JSONObject): GenreEntity? {
        val name = o.optString("name").takeIf { it.isNotBlank() } ?: return null
        return GenreEntity(
            id = o.optLong("id", 0L),
            name = name,
            visible = o.optBoolean("visible", true),
            position = o.optInt("position", 0),
            builtin = o.optBoolean("builtin", false),
        )
    }

    private fun repoToJson(e: RepoEntity) = JSONObject().apply {
        put("url", e.url)
        put("name", e.name)
        put("enabled", e.enabled)
        put("addedAt", e.addedAt)
        put("lastSyncAt", e.lastSyncAt)
        put("etag", e.etag)
    }

    private fun jsonToRepo(o: JSONObject): RepoEntity? {
        val url = o.optString("url").takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?: return null
        return RepoEntity(
            url = url,
            name = o.optString("name", url),
            enabled = o.optBoolean("enabled", true),
            addedAt = o.optLong("addedAt", System.currentTimeMillis()),
            lastSyncAt = o.optLong("lastSyncAt", 0L),
            etag = o.optNullableString("etag"),
        )
    }

    private fun extensionToJson(e: ExtensionEntity) = JSONObject().apply {
        put("pkg", e.pkg)
        put("name", e.name)
        put("version", e.version)
        put("versionName", e.versionName)
        put("apiVersion", e.apiVersion)
        put("author", e.author)
        put("descriptionJson", e.descriptionJson)
        put("languagesJson", e.languagesJson)
        put("typesJson", e.typesJson)
        put("capabilitiesJson", e.capabilitiesJson)
        put("repoUrl", e.repoUrl)
        put("iconUrl", e.iconUrl)
        put("status", e.status)
        put("trust", e.trust)
        put("permissionsJson", e.permissionsJson)
        put("certSha256", e.certSha256)
        put("packageSha256", e.packageSha256)
        put("installedAt", e.installedAt)
        put("lastUsedAt", e.lastUsedAt)
        put("lastError", e.lastError)
    }

    private fun jsonToExtension(o: JSONObject): ExtensionEntity? {
        val pkg = o.optString("pkg").takeIf { it.isNotBlank() } ?: return null
        return ExtensionEntity(
            pkg = pkg,
            name = o.optString("name", pkg),
            version = o.optInt("version", 1),
            versionName = o.optString("versionName", "1.0.0"),
            apiVersion = o.optInt("apiVersion", 1),
            author = o.optString("author", ""),
            descriptionJson = o.optString("descriptionJson", "{}"),
            languagesJson = o.optString("languagesJson", "[]"),
            typesJson = o.optString("typesJson", "[]"),
            capabilitiesJson = o.optString("capabilitiesJson", "{}"),
            repoUrl = o.optNullableString("repoUrl"),
            iconUrl = o.optNullableString("iconUrl"),
            status = o.optString("status", "ENABLED"),
            trust = o.optString("trust", "USER_INSTALLED"),
            permissionsJson = o.optString("permissionsJson", "[]"),
            certSha256 = o.optNullableString("certSha256"),
            packageSha256 = o.optString("packageSha256", ""),
            installedAt = o.optLong("installedAt", System.currentTimeMillis()),
            lastUsedAt = o.optLong("lastUsedAt", 0L),
            lastError = o.optNullableString("lastError"),
        )
    }

    private fun trackerLinkToJson(e: TrackerLinkEntity) = JSONObject().apply {
        put("mediaId", e.mediaId)
        put("service", e.service)
        put("remoteId", e.remoteId)
        put("title", e.title)
        put("totalEpisodes", e.totalEpisodes)
        put("progress", e.progress)
        put("status", e.status)
        put("lastEpisodeId", e.lastEpisodeId)
        put("pendingSync", e.pendingSync)
        put("autoMatchEpisodes", e.autoMatchEpisodes)
        put("autoMatchSeason", e.autoMatchSeason)
        put("updatedAt", e.updatedAt)
    }

    private fun jsonToTrackerLink(o: JSONObject): TrackerLinkEntity? {
        val mediaId = o.optString("mediaId").takeIf { it.isNotBlank() } ?: return null
        val service = o.optString("service").takeIf { it.isNotBlank() } ?: return null
        val remoteId = o.optString("remoteId").takeIf { it.isNotBlank() } ?: return null
        return TrackerLinkEntity(
            mediaId = mediaId,
            service = service,
            remoteId = remoteId,
            title = o.optString("title", ""),
            totalEpisodes = o.optInt("totalEpisodes", 0),
            progress = o.optInt("progress", 0),
            status = o.optString("status", "PLANNING"),
            lastEpisodeId = o.optString("lastEpisodeId", ""),
            pendingSync = o.optBoolean("pendingSync", false),
            autoMatchEpisodes = o.optBoolean("autoMatchEpisodes", false),
            autoMatchSeason = if (o.has("autoMatchSeason") && !o.isNull("autoMatchSeason")) o.optInt("autoMatchSeason") else null,
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun searchToJson(e: SearchHistoryEntity) = JSONObject().apply {
        put("query", e.query)
        put("timestamp", e.timestamp)
        // §profils : sans cette clé, une restauration reverserait l'historique de
        // tous les profils dans le profil par défaut.
        put("profileId", e.profileId)
    }

    private fun jsonToSearchHistory(o: JSONObject): SearchHistoryEntity? {
        val q = o.optString("query").takeIf { it.isNotBlank() } ?: return null
        return SearchHistoryEntity(
            query = q,
            timestamp = o.optLong("timestamp", System.currentTimeMillis()),
            // Sauvegarde antérieure aux profils : tout appartient au profil par défaut.
            profileId = o.optString("profileId").takeIf { it.isNotBlank() } ?: "default",
        )
    }

    private fun skipButtonToJson(e: SkipButtonEntity) = JSONObject().apply {
        put("id", e.id)
        put("label", e.label)
        put("seconds", e.seconds)
        put("position", e.position)
        put("enabled", e.enabled)
        put("profileId", e.profileId)
    }

    private fun jsonToSkipButton(o: JSONObject): SkipButtonEntity? {
        val label = o.optString("label").takeIf { it.isNotBlank() } ?: return null
        return SkipButtonEntity(
            id = o.optLong("id", 0L),
            label = label,
            seconds = o.optInt("seconds", 85).coerceIn(1, 3600),
            position = o.optInt("position", 0),
            enabled = o.optBoolean("enabled", true),
            profileId = o.optString("profileId").takeIf { it.isNotBlank() } ?: "default",
        )
    }

    private fun encodePrefs(prefs: Map<String, Any?>): JSONObject {
        val out = JSONObject()
        prefs.forEach { (k, v) ->
            val wrapped = when (v) {
                is Boolean -> JSONObject().put("t", "bool").put("v", v)
                is Int -> JSONObject().put("t", "int").put("v", v)
                is Long -> JSONObject().put("t", "long").put("v", v)
                is Float -> JSONObject().put("t", "float").put("v", v.toDouble())
                is Double -> JSONObject().put("t", "float").put("v", v)
                is String -> JSONObject().put("t", "str").put("v", v)
                is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.filterIsInstance<String>()))
                else -> null
            }
            if (wrapped != null) out.put(k, wrapped)
        }
        return out
    }

    private fun decodePrefs(obj: JSONObject?): Map<String, Any?> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val raw = obj.opt(k)
            if (raw is JSONObject && raw.has("t")) {
                when (raw.optString("t")) {
                    "bool" -> out[k] = raw.optBoolean("v")
                    "int" -> out[k] = raw.optInt("v")
                    "long" -> out[k] = raw.optLong("v")
                    "float" -> out[k] = raw.optDouble("v").toFloat()
                    "str" -> out[k] = raw.optString("v")
                    "set" -> {
                        val arr = raw.optJSONArray("v") ?: JSONArray()
                        out[k] = (0 until arr.length()).mapNotNull { arr.optString(it) }.toSet()
                    }
                }
            } else {
                when (raw) {
                    is Boolean, is Int, is Long, is String -> out[k] = raw
                    is Double -> out[k] = raw.toFloat()
                    is JSONArray -> out[k] = (0 until raw.length()).mapNotNull { raw.optString(it) }.toSet()
                }
            }
        }
        return out
    }

    private fun encodeExtensionSettings(settings: Map<String, Map<String, String>>): JSONObject {
        val out = JSONObject()
        settings.forEach { (pkg, entries) ->
            val obj = JSONObject()
            entries.forEach { (k, v) -> obj.put(k, v) }
            if (obj.length() > 0) out.put(pkg, obj)
        }
        return out
    }

    private fun decodeExtensionSettings(obj: JSONObject?): Map<String, Map<String, String>> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, Map<String, String>>()
        val pkgKeys = obj.keys()
        while (pkgKeys.hasNext()) {
            val pkg = pkgKeys.next()
            val entryObj = obj.optJSONObject(pkg) ?: continue
            val map = linkedMapOf<String, String>()
            val entryKeys = entryObj.keys()
            while (entryKeys.hasNext()) {
                val k = entryKeys.next()
                map[k] = entryObj.optString(k, "")
            }
            if (map.isNotEmpty()) out[pkg] = map
        }
        return out
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
}
