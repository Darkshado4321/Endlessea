package dev.endlesssea.app.tracking

import dev.endlesssea.data.db.TrackerAccountEntity
import dev.endlesssea.data.db.TrackerDao
import dev.endlesssea.data.db.TrackerLinkEntity
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * §suivi (conversation 11) — façade unique pour les services de suivi.
 *
 * Principes :
 *  · **jamais de réseau sans compte**: si aucun jeton n'est enregistré, aucune
 *    requête n'est émise (hors recherche TMDB explicitement demandée) ;
 *  · la progression est **écrite en local d'abord** puis poussée au service —
 *    un épisode vu hors ligne est donc marqué, et le `pendingSync` indique
 *    simplement qu'il reste à synchroniser ;
 *  · chaque échec réseau est mémorisé sur le rattachement, jamais fatal.
 */
@Singleton
class TrackerRepository @Inject constructor(
    private val dao: TrackerDao,
    http: OkHttpClient,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) {

    private val tokenVault by lazy { dev.endlesssea.app.security.SecureTokenVault(context) }

    /** §p6-suivi : base synchronisée, file hors ligne, conflits, pause. */
    val syncStore = TrackerSyncStore(context)

    fun conflicts(): List<TrackerConflict> = syncStore.conflicts()

    fun mutationQueue(): List<TrackerMutation> = syncStore.queue()

    var scrobblingPaused: Boolean
        get() = syncStore.scrobblingPaused
        set(value) {
            syncStore.scrobblingPaused = value
        }

    private fun enqueueMutation(link: TrackerLinkEntity) {
        if (link.remoteId.isBlank()) return
        syncStore.enqueue(
            TrackerMutation(
                mediaId = link.mediaId,
                service = link.service,
                remoteId = link.remoteId,
                title = link.title,
                progress = link.progress,
                status = link.status,
                queuedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private val services: List<TrackerService> = TrackerRegistry.all(http, context)

    val defaultService get() = prefs.defaultTrackerService

    val accounts: Flow<List<TrackerAccountEntity>> = dao.observeAccounts().map { list ->
        list.map { tokenVault.decryptAccount(it) }
    }
    val links: Flow<List<TrackerLinkEntity>> = dao.observeLinks()

    private fun service(id: String): TrackerService? = services.firstOrNull { it.id == id }

    suspend fun ensureLocalAccount() = withContext(Dispatchers.IO) {
        if (dao.account("LOCAL") == null) {
            dao.upsertAccount(
                TrackerAccountEntity(
                    service = "LOCAL",
                    userName = "Liste locale (hors-ligne)",
                    enabled = true,
                ),
            )
        }
    }

    suspend fun saveLocalListMetadata(mediaId: String, title: String, poster: String?, total: Int?) {
        val local = service("LOCAL") as? LocalListService ?: return
        val link = dao.link(mediaId)
        val remoteId = link?.takeIf { it.service == "LOCAL" }?.remoteId ?: "local_${mediaId.hashCode()}"
        local.upsertMetadata(remoteId, title, poster, total)
    }

    // ---------------------------------------------------------------- comptes

    /** Enregistre/change un jeton ou une clé d'API après vérification. */
    suspend fun connect(
        id: String,
        token: String? = null,
        apiKey: String? = null,
        clientId: String? = null,
        refreshToken: String? = null,
        enabled: Boolean = true,
        expiresAt: Long = 0L,
    ): String? = connectDetailed(id, token, apiKey, clientId, refreshToken, enabled, expiresAt).getOrNull()

    suspend fun connectDetailed(
        id: String,
        token: String? = null,
        apiKey: String? = null,
        clientId: String? = null,
        refreshToken: String? = null,
        enabled: Boolean = true,
        expiresAt: Long = 0L,
    ): Result<String> = withContext(Dispatchers.IO) {
        val svc = service(id) ?: return@withContext Result.failure(TrackerError("Service inconnu"))
        val cleanToken = TrackerTokenParser.extractAccessToken(token)
        val cleanKey = apiKey?.trim()?.takeIf { it.isNotBlank() }
        val cleanClient = clientId?.trim()?.takeIf { it.isNotBlank() }
        val cleanRefresh = refreshToken?.trim()?.takeIf { it.isNotBlank() }
        val entity = TrackerAccountEntity(
            service = id,
            accessToken = cleanToken,
            apiKey = cleanKey,
            clientId = cleanClient,
            refreshToken = cleanRefresh,
            enabled = enabled,
        )
        val name = try {
            svc.whoAmI(entity) ?: throw TrackerError("Identifiants refusés")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message ?: "Identifiants refusés"
            dao.account(id)?.let { dao.setLastError(id, msg) }
            TrackerRegistry.log("connect", "$id : $msg")
            return@withContext Result.failure(e)
        }
        val finalEntity = entity.copy(userName = name, expiresAt = expiresAt, lastError = null)
        dao.upsertAccount(tokenVault.encryptAccount(finalEntity))
        Result.success(name)
    }

    /** Vérifie un compte connecté et rafraîchit le jeton MAL/Simkl si nécessaire. */
    suspend fun verifyAccount(id: String): Result<String> = withContext(Dispatchers.IO) {
        val svc = service(id) ?: return@withContext Result.failure(TrackerError("Service inconnu"))
        val rawAccount = dao.account(id) ?: return@withContext Result.failure(TrackerError("Compte non connecté"))
        val account = decryptAndMigrateAccount(rawAccount)
        try {
            val name = withFreshAccount(account) { fresh ->
                svc.whoAmI(fresh) ?: throw TrackerError("Profil illisible")
            }
            val latest = dao.account(id)?.let { tokenVault.decryptAccount(it) } ?: account
            dao.upsertAccount(tokenVault.encryptAccount(latest.copy(userName = name, lastError = null)))
            Result.success(name)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message ?: "Vérification impossible"
            dao.setLastError(id, msg)
            Result.failure(e)
        }
    }

    /** Échange un code OAuth2 PKCE MyAnimeList contre access_token + refresh_token et connecte le compte. */
    suspend fun exchangeMalCode(
        clientId: String,
        code: String,
        codeVerifier: String,
        redirectUri: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        val mal = service("MAL") as? MalService
            ?: return@withContext Result.failure(TrackerError("MAL indisponible"))
        runCatching {
            val tokens = mal.exchangeAuthCode(clientId, code, codeVerifier, redirectUri)
            connectDetailed(
                id = "MAL",
                token = tokens.accessToken,
                clientId = clientId,
                refreshToken = tokens.refreshToken,
                expiresAt = tokens.expiresAt,
            ).getOrThrow()
        }
    }

    /** Connexion directe Kitsu par e-mail / pseudo + mot de passe. */
    suspend fun loginKitsuPassword(username: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        val kitsu = service("KITSU") as? KitsuService
            ?: return@withContext Result.failure(TrackerError("Kitsu indisponible"))
        runCatching {
            val tokens = kitsu.loginWithPassword(username, password)
            connectDetailed(
                id = "KITSU",
                token = tokens.accessToken,
                refreshToken = tokens.refreshToken,
                expiresAt = tokens.expiresAt,
            ).getOrThrow()
        }
    }

    suspend fun exchangeShikimoriCode(
        clientId: String,
        clientSecret: String,
        code: String,
        redirectUri: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val shiki = service("SHIKIMORI") as? ShikimoriService
            ?: return@withContext Result.failure(TrackerError("Shikimori indisponible"))
        runCatching {
            val tokens = shiki.exchangeAuthCode(clientId, clientSecret, code, redirectUri)
            connectDetailed(
                id = "SHIKIMORI",
                token = tokens.accessToken,
                clientId = clientId,
                refreshToken = tokens.refreshToken,
                expiresAt = tokens.expiresAt,
            ).getOrThrow()
        }
    }

    suspend fun exchangeTraktCode(
        clientId: String,
        clientSecret: String,
        code: String,
        redirectUri: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val trakt = service("TRAKT") as? TraktService
            ?: return@withContext Result.failure(TrackerError("Trakt indisponible"))
        runCatching {
            val tokens = trakt.exchangeAuthCode(clientId, clientSecret, code, redirectUri)
            connectDetailed(
                id = "TRAKT",
                token = tokens.accessToken,
                clientId = clientId,
                refreshToken = tokens.refreshToken,
                expiresAt = tokens.expiresAt,
            ).getOrThrow()
        }
    }

    /**
     * Termine automatiquement une connexion OAuth lors du retour via deep-link `endlesssea://auth/<service>`.
     */
    suspend fun completeOAuthCallback(callback: TrackerOAuthCallback): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            if (!callback.error.isNullOrBlank()) {
                return@withContext Result.failure(TrackerError("Autorisation refusée : ${callback.error}"))
            }
            val pending = TrackerOAuthCoordinator.loadPending(context)
            val serviceId = callback.service.ifBlank { pending?.service.orEmpty() }
            if (serviceId.isBlank()) {
                return@withContext Result.failure(TrackerError("Service OAuth introuvable dans le lien de retour"))
            }
            val clientId = pending?.takeIf { it.service == serviceId }?.clientId?.takeIf { it.isNotBlank() }
                ?: prefs.trackerClientId(serviceId)
            val result: Result<String> = when (serviceId) {
                "ANILIST" -> {
                    val token = callback.accessToken
                        ?: return@withContext Result.failure(TrackerError("Jeton AniList manquant dans l'URL de retour"))
                    connectDetailed(id = "ANILIST", token = token, clientId = clientId.ifBlank { null })
                }
                "MAL" -> {
                    val code = callback.code
                        ?: return@withContext Result.failure(TrackerError("Code MAL manquant dans l'URL de retour"))
                    val verifier = pending?.takeIf { it.service == "MAL" }?.codeVerifier?.takeIf { it.isNotBlank() }
                        ?: return@withContext Result.failure(TrackerError("Session PKCE MAL expirée — relancez depuis Comptes & suivi"))
                    val redirect = pending.redirectUri.takeIf { it.isNotBlank() }
                    exchangeMalCode(clientId, code, verifier, redirect)
                }
                "SHIKIMORI" -> {
                    val code = callback.code
                        ?: return@withContext Result.failure(TrackerError("Code Shikimori manquant"))
                    val secret = pending?.takeIf { it.service == "SHIKIMORI" }?.clientSecret.orEmpty()
                    val redirect = pending?.redirectUri?.takeIf { it.isNotBlank() }
                        ?: TrackerOAuthCoordinator.redirectUriFor("SHIKIMORI")
                    exchangeShikimoriCode(clientId, secret, code, redirect)
                }
                "TRAKT" -> {
                    val code = callback.code
                        ?: return@withContext Result.failure(TrackerError("Code Trakt manquant"))
                    val secret = pending?.takeIf { it.service == "TRAKT" }?.clientSecret.orEmpty()
                    val redirect = pending?.redirectUri?.takeIf { it.isNotBlank() }
                        ?: TrackerOAuthCoordinator.redirectUriFor("TRAKT")
                    exchangeTraktCode(clientId, secret, code, redirect)
                }
                else -> {
                    val token = callback.accessToken
                        ?: return@withContext Result.failure(TrackerError("Jeton manquant pour $serviceId"))
                    connectDetailed(id = serviceId, token = token, clientId = clientId.ifBlank { null })
                }
            }
            TrackerOAuthCoordinator.clearPending(context)
            result.map { userName ->
                syncPending()
                serviceId to userName
            }
        }

    suspend fun disconnect(id: String) = withContext(Dispatchers.IO) {
        dao.deleteAccount(id)
        // On garde les rattachements : rebrancher le même compte reprend le suivi.
    }

    suspend fun setEnabled(id: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        dao.setEnabled(id, enabled)
    }

    suspend fun account(id: String): TrackerAccountEntity? = withContext(Dispatchers.IO) {
        dao.account(id)?.let { decryptAndMigrateAccount(it) }
    }

    /** Compte connecté ET actif (un compte désactivé n'envoie rien). */
    private suspend fun activeAccount(id: String): TrackerAccountEntity? =
        dao.account(id)?.takeIf { it.enabled && it.userName.isNotBlank() }?.let { decryptAndMigrateAccount(it) }

    private suspend fun decryptAndMigrateAccount(entity: TrackerAccountEntity): TrackerAccountEntity {
        if (tokenVault.hasPlaintextSecrets(entity)) {
            runCatching { dao.upsertAccount(tokenVault.encryptAccount(entity)) }
        }
        return tokenVault.decryptAccount(entity)
    }

    suspend fun beginSimklPin(clientId: String): SimklPin =
        (service("SIMKL") as? SimklService)?.beginPin(clientId)
            ?: throw TrackerError("Simkl n'est pas disponible")

    suspend fun pollSimklPin(clientId: String, deviceCode: String): SimklToken? =
        (service("SIMKL") as? SimklService)?.pollPin(clientId, deviceCode)

    private suspend fun renewSimkl(account: TrackerAccountEntity): TrackerAccountEntity? {
        val simkl = service("SIMKL") as? SimklService ?: return null
        val token = simkl.refresh(account) ?: return null
        dao.updateTokens(
            "SIMKL",
            tokenVault.encrypt(token.accessToken) ?: token.accessToken,
            tokenVault.encrypt(token.refreshToken),
            token.expiresAt,
        )
        return account.copy(accessToken = token.accessToken, refreshToken = token.refreshToken, expiresAt = token.expiresAt)
    }

    private suspend fun renewMal(account: TrackerAccountEntity): TrackerAccountEntity? {
        val mal = service("MAL") as? MalService ?: return null
        val token = mal.refresh(account) ?: return null
        dao.updateTokens(
            "MAL",
            tokenVault.encrypt(token.accessToken) ?: token.accessToken,
            tokenVault.encrypt(token.refreshToken),
            token.expiresAt,
        )
        return account.copy(accessToken = token.accessToken, refreshToken = token.refreshToken, expiresAt = token.expiresAt)
    }

    private suspend fun renewKitsu(account: TrackerAccountEntity): TrackerAccountEntity? {
        val kitsu = service("KITSU") as? KitsuService ?: return null
        val token = kitsu.refresh(account) ?: return null
        dao.updateTokens(
            "KITSU",
            tokenVault.encrypt(token.accessToken) ?: token.accessToken,
            tokenVault.encrypt(token.refreshToken),
            token.expiresAt,
        )
        return account.copy(accessToken = token.accessToken, refreshToken = token.refreshToken, expiresAt = token.expiresAt)
    }

    /** Une échéance inconnue est renouvelée sur HTTP 401, pas sur une durée inventée. */
    private suspend fun <T> withFreshAccount(account: TrackerAccountEntity, action: suspend (TrackerAccountEntity) -> T): T {
        val due = account.expiresAt > 0L && account.expiresAt <= System.currentTimeMillis() + 60_000L
        val fresh = when {
            due && account.service == "MAL" -> renewMal(account) ?: account
            due && account.service == "SIMKL" -> renewSimkl(account) ?: account
            due && account.service == "KITSU" -> renewKitsu(account) ?: account
            else -> account
        }
        return try {
            action(fresh)
        } catch (error: TrackerError) {
            if (error.httpCode != 401 || fresh.service !in setOf("MAL", "SIMKL", "KITSU")) throw error
            val renewed = when (fresh.service) {
                "SIMKL" -> renewSimkl(fresh)
                "KITSU" -> renewKitsu(fresh)
                else -> renewMal(fresh)
            }
            action(renewed ?: throw error)
        }
    }

    // ---------------------------------------------------------------- recherche

    /** Errors remain distinguishable from a successful empty result for metadata selection. */
    suspend fun searchChecked(id: String, query: String): List<TrackerSearchHit> = withContext(Dispatchers.IO) {
        val svc = service(id) ?: throw TrackerError("Service inconnu")
        val account = activeAccount(id) ?: throw TrackerError("Connectez ou réactivez ce compte")
        withFreshAccount(account) { fresh ->
            if (svc is TmdbService) svc.search(fresh, query, prefs.metadataLanguage.value)
            else svc.search(fresh, query)
        }
    }

    suspend fun search(id: String, query: String): List<TrackerSearchHit> = try {
        searchChecked(id, query)
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
    catch (e: Exception) {
        TrackerRegistry.log("search", "$id : ${e.message}")
        emptyList()
    }

    // ---------------------------------------------------------------- rattachement

    suspend fun link(
        mediaId: String, service: String, hit: TrackerSearchHit, status: String = "PLANNING",
        autoMatchEpisodes: Boolean = false, autoMatchSeason: Int? = null,
    ) =
        withContext(Dispatchers.IO) {
            if (hit.remoteId.isBlank() || service == "TMDB") return@withContext false
            if (service == "LOCAL") ensureLocalAccount()
            progressMutex.withLock {
                val existing = dao.link(mediaId)?.takeIf { it.service == service && it.remoteId == hit.remoteId }
                val account = activeAccount(service)
                val remote = if (account == null) {
                    null
                } else {
                    try {
                        withFreshAccount(account) { service(service)?.readProgress(it, hit.remoteId) }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        dao.setLastError(service, "Progression distante illisible : ${e.message}")
                        null
                    }
                }
                val progress = maxOf(existing?.progress ?: 0, remote?.progress ?: 0)
                dao.upsertLink(TrackerLinkEntity(
                    mediaId = mediaId, service = service, remoteId = hit.remoteId, title = hit.title,
                    totalEpisodes = hit.totalEpisodes ?: existing?.totalEpisodes ?: 0,
                    progress = progress,
                    status = if (remote != null && remote.progress >= (existing?.progress ?: 0)) remote.status else existing?.status ?: status,
                    autoMatchEpisodes = autoMatchEpisodes, autoMatchSeason = autoMatchSeason,
                    pendingSync = existing?.pendingSync ?: false,
                ))
                true
            }
        }

    suspend fun unlink(mediaId: String) = withContext(Dispatchers.IO) {
        dao.deleteLink(mediaId)
        syncStore.dequeue(mediaId)
        syncStore.clearConflict(mediaId)
        syncStore.clearBaseline(mediaId)
    }

    suspend fun linkOf(mediaId: String): TrackerLinkEntity? =
        withContext(Dispatchers.IO) { dao.link(mediaId) }

    private val progressMutex = kotlinx.coroutines.sync.Mutex()

    suspend fun setEpisodeMatching(mediaId: String, enabled: Boolean, season: Int?) =
        withContext(Dispatchers.IO) {
            progressMutex.withLock {
                dao.link(mediaId)?.let {
                    dao.upsertLink(it.copy(autoMatchEpisodes = enabled, autoMatchSeason = season))
                }
            }
        }

    /** À 90 %, applique le numéro de la saison choisie ; une relecture ne compte jamais deux fois. */
    suspend fun markEpisodeWatched(
        mediaId: String, episodeId: String, number: Float?, season: Int?,
        service: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        progressMutex.withLock {
            val link = dao.link(mediaId)?.takeIf { it.remoteId.isNotBlank() } ?: return@withLock false
            val next = EpisodeMatching.nextProgress(
                link.autoMatchEpisodes, link.autoMatchSeason, season, number,
                link.progress, link.totalEpisodes,
            ) ?: return@withLock false
            val total = link.totalEpisodes.takeIf { it > 0 }
            val status = if (total != null && next == total) "COMPLETED" else "WATCHING"
            val updated = link.copy(
                progress = next, status = status, lastEpisodeId = episodeId,
                pendingSync = true, updatedAt = System.currentTimeMillis(),
            )
            dao.upsertLink(updated)
            enqueueMutation(updated)
            push(updated, next, total, status)
        }
    }

    fun seasonTracks(mediaId: String): List<SeasonTrack> = SeasonTracks.parse(prefs.seasonTracksJson(mediaId))

    fun saveSeasonTrack(mediaId: String, track: SeasonTrack) {
        if (track.season <= 0 || track.remoteId.isBlank() || track.service.isBlank()) return
        val next = seasonTracks(mediaId).filterNot { it.season == track.season && it.lang == track.lang } + track
        prefs.setSeasonTracksJson(mediaId, SeasonTracks.write(next))
    }

    fun removeSeasonTrack(mediaId: String, season: Int, lang: String = "") {
        prefs.setSeasonTracksJson(
            mediaId,
            SeasonTracks.write(seasonTracks(mediaId).filterNot { it.season == season && (lang.isBlank() || it.lang == lang) }),
        )
    }

    /** Pushes the season entry as stored, including a local count just copied onto it. */
    suspend fun pushSeasonTrack(mediaId: String, season: Int, lang: String = "") = withContext(Dispatchers.IO) {
        val track = seasonTracks(mediaId).firstOrNull { it.season == season && (lang.isBlank() || it.lang == lang) } ?: return@withContext false
        val account = activeAccount(track.service) ?: return@withContext false
        val svc = service(track.service) ?: return@withContext false
        runCatching {
            withFreshAccount(account) { fresh ->
                svc.pushProgress(fresh, track.remoteId, track.progress, track.total.takeIf { it > 0 }, track.status)
            }
        }.isSuccess
    }

    /** Pushes one season's own remote id, without replacing the fiche-wide link. */
    suspend fun markSeasonWatched(mediaId: String, season: Int?, episodeNumber: Float?, lang: String? = null): Boolean = withContext(Dispatchers.IO) {
        val seasonNumber = season?.takeIf { it > 0 } ?: return@withContext false
        val episode = episodeNumber?.toInt()?.takeIf { it > 0 } ?: return@withContext false
        val tracks = seasonTracks(mediaId).filter { it.season == seasonNumber }
        val track = tracks.firstOrNull { lang != null && it.lang == lang }
            ?: tracks.firstOrNull { it.lang.isBlank() }
            ?: tracks.firstOrNull()
            ?: return@withContext false
        if (episode <= track.progress) return@withContext false
        val status = if (track.total > 0 && episode >= track.total) "COMPLETED" else "WATCHING"
        val updated = track.copy(progress = episode, status = status)
        saveSeasonTrack(mediaId, updated)
        val account = activeAccount(updated.service) ?: return@withContext true
        val svc = service(updated.service) ?: return@withContext true
        runCatching {
            withFreshAccount(account) { fresh ->
                svc.pushProgress(fresh, updated.remoteId, episode, updated.total.takeIf { it > 0 }, status)
            }
        }.isSuccess
    }

    /**
     * On link, the remote watched count becomes the local one.
     * A higher remote value must not wipe « already watched through 100 ».
     */
    suspend fun applyLocalProgress(mediaId: String, progress: Int): Boolean = withContext(Dispatchers.IO) {
        if (progress <= 0) return@withContext false
        progressMutex.withLock {
            val link = dao.link(mediaId) ?: return@withLock false
            val total = link.totalEpisodes.takeIf { it > 0 }
            val newStatus = if (total != null && progress >= total) "COMPLETED" else "WATCHING"
            val updated = link.copy(
                progress = progress, status = newStatus, pendingSync = true,
                updatedAt = System.currentTimeMillis(),
            )
            dao.upsertLink(updated)
            enqueueMutation(updated)
            pushExact(updated, progress, total, newStatus)
        }
    }

    private suspend fun pushExact(
        link: TrackerLinkEntity,
        progress: Int,
        total: Int?,
        status: String,
    ): Boolean {
        if (link.remoteId.isBlank()) return false
        if (syncStore.scrobblingPaused) return false // en file, rien n'est poussé
        val account = activeAccount(link.service) ?: return false
        val svc = service(link.service) ?: return false
        val ok = runCatching {
            withFreshAccount(account) { fresh ->
                svc.pushProgress(fresh, link.remoteId, progress, total, status)
            }
        }.getOrElse { e ->
            dao.setLastError(link.service, e.message)
            false
        }
        if (ok) {
            dao.setLastError(link.service, null)
            dao.acknowledge(link.mediaId, link.remoteId, link.service, progress, status, link.updatedAt)
            syncStore.setBaseline(
                link.mediaId,
                TrackerSyncLogic.State(progress, status),
            )
            syncStore.dequeue(link.mediaId)
            syncStore.clearConflict(link.mediaId)
        } else {
            syncStore.recordFailure(link.mediaId)
        }
        return ok
    }

    /** Suivi manuel : « marquer l'épisode suivant vu » et changement de statut. */
    suspend fun setProgress(mediaId: String, progress: Int, status: String? = null): Boolean =
        withContext(Dispatchers.IO) {
            progressMutex.withLock {
                val link = dao.link(mediaId) ?: return@withLock false
                if (progress < 0 || (link.totalEpisodes > 0 && progress > link.totalEpisodes)) return@withLock false
                val total = link.totalEpisodes.takeIf { it > 0 }
                val newStatus = status ?: if (total != null && progress >= total) "COMPLETED" else "WATCHING"
                val updated = link.copy(
                    progress = progress, status = newStatus, pendingSync = true,
                    updatedAt = System.currentTimeMillis(),
                )
                dao.upsertLink(updated)
                enqueueMutation(updated)
                push(updated, progress, total, newStatus)
            }
        }

    /**
     * Pousse l'état vers le service après lecture du distant (ES-131) :
     *  - seul le local a divergé de la base → push ;
     *  - seul le distant a divergé → adoption (pull), jamais d'écrasement
     *    d'une mutation locale en attente ;
     *  - les deux ont divergé → conflit enregistré et présenté, rien
     *    n'est poussé ni adopté, la mutation reste en file.
     * En cas d'échec réseau le drapeau et la file restent levés.
     */
    private suspend fun push(
        link: TrackerLinkEntity,
        progress: Int,
        total: Int?,
        status: String,
    ): Boolean {
        if (link.remoteId.isBlank()) return false
        if (syncStore.scrobblingPaused) return false
        val account = activeAccount(link.service) ?: return false
        val svc = service(link.service) ?: return false
        if (link.service == "LOCAL") {
            // Liste locale : pas de distant, donc pas de conflit possible ;
            // l'écriture locale est la synchronisation.
            val ok = runCatching {
                withFreshAccount(account) { fresh ->
                    svc.pushProgress(fresh, link.remoteId, progress, total, status)
                }
            }.getOrDefault(false)
            if (ok) {
                dao.acknowledge(
                    link.mediaId, link.remoteId, link.service,
                    progress, status, link.updatedAt,
                )
                syncStore.setBaseline(
                    link.mediaId,
                    TrackerSyncLogic.State(progress, status),
                )
                syncStore.dequeue(link.mediaId)
            }
            return ok
        }
        // §chantier-M : hors ligne, aucun appel tracker imposé — la
        // mutation reste en file (pendingSync) et partira à la
        // reconnexion, la progression locale est déjà écrite.
        if (!dev.endlesssea.app.net.MobileData.availability(context)
                .allowsAutomaticPublicCall
        ) {
            return false
        }
        val local = TrackerSyncLogic.State(progress, status)
        var outcome = false
        runCatching {
            withFreshAccount(account) { fresh ->
                val remote = svc.readProgress(fresh, link.remoteId)
                    ?.let { TrackerSyncLogic.State(it.progress, it.status) }
                when (
                    TrackerSyncLogic.decide(
                        local = local,
                        remote = remote,
                        baseline = syncStore.baseline(link.mediaId),
                        localPending = link.pendingSync,
                    )
                ) {
                    TrackerSyncLogic.Decision.InSync -> {
                        syncStore.setBaseline(link.mediaId, local)
                        dao.acknowledge(
                            link.mediaId, link.remoteId, link.service,
                            progress, status, link.updatedAt,
                        )
                        syncStore.dequeue(link.mediaId)
                        outcome = true
                    }
                    TrackerSyncLogic.Decision.Push -> {
                        val pushed = svc.pushProgress(
                            fresh, link.remoteId, progress, total, status,
                        )
                        if (pushed) {
                            syncStore.setBaseline(link.mediaId, local)
                            dao.acknowledge(
                                link.mediaId, link.remoteId, link.service,
                                progress, status, link.updatedAt,
                            )
                            syncStore.dequeue(link.mediaId)
                            syncStore.clearConflict(link.mediaId)
                        }
                        outcome = pushed
                    }
                    TrackerSyncLogic.Decision.Pull -> {
                        // Distant seul divergé et aucune mutation locale en
                        // attente : adoption explicite, base mise à jour.
                        val adopted = link.copy(
                            progress = remote!!.progress,
                            status = remote.status,
                            pendingSync = false,
                            updatedAt = System.currentTimeMillis(),
                        )
                        dao.upsertLink(adopted)
                        syncStore.setBaseline(link.mediaId, remote)
                        syncStore.dequeue(link.mediaId)
                        outcome = true
                    }
                    TrackerSyncLogic.Decision.Conflict -> {
                        syncStore.recordConflict(
                            TrackerConflict(
                                mediaId = link.mediaId,
                                service = link.service,
                                remoteId = link.remoteId,
                                title = link.title,
                                localProgress = progress,
                                localStatus = status,
                                remoteProgress = remote?.progress ?: 0,
                                remoteStatus = remote?.status ?: "",
                                detectedAtMs = System.currentTimeMillis(),
                            ),
                        )
                        outcome = false
                    }
                }
            }
        }.onFailure { e ->
            dao.setLastError(link.service, e.message)
            TrackerRegistry.log("push", "${link.service} : ${e.message}")
            syncStore.recordFailure(link.mediaId)
            outcome = false
        }
        if (outcome) dao.setLastError(link.service, null)
        return outcome
    }

    /**
     * Résolution d'un conflit présenté (ES-131) : le choix de l'utilisateur
     * est le seul écrasement autorisé. [keepLocal] pousse l'état local tel
     * quel ; sinon l'état distant est adopté et la mutation abandonnée.
     */
    suspend fun resolveConflict(mediaId: String, keepLocal: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            progressMutex.withLock {
                val conflict = syncStore.conflicts()
                    .firstOrNull { it.mediaId == mediaId } ?: return@withLock false
                val link = dao.link(mediaId) ?: run {
                    syncStore.clearConflict(mediaId)
                    return@withLock false
                }
                if (keepLocal) {
                    val total = link.totalEpisodes.takeIf { it > 0 }
                    // pushExact contourne la détection : c'est le choix explicite.
                    val wasPaused = syncStore.scrobblingPaused
                    if (wasPaused) syncStore.scrobblingPaused = false
                    try {
                        pushExact(link, link.progress, total, link.status)
                    } finally {
                        if (wasPaused) syncStore.scrobblingPaused = true
                    }
                } else {
                    val adopted = link.copy(
                        progress = conflict.remoteProgress,
                        status = conflict.remoteStatus.ifBlank { link.status },
                        pendingSync = false,
                        updatedAt = System.currentTimeMillis(),
                    )
                    dao.upsertLink(adopted)
                    syncStore.setBaseline(
                        mediaId,
                        TrackerSyncLogic.State(adopted.progress, adopted.status),
                    )
                    syncStore.dequeue(mediaId)
                    syncStore.clearConflict(mediaId)
                    true
                }
            }
        }

    /**
     * Rejoue les mises à jour en attente (appelé à l'ouverture de l'écran
     * Comptes ou après une reconnexion) : un épisode marqué dans le train part
     * une fois le réseau revenu.
     */
    suspend fun syncPending(): Int = withContext(Dispatchers.IO) {
        if (syncStore.scrobblingPaused) return@withContext 0
        var done = 0
        progressMutex.withLock {
            // File d'abord (échéances respectées), puis les liens en attente
            // antérieurs à la file. Un conflit ne compte pas comme synchronisé.
            val dueIds = TrackerMutationQueueLogic
                .due(syncStore.queue(), System.currentTimeMillis())
                .map { it.mediaId }
                .toSet()
            val pending = dao.pendingLinks()
            val ordered = pending.sortedByDescending { it.mediaId in dueIds }
            ordered.forEach { link ->
                if (link.mediaId in dueIds || syncStore.queue().none { it.mediaId == link.mediaId }) {
                    val total = link.totalEpisodes.takeIf { it > 0 }
                    if (push(link, link.progress, total, link.status)) done++
                }
            }
        }
        done
    }

    // ---------------------------------------------------------------- métadonnées

    /**
     * §bandes-annonces : complète affiche/bannière/bande-annonce d'une fiche via
     * TMDB (uniquement si une clé est enregistrée — sinon null, aucun appel).
     */
    suspend fun enrich(
        remoteIdWithKind: String,
    ): TrackerDetails? = withContext(Dispatchers.IO) {
        val account = activeAccount("TMDB") ?: return@withContext null
        val svc = service("TMDB") ?: return@withContext null
        runCatching {
            if (svc is TmdbService) svc.details(account, remoteIdWithKind, prefs.metadataLanguage.value)
            else svc.details(account, remoteIdWithKind)
        }.getOrNull()
    }

    /** Read-only pull. No remote list entry is created and no pending local write is overwritten. */
    suspend fun pullLibrary(id: String): List<RemoteLibraryEntry> = withContext(Dispatchers.IO) {
        val account = activeAccount(id) ?: throw TrackerError("Connectez et activez AniList dans Comptes & suivi")
        val svc = service(id) ?: throw TrackerError("Service indisponible")
        val entries = kotlinx.coroutines.withTimeout(120_000) { withFreshAccount(account) { svc.library(it) } }
        if (activeAccount(id)?.accessToken != account.accessToken) throw TrackerError("Compte changé pendant l'import ; réessayez")
        progressMutex.withLock {
            val byId = entries.associateBy { it.id }
            dao.observeLinks().first().filter { it.service == id }.forEach { local ->
                val remote = byId[local.remoteId] ?: return@forEach
                val remoteState = TrackerSyncLogic.State(remote.progress, remote.status)
                when (
                    TrackerSyncLogic.decide(
                        local = TrackerSyncLogic.State(local.progress, local.status),
                        remote = remoteState,
                        baseline = syncStore.baseline(local.mediaId),
                        localPending = local.pendingSync,
                    )
                ) {
                    TrackerSyncLogic.Decision.Pull,
                    TrackerSyncLogic.Decision.InSync,
                    -> {
                        dao.upsertLink(
                            local.copy(
                                progress = remote.progress,
                                status = remote.status,
                                totalEpisodes = remote.total ?: local.totalEpisodes,
                                pendingSync = false,
                                updatedAt = System.currentTimeMillis(),
                            ),
                        )
                        syncStore.setBaseline(local.mediaId, remoteState)
                        syncStore.dequeue(local.mediaId)
                    }
                    TrackerSyncLogic.Decision.Conflict -> {
                        // Présenté, jamais écrasé : la mutation locale reste.
                        syncStore.recordConflict(
                            TrackerConflict(
                                mediaId = local.mediaId,
                                service = local.service,
                                remoteId = local.remoteId,
                                title = local.title,
                                localProgress = local.progress,
                                localStatus = local.status,
                                remoteProgress = remote.progress,
                                remoteStatus = remote.status,
                                detectedAtMs = System.currentTimeMillis(),
                            ),
                        )
                    }
                    TrackerSyncLogic.Decision.Push -> Unit // le push partira via la file
                }
            }
        }
        dao.setLastError(id, null)
        entries
    }

    suspend fun metadata(serviceId: String, remoteId: String): TrackerDetails? = withContext(Dispatchers.IO) {
        val svc = service(serviceId) ?: throw TrackerError("Service indisponible")
        val account = activeAccount(serviceId) ?: throw TrackerError("Service non connecté")
        withFreshAccount(account) { fresh ->
            if (svc is TmdbService) svc.details(fresh, remoteId, prefs.metadataLanguage.value)
            else svc.details(fresh, remoteId)
        }
    }

    /** Recherche TMDB (sert à trouver l'identifiant à partir du titre). */
    suspend fun searchTmdb(query: String): List<TrackerSearchHit> = search("TMDB", query)

    /** Nombre de fiches rattachées à un service (affiché dans les Paramètres). */
    fun linksCount(service: String): Flow<Int> = dao.observeLinkCount(service)

    /** Premier lien connu, pratique pour l'affichage de la fiche. */
    suspend fun firstLink(): TrackerLinkEntity? = withContext(Dispatchers.IO) {
        dao.observeLinks().first().firstOrNull()
    }

    /** §tracker-choose : récupère tous les services activés pour permettre à l'utilisateur de choisir. */
    suspend fun getEnabledServices(): List<TrackerAccountEntity> = withContext(Dispatchers.IO) {
        dao.observeAccounts().first().filter { it.enabled && it.userName.isNotBlank() }.map { tokenVault.decryptAccount(it) }
    }

    /** §tracker-choose : définit le service par défaut pour le tracking automatique. */
    suspend fun setDefaultService(service: String) = withContext(Dispatchers.IO) {
        prefs.setDefaultTrackerService(service)
    }

    /** §tracker-choose : récupère le service par défaut pour le tracking automatique. */
    fun getDefaultService(): String? = prefs.defaultTrackerService.value
}
