package dev.endlesssea.app.ui.theme

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.endlesssea.app.di.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ThemeManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createManager(scope: CoroutineScope): ThemeManager {
        val ds = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { tempFolder.newFile("theme_${System.nanoTime()}.preferences_pb") },
        )
        val store = ThemeDataStore(dataStore = ds, legacyPrefs = null, scope = scope)
        return ThemeManager(themeDataStore = store, uiModeManager = null, syncLegacyPrefs = null, scope = scope)
    }

    @Test
    fun `toggleDarkLightMode preserves preferred AMOLED or Dark variant`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val manager = createManager(scope)
            assertEquals(AppPrefs.THEME_SYSTEM, manager.themeConfig.value.themeMode)
            manager.setThemeMode(AppPrefs.THEME_AMOLED)
            assertEquals(AppPrefs.THEME_AMOLED, manager.themeConfig.value.themeMode)

            val light = manager.toggleDarkLightMode(systemIsDark = true)
            assertEquals(AppPrefs.THEME_LIGHT, light)
            assertFalse(manager.isDarkActive(systemIsDark = true))

            val backToAmoled = manager.toggleDarkLightMode(systemIsDark = true)
            assertEquals(AppPrefs.THEME_AMOLED, backToAmoled)
            assertTrue(manager.isDarkActive(systemIsDark = false))

            manager.setThemeMode(AppPrefs.THEME_DARK)
            assertEquals(AppPrefs.THEME_LIGHT, manager.toggleDarkLightMode(systemIsDark = false))
            assertEquals(AppPrefs.THEME_DARK, manager.toggleDarkLightMode(systemIsDark = false))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `save apply and delete custom themes persist through DataStore`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val file = tempFolder.newFile("custom_themes.preferences_pb")
            val ds1 = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val store1 = ThemeDataStore(dataStore = ds1, legacyPrefs = null, scope = scope)
            val manager1 = ThemeManager(themeDataStore = store1, uiModeManager = null, syncLegacyPrefs = null, scope = scope)

            manager1.setThemeMode(AppPrefs.THEME_DARK)
            manager1.setCustomAccentArgb(0xFFFF6B4AL)
            manager1.setPaletteStyle(PaletteStyle.VIBRANT)
            manager1.setContrastLevel(ThemeContrastLevel.HIGH)
            manager1.setFontId("outfit")

            val saved = manager1.saveCustomTheme("Coucher de soleil")
            assertNotNull(saved)
            assertEquals("Coucher de soleil", saved!!.name)
            assertEquals(1, manager1.customThemes.value.size)

            manager1.setThemeMode(AppPrefs.THEME_LIGHT)
            manager1.setAccentPreset("bleu")
            manager1.setPaletteStyle(PaletteStyle.MONOCHROME)
            assertEquals(AppPrefs.THEME_LIGHT, manager1.themeConfig.value.themeMode)

            assertTrue(manager1.applyCustomTheme(saved.id))
            val applied = manager1.themeConfig.value
            assertEquals(AppPrefs.THEME_DARK, applied.themeMode)
            assertEquals(ThemeConfig.CUSTOM_ACCENT_KEY, applied.accentKey)
            assertEquals(0xFFFF6B4AL, applied.customAccentArgb)
            assertEquals(PaletteStyle.VIBRANT, applied.paletteStyle)
            assertEquals(ThemeContrastLevel.HIGH, applied.contrastLevel)
            assertEquals("outfit", applied.fontId)

            assertTrue(manager1.deleteCustomTheme(saved.id))
            assertTrue(manager1.customThemes.value.isEmpty())
            assertNull(manager1.saveCustomTheme("   "))
        } finally {
            scope.cancel()
        }
    }
}
