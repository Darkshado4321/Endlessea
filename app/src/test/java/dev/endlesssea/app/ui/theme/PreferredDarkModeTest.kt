package dev.endlesssea.app.ui.theme

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import dev.endlesssea.app.di.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * §backup-restauration (ES-010, reste tranche 1) : `preferred_dark_mode`
 * a enfin un setter dédié.
 *
 * Régression couverte : la valeur était exportée dans le backup v3 mais
 * aucun setter ne permettait de la restaurer quand le mode restauré
 * était clair/système — l'ancienne préférence sombre subsistait et le
 * basculeur clair/sombre repartait sur la mauvaise variante.
 */
class PreferredDarkModeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun normalizeAcceptsOnlyDarkAndAmoled() {
        assertEquals(
            AppPrefs.THEME_DARK,
            ThemeDataStore.normalizePreferredDarkMode(AppPrefs.THEME_DARK),
        )
        assertEquals(
            AppPrefs.THEME_AMOLED,
            ThemeDataStore.normalizePreferredDarkMode(AppPrefs.THEME_AMOLED),
        )
        // Clair/système ne sont pas des variantes sombres : repli sûr.
        assertEquals(
            AppPrefs.THEME_DARK,
            ThemeDataStore.normalizePreferredDarkMode(AppPrefs.THEME_LIGHT),
        )
        assertEquals(
            AppPrefs.THEME_DARK,
            ThemeDataStore.normalizePreferredDarkMode(AppPrefs.THEME_SYSTEM),
        )
        // Absent ou hors domaine (backup corrompu / version future).
        assertEquals(AppPrefs.THEME_DARK, ThemeDataStore.normalizePreferredDarkMode(null))
        assertEquals(AppPrefs.THEME_DARK, ThemeDataStore.normalizePreferredDarkMode(-1))
        assertEquals(AppPrefs.THEME_DARK, ThemeDataStore.normalizePreferredDarkMode(99))
        // Repli explicite respecté, lui-même ramené dans le domaine.
        assertEquals(
            AppPrefs.THEME_AMOLED,
            ThemeDataStore.normalizePreferredDarkMode(null, fallback = AppPrefs.THEME_AMOLED),
        )
        assertEquals(
            AppPrefs.THEME_DARK,
            ThemeDataStore.normalizePreferredDarkMode(null, fallback = AppPrefs.THEME_LIGHT),
        )
    }

    @Test
    fun setterAppliesWithoutChangingCurrentModeAndPersists() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val file = tempFolder.newFile("preferred_dark.preferences_pb")
            val dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val store = ThemeDataStore(dataStore = dataStore, legacyPrefs = null, scope = scope)

            // Cas backup : mode courant clair, préférence sombre AMOLED.
            store.setThemeMode(AppPrefs.THEME_LIGHT)
            val applied = store.setPreferredDarkMode(AppPrefs.THEME_AMOLED)
            assertEquals(AppPrefs.THEME_AMOLED, applied)
            assertEquals(AppPrefs.THEME_AMOLED, store.preferredDarkMode.value)
            // Le mode courant n'a pas bougé : seule la variante préférée change.
            assertEquals(AppPrefs.THEME_LIGHT, store.themeConfig.value.themeMode)

            // Valeur hors domaine : repli sombre, retourné à l'appelant.
            assertEquals(AppPrefs.THEME_DARK, store.setPreferredDarkMode(99))
            assertEquals(AppPrefs.THEME_DARK, store.preferredDarkMode.value)
            store.setPreferredDarkMode(AppPrefs.THEME_AMOLED)

            // La valeur brute atteint bien le fichier DataStore.
            withTimeout(TIMEOUT_MS) {
                while (true) {
                    val prefs = dataStore.data.first()
                    if (prefs[intPreferencesKey("preferred_dark_mode")] == AppPrefs.THEME_AMOLED) break
                    delay(POLL_MS)
                }
            }

            // Relecture (redémarrage / restauration externe) : une valeur
            // valide est reprise, une valeur invalide garde la courante.
            dataStore.edit { prefs ->
                prefs[booleanPreferencesKey("migrated_from_prefs")] = true
                prefs[intPreferencesKey("preferred_dark_mode")] = AppPrefs.THEME_DARK
            }
            withTimeout(TIMEOUT_MS) {
                while (store.preferredDarkMode.value != AppPrefs.THEME_DARK) delay(POLL_MS)
            }
            dataStore.edit { prefs ->
                prefs[intPreferencesKey("preferred_dark_mode")] = AppPrefs.THEME_LIGHT
            }
            // Laisser l'émission arriver : la préférence ne doit pas
            // devenir « clair ».
            delay(300)
            assertEquals(AppPrefs.THEME_DARK, store.preferredDarkMode.value)
        } finally {
            scope.cancel()
        }
    }

    private companion object {
        // CI virtualisée : la première écriture DataStore peut dépasser 10 s
        // lorsque Robolectric et les 1 400 tests partagent le même disque.
        const val TIMEOUT_MS = 30_000L
        const val POLL_MS = 25L
    }
}
