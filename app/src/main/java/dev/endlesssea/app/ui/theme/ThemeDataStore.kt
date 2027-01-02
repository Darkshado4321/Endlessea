package dev.endlesssea.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.di.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "endless_sea_theme_datastore",
)

/**
 * Centralized DataStore repository for Endless Sea's dynamic Material 3 theme configuration,
 * preferred dark mode variant, and saved custom user themes.
 * Automatically migrates legacy theme keys from `endless_sea_prefs` on first load.
 */
@Singleton
class ThemeDataStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val legacyPrefs: SharedPreferences?,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(
        dataStore = context.themeDataStore,
        legacyPrefs = context.getSharedPreferences(dev.endlesssea.app.PrefsFiles.FILE, Context.MODE_PRIVATE),
    )

    private val _themeConfig = MutableStateFlow(legacyPrefs?.let { readLegacySeed(it) } ?: ThemeConfig())
    val themeConfig: StateFlow<ThemeConfig> = _themeConfig

    private val _customThemesJson = MutableStateFlow("[]")
    val customThemesJson: StateFlow<String> = _customThemesJson

    private val _preferredDarkMode = MutableStateFlow(
        _themeConfig.value.themeMode.takeIf { it == AppPrefs.THEME_DARK || it == AppPrefs.THEME_AMOLED }
            ?: AppPrefs.THEME_DARK,
    )
    val preferredDarkMode: StateFlow<Int> = _preferredDarkMode

    init {
        scope.launch {
            migrateLegacyIfNeeded()
            dataStore.data
                .catch { e ->
                    if (e is IOException) emit(emptyPreferences()) else throw e
                }
                .collect { prefs ->
                    _themeConfig.value = prefs.toThemeConfig()
                    _customThemesJson.value = prefs[KEY_CUSTOM_THEMES_JSON] ?: "[]"
                    val prefDark = prefs[KEY_PREFERRED_DARK_MODE]
                    if (prefDark == AppPrefs.THEME_DARK || prefDark == AppPrefs.THEME_AMOLED) {
                        _preferredDarkMode.value = prefDark
                    }
                }
        }
    }

    private suspend fun migrateLegacyIfNeeded() {
        dataStore.edit { prefs ->
            if (prefs[KEY_MIGRATED] == true) return@edit
            val seed = legacyPrefs?.let { readLegacySeed(it) } ?: ThemeConfig()
            prefs[KEY_THEME_MODE] = seed.themeMode
            prefs[KEY_PREFERRED_DARK_MODE] =
                if (seed.themeMode == AppPrefs.THEME_AMOLED) AppPrefs.THEME_AMOLED else AppPrefs.THEME_DARK
            prefs[KEY_DYNAMIC_COLOR] = seed.dynamicColor
            prefs[KEY_ACCENT_KEY] = seed.accentKey
            seed.customAccentArgb?.let { prefs[KEY_CUSTOM_ACCENT_ARGB] = it }
            prefs[KEY_PALETTE_ID] = seed.paletteId
            prefs[KEY_PALETTE_STYLE] = seed.paletteStyle.id
            prefs[KEY_CONTRAST_LEVEL] = seed.contrastLevel.id
            prefs[KEY_UI_BRIGHTNESS] = seed.uiBrightness
            prefs[KEY_TEXT_OUTLINE] = seed.textOutline
            prefs[KEY_FONT_ID] = seed.fontId
            if (prefs[KEY_CUSTOM_THEMES_JSON] == null) {
                prefs[KEY_CUSTOM_THEMES_JSON] = "[]"
            }
            prefs[KEY_MIGRATED] = true
        }
    }

    fun setThemeMode(mode: Int) {
        val safe = mode.coerceIn(AppPrefs.THEME_SYSTEM, AppPrefs.THEME_AMOLED)
        updateState { copy(themeMode = safe) }
        if (safe == AppPrefs.THEME_DARK || safe == AppPrefs.THEME_AMOLED) {
            _preferredDarkMode.value = safe
        }
        persist {
            it[KEY_THEME_MODE] = safe
            if (safe == AppPrefs.THEME_DARK || safe == AppPrefs.THEME_AMOLED) {
                it[KEY_PREFERRED_DARK_MODE] = safe
            }
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        updateState { copy(dynamicColor = enabled) }
        persist { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    /**
     * §deux-couleurs : choisir une ambiance accorde deja l'accent qui lui va.
     * Mais l'utilisateur pouvait ensuite en choisir un autre sans aucun moyen
     * de revenir a l'accord d'origine : il restait coince avec des surfaces
     * d'une couleur et un accent d'une autre. La valeur « suivre l'ambiance »
     * retablit cet accord.
     */
    fun setAccentPreset(accentKey: String) {
        val safeKey = when {
            accentKey == ThemeConfig.ACCENT_FOLLOW_PALETTE -> ThemeConfig.ACCENT_FOLLOW_PALETTE
            AppPrefs.ACCENTS.containsKey(accentKey) -> accentKey
            else -> AppPrefs.DEFAULT_ACCENT
        }
        updateState { copy(accentKey = safeKey) }
        persist { it[KEY_ACCENT_KEY] = safeKey }
    }

    fun setCustomAccentArgb(argb: Long) {
        val opaque = (argb and 0x00FFFFFFL) or 0xFF000000L
        updateState {
            copy(
                accentKey = ThemeConfig.CUSTOM_ACCENT_KEY,
                customAccentArgb = opaque,
            )
        }
        persist {
            it[KEY_ACCENT_KEY] = ThemeConfig.CUSTOM_ACCENT_KEY
            it[KEY_CUSTOM_ACCENT_ARGB] = opaque
        }
    }

    fun setPaletteId(paletteId: String) {
        val safePalette = AppPalettes.byId(paletteId)
        updateState {
            copy(
                paletteId = safePalette.id,
                accentKey = ThemeConfig.ACCENT_FOLLOW_PALETTE,
            )
        }
        persist {
            it[KEY_PALETTE_ID] = safePalette.id
            it[KEY_ACCENT_KEY] = ThemeConfig.ACCENT_FOLLOW_PALETTE
        }
    }

    fun setPaletteStyle(style: PaletteStyle) {
        updateState { copy(paletteStyle = style) }
        persist { it[KEY_PALETTE_STYLE] = style.id }
    }

    fun setContrastLevel(level: ThemeContrastLevel) {
        updateState { copy(contrastLevel = level) }
        persist { it[KEY_CONTRAST_LEVEL] = level.id }
    }

    fun setUiBrightness(brightness: Int) {
        val safe = brightness.coerceIn(0, 40)
        updateState { copy(uiBrightness = safe) }
        persist { it[KEY_UI_BRIGHTNESS] = safe }
    }

    fun setTextOutline(enabled: Boolean) {
        updateState { copy(textOutline = enabled) }
        persist { it[KEY_TEXT_OUTLINE] = enabled }
    }

    fun setFontId(fontId: String) {
        val safe = fontId.takeIf { it in SUPPORTED_FONTS } ?: "system"
        updateState { copy(fontId = safe) }
        persist { it[KEY_FONT_ID] = safe }
    }

    /**
     * §personnalisation : applique un thème JSON importé.
     *
     * Le texte est **validé avant d'être enregistré** : un fichier refusé
     * remonte une [ThemeImportException] à l'appelant, qui peut l'afficher,
     * plutôt que d'être persisté puis ignoré en silence à chaque démarrage.
     * Une chaîne vide retire le thème importé.
     */
    fun applyImportedTheme(json: String): ThemeImportResult? {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) {
            updateState { copy(customThemeJson = "") }
            persist { it[KEY_IMPORTED_THEME_JSON] = "" }
            return null
        }
        // Lève si le fichier est inexploitable : l'appelant doit le savoir.
        val result = CustomJsonTheme.apply(trimmed, androidx.compose.material3.darkColorScheme())
        updateState { copy(customThemeJson = trimmed) }
        persist { it[KEY_IMPORTED_THEME_JSON] = trimmed }
        return result
    }

    /** Retire le thème importé et revient à l'ambiance choisie. */
    fun clearImportedTheme() {
        updateState { copy(customThemeJson = "") }
        persist { it[KEY_IMPORTED_THEME_JSON] = "" }
    }

    fun setCustomThemesJson(json: String) {
        _customThemesJson.value = json
        persist { it[KEY_CUSTOM_THEMES_JSON] = json }
    }

    fun applyFullConfig(config: ThemeConfig) {
        val safeMode = config.themeMode.coerceIn(AppPrefs.THEME_SYSTEM, AppPrefs.THEME_AMOLED)
        val safePalette = AppPalettes.byId(config.paletteId)
        val safeAccent = when {
            config.accentKey == ThemeConfig.CUSTOM_ACCENT_KEY && config.customAccentArgb != null ->
                ThemeConfig.CUSTOM_ACCENT_KEY
            AppPrefs.ACCENTS.containsKey(config.accentKey) -> config.accentKey
            else -> safePalette.accent
        }
        val normalized = config.copy(
            themeMode = safeMode,
            accentKey = safeAccent,
            paletteId = safePalette.id,
            uiBrightness = config.uiBrightness.coerceIn(0, 40),
            fontId = config.fontId.takeIf { it in SUPPORTED_FONTS } ?: "system",
        )
        _themeConfig.value = normalized
        if (safeMode == AppPrefs.THEME_DARK || safeMode == AppPrefs.THEME_AMOLED) {
            _preferredDarkMode.value = safeMode
        }
        persist { prefs ->
            prefs[KEY_THEME_MODE] = normalized.themeMode
            if (safeMode == AppPrefs.THEME_DARK || safeMode == AppPrefs.THEME_AMOLED) {
                prefs[KEY_PREFERRED_DARK_MODE] = safeMode
            }
            prefs[KEY_DYNAMIC_COLOR] = normalized.dynamicColor
            prefs[KEY_ACCENT_KEY] = normalized.accentKey
            if (normalized.customAccentArgb != null) {
                prefs[KEY_CUSTOM_ACCENT_ARGB] = normalized.customAccentArgb
            } else {
                prefs.remove(KEY_CUSTOM_ACCENT_ARGB)
            }
            prefs[KEY_PALETTE_ID] = normalized.paletteId
            prefs[KEY_PALETTE_STYLE] = normalized.paletteStyle.id
            prefs[KEY_CONTRAST_LEVEL] = normalized.contrastLevel.id
            prefs[KEY_UI_BRIGHTNESS] = normalized.uiBrightness
            prefs[KEY_TEXT_OUTLINE] = normalized.textOutline
            prefs[KEY_FONT_ID] = normalized.fontId
            prefs[KEY_IMPORTED_THEME_JSON] = normalized.customThemeJson
        }
    }

    suspend fun resetTheme() {
        val defaults = ThemeConfig()
        _themeConfig.value = defaults
        _preferredDarkMode.value = AppPrefs.THEME_DARK
        val existingThemes = _customThemesJson.value
        dataStore.edit { prefs ->
            prefs.clear()
            prefs[KEY_MIGRATED] = true
            prefs[KEY_THEME_MODE] = defaults.themeMode
            prefs[KEY_PREFERRED_DARK_MODE] = AppPrefs.THEME_DARK
            prefs[KEY_DYNAMIC_COLOR] = defaults.dynamicColor
            prefs[KEY_ACCENT_KEY] = defaults.accentKey
            prefs[KEY_PALETTE_ID] = defaults.paletteId
            prefs[KEY_PALETTE_STYLE] = defaults.paletteStyle.id
            prefs[KEY_CONTRAST_LEVEL] = defaults.contrastLevel.id
            prefs[KEY_UI_BRIGHTNESS] = defaults.uiBrightness
            prefs[KEY_TEXT_OUTLINE] = defaults.textOutline
            prefs[KEY_FONT_ID] = defaults.fontId
            prefs[KEY_CUSTOM_THEMES_JSON] = existingThemes
        }
    }

    private inline fun updateState(block: ThemeConfig.() -> ThemeConfig) {
        _themeConfig.value = _themeConfig.value.block()
    }

    private fun persist(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        scope.launch {
            dataStore.edit { prefs ->
                prefs[KEY_MIGRATED] = true
                block(prefs)
            }
        }
    }

    private fun Preferences.toThemeConfig(): ThemeConfig {
        val accentRaw = this[KEY_ACCENT_KEY]
        val customArgb = this[KEY_CUSTOM_ACCENT_ARGB]
        val safeAccent = when {
            accentRaw == ThemeConfig.CUSTOM_ACCENT_KEY && customArgb != null -> ThemeConfig.CUSTOM_ACCENT_KEY
            accentRaw != null && AppPrefs.ACCENTS.containsKey(accentRaw) -> accentRaw
            else -> AppPrefs.DEFAULT_ACCENT
        }
        return ThemeConfig(
            themeMode = (this[KEY_THEME_MODE] ?: AppPrefs.THEME_SYSTEM)
                .coerceIn(AppPrefs.THEME_SYSTEM, AppPrefs.THEME_AMOLED),
            dynamicColor = this[KEY_DYNAMIC_COLOR] ?: false,
            accentKey = safeAccent,
            customAccentArgb = customArgb,
            paletteId = AppPalettes.byId(this[KEY_PALETTE_ID] ?: "mer").id,
            paletteStyle = PaletteStyle.of(this[KEY_PALETTE_STYLE]),
            contrastLevel = ThemeContrastLevel.of(this[KEY_CONTRAST_LEVEL]),
            uiBrightness = (this[KEY_UI_BRIGHTNESS] ?: 18).coerceIn(0, 40),
            textOutline = this[KEY_TEXT_OUTLINE] ?: true,
            fontId = (this[KEY_FONT_ID] ?: "system").takeIf { it in SUPPORTED_FONTS } ?: "system",
            customThemeJson = this[KEY_IMPORTED_THEME_JSON].orEmpty(),
        )
    }

    companion object {
        private val SUPPORTED_FONTS = setOf("system", "outfit", "rubik", "lora")

        private val KEY_MIGRATED = booleanPreferencesKey("migrated_from_prefs")
        private val KEY_THEME_MODE = intPreferencesKey("theme_mode")
        private val KEY_PREFERRED_DARK_MODE = intPreferencesKey("preferred_dark_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_ACCENT_KEY = stringPreferencesKey("accent_key")
        private val KEY_CUSTOM_ACCENT_ARGB = longPreferencesKey("custom_accent_argb")
        private val KEY_PALETTE_ID = stringPreferencesKey("palette_id")
        private val KEY_PALETTE_STYLE = stringPreferencesKey("palette_style")
        private val KEY_CONTRAST_LEVEL = stringPreferencesKey("contrast_level")
        private val KEY_UI_BRIGHTNESS = intPreferencesKey("ui_brightness")
        private val KEY_TEXT_OUTLINE = booleanPreferencesKey("text_outline")
        private val KEY_FONT_ID = stringPreferencesKey("font_id")
        private val KEY_CUSTOM_THEMES_JSON = stringPreferencesKey("custom_themes_json")
        // §personnalisation : thème importé par l'utilisateur (CustomJsonTheme).
        private val KEY_IMPORTED_THEME_JSON = stringPreferencesKey("imported_theme_json")

        internal fun readLegacySeed(legacy: SharedPreferences): ThemeConfig {
            val rawAccent = legacy.getString("accent", AppPrefs.DEFAULT_ACCENT)
            val safeAccent = if (rawAccent != null && AppPrefs.ACCENTS.containsKey(rawAccent)) {
                rawAccent
            } else {
                AppPrefs.DEFAULT_ACCENT
            }
            return ThemeConfig(
                themeMode = legacy.getInt("theme_mode", AppPrefs.THEME_SYSTEM)
                    .coerceIn(AppPrefs.THEME_SYSTEM, AppPrefs.THEME_AMOLED),
                dynamicColor = false,
                accentKey = safeAccent,
                customAccentArgb = null,
                paletteId = AppPalettes.byId(legacy.getString("palette", "mer") ?: "mer").id,
                paletteStyle = PaletteStyle.TONAL_SPOT,
                contrastLevel = ThemeContrastLevel.STANDARD,
                uiBrightness = legacy.getInt("ui_brightness", 18).coerceIn(0, 40),
                textOutline = legacy.getBoolean("text_outline", true),
                fontId = (legacy.getString("font_id", "system") ?: "system")
                    .takeIf { it in SUPPORTED_FONTS } ?: "system",
            )
        }
    }
}
