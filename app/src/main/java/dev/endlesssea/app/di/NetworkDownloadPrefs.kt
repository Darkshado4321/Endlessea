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
 */
class NetworkDownloadPrefs(private val p: SharedPreferences) {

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

    private val _autoDeleteWatchedDownloads = MutableStateFlow(p.getBoolean("dl_auto_delete_watched", false))
    val autoDeleteWatchedDownloads: StateFlow<Boolean> = _autoDeleteWatchedDownloads
    fun setAutoDeleteWatchedDownloads(v: Boolean) { p.edit().putBoolean("dl_auto_delete_watched", v).apply(); _autoDeleteWatchedDownloads.value = v }

    private val _preDownloadNextCount = MutableStateFlow(p.getInt("dl_pre_next_count", 0).coerceIn(0, 5))
    val preDownloadNextCount: StateFlow<Int> = _preDownloadNextCount
    fun setPreDownloadNextCount(v: Int) { val c = v.coerceIn(0, 5); p.edit().putInt("dl_pre_next_count", c).apply(); _preDownloadNextCount.value = c }

    // ------------------------------------------------------------ Torrent / TorrServer
    private val _torrServerUrl = MutableStateFlow(p.getString("torrserver_url", "") ?: "")
    val torrServerUrl: StateFlow<String> = _torrServerUrl
    fun setTorrServerUrl(v: String) { val t = v.trim(); p.edit().putString("torrserver_url", t).apply(); _torrServerUrl.value = t }

    private val _dhtEnabled = MutableStateFlow(p.getBoolean("torrent_dht", true))
    val dhtEnabled: StateFlow<Boolean> = _dhtEnabled
    fun setDhtEnabled(v: Boolean) { p.edit().putBoolean("torrent_dht", v).apply(); _dhtEnabled.value = v }

    private val _pexEnabled = MutableStateFlow(p.getBoolean("torrent_pex", true))
    val pexEnabled: StateFlow<Boolean> = _pexEnabled
    fun setPexEnabled(v: Boolean) { p.edit().putBoolean("torrent_pex", v).apply(); _pexEnabled.value = v }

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

    // ------------------------------------------------------------ SMB / FTP / WebDAV & Media Servers (Jellyfin, Seerr, Navidrome, Audiobookshelf, Syncplay)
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

    private val _jellyfinApiKey = MutableStateFlow(p.getString("jellyfin_key", "") ?: "")
    val jellyfinApiKey: StateFlow<String> = _jellyfinApiKey
    fun setJellyfinApiKey(v: String) { val t = v.trim(); p.edit().putString("jellyfin_key", t).apply(); _jellyfinApiKey.value = t }

    private val _seerrUrl = MutableStateFlow(p.getString("seerr_url", "") ?: "")
    val seerrUrl: StateFlow<String> = _seerrUrl
    fun setSeerrUrl(v: String) { val t = v.trim(); p.edit().putString("seerr_url", t).apply(); _seerrUrl.value = t }

    private val _navidromeUrl = MutableStateFlow(p.getString("navidrome_url", "") ?: "")
    val navidromeUrl: StateFlow<String> = _navidromeUrl
    fun setNavidromeUrl(v: String) { val t = v.trim(); p.edit().putString("navidrome_url", t).apply(); _navidromeUrl.value = t }

    private val _audiobookshelfUrl = MutableStateFlow(p.getString("audiobookshelf_url", "") ?: "")
    val audiobookshelfUrl: StateFlow<String> = _audiobookshelfUrl
    fun setAudiobookshelfUrl(v: String) { val t = v.trim(); p.edit().putString("audiobookshelf_url", t).apply(); _audiobookshelfUrl.value = t }

    private val _syncplayServer = MutableStateFlow(p.getString("syncplay_server", "syncplay.pl:8999") ?: "syncplay.pl:8999")
    val syncplayServer: StateFlow<String> = _syncplayServer
    fun setSyncplayServer(v: String) { val t = v.trim(); p.edit().putString("syncplay_server", t).apply(); _syncplayServer.value = t }

    fun syncNetGlobals() {
        dev.endlesssea.core.net.EsNet.customUserAgent = _customUserAgent.value
        dev.endlesssea.core.net.EsNet.proxyType = _proxyType.value
        dev.endlesssea.core.net.EsNet.proxyHost = _proxyHost.value
        dev.endlesssea.core.net.EsNet.proxyPort = _proxyPort.value
        dev.endlesssea.core.net.EsNet.proxyUser = _proxyUser.value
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
}
