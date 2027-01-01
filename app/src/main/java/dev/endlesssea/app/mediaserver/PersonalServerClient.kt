package dev.endlesssea.app.mediaserver

import android.content.Context
import dev.endlesssea.app.security.SecureTokenVault
import dev.endlesssea.core.net.EsNet
import dev.endlesssea.core.net.OfflinePolicy
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * §tranche15-E — client réel du serveur personnel connecté par
 * l'utilisateur (protocole type Jellyfin, reconstruit, aucun code repris).
 *
 * Avant : seuls l'adresse et la clé étaient testés, la lecture n'était
 * « pas encore branchée » — exactement le squelette refusé. Ici la
 * chaîne complète : connexion (identifiant/mot de passe, ou clé API),
 * bibliothèques, titres, saisons/épisodes, fiche, flux (direct puis
 * transcodé en repli), sous-titres externes du serveur, reprise depuis
 * la progression du serveur, rapports de lecture vers ce seul serveur.
 *
 * Aucun serveur par défaut, aucun contenu embarqué : sans adresse
 * saisie par l'utilisateur, rien ne part. Hors-ligne strict : hôte
 * domestique autorisé, hôte public refusé avec message clair (politique
 * existante). Le jeton de session vit au coffre ; le mot de passe n'est
 * jamais stocké. Les anciennes clés `jellyfin_url`/`jellyfin_key` sont
 * relues telles quelles (données préservées).
 */
class PersonalServerClient(private val context: Context) {

    data class Session(
        val baseUrl: String,
        val userId: String,
        val userName: String,
        val serverName: String,
    )

    data class Library(val id: String, val name: String, val collectionType: String)

    data class Item(
        val id: String,
        val title: String,
        val type: String,
        val year: Int?,
        val overview: String,
        val posterUrl: String?,
        val backdropUrl: String?,
        val runtimeMs: Long,
        val positionMs: Long,
        val played: Boolean,
        val seriesName: String?,
        val seasonNumber: Int?,
        val episodeNumber: Int?,
        val childCount: Int?,
        val genres: List<String>,
        val communityRating: Double?,
    ) {
        val isPlayable: Boolean get() = type == "Movie" || type == "Episode" || type == "Video"
        val isContainer: Boolean
            get() = type == "Series" || type == "Season" || type == "BoxSet" ||
                type == "CollectionFolder" || type == "Folder"
        val progressFraction: Float
            get() = PersonalServerLogic.progressFraction(positionMs, runtimeMs)
        val resumeMs: Long
            get() = PersonalServerLogic.sanitizeResumeMs(positionMs, runtimeMs)
    }

    class ServerException(message: String) : Exception(message)

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val legacyPrefs =
        context.getSharedPreferences(dev.endlesssea.app.PrefsFiles.FILE, Context.MODE_PRIVATE)
    private val vault = SecureTokenVault(context.applicationContext ?: context)

    /** Adresse saisie (clé historique), normalisée, ou null. */
    fun configuredBaseUrl(): String? =
        PersonalServerLogic.normalizeServerUrl(
            legacyPrefs.getString("jellyfin_url", "").orEmpty(),
        )?.baseUrl

    fun configuredApiKey(): String = legacyPrefs.getString("jellyfin_key", "").orEmpty()

    fun session(): Session? {
        val base = configuredBaseUrl() ?: return null
        val userId = prefs.getString("user_id", "").orEmpty()
        if (userId.isBlank() || token().isBlank()) return null
        return Session(
            baseUrl = base,
            userId = userId,
            userName = prefs.getString("user_name", "").orEmpty(),
            serverName = prefs.getString("server_name", "").orEmpty(),
        )
    }

    private fun token(): String =
        vault.decrypt(prefs.getString("token_vault", null)).orEmpty()
            .ifBlank { configuredApiKey() }

    /** En-tête pour les affiches du serveur (jamais le jeton dans l'URL). */
    fun authHeader(): String = PersonalServerLogic.authorizationHeader(
        "EndlessSea", "Android", DEVICE_ID, "2.0.29", token(),
    )

    fun disconnect() {
        prefs.edit().remove("user_id").remove("user_name")
            .remove("server_name").remove("token_vault").apply()
    }

    // ------------------------------------------------------------ connexion

