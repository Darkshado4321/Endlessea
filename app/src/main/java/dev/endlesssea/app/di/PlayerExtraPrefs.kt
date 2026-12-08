package dev.endlesssea.app.di

import android.content.SharedPreferences
import dev.endlesssea.player.AmbientConfig
import dev.endlesssea.player.AmbientProfile
import dev.endlesssea.player.AmbientStyle
import dev.endlesssea.player.Anime4KMode
import dev.endlesssea.player.Anime4KTier
import dev.endlesssea.player.AudioProcessingConfig
import dev.endlesssea.player.AudioVisualizerStyle
import dev.endlesssea.player.AutoEqProfile
import dev.endlesssea.player.ColorFilterPreset
import dev.endlesssea.player.DynamicTonePadConfig
import dev.endlesssea.player.EqPreset
import dev.endlesssea.player.LiveVideoSettings
import dev.endlesssea.player.PlayerFlowConfig
import dev.endlesssea.player.PostProcessingFx
import dev.endlesssea.player.ShaderPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class PlayerControlTheme(val id: String, val label: String) {
    CLASSIC("classic", "Classique"),
    GLASS("glass", "Verre (Glass)"),
    GLOSSY("glossy", "Brillant (Glossy)"),
    PURE("pure", "Vue pure");

    companion object {
        fun of(id: String?): PlayerControlTheme = entries.firstOrNull { it.id == id } ?: GLASS
    }
}

enum class AssOverrideMode(val id: String, val label: String) {
    NO("no", "Non (styles ASS d'origine)"),
    YES("yes", "Oui (police + couleur personnalisées)"),
    SCALE("scale", "Scale (échelle uniquement)"),
    FORCE("force", "Force (remplacer tous les styles)"),
    STRIP("strip", "Strip (texte brut sans balises ASS)");

    companion object {
        fun of(id: String?): AssOverrideMode = entries.firstOrNull { it.id == id } ?: NO
    }
}

/**
 * Modular store for all advanced Player / Audio / Anime4K / Interpolation / Ambient / Controls / Subtitles preferences.
 */
class PlayerExtraPrefs(private val p: SharedPreferences) {

    // ------------------------------------------------------------ Anime4K & Shaders
    private val _anime4kMode = MutableStateFlow(Anime4KMode.of(p.getString("anime4k_mode", "off")).id)
    val anime4kMode: StateFlow<String> = _anime4kMode
    fun setAnime4kMode(v: String) {
        val safe = Anime4KMode.of(v).id
        p.edit().putString("anime4k_mode", safe).apply(); _anime4kMode.value = safe
    }

    private val _anime4kTier = MutableStateFlow(Anime4KTier.of(p.getString("anime4k_tier", "balanced")).id)
    val anime4kTier: StateFlow<String> = _anime4kTier
    fun setAnime4kTier(v: String) {
        val safe = Anime4KTier.of(v).id
        p.edit().putString("anime4k_tier", safe).apply(); _anime4kTier.value = safe
    }

    private val _anime4k4k = MutableStateFlow(p.getBoolean("anime4k_4k", false))
    val anime4k4k: StateFlow<Boolean> = _anime4k4k
    fun setAnime4k4k(v: Boolean) { p.edit().putBoolean("anime4k_4k", v).apply(); _anime4k4k.value = v }

    private val _shaderPreset = MutableStateFlow(ShaderPreset.of(p.getString("shader_preset", "none")).id)
    val shaderPreset: StateFlow<String> = _shaderPreset
    fun setShaderPreset(v: String) {
        val safe = ShaderPreset.of(v).id
        p.edit().putString("shader_preset", safe).apply(); _shaderPreset.value = safe
    }

    private val _customShaderSource = MutableStateFlow(p.getString("custom_shader_source", "") ?: "")
    val customShaderSource: StateFlow<String> = _customShaderSource
    fun setCustomShaderSource(v: String) { p.edit().putString("custom_shader_source", v).apply(); _customShaderSource.value = v }

