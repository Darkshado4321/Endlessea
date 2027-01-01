package dev.endlesssea.app.ui.theme

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * §accent-palette (ES-013) : « suivre la palette » ne doit pas retomber
 * sur le bleu par défaut à la relecture.
 *
 * Régression couverte : la valeur "palette" était bien écrite dans le
 * DataStore par setAccentPreset/setPaletteId, mais la relecture
 * (Preferences.toThemeConfig) ne reconnaissait que "custom" et les
 * accents nommés ; "palette" retombait donc sur
 * [AppPrefs.DEFAULT_ACCENT] dès la première émission du flux, et
 * l'accord ambiance/accent était perdu au redémarrage.
 */
class AccentFollowPaletteRoundTripTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun normalizeAccentKeyKeepsFollowPaletteAndValidCustomOnly() {
        // Suivre la palette : toujours valide, jamais remplacé par le bleu.
        assertEquals(
            ThemeConfig.ACCENT_FOLLOW_PALETTE,
            ThemeDataStore.normalizeAccentKey(ThemeConfig.ACCENT_FOLLOW_PALETTE, customAccentArgb = null),
        )
        assertEquals(
            ThemeConfig.ACCENT_FOLLOW_PALETTE,
            ThemeDataStore.normalizeAccentKey(
                ThemeConfig.ACCENT_FOLLOW_PALETTE,
                customAccentArgb = 0xFFFF0000L,
                fallback = "sakura",
            ),
        )
        // Accent nommé connu : conservé.
        assertEquals("emeraude", ThemeDataStore.normalizeAccentKey("emeraude", customAccentArgb = null))
        // Custom : valide seulement avec sa couleur.
        assertEquals(
            ThemeConfig.CUSTOM_ACCENT_KEY,
            ThemeDataStore.normalizeAccentKey(ThemeConfig.CUSTOM_ACCENT_KEY, customAccentArgb = 0xFFFF0000L),
        )
        assertEquals(
            AppPrefs.DEFAULT_ACCENT,
            ThemeDataStore.normalizeAccentKey(ThemeConfig.CUSTOM_ACCENT_KEY, customAccentArgb = null),
        )
        // Inconnu / absent : repli explicite.
        assertEquals(AppPrefs.DEFAULT_ACCENT, ThemeDataStore.normalizeAccentKey("inconnu", customAccentArgb = null))
        assertEquals(AppPrefs.DEFAULT_ACCENT, ThemeDataStore.normalizeAccentKey(null, customAccentArgb = null))
        assertEquals(
            "sakura",
            ThemeDataStore.normalizeAccentKey("inconnu", customAccentArgb = null, fallback = "sakura"),
        )
    }

    @Test
    fun followPaletteSurvivesDataStoreWriteAndReRead() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val file = tempFolder.newFile("accent_follow_palette.preferences_pb")
            val dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val store = ThemeDataStore(dataStore = dataStore, legacyPrefs = null, scope = scope)

            // Écriture : choisir une ambiance puis « suivre l'ambiance ».
            store.setPaletteId("sakura")
            store.setAccentPreset(ThemeConfig.ACCENT_FOLLOW_PALETTE)
            assertEquals(ThemeConfig.ACCENT_FOLLOW_PALETTE, store.themeConfig.value.accentKey)
            assertTrue(store.themeConfig.value.accentFollowsPalette)

            // La valeur brute "palette" doit bien atteindre le fichier.
            withTimeout(TIMEOUT_MS) {
                while (true) {
                    val values = dataStore.data.first().asMap().values
                    if (ThemeConfig.ACCENT_FOLLOW_PALETTE in values && "sakura" in values) break
                    delay(POLL_MS)
                }
            }

            // Relecture : on écrit directement dans le DataStore, comme le
            // ferait un redémarrage relisant le fichier, avec une autre
            // ambiance pour prouver que l'émission relue a été traitée.
            // Avant le correctif, accentKey retombait ici sur "bleu".
            dataStore.edit { prefs ->
                prefs[booleanPreferencesKey("migrated_from_prefs")] = true
                prefs[stringPreferencesKey("palette_id")] = "foret"
                prefs[stringPreferencesKey("accent_key")] = ThemeConfig.ACCENT_FOLLOW_PALETTE
            }
            withTimeout(TIMEOUT_MS) {
                while (true) {
                    val config = store.themeConfig.value
                    if (config.paletteId == "foret" &&
                        config.accentKey == ThemeConfig.ACCENT_FOLLOW_PALETTE
                    ) {
                        break
                    }
                    delay(POLL_MS)
                }
            }
            assertTrue(store.themeConfig.value.accentFollowsPalette)
            // L'accent effectif suit bien la nouvelle ambiance (forêt),
            // pas le bleu par défaut.
            assertEquals(
                AppPrefs.ACCENTS.getValue(AppPalettes.byId("foret").accent),
                store.themeConfig.value.effectiveAccentArgb(),
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun applyFullConfigKeepsFollowPaletteInsteadOfFreezingPaletteAccent() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val file = tempFolder.newFile("accent_follow_apply.preferences_pb")
            val dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val store = ThemeDataStore(dataStore = dataStore, legacyPrefs = null, scope = scope)

            store.applyFullConfig(
                ThemeConfig(
                    accentKey = ThemeConfig.ACCENT_FOLLOW_PALETTE,
                    paletteId = "sakura",
                ),
            )
            // Avant le correctif, applyFullConfig figeait l'accent propre
            // de la palette ("sakura") au lieu de garder « suivre ».
            assertEquals(ThemeConfig.ACCENT_FOLLOW_PALETTE, store.themeConfig.value.accentKey)
            assertEquals("sakura", store.themeConfig.value.paletteId)

            withTimeout(TIMEOUT_MS) {
                while (true) {
                    val values = dataStore.data.first().asMap().values
                    if (ThemeConfig.ACCENT_FOLLOW_PALETTE in values && "sakura" in values) break
                    delay(POLL_MS)
                }
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun customThemeJsonRoundTripKeepsFollowPalette() {
        val theme = CustomUserTheme(
            id = "custom_test",
            name = "Test",
            accentKey = ThemeConfig.ACCENT_FOLLOW_PALETTE,
            paletteId = "sakura",
        )
        val decoded = ThemeManager.decodeThemes(ThemeManager.encodeThemes(listOf(theme)))
        assertEquals(1, decoded.size)
        assertEquals(ThemeConfig.ACCENT_FOLLOW_PALETTE, decoded.single().accentKey)
        assertEquals("sakura", decoded.single().paletteId)
        assertTrue(decoded.single().toThemeConfig().accentFollowsPalette)
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val POLL_MS = 25L
    }
}
