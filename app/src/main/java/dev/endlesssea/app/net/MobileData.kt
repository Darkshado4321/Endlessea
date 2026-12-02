package dev.endlesssea.app.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Données mobiles : le réglage vit dans Statistiques, clé partagée avec [dev.endlesssea.app.di.AppPrefs]. */
object MobileData {
    const val PREF_FILE = "endless_sea_prefs"
    const val PREF_KEY = "allow_mobile_data"

    fun allowed(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        if (prefs.getBoolean(PREF_KEY, true)) return true
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = manager.activeNetwork ?: return true
        val caps = manager.getNetworkCapabilities(network) ?: return true
        val unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return unmetered
    }
}
