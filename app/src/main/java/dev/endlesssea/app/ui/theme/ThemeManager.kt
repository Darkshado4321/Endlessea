package dev.endlesssea.app.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.di.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class CustomUserTheme(
    val id: String,
    val name: String,
    val themeMode: Int = AppPrefs.THEME_SYSTEM,
    val dynamicColor: Boolean = false,
    val accentKey: String = AppPrefs.DEFAULT_ACCENT,
    val customAccentArgb: Long? = null,
    val paletteId: String = "mer",
    val paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    val contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
    val uiBrightness: Int = 18,
    val textOutline: Boolean = true,
    val fontId: String = "system",
    val posterColorIntensity: Float = PosterPalette.DEFAULT_INTENSITY,
) {
    fun toThemeConfig(): ThemeConfig = ThemeConfig(
        themeMode = themeMode,
        dynamicColor = dynamicColor,
        accentKey = accentKey,
        customAccentArgb = customAccentArgb,
        paletteId = paletteId,
        paletteStyle = paletteStyle,
        contrastLevel = contrastLevel,
        uiBrightness = uiBrightness,
        textOutline = textOutline,
        fontId = fontId,
        posterColorIntensity = posterColorIntensity,
    )

    fun effectiveAccentArgb(): Long = toThemeConfig().effectiveAccentArgb()

    companion object {
        fun fromConfig(id: String, name: String, config: ThemeConfig): CustomUserTheme = CustomUserTheme(
            id = id,
            name = name,
            themeMode = config.themeMode,
            dynamicColor = config.dynamicColor,
            accentKey = config.accentKey,
            customAccentArgb = config.customAccentArgb,
            paletteId = config.paletteId,
            paletteStyle = config.paletteStyle,
            contrastLevel = config.contrastLevel,
            uiBrightness = config.uiBrightness,
            textOutline = config.textOutline,
            fontId = config.fontId,
            posterColorIntensity = config.posterColorIntensity,
        )
    }
}

/**
 * Manages custom user themes and system-wide dark/light/AMOLED mode toggling
 * backed by Jetpack DataStore Preferences ([ThemeDataStore]).
 */
