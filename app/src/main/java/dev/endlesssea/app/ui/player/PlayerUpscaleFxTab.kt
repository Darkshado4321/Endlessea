@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.endlesssea.player.*

@Composable
internal fun PlayerUpscaleFxTab(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val prefs = viewModel.appPrefs
    val extra = viewModel.extra
    val state by viewModel.uiState.collectAsState()
    val renderMode by viewModel.videoRender.collectAsState()
    val upscaleTarget by viewModel.upscaleTarget.collectAsState()
    val embedOn by viewModel.mediacodecEmbed.collectAsState()
    val thermal by viewModel.thermalStatus.collectAsState()

    val a4kMode by extra.anime4kMode.collectAsState()
    val a4kTier by extra.anime4kTier.collectAsState()
    val a4k4k by extra.anime4k4k.collectAsState()
    val shaderPreset by extra.shaderPreset.collectAsState()
    val customShader by extra.customShaderSource.collectAsState()

    val cfPreset by extra.colorFilterPreset.collectAsState()
    val cfBright by extra.colorBrightness.collectAsState()
    val cfContrast by extra.colorContrast.collectAsState()
    val cfSat by extra.colorSaturation.collectAsState()
    val cfGamma by extra.colorGamma.collectAsState()
    val cfTemp by extra.colorTemperature.collectAsState()
    val cfHue by extra.colorHue.collectAsState()
    val cfSharp by extra.colorSharpness.collectAsState()

    val postFx by extra.postProcessingFx.collectAsState()
    val fxBloom by extra.fxBloom.collectAsState()
    val fxScanlines by extra.fxScanlines.collectAsState()
    val fxVignette by extra.fxVignette.collectAsState()

    val shaderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val raw = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            val sanitized = GlslSanitizer.sanitizeForAndroid(raw)
            extra.setCustomShaderSource(sanitized)
            extra.setShaderPreset(ShaderPreset.CUSTOM.id)
            viewModel.showBriefToast("Shader GLSL normalisé pour Android (${sanitized.lines().size} lignes)")
        }
    }

    val effectiveTier = UpscalingLevel.recommendUpscaleTier(Anime4KTier.of(a4kTier), thermal)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Mode de rendu GPU")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = renderMode == "surface",
                onClick = { viewModel.setVideoRender("surface") },
                label = { Text("HDR Natif (0 lag)", maxLines = 1, softWrap = false) },
            )
            FilterChip(
                selected = renderMode != "surface",
                onClick = { viewModel.setVideoRender("texture") },
                label = { Text("Texture GPU (Anime4K + FX)", maxLines = 1, softWrap = false) },
            )
        }

        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionLabel("Anime4K (A / B / C / A+ / B+ / C+)")
            if (thermal >= 2) {
                Text(
                    "Garde thermique : ${effectiveTier.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        ChipStrip(Anime4KMode.entries.map { it.id to it.label }, a4kMode, {
            extra.setAnime4kMode(it)
            if (it != "off" && renderMode == "surface") viewModel.setVideoRender("texture")
        }, enabled = !embedOn)
        Text(Anime4KMode.of(a4kMode).description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionLabel("Qualité Anime4K & Cible résolution")
        ChipStrip(Anime4KTier.entries.map { it.id to it.label }, a4kTier, extra::setAnime4kTier, enabled = !embedOn)
        ToggleRow("Anime4K cible 4K (2160p)", "Active l'upscale GPU jusqu'à 2160p si compatible", a4k4k, enabled = !embedOn) {
            extra.setAnime4k4k(it)
            if (it && renderMode == "surface") viewModel.setVideoRender("texture")
        }

        ChipStrip(
            listOf(0 to "Natif", 720 to "720p", 1080 to "1080p", 1440 to "1440p", 2160 to "4K").map { it.first.toString() to it.second },
            upscaleTarget.toString(),
            { v -> viewModel.setUpscaleTarget(v.toIntOrNull() ?: 0) },
            enabled = !embedOn,
        )
        SliderRow("Netteté CAS", state.videoSharpen, 0f..2f, "${(state.videoSharpen * 100).toInt()} %") { viewModel.setVideoSharpen(it) }

        HorizontalDivider()
        SectionLabel("Shaders & Custom GLSL/Hook")
        ChipStrip(ShaderPreset.entries.map { it.id to it.label }, shaderPreset, {
            extra.setShaderPreset(it)
            if (it != "none" && renderMode == "surface") viewModel.setVideoRender("texture")
        }, enabled = !embedOn)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { shaderPicker.launch(arrayOf("*/*")) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) { Text("Importer .glsl / .hook") }
            if (customShader.isNotBlank()) {
                TextButton(
                    onClick = { extra.setCustomShaderSource(""); extra.setShaderPreset("none") },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) { Text("Effacer shader") }
            }
        }
        if (customShader.isNotBlank()) {
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(
                    customShader.lines().take(6).joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                )
            }
        }

        HorizontalDivider()
        SectionLabel("12 Préréglages de couleurs")
        ChipStrip(ColorFilterPreset.entries.map { it.id to it.label }, cfPreset, {
            extra.setColorFilterPreset(it)
            if (it != ColorFilterPreset.NATURAL.id && renderMode == "surface") viewModel.setVideoRender("texture")
        })
        SliderRow("Luminosité", cfBright, -1f..1f, "%+.0f %%".format(cfBright * 100)) { extra.setColorBrightness(it) }
        SliderRow("Contraste", cfContrast, 0.2f..2f, "%.2f".format(cfContrast)) { extra.setColorContrast(it) }
        SliderRow("Saturation", cfSat, -1f..1f, "%+.0f %%".format(cfSat * 100)) { extra.setColorSaturation(it) }
        SliderRow("Gamma", cfGamma, 0.3f..3f, "%.2f".format(cfGamma)) { extra.setColorGamma(it) }
        SliderRow("Température", cfTemp, -1f..1f, "%+.2f".format(cfTemp)) { extra.setColorTemperature(it) }
        SliderRow("Teinte (Hue)", cfHue, -180f..180f, "${cfHue.toInt()}°") { extra.setColorHue(it) }
        SliderRow("Netteté filtre", cfSharp, 0f..2f, "%.2f".format(cfSharp)) { extra.setColorSharpness(it) }

        HorizontalDivider()
        SectionLabel("14 Post-Processing FX")
        ChipStrip(PostProcessingFx.entries.map { it.id to it.label }, postFx, {
            extra.setPostProcessingFx(it)
            if (it != "none" && renderMode == "surface") viewModel.setVideoRender("texture")
        }, enabled = !embedOn)
        SliderRow("Intensité Bloom", fxBloom, 0f..1f, "${(fxBloom * 100).toInt()} %") { extra.setFxBloom(it) }
        SliderRow("Scanlines CRT", fxScanlines, 0f..1f, "${(fxScanlines * 100).toInt()} %") { extra.setFxScanlines(it) }
        SliderRow("Vignette cinéma", fxVignette, 0f..1f, "${(fxVignette * 100).toInt()} %") { extra.setFxVignette(it) }

        TextButton(
            onClick = {
                extra.setAnime4kMode("off")
                extra.setShaderPreset("none")
                extra.setColorFilterPreset(ColorFilterPreset.NATURAL.id)
                extra.setPostProcessingFx("none")
                extra.setFxBloom(0f); extra.setFxScanlines(0f); extra.setFxVignette(0f)
                prefs.setUpscaleTarget(0)
            },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) { Text("Réinitialiser Upscale & FX") }
    }
}