    // ------------------------------------------------------------ Color Filter Presets & 14 Post-FX
    private val _colorFilterPreset = MutableStateFlow(ColorFilterPreset.of(p.getString("color_filter_preset", "natural")).id)
    val colorFilterPreset: StateFlow<String> = _colorFilterPreset
    fun setColorFilterPreset(v: String) {
        val preset = ColorFilterPreset.of(v)
        p.edit().putString("color_filter_preset", preset.id).apply(); _colorFilterPreset.value = preset.id
        if (preset != ColorFilterPreset.CUSTOM) {
            setColorBrightness(preset.brightness)
            setColorContrast(preset.contrast)
            setColorSaturation(preset.saturation)
            setColorGamma(preset.gamma)
            setColorTemperature(preset.temperature)
            setColorHue(preset.hue)
            setColorSharpness(preset.sharpness)
        }
    }

    private val _colorBrightness = MutableStateFlow(p.getFloat("cf_brightness", 0f))
    val colorBrightness: StateFlow<Float> = _colorBrightness
    fun setColorBrightness(v: Float) { val c = v.coerceIn(-1f, 1f); p.edit().putFloat("cf_brightness", c).apply(); _colorBrightness.value = c }

    private val _colorContrast = MutableStateFlow(p.getFloat("cf_contrast", 1f))
    val colorContrast: StateFlow<Float> = _colorContrast
    fun setColorContrast(v: Float) { val c = v.coerceIn(0f, 2f); p.edit().putFloat("cf_contrast", c).apply(); _colorContrast.value = c }

    private val _colorSaturation = MutableStateFlow(p.getFloat("cf_saturation", 0f))
    val colorSaturation: StateFlow<Float> = _colorSaturation
    fun setColorSaturation(v: Float) { val c = v.coerceIn(-1f, 1f); p.edit().putFloat("cf_saturation", c).apply(); _colorSaturation.value = c }

    private val _colorGamma = MutableStateFlow(p.getFloat("cf_gamma", 1f))
    val colorGamma: StateFlow<Float> = _colorGamma
    fun setColorGamma(v: Float) { val c = v.coerceIn(0.1f, 4f); p.edit().putFloat("cf_gamma", c).apply(); _colorGamma.value = c }

    private val _colorTemperature = MutableStateFlow(p.getFloat("cf_temp", 0f))
    val colorTemperature: StateFlow<Float> = _colorTemperature
    fun setColorTemperature(v: Float) { val c = v.coerceIn(-1f, 1f); p.edit().putFloat("cf_temp", c).apply(); _colorTemperature.value = c }

    private val _colorHue = MutableStateFlow(p.getFloat("cf_hue", 0f))
    val colorHue: StateFlow<Float> = _colorHue
    fun setColorHue(v: Float) { val c = v.coerceIn(-180f, 180f); p.edit().putFloat("cf_hue", c).apply(); _colorHue.value = c }

    private val _colorSharpness = MutableStateFlow(p.getFloat("cf_sharpness", 0f))
    val colorSharpness: StateFlow<Float> = _colorSharpness
    fun setColorSharpness(v: Float) { val c = v.coerceIn(0f, 2f); p.edit().putFloat("cf_sharpness", c).apply(); _colorSharpness.value = c }

    private val _postProcessingFx = MutableStateFlow(PostProcessingFx.of(p.getString("post_fx_mode", "none")).id)
    val postProcessingFx: StateFlow<String> = _postProcessingFx
    fun setPostProcessingFx(v: String) {
        val safe = PostProcessingFx.of(v).id
        p.edit().putString("post_fx_mode", safe).apply(); _postProcessingFx.value = safe
    }

    private val _fxBloom = MutableStateFlow(p.getFloat("fx_bloom", 0f))
    val fxBloom: StateFlow<Float> = _fxBloom
    fun setFxBloom(v: Float) { val c = v.coerceIn(0f, 1f); p.edit().putFloat("fx_bloom", c).apply(); _fxBloom.value = c }