    /**
     * Connecte au serveur saisi. Avec identifiant : authentification par
     * nom (mot de passe utilisé une fois, jamais stocké). Sans
     * identifiant mais avec clé API : la clé sert de jeton et
     * l'utilisateur est résolu via la liste des utilisateurs du serveur
     * (clé d'administration) — si plusieurs, le premier actif est pris
     * et son nom affiché, jamais en silence.
     */
    fun connect(username: String, password: String): Session {
        val base = configuredBaseUrl()
            ?: throw ServerException("Adresse du serveur illisible ou absente.")
        val info = getJson(PersonalServerLogic.Endpoints.publicInfo(base), tokenOverride = "")
        val serverName = info.optString("ServerName").ifBlank { "Serveur personnel" }
        val apiKey = configuredApiKey()
        val session = if (username.isNotBlank()) {
            val body = JSONObject()
                .put("Username", username.trim())
                .put("Pw", password)
                .toString()
            val auth = postJson(
                PersonalServerLogic.Endpoints.authenticateByName(base), body,
                tokenOverride = "",
            )
            val accessToken = auth.optString("AccessToken")
            val user = auth.optJSONObject("User")
                ?: throw ServerException("Réponse du serveur sans utilisateur.")
            if (accessToken.isBlank()) {
                throw ServerException("Le serveur n'a pas renvoyé de jeton de session.")
            }
            storeSession(base, user.optString("Id"), user.optString("Name"), serverName, accessToken)
        } else if (apiKey.isNotBlank()) {
            val users = getJsonArray("$base/Users", tokenOverride = apiKey)
            var chosen: JSONObject? = null
            for (i in 0 until users.length()) {
                val user = users.optJSONObject(i) ?: continue
                val disabled = user.optJSONObject("Policy")?.optBoolean("IsDisabled") == true
                if (!disabled) {
                    chosen = user
                    break
                }
            }
            val user = chosen ?: throw ServerException(
                "Clé acceptée mais aucun utilisateur actif lisible : " +
                    "connectez-vous avec votre identifiant et mot de passe.",
            )
            storeSession(base, user.optString("Id"), user.optString("Name"), serverName, apiKey)
        } else {
            throw ServerException(
                "Renseignez votre identifiant et mot de passe du serveur, ou une clé API.",
            )
        }
        return session
    }

    private fun storeSession(
        base: String,
        userId: String,
        userName: String,
        serverName: String,
        accessToken: String,
    ): Session {
        if (userId.isBlank()) throw ServerException("Utilisateur du serveur sans identifiant.")
        prefs.edit()
            .putString("user_id", userId)
            .putString("user_name", userName)
            .putString("server_name", serverName)
            .putString("token_vault", vault.encrypt(accessToken))
            .apply()
        return Session(base, userId, userName, serverName)
    }

    // ------------------------------------------------------------ catalogue

    fun libraries(session: Session): List<Library> {
        val root = getJson(PersonalServerLogic.Endpoints.userViews(session.baseUrl, session.userId))
        val items = root.optJSONArray("Items") ?: JSONArray()
        return (0 until items.length()).mapNotNull { i ->
            val o = items.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("Id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Library(id, o.optString("Name").ifBlank { "Bibliothèque" }, o.optString("CollectionType"))
        }
    }

    fun resumeItems(session: Session, limit: Int = 24): List<Item> =
        parseItems(
            getJson(PersonalServerLogic.Endpoints.resumeItems(session.baseUrl, session.userId, limit)),
            session.baseUrl,
        )

    fun latestItems(session: Session, limit: Int = 24): List<Item> {
        val raw = getText(PersonalServerLogic.Endpoints.latestItems(session.baseUrl, session.userId, limit))
        val array = runCatching { JSONArray(raw) }.getOrNull()
            ?: runCatching { JSONObject(raw).optJSONArray("Items") }.getOrNull()
            ?: JSONArray()
        return parseItemArray(array, session.baseUrl)
    }

    /** Enfants d'une bibliothèque, série ou saison, triés par le serveur. */
    fun children(session: Session, parentId: String, limit: Int = 200): List<Item> {
        val url = "${session.baseUrl}/Users/${enc(session.userId)}/Items" +
            "?ParentId=${enc(parentId)}&Limit=${limit.coerceIn(1, 500)}" +
            "&Fields=Overview,Genres,UserData,ChildCount,PrimaryImageAspectRatio" +
            "&SortBy=SortName&SortOrder=Ascending"
        return parseItems(getJson(url), session.baseUrl)
    }

    fun search(session: Session, query: String, limit: Int = 60): List<Item> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val url = "${session.baseUrl}/Users/${enc(session.userId)}/Items" +
            "?SearchTerm=${enc(clean)}&Recursive=true&Limit=${limit.coerceIn(1, 200)}" +
            "&IncludeItemTypes=Movie,Series,Episode&Fields=Overview,Genres,UserData,ChildCount"
        return parseItems(getJson(url), session.baseUrl)
    }

