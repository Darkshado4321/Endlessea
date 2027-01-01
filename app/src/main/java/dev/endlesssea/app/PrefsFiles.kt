package dev.endlesssea.app

/**
 * Noms de fichiers de préférences partagés.
 *
 * §deduplication : le nom du fichier SharedPreferences `endless_sea_prefs`
 * était codé en dur dans une dizaine de fichiers (AppPrefs, EsImages,
 * MobileData, Max13cPrefs, PlayerUiPrefs, ThemeDataStore, …). Un renommage
 * ou une divergence entre deux copies divisait silencieusement les
 * préférences entre deux fichiers. Il existe désormais une source unique.
 * Tous les `getSharedPreferences(...)` doivent référencer [FILE].
 */
object PrefsFiles {
    const val FILE = "endless_sea_prefs"
}
