@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.endlesssea.player.*

@Composable
internal fun PlayerFlowAmbientTab(viewModel: PlayerViewModel) {
    val extra = viewModel.extra
    val stats by viewModel.engineStats.collectAsState()
    val thermal by viewModel.thermalStatus.collectAsState()
    val autoFps by viewModel.autoFrameRate.collectAsState()

    val flowOn by extra.flowEnabled.collectAsState()
    val flowFps by extra.flowTargetFps.collectAsState()
    val flowQuality by extra.flowQuality.collectAsState()
    val flowApi by extra.flowComputeApi.collectAsState()
    val flowTscale by extra.flowTscale.collectAsState()

    val ambientOn by extra.ambientEnabled.collectAsState()
    val ambientStyle by extra.ambientStyle.collectAsState()
    val ambientProfile by extra.ambientProfile.collectAsState()
    val ambientBattery by extra.ambientBatterySaver.collectAsState()
    val ambientIntensity by extra.ambientIntensity.collectAsState()
    val ambientSat by extra.ambientSaturation.collectAsState()
    val ambientSpread by extra.ambientSpread.collectAsState()
    val ambientBlur by extra.ambientBlur.collectAsState()

    val cappedFps = PlayerFlowConfig(flowOn, flowFps, flowQuality, flowApi, flowTscale)
        .effectiveTargetFps(stats.displayRefreshHz)
    val effectiveAmbientProfile = UpscalingLevel.recommendAmbientProfile(AmbientProfile.of(ambientProfile), thermal)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("PlayerFlow — Fluidité & Interpolation")
        ToggleRow(
            "Activer PlayerFlow",
            "Synchronise la fréquence cible (cappée au taux de rafraîchissement écran ${stats.displayRefreshHz.toInt().takeIf { it > 0 } ?: 60} Hz)",
            flowOn,
            onChange = extra::setFlowEnabled,
        )
        if (flowOn) {
            SliderRow(
                "FPS cible (effectif : $cappedFps fps)",
                flowFps.toFloat(),
                48f..144f,
                "$flowFps fps",
            ) { extra.setFlowTargetFps(it.toInt()) }
            SliderRow("Qualité de lissage temporel", flowQuality.toFloat(), 0f..100f, "$flowQuality %") {
                extra.setFlowQuality(it.toInt())
            }
            SectionLabel("API de calcul")
            ChipStrip(
                listOf("auto" to "Auto", "opencl" to "OpenCL", "vulkan" to "Vulkan"),
                flowApi,
                extra::setFlowComputeApi,
            )
            SectionLabel("Filtre temporel (tscale)")
            ChipStrip(
                listOf("oversample" to "Oversample", "mitchell" to "Mitchell", "catmull_rom" to "Catmull-Rom", "linear" to "Linear"),
                flowTscale,
                extra::setFlowTscale,
            )
        }
        ToggleRow(
            "Synchro FPS / Hz natif écran",
            "Adapte Surface.setFrameRate à la cadence native (24/30/60 fps)",
            autoFps,
            onChange = viewModel::setAutoFrameRate,
        )

        HorizontalDivider()
        SectionLabel("Mode Ambient (6 styles dynamiques)")
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(
                "État thermique : ${viewModel.thermalLabel} · Profil effectif : ${effectiveAmbientProfile.label}",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(10.dp),
            )
        }
        ToggleRow(
            "Activer le rétroéclairage Ambient",
            "Halo coloré derrière la vidéo selon l'aspect",
            ambientOn,
            onChange = extra::setAmbientEnabled,
        )
        if (ambientOn) {
            SectionLabel("Style Ambient")
            ChipStrip(AmbientStyle.entries.map { it.id to it.label }, ambientStyle, extra::setAmbientStyle)
            SectionLabel("Profil de cadence")
            ChipStrip(AmbientProfile.entries.map { it.id to it.label }, ambientProfile, extra::setAmbientProfile)
            ToggleRow("Économie de batterie Ambient", "Réduit la fréquence si l'appareil chauffe", ambientBattery, onChange = extra::setAmbientBatterySaver)
            SliderRow("Intensité lumineuse", ambientIntensity, 0f..1f, "${(ambientIntensity * 100).toInt()} %") { extra.setAmbientIntensity(it) }
            SliderRow("Saturation du halo", ambientSat, 0.5f..2f, "%.2f×".format(ambientSat)) { extra.setAmbientSaturation(it) }
            SliderRow("Étendue (spread)", ambientSpread, 0.2f..1.5f, "%.2f×".format(ambientSpread)) { extra.setAmbientSpread(it) }
            SliderRow("Flou / douceur", ambientBlur, 0.1f..1f, "${(ambientBlur * 100).toInt()} %") { extra.setAmbientBlur(it) }
        }
    }
}