    private val _fxScanlines = MutableStateFlow(p.getFloat("fx_scanlines", 0f))
    val fxScanlines: StateFlow<Float> = _fxScanlines
    fun setFxScanlines(v: Float) { val c = v.coerceIn(0f, 1f); p.edit().putFloat("fx_scanlines", c).apply(); _fxScanlines.value = c }

    private val _fxVignette = MutableStateFlow(p.getFloat("fx_vignette", 0f))
    val fxVignette: StateFlow<Float> = _fxVignette
    fun setFxVignette(v: Float) { val c = v.coerceIn(0f, 1f); p.edit().putFloat("fx_vignette", c).apply(); _fxVignette.value = c }

    // ------------------------------------------------------------ PlayerFlow / Interpolation
    private val _flowEnabled = MutableStateFlow(p.getBoolean("flow_enabled", false))
    val flowEnabled: StateFlow<Boolean> = _flowEnabled
    fun setFlowEnabled(v: Boolean) { p.edit().putBoolean("flow_enabled", v).apply(); _flowEnabled.value = v }

    private val _flowTargetFps = MutableStateFlow(p.getInt("flow_target_fps", 60))
    val flowTargetFps: StateFlow<Int> = _flowTargetFps
    fun setFlowTargetFps(v: Int) { val c = v.coerceIn(48, 144); p.edit().putInt("flow_target_fps", c).apply(); _flowTargetFps.value = c }

    private val _flowQuality = MutableStateFlow(p.getInt("flow_quality", 65))
    val flowQuality: StateFlow<Int> = _flowQuality
    fun setFlowQuality(v: Int) { val c = v.coerceIn(0, 100); p.edit().putInt("flow_quality", c).apply(); _flowQuality.value = c }

    private val _flowComputeApi = MutableStateFlow(p.getString("flow_compute_api", "auto") ?: "auto")
    val flowComputeApi: StateFlow<String> = _flowComputeApi
    fun setFlowComputeApi(v: String) {
        val safe = v.takeIf { it in setOf("auto", "opencl", "vulkan") } ?: "auto"
        p.edit().putString("flow_compute_api", safe).apply(); _flowComputeApi.value = safe
    }

    private val _flowTscale = MutableStateFlow(p.getString("flow_tscale", "oversample") ?: "oversample")
    val flowTscale: StateFlow<String> = _flowTscale
    fun setFlowTscale(v: String) {
        val safe = v.takeIf { it in setOf("oversample", "mitchell", "catmull_rom", "linear") } ?: "oversample"
        p.edit().putString("flow_tscale", safe).apply(); _flowTscale.value = safe
    }

    fun buildPlayerFlowConfig(): PlayerFlowConfig = PlayerFlowConfig(
        enabled = _flowEnabled.value,
        targetFps = _flowTargetFps.value,
        quality = _flowQuality.value,
        computeApi = _flowComputeApi.value,
        tscale = _flowTscale.value,
    )

    // ------------------------------------------------------------ Ambient Mode (6 styles + 8 sliders)
    private val _ambientEnabled = MutableStateFlow(p.getBoolean("ambient_enabled", false))
    val ambientEnabled: StateFlow<Boolean> = _ambientEnabled
    fun setAmbientEnabled(v: Boolean) { p.edit().putBoolean("ambient_enabled", v).apply(); _ambientEnabled.value = v }

    private val _ambientStyle = MutableStateFlow(AmbientStyle.of(p.getString("ambient_style", "glow")).id)
    val ambientStyle: StateFlow<String> = _ambientStyle
    fun setAmbientStyle(v: String) {
        val safe = AmbientStyle.of(v).id
        p.edit().putString("ambient_style", safe).apply(); _ambientStyle.value = safe
    }

    private val _ambientProfile = MutableStateFlow(AmbientProfile.of(p.getString("ambient_profile", "balanced")).id)
    val ambientProfile: StateFlow<String> = _ambientProfile
    fun setAmbientProfile(v: String) {
        val safe = AmbientProfile.of(v).id
        p.edit().putString("ambient_profile", safe).apply(); _ambientProfile.value = safe
    }

