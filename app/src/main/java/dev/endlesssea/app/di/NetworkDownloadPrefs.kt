package dev.endlesssea.app.di

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class NetworkShareConfig(
    val id: String,
    val protocol: String, // SMB | FTP | SFTP | WebDAV
    val label: String,
    val host: String,
    val port: Int,
    val username: String,
    val path: String,
)

/**
 * Modular store for Network, Proxy, User-Agent, Remote Shares, Media Servers, Torrents, & Download Scheduler prefs.
 *
 * §fantomes (tranche 1, audit 02 §4.1) : plusieurs reglages exposes en
 * 2.0.29 n'etaient lus par aucun moteur — URL TorrServer, partages
 * SMB/WebDAV/FTP/SFTP, serveurs Jellyfin/Emby, Seerr, Navidrome,
 * Audiobookshelf, Syncplay. Leur UI a ete retiree de
 * NetworkSettingsSection, mais **toutes les cles et tous les accesseurs
 * ci-dessous sont conserves tels quels**: aucune valeur saisie par
 * l'utilisateur n'est effacee ni migree, et un futur client pourra les
 * reprendre sans perte. Ne pas supprimer ces cles sans decision explicite.
 *
 * DHT et PEX font exception : ils sont desormais branches sur le moteur
 * torrent. TorrentSession n'a pas acces aux preferences (pas de Context,
 * appele par TorrentService), donc ce magasin publie les deux booleens
 * dans [dev.endlesssea.app.torrent.TorrentPeerDiscovery], sur le meme
 * principe que les globales EsNet synchronisees par [syncNetGlobals].
 * AppPrefs construit ce magasin des le demarrage de l'application
 * (EndlessSeaApp injecte AppPrefs), donc la publication a toujours lieu
 * avant le demarrage d'une session torrent ; a defaut, les valeurs par
 * defaut (true/true) reproduisent le comportement 2.0.29.
 */
