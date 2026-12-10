package dev.endlesssea.app.ui.player

import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.player.Anime4KTier
import dev.endlesssea.player.DebandMode
import dev.endlesssea.player.LiveVideoSettings
import dev.endlesssea.player.UpscalingLevel

/**
 * Calcul des réglages vidéo effectifs (shaders, HDR, Anime4K, filtre thermique)
 * extrait de [PlayerViewModel] pour garder le ViewModel modulaire.
 */
internal object PlayerVideoSettingsHelper {

    fun buildEffectiveVideoSettings(
        state: PlayerUiState,
        prefs: AppPrefs,
        suppressGpuShaders: Boolean,
        thermalStatus: Int,
    ): LiveVideoSettings {
        if (suppressGpuShaders) return LiveVideoSettings()
        val cfg = prefs.buildPlayerRenderConfig()
        val style = when (state.enhance) {
            "anime" -> LiveVideoSettings(saturation = .08f, sharpness = .55f)
            "anime_fort" -> LiveVideoSettings(saturation = .12f, contrast = 1.08f, sharpness = .95f)
            "net" -> LiveVideoSettings(saturation = .04f, sharpness = .35f)
            "propre" -> LiveVideoSettings(contrast = 1.06f, sharpness = .72f, saturation = .03f)
            "eclat" -> LiveVideoSettings(saturation = .18f, contrast = 1.22f)
            "doux" -> LiveVideoSettings(brightness = .02f, saturation = -.06f, contrast = .92f)
            "cinema" -> LiveVideoSettings(contrast = 1.1f, temperature = .4f)
            "nuit" -> LiveVideoSettings(brightness = .14f, contrast = .95f)
            else -> LiveVideoSettings()
        }
        val scaleDerivedTarget = when {
            prefs.upscaleTarget.value in setOf(720, 1080, 1440, 2160) -> prefs.upscaleTarget.value
            prefs.extra.anime4k4k.value -> 2160
            state.videoScale >= 1.9f -> 2160
            state.videoScale >= 1.35f -> 1080
            else -> 0
        }
        val target = if (cfg.mediacodecEmbed) 0 else scaleDerivedTarget
        val effectiveSharp = maxOf(
            style.sharpness,
            state.filterSharp * .85f,
            cfg.mpvSharpen,
            prefs.extra.colorSharpness.value,
            if (target > 0) maxOf(state.videoSharpen, 0.65f) else 0f,
        )
        val debandInt = when (cfg.debandMode) {
            DebandMode.CPU -> 1
            DebandMode.GPU -> 2
            DebandMode.NONE -> 0
        }
        val hdrTone = if (cfg.enableHdrToys) cfg.hdrToysToneMapping.shaderMode else 0
        val hdrGamut = if (cfg.enableHdrToys) cfg.hdrToysGamutMapping.shaderMode else 0
        val hdrBoost = when {
            cfg.hdrScreenOutput && cfg.boostSdrToHdr -> 0.55f
            cfg.inverseToneMapping -> 0.45f
            else -> 0f
        }
        val baseCombined = style.copy(
            brightness = style.brightness + state.filterBrightness / 100f,
            saturation = style.saturation + state.filterSaturation / 100f,
            hue = state.filterHue,
            contrast = style.contrast * state.filterContrast,
            gamma = state.filterGamma,
            temperature = style.temperature + state.filterTemp,
            sharpness = effectiveSharp,
            targetHeight = target,
            debandMode = if (cfg.mediacodecEmbed) 0 else debandInt,
            debandThreshold = cfg.debandThreshold.toFloat(),
            debandGrain = cfg.debandGrain.toFloat(),
            hdrToneMapMode = if (cfg.mediacodecEmbed) 0 else hdrTone,
            hdrBoost = if (cfg.mediacodecEmbed) 0f else hdrBoost,
            astraShadowWeight = cfg.astra.shadowWeight,
            astraExposure = cfg.astra.exposureValue,
            gamutMode = if (cfg.mediacodecEmbed) 0 else hdrGamut,
        )
        val mergedExtra = prefs.extra.buildLiveVideoSettings(baseCombined)
        val guardedTier = if (prefs.thermalGuard.value) {
            UpscalingLevel.recommendUpscaleTier(
                Anime4KTier.of(prefs.extra.anime4kTier.value),
                thermalStatus,
            )
        } else {
            Anime4KTier.of(prefs.extra.anime4kTier.value)
        }
        val allowA4k = !cfg.mediacodecEmbed && !(cfg.gpuNext && !prefs.isVulkanSupported)
        return mergedExtra.copy(
            brightness = baseCombined.brightness + prefs.extra.colorBrightness.value,
            contrast = baseCombined.contrast * prefs.extra.colorContrast.value,
            saturation = baseCombined.saturation + prefs.extra.colorSaturation.value,
            gamma = baseCombined.gamma * prefs.extra.colorGamma.value,
            temperature = baseCombined.temperature + prefs.extra.colorTemperature.value,
            hue = baseCombined.hue + prefs.extra.colorHue.value,
            anime4kMode = if (allowA4k) mergedExtra.anime4kMode else 0,
            anime4kStrength = if (allowA4k) guardedTier.sharpenGain else 0f,
            fxMode = if (cfg.mediacodecEmbed) 0 else mergedExtra.fxMode,
        ).bounded()
    }
}