    private val _ambientBatterySaver = MutableStateFlow(p.getBoolean("ambient_battery_saver", true))
    val ambientBatterySaver: StateFlow<Boolean> = _ambientBatterySaver
    fun setAmbientBatterySaver(v: Boolean) { p.edit().putBoolean("ambient_battery_saver", v).apply(); _ambientBatterySaver.value = v }

    private val _ambientIntensity = MutableStateFlow(p.getFloat("ambient_intensity", 0.65f))
    val ambientIntensity: StateFlow<Float> = _ambientIntensity
    fun setAmbientIntensity(v: Float) { val c = v.coerceIn(0f, 1f); p.edit().putFloat("ambient_intensity", c).apply(); _ambientIntensity.value = c }

    private val _ambientSaturation = MutableStateFlow(p.getFloat("ambient_saturation", 1.25f))
    val ambientSaturation: StateFlow<Float> = _ambientSaturation
    fun setAmbientSaturation(v: Float) { val c = v.coerceIn(0.5f, 2f); p.edit().putFloat("ambient_saturation", c).apply(); _ambientSaturation.value = c }

    private val _ambientSpread = MutableStateFlow(p.getFloat("ambient_spread", 0.85f))
    val ambientSpread: StateFlow<Float> = _ambientSpread
    fun setAmbientSpread(v: Float) { val c = v.coerceIn(0.2f, 1.5f); p.edit().putFloat("ambient_spread", c).apply(); _ambientSpread.value = c }

    private val _ambientBlur = MutableStateFlow(p.getFloat("ambient_blur", 0.75f))
    val ambientBlur: StateFlow<Float> = _ambientBlur
    fun setAmbientBlur(v: Float) { val c = v.coerceIn(0.1f, 1f); p.edit().putFloat("ambient_blur", c).apply(); _ambientBlur.value = c }

    fun buildAmbientConfig(): AmbientConfig = AmbientConfig(
        enabled = _ambientEnabled.value,
        style = AmbientStyle.of(_ambientStyle.value),
        profile = AmbientProfile.of(_ambientProfile.value),
        batterySaver = _ambientBatterySaver.value,
        intensity = _ambientIntensity.value,
        saturationBoost = _ambientSaturation.value,
        spread = _ambientSpread.value,
        blurStrength = _ambientBlur.value,
    )

    // ------------------------------------------------------------ Audio & Visualizer
    private val _eqEnabled = MutableStateFlow(p.getBoolean("eq_enabled", false))
    val eqEnabled: StateFlow<Boolean> = _eqEnabled
    fun setEqEnabled(v: Boolean) { p.edit().putBoolean("eq_enabled", v).apply(); _eqEnabled.value = v }

    private val _eqPreset = MutableStateFlow(EqPreset.of(p.getString("eq_preset", "flat")).id)
    val eqPreset: StateFlow<String> = _eqPreset
    fun setEqPreset(v: String) {
        val safe = EqPreset.of(v).id
        p.edit().putString("eq_preset", safe).apply(); _eqPreset.value = safe
    }

    private val _eqCustomBands = MutableStateFlow(loadBands(p.getString("eq_bands_csv", null)))
    val eqCustomBands: StateFlow<List<Float>> = _eqCustomBands
    fun setEqCustomBand(index: Int, db: Float) {
        val list = _eqCustomBands.value.toMutableList()
        if (index in list.indices) list[index] = db.coerceIn(-15f, 15f)
        p.edit().putString("eq_bands_csv", list.joinToString(",")).apply()
        _eqCustomBands.value = list
        setEqPreset("custom")
    }

    private val _tonePadEnabled = MutableStateFlow(p.getBoolean("tone_pad_enabled", false))
    val tonePadEnabled: StateFlow<Boolean> = _tonePadEnabled
    fun setTonePadEnabled(v: Boolean) { p.edit().putBoolean("tone_pad_enabled", v).apply(); _tonePadEnabled.value = v }

