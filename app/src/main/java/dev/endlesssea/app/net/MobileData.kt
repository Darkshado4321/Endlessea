package dev.endlesssea.app.net

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager

/** Garde-fous réseau et batterie partagés entre AppModule, Torrents et WorkManager. */
object MobileData {
    const val PREF_FILE = dev.endlesssea.app.PrefsFiles.FILE
    const val PREF_KEY = "allow_mobile_data"
    const val WIFI_ONLY_KEY = "wifi_only"

    /** Clé du hors-ligne strict (ES-117), même fichier que [dev.endlesssea.app.di.AppPrefs]. */
    const val STRICT_OFFLINE_KEY = "dl_strict_offline"

    /**
     * Hors-ligne strict lu depuis la préférence persistée, pas depuis le
     * volatile [dev.endlesssea.core.net.EsNet.strictOffline]: un worker ou
     * un service démarré dans un processus frais (avant toute construction
     * d'AppPrefs) doit voir le vrai réglage, sinon il partait sur le réseau
     * malgré le mode strict.
     */
    fun strictOffline(context: Context): Boolean =
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            .getBoolean(STRICT_OFFLINE_KEY, false)

    /**
     * État réseau unique (chantier M) : voir
     * [dev.endlesssea.core.net.OfflinePolicy]. À consulter avant tout appel
     * automatique et pour les états vides hors ligne.
     */
    fun availability(context: Context): dev.endlesssea.core.net.NetworkAvailability =
        dev.endlesssea.core.net.OfflinePolicy.decide(
            strictOffline = strictOffline(context),
            hasNetwork = isNetworkConnected(context),
        )

    fun allowed(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val wifiOnly = prefs.getBoolean(WIFI_ONLY_KEY, true)
        val allowMobile = prefs.getBoolean(PREF_KEY, false)
        if (allowMobile && !wifiOnly) return isNetworkConnected(context)
        return isUnmeteredWifi(context)
    }

    fun isNetworkConnected(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isUnmeteredWifi(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        val unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val wifiOrEth = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return unmetered && wifiOrEth
    }

    fun isChargingAndBatteryOk(context: Context, minBattery: Int, requireCharging: Boolean): Boolean {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return true
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        if (requireCharging && !charging) return false
        if (minBattery <= 0 || charging) return true
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return true
        val pct = (level * 100) / scale
        return pct >= minBattery
    }
}