@Singleton
class ThemeManager internal constructor(
    private val themeDataStore: ThemeDataStore,
    private val uiModeManager: UiModeManager? = null,
    private val syncLegacyPrefs: ((ThemeConfig) -> Unit)? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        themeDataStore: ThemeDataStore,
        appPrefs: AppPrefs,
    ) : this(
        themeDataStore = themeDataStore,
        uiModeManager = context.getSystemService(UiModeManager::class.java),
        syncLegacyPrefs = { cfg ->
            appPrefs.setThemeMode(cfg.themeMode)
            appPrefs.setPalette(cfg.paletteId)
            // §accent-palette (ES-013, reste tranche 1) : "palette"
            // (suivre l'ambiance) est mirroitée telle quelle — depuis la
            // tranche 1, AppPrefs.normalizeAccent l'accepte, donc le
            // miroir legacy ne diverge plus du DataStore. Seul "custom"
            // reste non mirroité : sa couleur vit dans le DataStore et
            // le legacy n'a pas de champ pour l'ARGB.
            if (cfg.accentKey != ThemeConfig.CUSTOM_ACCENT_KEY) {
                appPrefs.setAccent(cfg.accentKey)
            }
            appPrefs.setUiBrightness(cfg.uiBrightness)
            appPrefs.setTextOutline(cfg.textOutline)
            appPrefs.setFontId(cfg.fontId)
        },
    )

    val themeConfig: StateFlow<ThemeConfig> = themeDataStore.themeConfig
    val preferredDarkMode: StateFlow<Int> = themeDataStore.preferredDarkMode

    private val _customThemes = MutableStateFlow(decodeThemes(themeDataStore.customThemesJson.value))
    val customThemes: StateFlow<List<CustomUserTheme>> = _customThemes

    init {
        scope.launch {
            themeDataStore.customThemesJson.collect { raw ->
                _customThemes.value = decodeThemes(raw)
            }
        }
    }

    fun isDarkActive(systemIsDark: Boolean, mode: Int = themeConfig.value.themeMode): Boolean = when (mode) {
        AppPrefs.THEME_LIGHT -> false
        AppPrefs.THEME_DARK, AppPrefs.THEME_AMOLED -> true
        else -> systemIsDark
    }

    /**
     * Toggles cleanly between Light mode and the user's preferred Dark/AMOLED mode,
     * persisting the selection in DataStore and syncing system night mode on API 31+.
     */
    fun toggleDarkLightMode(systemIsDark: Boolean): Int {
        val nextMode = if (isDarkActive(systemIsDark)) {
            AppPrefs.THEME_LIGHT
        } else {
            preferredDarkMode.value.takeIf { it == AppPrefs.THEME_DARK || it == AppPrefs.THEME_AMOLED }
                ?: AppPrefs.THEME_DARK
        }
        setThemeMode(nextMode)
        return nextMode
    }

    fun setThemeMode(mode: Int) {
        val safe = mode.coerceIn(AppPrefs.THEME_SYSTEM, AppPrefs.THEME_AMOLED)
        themeDataStore.setThemeMode(safe)
        syncLegacyPrefs?.invoke(themeDataStore.themeConfig.value)
        applySystemNightMode(safe)
    }

    fun applySystemNightMode(mode: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val target = when (mode) {
            AppPrefs.THEME_LIGHT -> UiModeManager.MODE_NIGHT_NO
            AppPrefs.THEME_DARK, AppPrefs.THEME_AMOLED -> UiModeManager.MODE_NIGHT_YES
            else -> UiModeManager.MODE_NIGHT_AUTO
        }
        runCatching { uiModeManager?.setApplicationNightMode(target) }
    }

    fun saveCustomTheme(name: String, baseConfig: ThemeConfig = themeConfig.value): CustomUserTheme? {
        val cleanName = name.trim().take(36)
        if (cleanName.isBlank()) return null
        val currentList = _customThemes.value
        val existingByName = currentList.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
        val themeId = existingByName?.id ?: ("custom_" + UUID.randomUUID().toString().take(8))
        val entry = CustomUserTheme.fromConfig(id = themeId, name = cleanName, config = baseConfig)
        val nextList = (currentList.filterNot { it.id == themeId } + entry).takeLast(MAX_CUSTOM_THEMES)
        _customThemes.value = nextList
        themeDataStore.setCustomThemesJson(encodeThemes(nextList))
        return entry
    }

    fun applyCustomTheme(id: String): Boolean {
        val target = _customThemes.value.firstOrNull { it.id == id } ?: return false
        val cfg = target.toThemeConfig()
        themeDataStore.applyFullConfig(cfg)
        syncLegacyPrefs?.invoke(cfg)
        applySystemNightMode(cfg.themeMode)
        return true
    }

    fun deleteCustomTheme(id: String): Boolean {
        val currentList = _customThemes.value
        if (currentList.none { it.id == id }) return false
        val nextList = currentList.filterNot { it.id == id }
        _customThemes.value = nextList
        themeDataStore.setCustomThemesJson(encodeThemes(nextList))
        return true
    }

    /**
     * Variante sombre préférée (sombre/AMOLED), sans changer le mode
     * courant. Point d'entrée de la restauration backup pour
     * `preferred_dark_mode`; validation bornée dans [ThemeDataStore].
     */
    fun setPreferredDarkMode(mode: Int): Int = themeDataStore.setPreferredDarkMode(mode)

    fun setDynamicColor(enabled: Boolean) = themeDataStore.setDynamicColor(enabled)
    fun setAccentPreset(accentKey: String) = themeDataStore.setAccentPreset(accentKey)
    fun setCustomAccentArgb(argb: Long) = themeDataStore.setCustomAccentArgb(argb)
    fun setPaletteId(paletteId: String) = themeDataStore.setPaletteId(paletteId)
    fun setPaletteStyle(style: PaletteStyle) = themeDataStore.setPaletteStyle(style)
    fun setContrastLevel(level: ThemeContrastLevel) = themeDataStore.setContrastLevel(level)
    fun setUiBrightness(brightness: Int) = themeDataStore.setUiBrightness(brightness)
    fun setTextOutline(enabled: Boolean) = themeDataStore.setTextOutline(enabled)
    fun setFontId(fontId: String) = themeDataStore.setFontId(fontId)
    fun setPosterColorIntensity(intensity: Float) =
        themeDataStore.setPosterColorIntensity(intensity)

    /**
     * §personnalisation : applique un thème JSON importé.
     * Lève [ThemeImportException] si le fichier est inexploitable.
     */
    fun applyImportedTheme(json: String): ThemeImportResult? = themeDataStore.applyImportedTheme(json)

    /** Retire le thème importé. */
    fun clearImportedTheme() = themeDataStore.clearImportedTheme()

    /** Thème courant sérialisé en JSON, pour l'exporter et le retoucher. */
    fun exportCurrentTheme(systemDark: Boolean = true): String =
        CustomJsonTheme.export(
            resolveEndlessSeaColorScheme(themeConfig.value, systemDark = systemDark),
            name = "Endlessea",
        )

    suspend fun resetTheme() {
        themeDataStore.resetTheme()
        syncLegacyPrefs?.invoke(themeDataStore.themeConfig.value)
        applySystemNightMode(themeDataStore.themeConfig.value.themeMode)
    }

    companion object {
        private const val MAX_CUSTOM_THEMES = 24

        internal fun encodeThemes(themes: List<CustomUserTheme>): String {
            val arr = JSONArray()
            themes.forEach { t ->
                val obj = JSONObject()
                    .put("id", t.id)
                    .put("name", t.name)
                    .put("themeMode", t.themeMode)
                    .put("dynamicColor", t.dynamicColor)
                    .put("accentKey", t.accentKey)
                    .put("paletteId", t.paletteId)
                    .put("paletteStyle", t.paletteStyle.id)
                    .put("contrastLevel", t.contrastLevel.id)
                    .put("uiBrightness", t.uiBrightness)
                    .put("textOutline", t.textOutline)
                    .put("fontId", t.fontId)
                    .put("posterColorIntensity", t.posterColorIntensity.toDouble())
                if (t.customAccentArgb != null) {
                    obj.put("customAccentArgb", t.customAccentArgb)
                }
                arr.put(obj)
            }
            return arr.toString()
        }

        internal fun decodeThemes(raw: String): List<CustomUserTheme> = runCatching {
            val arr = JSONArray(raw.ifBlank { "[]" })
            (0 until arr.length()).mapNotNull { idx ->
                val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = o.optString("id").trim()
                val name = o.optString("name").trim()
                if (id.isBlank() || name.isBlank()) return@mapNotNull null
                val customArgb = if (o.has("customAccentArgb") && !o.isNull("customAccentArgb")) {
                    o.optLong("customAccentArgb")
                } else {
                    null
                }
                CustomUserTheme(
                    id = id,
                    name = name,
                    themeMode = o.optInt("themeMode", AppPrefs.THEME_SYSTEM)
                        .coerceIn(AppPrefs.THEME_SYSTEM, AppPrefs.THEME_AMOLED),
                    dynamicColor = o.optBoolean("dynamicColor", false),
                    // Meme validation qu'a la relecture DataStore :
                    // "palette" (suivre l'ambiance) et "custom" avec
                    // couleur survivent a l'aller-retour JSON, une cle
                    // inconnue retombe sur le defaut au lieu d'etre
                    // conservee telle quelle.
                    accentKey = ThemeDataStore.normalizeAccentKey(
                        o.optString("accentKey", AppPrefs.DEFAULT_ACCENT),
                        customAccentArgb = customArgb,
                    ),
                    customAccentArgb = customArgb,
                    paletteId = AppPalettes.byId(o.optString("paletteId", "mer")).id,
                    paletteStyle = PaletteStyle.of(o.optString("paletteStyle")),
                    contrastLevel = ThemeContrastLevel.of(o.optString("contrastLevel")),
                    uiBrightness = o.optInt("uiBrightness", 18).coerceIn(0, 40),
                    textOutline = o.optBoolean("textOutline", true),
                    fontId = o.optString("fontId", "system").ifBlank { "system" },
                    posterColorIntensity = PosterPalette.sanitizeIntensity(
                        o.optDouble(
                            "posterColorIntensity",
                            PosterPalette.DEFAULT_INTENSITY.toDouble(),
                        ).toFloat(),
                    ),
                )
            }
        }.getOrDefault(emptyList())
    }
}