    private val _tonePadX = MutableStateFlow(p.getFloat("tone_pad_x", 0f))
    val tonePadX: StateFlow<Float> = _tonePadX
    private val _tonePadY = MutableStateFlow(p.getFloat("tone_pad_y", 0f))
    val tonePadY: StateFlow<Float> = _tonePadY
    private val _tonePadFocused = MutableStateFlow(p.getBoolean("tone_pad_focused", false))
    val tonePadFocused: StateFlow<Boolean> = _tonePadFocused
    fun setTonePad(x: Float, y: Float, focused: Boolean = _tonePadFocused.value) {
        val cx = x.coerceIn(-1f, 1f); val cy = y.coerceIn(-1f, 1f)
        p.edit().putFloat("tone_pad_x", cx).putFloat("tone_pad_y", cy).putBoolean("tone_pad_focused", focused).apply()
        _tonePadX.value = cx; _tonePadY.value = cy; _tonePadFocused.value = focused
    }

    private val _autoEqId = MutableStateFlow(p.getString("autoeq_id", "off") ?: "off")
    val autoEqId: StateFlow<String> = _autoEqId
    fun setAutoEqId(v: String) { p.edit().putString("autoeq_id", v).apply(); _autoEqId.value = v }

    private val _autoEqCustomRaw = MutableStateFlow(p.getString("autoeq_custom_raw", "") ?: "")
    val autoEqCustomRaw: StateFlow<String> = _autoEqCustomRaw
    fun setAutoEqCustomRaw(v: String) { p.edit().putString("autoeq_custom_raw", v).apply(); _autoEqCustomRaw.value = v }

    private val _audioDrcEnabled = MutableStateFlow(p.getBoolean("audio_drc", false))
    val audioDrcEnabled: StateFlow<Boolean> = _audioDrcEnabled
    fun setAudioDrcEnabled(v: Boolean) { p.edit().putBoolean("audio_drc", v).apply(); _audioDrcEnabled.value = v }

    private val _audioSpatialEnabled = MutableStateFlow(p.getBoolean("audio_spatial", false))
    val audioSpatialEnabled: StateFlow<Boolean> = _audioSpatialEnabled
    fun setAudioSpatialEnabled(v: Boolean) { p.edit().putBoolean("audio_spatial", v).apply(); _audioSpatialEnabled.value = v }

    private val _audioPitchCorrection = MutableStateFlow(p.getBoolean("audio_pitch_correction", true))
    val audioPitchCorrection: StateFlow<Boolean> = _audioPitchCorrection
    fun setAudioPitchCorrection(v: Boolean) { p.edit().putBoolean("audio_pitch_correction", v).apply(); _audioPitchCorrection.value = v }

    private val _audioVisualizerStyle = MutableStateFlow(AudioVisualizerStyle.of(p.getString("audio_visualizer", "off")).id)
    val audioVisualizerStyle: StateFlow<String> = _audioVisualizerStyle
    fun setAudioVisualizerStyle(v: String) {
        val safe = AudioVisualizerStyle.of(v).id
        p.edit().putString("audio_visualizer", safe).apply(); _audioVisualizerStyle.value = safe
    }

    private val _showLyricsOverlay = MutableStateFlow(p.getBoolean("show_lyrics_overlay", false))
    val showLyricsOverlay: StateFlow<Boolean> = _showLyricsOverlay
    fun setShowLyricsOverlay(v: Boolean) { p.edit().putBoolean("show_lyrics_overlay", v).apply(); _showLyricsOverlay.value = v }

    fun buildAudioProcessingConfig(boostPercent: Int): AudioProcessingConfig {
        val autoEq = when (_autoEqId.value) {
            "off" -> null
            "custom" -> AutoEqProfile.parse(_autoEqCustomRaw.value)
            else -> AutoEqProfile.BUILT_INS.firstOrNull { it.id == _autoEqId.value }
        }
        return AudioProcessingConfig(
            eqEnabled = _eqEnabled.value,
            eqPreset = EqPreset.of(_eqPreset.value),
            customBandsDb = _eqCustomBands.value,
            tonePad = DynamicTonePadConfig(_tonePadEnabled.value, _tonePadX.value, _tonePadY.value, _tonePadFocused.value),
            autoEq = autoEq,
            boostPercent = boostPercent,
            drcEnabled = _audioDrcEnabled.value,
            spatialEnabled = _audioSpatialEnabled.value,
            pitchCorrection = _audioPitchCorrection.value,
        )
    }