    fun item(session: Session, itemId: String): Item {
        val url = "${session.baseUrl}/Users/${enc(session.userId)}/Items/${enc(itemId)}" +
            "?Fields=Overview,Genres,UserData,ChildCount"
        return parseItem(getJson(url), session.baseUrl)
            ?: throw ServerException("Titre introuvable sur le serveur.")
    }

    fun setPlayed(session: Session, itemId: String, played: Boolean) {
        val url = PersonalServerLogic.Endpoints.markPlayed(session.baseUrl, session.userId, itemId)
        if (played) postJson(url, "{}") else delete(url)
    }

    // ------------------------------------------------------------ lecture

    /**
     * Flux lisibles d'un titre : direct d'abord (fichier tel quel),
     * transcodé HLS en repli — le lecteur bascule tout seul si le
     * direct échoue. Sous-titres externes du serveur joints au flux.
     * L'en-tête d'autorisation voyage avec le flux (jamais dans l'URL).
     */
    fun playbackLinks(session: Session, item: Item): List<VideoLink> {
        val info = getJson(
            PersonalServerLogic.Endpoints.playbackInfo(session.baseUrl, item.id, session.userId),
        )
        val sources = info.optJSONArray("MediaSources") ?: JSONArray()
        if (sources.length() == 0) {
            throw ServerException("Le serveur ne propose aucun flux pour ce titre.")
        }
        val playSessionId = info.optString("PlaySessionId")
        val links = mutableListOf<VideoLink>()
        for (i in 0 until sources.length()) {
            val source = sources.optJSONObject(i) ?: continue
            val sourceId = source.optString("Id").ifBlank { item.id }
            val container = source.optString("Container")
            val streams = source.optJSONArray("MediaStreams") ?: JSONArray()
            var width = 0
            var height = 0
            var videoCodec: String? = null
            val subtitles = mutableListOf<SubtitleTrack>()
            for (j in 0 until streams.length()) {
                val stream = streams.optJSONObject(j) ?: continue
                when (stream.optString("Type")) {
                    "Video" -> {
                        width = stream.optInt("Width")
                        height = stream.optInt("Height")
                        videoCodec = stream.optString("Codec").takeIf { it.isNotBlank() }
                    }
                    "Subtitle" -> subtitleTrack(session, item.id, sourceId, stream)
                        ?.let { subtitles += it }
                }
            }
            val quality = qualityForHeight(height)
            val headers = mapOf(
                "Authorization" to PersonalServerLogic.authorizationHeader(
                    "EndlessSea", "Android", DEVICE_ID, "2.0.29", token(),
                ),
            )
            if (source.optBoolean("SupportsDirectPlay", true) ||
                source.optBoolean("SupportsDirectStream", true)
            ) {
                links += VideoLink(
                    url = PersonalServerLogic.Endpoints.videoStream(
                        session.baseUrl, item.id, sourceId,
                    ),
                    streamType = StreamType.DIRECT_FILE,
                    quality = quality,
                    server = "Serveur personnel · direct" +
                        container.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty(),
                    headers = headers,
                    subtitles = subtitles,
                    audioLang = AudioLang.OTHER,
                ).apply {
                    this.width = width
                    this.height = height
                    codec = videoCodec
                    bitrateKbps = (source.optLong("Bitrate") / 1000L).toInt()
                }
            }
            // Repli transcodé : toujours proposé après le direct, le
            // lecteur ne l'utilise que si le direct échoue.
            val transcode = "${session.baseUrl}/Videos/${enc(item.id)}/master.m3u8" +
                "?MediaSourceId=${enc(sourceId)}&VideoCodec=h264&AudioCodec=aac,mp3" +
                "&TranscodingMaxAudioChannels=2&SegmentContainer=ts&MinSegments=1" +
                "&BreakOnNonKeyFrames=true" +
                if (playSessionId.isNotBlank()) "&PlaySessionId=${enc(playSessionId)}" else ""
            links += VideoLink(
                url = transcode,
                streamType = StreamType.HLS,
                quality = quality,
                server = "Serveur personnel · transcodé",
                headers = headers,
                subtitles = subtitles,
                audioLang = AudioLang.OTHER,
            ).apply {
                this.width = width
                this.height = height
            }
            // Une seule source suffit : les suivantes sont des variantes
            // du même fichier, le choix direct/transcodé couvre le besoin.
            break
        }
        if (links.isEmpty()) throw ServerException("Aucun flux lisible pour ce titre.")
        return links
    }