class NetworkDownloadPrefs(
    private val p: SharedPreferences,
    // §chantier-C : coffre pour le mot de passe proxy (jamais en clair).
    private val vault: dev.endlesssea.app.security.SecureTokenVault? = null,
) {

    // ------------------------------------------------------------ Strict Download & Torrent Guards
    private val _torrentMobileData = MutableStateFlow(p.getBoolean("torrent_mobile_data", false))
    val torrentMobileData: StateFlow<Boolean> = _torrentMobileData
    fun setTorrentMobileData(v: Boolean) { p.edit().putBoolean("torrent_mobile_data", v).apply(); _torrentMobileData.value = v }

    private val _downloadMinBattery = MutableStateFlow(p.getInt("dl_min_battery", 15).coerceIn(0, 60))
    val downloadMinBattery: StateFlow<Int> = _downloadMinBattery
    fun setDownloadMinBattery(v: Int) { val c = v.coerceIn(0, 60); p.edit().putInt("dl_min_battery", c).apply(); _downloadMinBattery.value = c }

    private val _downloadRequireCharging = MutableStateFlow(p.getBoolean("dl_require_charging", false))
    val downloadRequireCharging: StateFlow<Boolean> = _downloadRequireCharging
    fun setDownloadRequireCharging(v: Boolean) {
        p.edit().putBoolean("dl_require_charging", v).putString("dl_power_profile", dev.endlesssea.downloader.DownloadPowerProfile.CUSTOM.id).apply()
        _downloadRequireCharging.value = v
        _downloadPowerProfile.value = dev.endlesssea.downloader.DownloadPowerProfile.CUSTOM.id
    }

    private val _downloadRequireBatteryNotLow = MutableStateFlow(p.getBoolean("dl_require_battery_not_low", true))
    val downloadRequireBatteryNotLow: StateFlow<Boolean> = _downloadRequireBatteryNotLow
    fun setDownloadRequireBatteryNotLow(v: Boolean) {
        p.edit().putBoolean("dl_require_battery_not_low", v).putString("dl_power_profile", dev.endlesssea.downloader.DownloadPowerProfile.CUSTOM.id).apply()
        _downloadRequireBatteryNotLow.value = v
        _downloadPowerProfile.value = dev.endlesssea.downloader.DownloadPowerProfile.CUSTOM.id
    }

    private val _downloadRequireStorageNotLow = MutableStateFlow(p.getBoolean("dl_require_storage_not_low", true))
    val downloadRequireStorageNotLow: StateFlow<Boolean> = _downloadRequireStorageNotLow
    fun setDownloadRequireStorageNotLow(v: Boolean) {
        p.edit().putBoolean("dl_require_storage_not_low", v).putString("dl_power_profile", dev.endlesssea.downloader.DownloadPowerProfile.CUSTOM.id).apply()
        _downloadRequireStorageNotLow.value = v
        _downloadPowerProfile.value = dev.endlesssea.downloader.DownloadPowerProfile.CUSTOM.id
    }

    private val _downloadPowerProfile = MutableStateFlow(
        dev.endlesssea.downloader.DownloadPowerProfile.of(p.getString("dl_power_profile", null)).id,
    )
    val downloadPowerProfile: StateFlow<String> = _downloadPowerProfile
    fun setDownloadPowerProfile(profileId: String) {
        val profile = dev.endlesssea.downloader.DownloadPowerProfile.of(profileId)
        val policy = dev.endlesssea.downloader.DownloadConstraintPolicy.forProfile(
            profile = profile,
            offPeakOnly = _downloadScheduleEnabled.value,
            startHour = _downloadScheduleStartHour.value,
            endHour = _downloadScheduleEndHour.value,
        )
        p.edit()
            .putString("dl_power_profile", profile.id)
            .apply()
        _downloadPowerProfile.value = profile.id
        if (profile != dev.endlesssea.downloader.DownloadPowerProfile.CUSTOM) {
            p.edit()
                .putBoolean("dl_require_charging", policy.requiresCharging)
                .putBoolean("dl_require_battery_not_low", policy.requiresBatteryNotLow)
                .putBoolean("dl_require_storage_not_low", policy.requiresStorageNotLow)
                .putInt("dl_min_battery", policy.minBatteryPct)
                .apply()
            _downloadRequireCharging.value = policy.requiresCharging
            _downloadRequireBatteryNotLow.value = policy.requiresBatteryNotLow
            _downloadRequireStorageNotLow.value = policy.requiresStorageNotLow
            _downloadMinBattery.value = policy.minBatteryPct
        }
    }

    private val _downloadScheduleEnabled = MutableStateFlow(p.getBoolean("dl_schedule_enabled", false))
    val downloadScheduleEnabled: StateFlow<Boolean> = _downloadScheduleEnabled
    fun setDownloadScheduleEnabled(v: Boolean) { p.edit().putBoolean("dl_schedule_enabled", v).apply(); _downloadScheduleEnabled.value = v }

    private val _downloadScheduleStartHour = MutableStateFlow(p.getInt("dl_sched_start_h", 23).coerceIn(0, 23))
    val downloadScheduleStartHour: StateFlow<Int> = _downloadScheduleStartHour
    fun setDownloadScheduleStartHour(v: Int) { val c = v.coerceIn(0, 23); p.edit().putInt("dl_sched_start_h", c).apply(); _downloadScheduleStartHour.value = c }

    private val _downloadScheduleEndHour = MutableStateFlow(p.getInt("dl_sched_end_h", 7).coerceIn(0, 23))
    val downloadScheduleEndHour: StateFlow<Int> = _downloadScheduleEndHour
    fun setDownloadScheduleEndHour(v: Int) { val c = v.coerceIn(0, 23); p.edit().putInt("dl_sched_end_h", c).apply(); _downloadScheduleEndHour.value = c }

    // §es-114 (tranche 4) : branche sur AutoDeletePlanner — suppression
    // seulement apres seuil vu + delai + fenetre d'annulation (voir
    // DownloadsViewModel). Defaut inchange : desactive.
    private val _autoDeleteWatchedDownloads = MutableStateFlow(p.getBoolean("dl_auto_delete_watched", false))
    val autoDeleteWatchedDownloads: StateFlow<Boolean> = _autoDeleteWatchedDownloads
    fun setAutoDeleteWatchedDownloads(v: Boolean) { p.edit().putBoolean("dl_auto_delete_watched", v).apply(); _autoDeleteWatchedDownloads.value = v }

    private val _preDownloadNextCount = MutableStateFlow(p.getInt("dl_pre_next_count", 0).coerceIn(0, 5))
    val preDownloadNextCount: StateFlow<Int> = _preDownloadNextCount
    fun setPreDownloadNextCount(v: Int) { val c = v.coerceIn(0, 5); p.edit().putInt("dl_pre_next_count", c).apply(); _preDownloadNextCount.value = c }

    // ------------------------------------------------------------ §es-113/114 auto (tranche 4)
    // Opt-in explicite par serie (mediaId) ou par categorie de
    // bibliotheque ; exclusions prioritaires. Aucune valeur par defaut
    // n'active quoi que ce soit : ensembles vides, Wi-Fi seul, plafond
    // explicite par passe. Les episodes ne viennent que des sources
    // deja presentes (meme resolution de liens que le telechargement
    // manuel), aucun nouveau format/addon.
    private val _autoDownloadSeries = MutableStateFlow(loadStringSet("dl_auto_series"))
    val autoDownloadSeries: StateFlow<Set<String>> = _autoDownloadSeries
    fun setAutoDownloadSeries(mediaId: String, enabled: Boolean) {
        val next = if (enabled) _autoDownloadSeries.value + mediaId else _autoDownloadSeries.value - mediaId
        saveStringSet("dl_auto_series", next); _autoDownloadSeries.value = next
    }

    private val _autoDownloadCategories = MutableStateFlow(loadStringSet("dl_auto_categories"))
    val autoDownloadCategories: StateFlow<Set<String>> = _autoDownloadCategories
    fun setAutoDownloadCategory(category: String, enabled: Boolean) {
        val next = if (enabled) _autoDownloadCategories.value + category else _autoDownloadCategories.value - category
        saveStringSet("dl_auto_categories", next); _autoDownloadCategories.value = next
    }

    private val _autoDownloadExcludedSeries = MutableStateFlow(loadStringSet("dl_auto_excluded_series"))
    val autoDownloadExcludedSeries: StateFlow<Set<String>> = _autoDownloadExcludedSeries
    fun setAutoDownloadExcluded(mediaId: String, excluded: Boolean) {
        val next = if (excluded) _autoDownloadExcludedSeries.value + mediaId else _autoDownloadExcludedSeries.value - mediaId
        saveStringSet("dl_auto_excluded_series", next); _autoDownloadExcludedSeries.value = next
    }

    private val _autoDownloadWifiOnly = MutableStateFlow(p.getBoolean("dl_auto_wifi_only", true))
    val autoDownloadWifiOnly: StateFlow<Boolean> = _autoDownloadWifiOnly
    fun setAutoDownloadWifiOnly(v: Boolean) { p.edit().putBoolean("dl_auto_wifi_only", v).apply(); _autoDownloadWifiOnly.value = v }

    /** Plafond explicite d'episodes mis en file par passe automatique. */
    private val _autoDownloadCap = MutableStateFlow(p.getInt("dl_auto_cap", 3).coerceIn(1, 20))
    val autoDownloadCap: StateFlow<Int> = _autoDownloadCap
    fun setAutoDownloadCap(v: Int) { val c = v.coerceIn(1, 20); p.edit().putInt("dl_auto_cap", c).apply(); _autoDownloadCap.value = c }

    /** §es-114 : seuil « vu » (pourcentage) avant suppression automatique. */
    private val _autoDeleteThresholdPct = MutableStateFlow(p.getInt("dl_auto_delete_threshold_pct", 90).coerceIn(50, 100))
    val autoDeleteThresholdPct: StateFlow<Int> = _autoDeleteThresholdPct
    fun setAutoDeleteThresholdPct(v: Int) { val c = v.coerceIn(50, 100); p.edit().putInt("dl_auto_delete_threshold_pct", c).apply(); _autoDeleteThresholdPct.value = c }

    /** §es-114 : delai apres visionnage avant que la suppression soit proposee. */
    private val _autoDeleteDelayHours = MutableStateFlow(p.getInt("dl_auto_delete_delay_hours", 24).coerceIn(0, 720))
    val autoDeleteDelayHours: StateFlow<Int> = _autoDeleteDelayHours
    fun setAutoDeleteDelayHours(v: Int) { val c = v.coerceIn(0, 720); p.edit().putInt("dl_auto_delete_delay_hours", c).apply(); _autoDeleteDelayHours.value = c }

    /** §es-114 : suppressions annulees par l'utilisateur (taskIds), jamais reproposees. */
    private val _autoDeleteCancelled = MutableStateFlow(loadStringSet("dl_auto_delete_cancelled"))
    val autoDeleteCancelled: StateFlow<Set<String>> = _autoDeleteCancelled
    fun cancelAutoDelete(taskId: String) {
        val next = _autoDeleteCancelled.value + taskId
        saveStringSet("dl_auto_delete_cancelled", next); _autoDeleteCancelled.value = next
    }

    /**
     * §es-114 : echeances de suppression programmees (taskId -> epoch ms),
     * persistees pour que la fenetre d'annulation survive au processus.
     */
    private val _autoDeleteScheduled = MutableStateFlow(loadLongMap("dl_auto_delete_scheduled"))
    val autoDeleteScheduled: StateFlow<Map<String, Long>> = _autoDeleteScheduled
    fun setAutoDeleteScheduled(map: Map<String, Long>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        p.edit().putString("dl_auto_delete_scheduled", obj.toString()).apply()
        _autoDeleteScheduled.value = map
    }

    /**
     * §es-117 : hors-ligne strict, opt-in, défaut inactif. Publié dans
     * [dev.endlesssea.core.net.EsNet] (même principe que le proxy) pour que
     * l'intercepteur HTTP central bloque avant toute connexion.
     */
    private val _strictOffline = MutableStateFlow(p.getBoolean("dl_strict_offline", false))
    val strictOffline: StateFlow<Boolean> = _strictOffline
    fun setStrictOffline(v: Boolean) {
        p.edit().putBoolean("dl_strict_offline", v).apply(); _strictOffline.value = v
        dev.endlesssea.core.net.EsNet.strictOffline = v
    }

    /**
     * §es-113 : passe automatique en arrière-plan (découverte + mise en
     * file), opt-in explicite, défaut inactif. Bornée par le plafond par
     * passe et les contraintes WorkManager (voir AutoDownloadWorker).
     */
    private val _autoDownloadBackground = MutableStateFlow(p.getBoolean("dl_auto_background", false))
    val autoDownloadBackground: StateFlow<Boolean> = _autoDownloadBackground
    fun setAutoDownloadBackground(v: Boolean) {
        p.edit().putBoolean("dl_auto_background", v).apply(); _autoDownloadBackground.value = v
    }

    private fun loadStringSet(key: String): Set<String> = runCatching {
        val arr = JSONArray(p.getString(key, "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { v -> v.isNotBlank() } }.toSet()
    }.getOrDefault(emptySet())

    private fun saveStringSet(key: String, values: Set<String>) {
        val arr = JSONArray()
        values.sorted().forEach { arr.put(it) }
        p.edit().putString(key, arr.toString()).apply()
    }

    private fun loadLongMap(key: String): Map<String, Long> = runCatching {
        val obj = JSONObject(p.getString(key, "{}") ?: "{}")
        buildMap { obj.keys().forEach { k -> put(k, obj.optLong(k)) } }
    }.getOrDefault(emptyMap())

    // ------------------------------------------------------------ Torrent / TorrServer
    // torrserver_url : stockage seul depuis la tranche 1 (aucun client
    // TorrServer, UI retiree). Cle conservee, valeur jamais effacee.
    private val _torrServerUrl = MutableStateFlow(p.getString("torrserver_url", "") ?: "")
    val torrServerUrl: StateFlow<String> = _torrServerUrl
    fun setTorrServerUrl(v: String) { val t = v.trim(); p.edit().putString("torrserver_url", t).apply(); _torrServerUrl.value = t }

    private val _dhtEnabled = MutableStateFlow(p.getBoolean("torrent_dht", true))
    val dhtEnabled: StateFlow<Boolean> = _dhtEnabled
    fun setDhtEnabled(v: Boolean) {
        p.edit().putBoolean("torrent_dht", v).apply(); _dhtEnabled.value = v
        dev.endlesssea.app.torrent.TorrentPeerDiscovery.dhtEnabled = v
    }

    private val _pexEnabled = MutableStateFlow(p.getBoolean("torrent_pex", true))
    val pexEnabled: StateFlow<Boolean> = _pexEnabled
    fun setPexEnabled(v: Boolean) {
        p.edit().putBoolean("torrent_pex", v).apply(); _pexEnabled.value = v
        dev.endlesssea.app.torrent.TorrentPeerDiscovery.pexEnabled = v
    }

    // ------------------------------------------------------------ Proxy & Custom User-Agent
    private val _customUserAgent = MutableStateFlow(p.getString("net_user_agent", "") ?: "")
    val customUserAgent: StateFlow<String> = _customUserAgent
    fun setCustomUserAgent(v: String) {
        val t = v.trim()
        p.edit().putString("net_user_agent", t).apply(); _customUserAgent.value = t
        dev.endlesssea.core.net.EsNet.customUserAgent = t
    }

    private val _proxyType = MutableStateFlow(p.getString("net_proxy_type", "none") ?: "none")
    val proxyType: StateFlow<String> = _proxyType
    fun setProxyType(v: String) {
        val safe = v.takeIf { it in setOf("none", "http", "socks") } ?: "none"
        p.edit().putString("net_proxy_type", safe).apply(); _proxyType.value = safe
        dev.endlesssea.core.net.EsNet.proxyType = safe
    }

    private val _proxyHost = MutableStateFlow(p.getString("net_proxy_host", "") ?: "")
    val proxyHost: StateFlow<String> = _proxyHost
    fun setProxyHost(v: String) {
        val t = v.trim()
        p.edit().putString("net_proxy_host", t).apply(); _proxyHost.value = t
        dev.endlesssea.core.net.EsNet.proxyHost = t
    }

    private val _proxyPort = MutableStateFlow(p.getInt("net_proxy_port", 8080).coerceIn(1, 65535))
    val proxyPort: StateFlow<Int> = _proxyPort
    fun setProxyPort(v: Int) {
        val c = v.coerceIn(1, 65535)
        p.edit().putInt("net_proxy_port", c).apply(); _proxyPort.value = c
        dev.endlesssea.core.net.EsNet.proxyPort = c
    }

    private val _proxyUser = MutableStateFlow(p.getString("net_proxy_user", "") ?: "")
    val proxyUser: StateFlow<String> = _proxyUser
    fun setProxyUser(v: String) {
        val t = v.trim()
        p.edit().putString("net_proxy_user", t).apply(); _proxyUser.value = t
        dev.endlesssea.core.net.EsNet.proxyUser = t
    }

    /**
     * §chantier-C — mot de passe du proxy HTTP. L'utilisateur était
     * réglable mais `EsNet.proxyPassword` restait toujours vide :
     * l'authentification Basic ne pouvait jamais aboutir. Stocké
     * chiffré au coffre sous `net_proxy_password_vault` (suffixe
     * `_vault` exclu des sauvegardes en clair), publié dans EsNet.
     * SOCKS reste sans authentification (dit dans l'UI).
     */
    private val _proxyPassword = MutableStateFlow(
        vault?.decrypt(p.getString("net_proxy_password_vault", null)) ?: "",
    )
    val proxyPassword: StateFlow<String> = _proxyPassword
    fun setProxyPassword(v: String) {
        _proxyPassword.value = v
        val encrypted = if (v.isEmpty()) null else vault?.encrypt(v)
        if (encrypted == null) {
            p.edit().remove("net_proxy_password_vault").apply()
        } else {
            p.edit().putString("net_proxy_password_vault", encrypted).apply()
        }
        dev.endlesssea.core.net.EsNet.proxyPassword = v
    }

    // ------------------------------------------------------------ SMB / FTP / WebDAV & Media Servers (Jellyfin, Seerr, Navidrome, Audiobookshelf, Syncplay)
    // Stockage seul depuis la tranche 1 (voir doc de classe) : aucun client
    // ne lit ces valeurs et leur UI a ete retiree. Cles conservees telles
    // quelles pour ne perdre aucun reglage 2.0.29.
    private val _networkShares = MutableStateFlow(loadShares())
    val networkShares: StateFlow<List<NetworkShareConfig>> = _networkShares

    fun addShare(share: NetworkShareConfig) {
        val next = (_networkShares.value.filterNot { it.id == share.id } + share)
        saveShares(next)
    }

    fun removeShare(id: String) {
        saveShares(_networkShares.value.filterNot { it.id == id })
    }

    private fun saveShares(list: List<NetworkShareConfig>) {
        val arr = JSONArray().apply {
            list.forEach { s ->
                put(
                    JSONObject().put("id", s.id).put("protocol", s.protocol).put("label", s.label)
                        .put("host", s.host).put("port", s.port).put("username", s.username).put("path", s.path),
                )
            }
        }
        p.edit().putString("net_shares_json", arr.toString()).apply()
        _networkShares.value = list
    }

    private fun loadShares(): List<NetworkShareConfig> = runCatching {
        val arr = JSONArray(p.getString("net_shares_json", "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            NetworkShareConfig(
                id = o.optString("id"),
                protocol = o.optString("protocol", "SMB"),
                label = o.optString("label"),
                host = o.optString("host"),
                port = o.optInt("port", 445),
                username = o.optString("username"),
                path = o.optString("path"),
            )
        }
    }.getOrDefault(emptyList())

    private val _jellyfinUrl = MutableStateFlow(p.getString("jellyfin_url", "") ?: "")
    val jellyfinUrl: StateFlow<String> = _jellyfinUrl
    fun setJellyfinUrl(v: String) { val t = v.trim(); p.edit().putString("jellyfin_url", t).apply(); _jellyfinUrl.value = t }

    private val _jellyfinApiKey = MutableStateFlow(dev.endlesssea.app.security.VaultedSecretPref.read(p, "jellyfin_key", vault))
    val jellyfinApiKey: StateFlow<String> = _jellyfinApiKey
    fun setJellyfinApiKey(v: String) { val t = v.trim(); dev.endlesssea.app.security.VaultedSecretPref.write(p, "jellyfin_key", t, vault); _jellyfinApiKey.value = t }

    private val _seerrUrl = MutableStateFlow(p.getString("seerr_url", "") ?: "")
    val seerrUrl: StateFlow<String> = _seerrUrl
    fun setSeerrUrl(v: String) { val t = v.trim(); p.edit().putString("seerr_url", t).apply(); _seerrUrl.value = t }

    private val _navidromeUrl = MutableStateFlow(p.getString("navidrome_url", "") ?: "")
    val navidromeUrl: StateFlow<String> = _navidromeUrl
    fun setNavidromeUrl(v: String) { val t = v.trim(); p.edit().putString("navidrome_url", t).apply(); _navidromeUrl.value = t }

    private val _audiobookshelfUrl = MutableStateFlow(p.getString("audiobookshelf_url", "") ?: "")
    val audiobookshelfUrl: StateFlow<String> = _audiobookshelfUrl
    fun setAudiobookshelfUrl(v: String) { val t = v.trim(); p.edit().putString("audiobookshelf_url", t).apply(); _audiobookshelfUrl.value = t }

    // Tranche 15 F : aucun serveur par défaut, valeur déjà saisie conservée.
    private val _syncplayServer = MutableStateFlow(p.getString("syncplay_server", "") ?: "")
    val syncplayServer: StateFlow<String> = _syncplayServer
    fun setSyncplayServer(v: String) { val t = v.trim(); p.edit().putString("syncplay_server", t).apply(); _syncplayServer.value = t }

    init {
        // Publication initiale DHT/PEX (voir doc de classe). Placee en fin
        // de classe pour ne lire les StateFlow qu'une fois initialises.
        dev.endlesssea.app.torrent.TorrentPeerDiscovery.dhtEnabled = _dhtEnabled.value
        dev.endlesssea.app.torrent.TorrentPeerDiscovery.pexEnabled = _pexEnabled.value
    }

    fun syncNetGlobals() {
        dev.endlesssea.app.torrent.TorrentPeerDiscovery.dhtEnabled = _dhtEnabled.value
        dev.endlesssea.app.torrent.TorrentPeerDiscovery.pexEnabled = _pexEnabled.value
        dev.endlesssea.core.net.EsNet.customUserAgent = _customUserAgent.value
        dev.endlesssea.core.net.EsNet.proxyType = _proxyType.value
        dev.endlesssea.core.net.EsNet.proxyHost = _proxyHost.value
        dev.endlesssea.core.net.EsNet.proxyPort = _proxyPort.value
        dev.endlesssea.core.net.EsNet.proxyUser = _proxyUser.value
        dev.endlesssea.core.net.EsNet.proxyPassword = _proxyPassword.value
        dev.endlesssea.core.net.EsNet.strictOffline = _strictOffline.value
    }

    fun isInScheduledWindow(hourOfDay: Int): Boolean {
        if (!_downloadScheduleEnabled.value) return true
        val start = _downloadScheduleStartHour.value
        val end = _downloadScheduleEndHour.value
        return if (start <= end) hourOfDay in start until end else (hourOfDay >= start || hourOfDay < end)
    }

    fun buildConstraintPolicy(
        wifiOnly: Boolean,
        allowMobileData: Boolean,
    ): dev.endlesssea.downloader.DownloadConstraintPolicy = dev.endlesssea.downloader.DownloadConstraintPolicy(
        requiresUnmeteredNetwork = wifiOnly && !allowMobileData,
        requiresCharging = _downloadRequireCharging.value,
        requiresBatteryNotLow = _downloadRequireBatteryNotLow.value,
        requiresStorageNotLow = _downloadRequireStorageNotLow.value,
        minBatteryPct = _downloadMinBattery.value,
        offPeakOnly = _downloadScheduleEnabled.value,
        offPeakStartHour = _downloadScheduleStartHour.value,
        offPeakEndHour = _downloadScheduleEndHour.value,
        powerProfile = dev.endlesssea.downloader.DownloadPowerProfile.of(_downloadPowerProfile.value),
    )
    /**
     * §backup (tranche 1) : relit tous les flux depuis les préférences
     * partagées après une restauration, avec exactement les mêmes
     * clés, défauts et normalisations que les initialiseurs.
     */
    fun reload() {
        _torrentMobileData.value = p.getBoolean("torrent_mobile_data", false)
        _downloadMinBattery.value = p.getInt("dl_min_battery", 15).coerceIn(0, 60)
        _downloadRequireCharging.value = p.getBoolean("dl_require_charging", false)
        _downloadRequireBatteryNotLow.value = p.getBoolean("dl_require_battery_not_low", true)
        _downloadRequireStorageNotLow.value = p.getBoolean("dl_require_storage_not_low", true)
        _downloadScheduleEnabled.value = p.getBoolean("dl_schedule_enabled", false)
        _downloadScheduleStartHour.value = p.getInt("dl_sched_start_h", 23).coerceIn(0, 23)
        _downloadScheduleEndHour.value = p.getInt("dl_sched_end_h", 7).coerceIn(0, 23)
        _autoDeleteWatchedDownloads.value = p.getBoolean("dl_auto_delete_watched", false)
        _preDownloadNextCount.value = p.getInt("dl_pre_next_count", 0).coerceIn(0, 5)
        _autoDownloadSeries.value = loadStringSet("dl_auto_series")
        _autoDownloadCategories.value = loadStringSet("dl_auto_categories")
        _autoDownloadExcludedSeries.value = loadStringSet("dl_auto_excluded_series")
        _autoDownloadWifiOnly.value = p.getBoolean("dl_auto_wifi_only", true)
        _autoDownloadCap.value = p.getInt("dl_auto_cap", 3).coerceIn(1, 20)
        _autoDeleteThresholdPct.value = p.getInt("dl_auto_delete_threshold_pct", 90).coerceIn(50, 100)
        _autoDeleteDelayHours.value = p.getInt("dl_auto_delete_delay_hours", 24).coerceIn(0, 720)
        _autoDeleteCancelled.value = loadStringSet("dl_auto_delete_cancelled")
        _autoDeleteScheduled.value = loadLongMap("dl_auto_delete_scheduled")
        _strictOffline.value = p.getBoolean("dl_strict_offline", false)
        _autoDownloadBackground.value = p.getBoolean("dl_auto_background", false)
        _torrServerUrl.value = p.getString("torrserver_url", "") ?: ""
        _dhtEnabled.value = p.getBoolean("torrent_dht", true)
        _pexEnabled.value = p.getBoolean("torrent_pex", true)
        _customUserAgent.value = p.getString("net_user_agent", "") ?: ""
        _proxyType.value = p.getString("net_proxy_type", "none") ?: "none"
        _proxyHost.value = p.getString("net_proxy_host", "") ?: ""
        _proxyPort.value = p.getInt("net_proxy_port", 8080).coerceIn(1, 65535)
        _proxyUser.value = p.getString("net_proxy_user", "") ?: ""
        _proxyPassword.value =
            vault?.decrypt(p.getString("net_proxy_password_vault", null)) ?: ""
        _networkShares.value = loadShares()
        _jellyfinUrl.value = p.getString("jellyfin_url", "") ?: ""
        _jellyfinApiKey.value = dev.endlesssea.app.security.VaultedSecretPref.read(p, "jellyfin_key", vault)
        _seerrUrl.value = p.getString("seerr_url", "") ?: ""
        _navidromeUrl.value = p.getString("navidrome_url", "") ?: ""
        _audiobookshelfUrl.value = p.getString("audiobookshelf_url", "") ?: ""
        _syncplayServer.value = p.getString("syncplay_server", "") ?: "" // tranche 15 F : aucun serveur par défaut, valeur déjà saisie conservée
        syncNetGlobals()
        dev.endlesssea.app.torrent.TorrentPeerDiscovery.dhtEnabled = _dhtEnabled.value
        dev.endlesssea.app.torrent.TorrentPeerDiscovery.pexEnabled = _pexEnabled.value
    }

}