    // ------------------------------------------------------------ Controls, HUD, Danmaku, Config Scripts, Online Sub Keys
    private val _playerControlTheme = MutableStateFlow(PlayerControlTheme.of(p.getString("player_control_theme", "glass")).id)
    val playerControlTheme: StateFlow<String> = _playerControlTheme
    fun setPlayerControlTheme(v: String) {
        val safe = PlayerControlTheme.of(v).id
        p.edit().putString("player_control_theme", safe).apply(); _playerControlTheme.value = safe
    }

    private val _seekbarStyle = MutableStateFlow(p.getInt("player_seekbar_style", 0).coerceIn(0, 7))
    val seekbarStyle: StateFlow<Int> = _seekbarStyle
    fun setSeekbarStyle(v: Int) { val c = v.coerceIn(0, 7); p.edit().putInt("player_seekbar_style", c).apply(); _seekbarStyle.value = c }

    private val _persistentHud = MutableStateFlow(p.getBoolean("player_persistent_hud", false))
    val persistentHud: StateFlow<Boolean> = _persistentHud
    fun setPersistentHud(v: Boolean) { p.edit().putBoolean("player_persistent_hud", v).apply(); _persistentHud.value = v }

    private val _hudOpacity = MutableStateFlow(p.getFloat("player_hud_opacity", 0.85f).coerceIn(0.25f, 1.0f))
    val hudOpacity: StateFlow<Float> = _hudOpacity
    fun setHudOpacity(v: Float) {
        val c = v.coerceIn(0.25f, 1.0f)
        p.edit().putFloat("player_hud_opacity", c).apply()
        _hudOpacity.value = c
    }

    private val _hudAutoHideSec = MutableStateFlow(p.getInt("player_hud_autohide_sec", 3).coerceIn(1, 15))
    val hudAutoHideSec: StateFlow<Int> = _hudAutoHideSec
    fun setHudAutoHideSec(v: Int) {
        val c = v.coerceIn(1, 15)
        p.edit().putInt("player_hud_autohide_sec", c).apply()
        _hudAutoHideSec.value = c
    }

    private val _hudCompactMode = MutableStateFlow(p.getBoolean("player_hud_compact", false))
    val hudCompactMode: StateFlow<Boolean> = _hudCompactMode
    fun setHudCompactMode(v: Boolean) {
        p.edit().putBoolean("player_hud_compact", v).apply()
        _hudCompactMode.value = v
    }

    private val _hiddenPlayerButtons = MutableStateFlow(loadHiddenPlayerButtons())
    val hiddenPlayerButtons: StateFlow<Set<String>> = _hiddenPlayerButtons
    fun togglePlayerButtonVisible(id: String) {
        val next = _hiddenPlayerButtons.value.toMutableSet().apply { if (!add(id)) remove(id) }
        p.edit().putStringSet("hidden_player_buttons", next).apply()
        _hiddenPlayerButtons.value = next
    }
    fun setHiddenPlayerButtons(hidden: Set<String>) {
        p.edit().putStringSet("hidden_player_buttons", hidden.toSet()).apply()
        _hiddenPlayerButtons.value = hidden.toSet()
    }

    private fun loadHiddenPlayerButtons(): Set<String> =
        if (p.contains("hidden_player_buttons")) {
            loadStringSet("hidden_player_buttons")
        } else {
            dev.endlesssea.app.ui.player.themes.PlayerButtonPresets.ESSENTIEL_HIDDEN
        }

    private val _danmakuEnabled = MutableStateFlow(p.getBoolean("danmaku_enabled", false))
    val danmakuEnabled: StateFlow<Boolean> = _danmakuEnabled
    fun setDanmakuEnabled(v: Boolean) { p.edit().putBoolean("danmaku_enabled", v).apply(); _danmakuEnabled.value = v }