    private fun subtitleTrack(
        session: Session,
        itemId: String,
        sourceId: String,
        stream: JSONObject,
    ): SubtitleTrack? {
        if (!stream.optBoolean("IsExternal")) return null
        val index = stream.optInt("Index", -1)
        if (index < 0) return null
        val codec = stream.optString("Codec").lowercase()
        val format = when (codec) {
            "srt", "subrip" -> SubtitleFormat.SRT
            "ass" -> SubtitleFormat.ASS
            "ssa" -> SubtitleFormat.SSA
            "vtt", "webvtt" -> SubtitleFormat.VTT
            else -> return null
        }
        val delivery = stream.optString("DeliveryUrl")
        val url = if (delivery.isNotBlank()) {
            if (delivery.startsWith("http")) delivery else session.baseUrl + delivery
        } else {
            "${session.baseUrl}/Videos/${enc(itemId)}/${enc(sourceId)}" +
                "/Subtitles/$index/Stream.${codec.ifBlank { "srt" }}"
        }
        val lang = stream.optString("Language").ifBlank { "und" }
        return SubtitleTrack(
            url = url,
            lang = lang,
            label = stream.optString("DisplayTitle").ifBlank { lang },
            format = format,
        ).apply {
            isForced = stream.optBoolean("IsForced")
            isDefault = stream.optBoolean("IsDefault")
            headers = mapOf(
                "Authorization" to PersonalServerLogic.authorizationHeader(
                    "EndlessSea", "Android", DEVICE_ID, "2.0.29", token(),
                ),
            )
        }
    }

    // ------------------------------------------------- rapports de lecture

    /** Rapports vers le seul serveur de l'utilisateur, jamais ailleurs. */
    fun reportStart(itemId: String, positionMs: Long) {
        val base = baseOrNull() ?: return
        report(PersonalServerLogic.Endpoints.playingStart(base), itemId, positionMs, paused = false)
    }

    fun reportProgress(itemId: String, positionMs: Long, paused: Boolean) {
        val base = baseOrNull() ?: return
        report(PersonalServerLogic.Endpoints.playingProgress(base), itemId, positionMs, paused)
    }

    fun reportStopped(itemId: String, positionMs: Long) {
        val base = baseOrNull() ?: return
        report(PersonalServerLogic.Endpoints.playingStopped(base), itemId, positionMs, paused = true)
    }

    private fun baseOrNull(): String? = session()?.baseUrl

    private fun report(url: String, itemId: String, positionMs: Long, paused: Boolean) {
        runCatching {
            val body = JSONObject()
                .put("ItemId", itemId)
                .put("PositionTicks", PersonalServerLogic.msToTicks(positionMs.coerceAtLeast(0L)))
                .put("IsPaused", paused)
                .put("CanSeek", true)
                .toString()
            postJson(url, body)
        }
    }

    // ------------------------------------------------------------ HTTP

    private fun checkOffline(url: String) {
        if (OfflinePolicy.blocksUrl(EsNet.strictOffline, url)) {
            throw ServerException(OfflinePolicy.blockedMessage(url))
        }
    }

    private fun connection(url: String, method: String, tokenOverride: String?): HttpURLConnection {
        checkOffline(url)
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("Accept", "application/json")
        val effectiveToken = tokenOverride ?: token()
        conn.setRequestProperty(
            "Authorization",
            PersonalServerLogic.authorizationHeader(
                "EndlessSea", "Android", DEVICE_ID, "2.0.29", effectiveToken,
            ),
        )
        return conn
    }