    private val _danmakuOpacity = MutableStateFlow(p.getFloat("danmaku_opacity", 0.85f))
    val danmakuOpacity: StateFlow<Float> = _danmakuOpacity
    fun setDanmakuOpacity(v: Float) { val c = v.coerceIn(0.2f, 1f); p.edit().putFloat("danmaku_opacity", c).apply(); _danmakuOpacity.value = c }

    private val _assOverrideMode = MutableStateFlow(AssOverrideMode.of(p.getString("ass_override_mode", "no")).id)
    val assOverrideMode: StateFlow<String> = _assOverrideMode
    fun setAssOverrideMode(v: String) {
        val safe = AssOverrideMode.of(v).id
        p.edit().putString("ass_override_mode", safe).apply(); _assOverrideMode.value = safe
    }

    private val _customSubFontFolderUri = MutableStateFlow(p.getString("custom_sub_font_dir", "") ?: "")
    val customSubFontFolderUri: StateFlow<String> = _customSubFontFolderUri
    fun setCustomSubFontFolderUri(v: String) { p.edit().putString("custom_sub_font_dir", v).apply(); _customSubFontFolderUri.value = v }

    private val _playerConfExtra = MutableStateFlow(p.getString("player_conf_extra", "") ?: "")
    val playerConfExtra: StateFlow<String> = _playerConfExtra
    fun setPlayerConfExtra(v: String) { p.edit().putString("player_conf_extra", v).apply(); _playerConfExtra.value = v }

    private val _inputConfExtra = MutableStateFlow(p.getString("input_conf_extra", "") ?: "")
    val inputConfExtra: StateFlow<String> = _inputConfExtra
    fun setInputConfExtra(v: String) { p.edit().putString("input_conf_extra", v).apply(); _inputConfExtra.value = v }

    private val _customScriptButtonsJson = MutableStateFlow(p.getString("custom_script_buttons", "[]") ?: "[]")
    val customScriptButtonsJson: StateFlow<String> = _customScriptButtonsJson
    fun setCustomScriptButtonsJson(v: String) { p.edit().putString("custom_script_buttons", v).apply(); _customScriptButtonsJson.value = v }

    private val _screenshotFormat = MutableStateFlow(p.getString("screenshot_format", "png") ?: "png")
    val screenshotFormat: StateFlow<String> = _screenshotFormat
    fun setScreenshotFormat(v: String) {
        val safe = v.takeIf { it in setOf("png", "jpg", "webp") } ?: "png"
        p.edit().putString("screenshot_format", safe).apply(); _screenshotFormat.value = safe
    }

    // Subtitle online API keys + translation
    private val _wyzieApiKey = MutableStateFlow(p.getString("wyzie_api_key", "") ?: "")
    val wyzieApiKey: StateFlow<String> = _wyzieApiKey
    fun setWyzieApiKey(v: String) { p.edit().putString("wyzie_api_key", v.trim()).apply(); _wyzieApiKey.value = v.trim() }

    private val _includeAiSubtitles = MutableStateFlow(p.getBoolean("include_ai_subtitles", true))
    val includeAiSubtitles: StateFlow<Boolean> = _includeAiSubtitles
    fun setIncludeAiSubtitles(v: Boolean) { p.edit().putBoolean("include_ai_subtitles", v).apply(); _includeAiSubtitles.value = v }

    private val _openSubtitlesApiKey = MutableStateFlow(p.getString("os_v1_api_key", "") ?: "")
    val openSubtitlesApiKey: StateFlow<String> = _openSubtitlesApiKey
    fun setOpenSubtitlesApiKey(v: String) { p.edit().putString("os_v1_api_key", v.trim()).apply(); _openSubtitlesApiKey.value = v.trim() }

    private val _subdlApiKey = MutableStateFlow(p.getString("subdl_api_key", "") ?: "")
    val subdlApiKey: StateFlow<String> = _subdlApiKey
    fun setSubdlApiKey(v: String) { p.edit().putString("subdl_api_key", v.trim()).apply(); _subdlApiKey.value = v.trim() }

    private val _subsourceApiKey = MutableStateFlow(p.getString("subsource_api_key", "") ?: "")
    val subsourceApiKey: StateFlow<String> = _subsourceApiKey
    fun setSubsourceApiKey(v: String) { p.edit().putString("subsource_api_key", v.trim()).apply(); _subsourceApiKey.value = v.trim() }

    private val _betaSeriesApiKey = MutableStateFlow(p.getString("betaseries_api_key", "") ?: "")
    val betaSeriesApiKey: StateFlow<String> = _betaSeriesApiKey
    fun setBetaSeriesApiKey(v: String) { p.edit().putString("betaseries_api_key", v.trim()).apply(); _betaSeriesApiKey.value = v.trim() }

    private val _subTranslateProvider = MutableStateFlow(p.getString("sub_translate_provider", "google") ?: "google")
    val subTranslateProvider: StateFlow<String> = _subTranslateProvider
    fun setSubTranslateProvider(v: String) { p.edit().putString("sub_translate_provider", v).apply(); _subTranslateProvider.value = v }

    private val _subTranslateApiKey = MutableStateFlow(p.getString("sub_translate_api_key", "") ?: "")
    val subTranslateApiKey: StateFlow<String> = _subTranslateApiKey
    fun setSubTranslateApiKey(v: String) { p.edit().putString("sub_translate_api_key", v.trim()).apply(); _subTranslateApiKey.value = v.trim() }

    fun bookmarks(mediaId: String): List<Pair<Long, String>> {
        val raw = p.getString("bookmarks_$mediaId", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                o.optLong("pos") to o.optString("label")
            }
        }.getOrDefault(emptyList())
    }

    fun addBookmark(mediaId: String, posMs: Long, label: String) {
        val next = (bookmarks(mediaId) + (posMs to label)).distinctBy { it.first / 1000L }.sortedBy { it.first }
        val arr = JSONArray().apply {
            next.forEach { (pos, lbl) -> put(JSONObject().put("pos", pos).put("label", lbl)) }
        }
        p.edit().putString("bookmarks_$mediaId", arr.toString()).apply()
    }

    fun removeBookmark(mediaId: String, posMs: Long) {
        val next = bookmarks(mediaId).filterNot { it.first == posMs }
        val arr = JSONArray().apply {
            next.forEach { (pos, lbl) -> put(JSONObject().put("pos", pos).put("label", lbl)) }
        }
        p.edit().putString("bookmarks_$mediaId", arr.toString()).apply()
    }

    fun buildLiveVideoSettings(base: LiveVideoSettings): LiveVideoSettings {
        val a4k = Anime4KMode.of(_anime4kMode.value)
        val tier = Anime4KTier.of(_anime4kTier.value)
        val fx = PostProcessingFx.of(_postProcessingFx.value)
        return base.copy(
            brightness = _colorBrightness.value,
            contrast = _colorContrast.value,
            saturation = _colorSaturation.value,
            gamma = _colorGamma.value,
            temperature = _colorTemperature.value,
            hue = _colorHue.value,
            sharpness = maxOf(base.sharpness, _colorSharpness.value),
            anime4kMode = a4k.shaderCode,
            anime4kStrength = tier.sharpenGain,
            fxMode = fx.shaderMode,
            bloomStrength = _fxBloom.value,
            scanlines = _fxScanlines.value,
            vignette = _fxVignette.value,
        ).bounded()
    }

    private fun loadBands(raw: String?): List<Float> {
        val parsed = raw?.split(",")?.mapNotNull { it.trim().toFloatOrNull()?.coerceIn(-15f, 15f) }.orEmpty()
        return if (parsed.size == 7) parsed else List(7) { 0f }
    }

    private fun loadStringSet(key: String): Set<String> =
        p.getStringSet(key, emptySet())?.toSet() ?: emptySet()
}