    private fun readBody(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            throw ServerException(
                when (code) {
                    401, 403 -> "Identifiant, mot de passe ou clé refusé par le serveur (HTTP $code)."
                    404 -> "Introuvable sur le serveur (HTTP 404)."
                    else -> "Le serveur a répondu HTTP $code."
                },
            )
        }
        return body
    }

    private fun getText(url: String, tokenOverride: String? = null): String =
        try {
            readBody(connection(url, "GET", tokenOverride))
        } catch (e: ServerException) {
            throw e
        } catch (e: Exception) {
            throw ServerException(OfflinePolicy.humanMessage(e))
        }

    private fun getJson(url: String, tokenOverride: String? = null): JSONObject =
        runCatching { JSONObject(getText(url, tokenOverride)) }
            .getOrElse { throw ServerException("Réponse du serveur illisible.") }

    private fun getJsonArray(url: String, tokenOverride: String? = null): JSONArray =
        runCatching { JSONArray(getText(url, tokenOverride)) }
            .getOrElse { throw ServerException("Réponse du serveur illisible.") }

    private fun postJson(url: String, body: String, tokenOverride: String? = null): JSONObject {
        return try {
            val conn = connection(url, "POST", tokenOverride)
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val text = readBody(conn)
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: ServerException) {
            throw e
        } catch (e: Exception) {
            throw ServerException(OfflinePolicy.humanMessage(e))
        }
    }

    private fun delete(url: String) {
        try {
            readBody(connection(url, "DELETE", null))
        } catch (e: ServerException) {
            throw e
        } catch (e: Exception) {
            throw ServerException(OfflinePolicy.humanMessage(e))
        }
    }

    companion object {
        private const val PREFS = "sys15_personal_server"
        private const val DEVICE_ID = "endlesssea-android"

        /** Identité locale d'un titre serveur (historique, reprise). */
        fun mediaId(itemId: String): String = "server:$itemId"
        fun episodeId(itemId: String): String = "server-ep:$itemId"
        fun itemIdFromMediaId(mediaId: String?): String? =
            mediaId?.removePrefix("server:")?.takeIf { it.isNotBlank() && it != mediaId }

        fun qualityForHeight(height: Int): Quality = when {
            height <= 0 -> Quality.UNKNOWN
            height <= 360 -> Quality.Q360
            height <= 480 -> Quality.Q480
            height <= 720 -> Quality.Q720
            height <= 1080 -> Quality.Q1080
            height <= 1440 -> Quality.Q1440
            else -> Quality.Q4K
        }

        fun enc(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        /** Analyse pure d'une liste de titres (testable sans réseau). */
        fun parseItems(root: JSONObject, baseUrl: String): List<Item> =
            parseItemArray(root.optJSONArray("Items") ?: JSONArray(), baseUrl)

        fun parseItemArray(array: JSONArray, baseUrl: String): List<Item> =
            (0 until array.length()).mapNotNull { i ->
                array.optJSONObject(i)?.let { parseItem(it, baseUrl) }
            }

        fun parseItem(o: JSONObject, baseUrl: String): Item? {
            val id = o.optString("Id").takeIf { it.isNotBlank() } ?: return null
            val userData = o.optJSONObject("UserData")
            val genres = o.optJSONArray("Genres")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { g -> g.isNotBlank() } }
            }.orEmpty()
            val hasPrimary = o.optJSONObject("ImageTags")?.has("Primary") == true
            val hasBackdrop = (o.optJSONArray("BackdropImageTags")?.length() ?: 0) > 0
            return Item(
                id = id,
                title = o.optString("Name").ifBlank { "Sans titre" },
                type = o.optString("Type"),
                year = o.optInt("ProductionYear").takeIf { it > 0 },
                overview = o.optString("Overview"),
                posterUrl = if (hasPrimary) {
                    PersonalServerLogic.Endpoints.primaryImage(baseUrl, id, 480)
                } else {
                    null
                },
                backdropUrl = if (hasBackdrop) {
                    "$baseUrl/Items/${enc(id)}/Images/Backdrop?maxWidth=1280"
                } else {
                    null
                },
                runtimeMs = PersonalServerLogic.ticksToMs(o.optLong("RunTimeTicks")),
                positionMs = PersonalServerLogic.ticksToMs(
                    userData?.optLong("PlaybackPositionTicks") ?: 0L,
                ),
                played = userData?.optBoolean("Played") == true,
                seriesName = o.optString("SeriesName").takeIf { it.isNotBlank() },
                seasonNumber = o.optInt("ParentIndexNumber").takeIf { o.has("ParentIndexNumber") },
                episodeNumber = o.optInt("IndexNumber").takeIf { o.has("IndexNumber") },
                childCount = o.optInt("ChildCount").takeIf { o.has("ChildCount") },
                genres = genres,
                communityRating = o.optDouble("CommunityRating").takeIf { !it.isNaN() && it > 0 },
            )
        }
    }
}
