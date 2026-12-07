@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.endlesssea.player.*

@Composable
internal fun PlayerDecoderHdrTab(
    viewModel: PlayerViewModel,
    videoRotation: Int,
    onRotationRestored: (Int) -> Unit,
) {
    val prefs = viewModel.appPrefs
    val resolvedBackend by viewModel.resolvedBackend.collectAsState()
    val profile by prefs.playerProfile.collectAsState()
    val tryHwDec by prefs.tryHwDec.collectAsState()
    val reqDecoder by prefs.requestedDecoder.collectAsState()
    val abrEnabled by viewModel.adaptiveBitrateEnabled.collectAsState()
    val embedOn by prefs.mediacodecEmbed.collectAsState()
    val gpuNext by prefs.gpuNext.collectAsState()
    val useVulkan by prefs.useVulkan.collectAsState()
    val vulkanImport by prefs.vulkanFrameImport.collectAsState()
    val dvDirect by prefs.dolbyVisionDirect.collectAsState()
    val dvP7 by prefs.doviProfile7.collectAsState()
    val keepFrame by prefs.keepVideoFrameBetweenFiles.collectAsState()
    val yuv420p by prefs.useYuv420p.collectAsState()

    val debandMode by prefs.debanding.collectAsState()
    val debandIters by prefs.debandIterations.collectAsState()
    val debandThresh by prefs.debandThreshold.collectAsState()
    val debandRange by prefs.debandRange.collectAsState()
    val debandGrain by prefs.debandGrain.collectAsState()

    val hdrScreenOut by prefs.hdrScreenOutput.collectAsState()
    val hdrMode by prefs.hdrScreenMode.collectAsState()
    val boostSdr by prefs.boostSdrToHdr.collectAsState()
    val liquidHdr by prefs.liquidGlassInHdr.collectAsState()
    val enableHdrToys by prefs.enableHdrToys.collectAsState()
    val hdrToysTm by prefs.hdrToysToneMapping.collectAsState()
    val hdrToysGm by prefs.hdrToysGamutMapping.collectAsState()

    val astraRef by prefs.astraRefWhite.collectAsState()
    val astraCr by prefs.astraContrastRatio.collectAsState()
    val astraAnchor by prefs.astraAutoExpAnchor.collectAsState()
    val astraNeg by prefs.astraAutoExpLimitNeg.collectAsState()
    val astraPos by prefs.astraAutoExpLimitPos.collectAsState()
    val astraLimIn by prefs.astraAutoExpLimitInput.collectAsState()
    val astraEv by prefs.astraExposureValue.collectAsState()
    val astraShadow by prefs.astraShadowWeight.collectAsState()

    val nativeTm by prefs.nativeToneMapping.collectAsState()
    val gamutMode by prefs.gamutMappingMode.collectAsState()
    val targetPeak by prefs.targetPeak.collectAsState()
    val computePeak by prefs.hdrComputePeak.collectAsState()
    val inverseTm by prefs.inverseToneMapping.collectAsState()
    val mpvSharpen by prefs.mpvSharpen.collectAsState()

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(
                resolvedBackend.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(12.dp),
            )
        }

        SectionLabel("Bascule moteur (handoff complet)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                PlaybackEngineChoice.PLAYER to "Lecteur avancé",
                PlaybackEngineChoice.NATIVE to "Media3 natif",
            ).forEach { (choice, label) ->
                FilterChip(
                    selected = resolvedBackend.activeEngine == choice,
                    onClick = { viewModel.switchEnginePerVideo(choice, videoRotation, onRotationRestored) },
                    label = { Text(label, maxLines = 1, softWrap = false) },
                )
            }
        }

        SectionLabel("Profil lecteur")
        ChipStrip(PlayerProfile.entries.map { it.id to it.label }, profile, prefs::setPlayerProfile)

        SectionLabel("Décodeur")
        ChipStrip(RequestedDecoder.entries.map { it.id to it.label }, reqDecoder, prefs::setRequestedDecoder, enabled = !embedOn)

        ToggleRow(
            "Changement de débit adaptatif (ABR)",
            "Sélectionne automatiquement la qualité HLS/DASH selon la bande passante",
            abrEnabled,
            onChange = viewModel::setAdaptiveBitrateEnabled,
        )
        ToggleRow("Essayer le décodage matériel", "Accélération matérielle GPU si compatible", tryHwDec, enabled = !embedOn, onChange = prefs::setTryHwDec)
        ToggleRow(
            "MediaCodec embed (DV direct)",
            "Vidéo directe à l'écran ; bloque le rendu GPU Next, Vulkan, deband, YUV420P, Anime4K et OSD/sous-titres",
            embedOn,
            onChange = prefs::setMediacodecEmbed,
        )
        ToggleRow(
            "Moteur GPU nouvelle génération",
            if (gpuNext && !viewModel.isVulkanSupported) "Vulkan inactif : tampon opengl-pbo désactivé (évite écran violet), Anime4K désactivé"
            else "Rendu vidéo nouvelle génération (gpu-next)",
            gpuNext,
            enabled = !embedOn,
            onChange = prefs::setGpuNext,
        )
        ToggleRow(
            "Vulkan expérimental (HW+ zéro-copie)",
            if (viewModel.isVulkanSupported) "Compatible avec cet appareil" else "Incompatible sur cet appareil",
            useVulkan,
            enabled = viewModel.isVulkanSupported && !embedOn,
            onChange = prefs::setUseVulkan,
        )
        if (useVulkan && !embedOn) {
            SectionLabel("Import des images Vulkan")
            ChipStrip(VulkanFrameImport.entries.map { it.id to it.label }, vulkanImport, prefs::setVulkanFrameImport)
        }
        ToggleRow("Dolby Vision direct", "DV direct vers MediaCodec, sous-titres sur overlay", dvDirect, onChange = prefs::setDolbyVisionDirect)
        SectionLabel("Dolby Vision Profile 7")
        ChipStrip(DoviProfile7Mode.entries.map { it.id to it.label }, dvP7, prefs::setDoviProfile7)
        ToggleRow("Garder la dernière image entre fichiers", "Évite le flash noir en playlist", keepFrame, onChange = prefs::setKeepVideoFrameBetweenFiles)
        ToggleRow("Forcer format YUV420P", "Utile sur GPU anciens hors MediaCodec embed", yuv420p, enabled = !embedOn, onChange = prefs::setUseYuv420p)

        HorizontalDivider()
        SectionLabel("Deband (anti-banding 8-bit)")
        ChipStrip(DebandMode.entries.map { it.id to it.label }, debandMode, prefs::setDebanding, enabled = !embedOn)
        if (debandMode == "gpu" && !embedOn) {
            SliderRow("Itérations", debandIters.toFloat(), 0f..16f, "$debandIters") { prefs.setDebandIterations(it.toInt()) }
            SliderRow("Seuil", debandThresh.toFloat(), 0f..200f, "$debandThresh") { prefs.setDebandThreshold(it.toInt()) }
            SliderRow("Portée (range)", debandRange.toFloat(), 1f..64f, "$debandRange") { prefs.setDebandRange(it.toInt()) }
            SliderRow("Grain anti-banding", debandGrain.toFloat(), 0f..200f, "$debandGrain") { prefs.setDebandGrain(it.toInt()) }
        }

        HorizontalDivider()
        SectionLabel("HDR & hdr-toys")
        ToggleRow("Sortie écran HDR", "Active les modes PQ/HLG/BT.2020/Linear", hdrScreenOut, onChange = prefs::setHdrScreenOutput)
        if (hdrScreenOut) {
            ChipStrip(HdrScreenMode.entries.filter { it != HdrScreenMode.OFF }.map { it.id to it.label }, hdrMode, prefs::setHdrScreenMode)
            ToggleRow("Boost SDR → HDR", "Élargit la dynamique des sources SDR", boostSdr, onChange = prefs::setBoostSdrToHdr)
            ToggleRow(
                "Liquid Glass en HDR",
                "Avertissement : peut réduire les pic lumineux sur certaines dalles OLED",
                liquidHdr,
                onChange = prefs::setLiquidGlassInHdr,
            )
        }
        ToggleRow("Shaders hdr-toys", "Tone mapping ASTRA & Gamut Bottosson", enableHdrToys, enabled = !embedOn, onChange = prefs::setEnableHdrToys)
        if (enableHdrToys && !embedOn) {
            ChipStrip(HdrToysToneMapper.entries.map { it.id to it.label }, hdrToysTm, prefs::setHdrToysToneMapping)
            ChipStrip(HdrToysGamutMapper.entries.map { it.id to it.label }, hdrToysGm, prefs::setHdrToysGamutMapping)
            if (hdrToysTm == HdrToysToneMapper.ASTRA.id) {
                Text("Paramètres ASTRA (8 contrôles)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                SliderRow("Blanc de réf. (nits)", astraRef, 80f..400f, "${astraRef.toInt()} nits") { prefs.setAstraRefWhite(it) }
                SliderRow("Contraste dalle", astraCr, 100f..10000f, "${astraCr.toInt()}:1") { prefs.setAstraContrastRatio(it) }
                SliderRow("Ancrage auto-exp", astraAnchor, 0.1f..1f, "%.2f".format(astraAnchor)) { prefs.setAstraAutoExpAnchor(it) }
                SliderRow("Limite exp. négative", astraNeg, 0f..5f, "%.1f".format(astraNeg)) { prefs.setAstraAutoExpLimitNeg(it) }
                SliderRow("Limite exp. positive", astraPos, 0f..5f, "%.1f".format(astraPos)) { prefs.setAstraAutoExpLimitPos(it) }
                ToggleRow("Auto-exp limit input", "Borne selon luminance source", astraLimIn, onChange = prefs::setAstraAutoExpLimitInput)
                SliderRow("Compensation EV", astraEv, -4f..4f, "%+.2f EV".format(astraEv)) { prefs.setAstraExposureValue(it) }
                SliderRow("Poids des ombres", astraShadow, 0f..1f, "%.2f".format(astraShadow)) { prefs.setAstraShadowWeight(it) }
            }
        }

        SectionLabel("Tone mapping & Gamut natifs")
        ChipStrip(NativeToneMapper.entries.map { it.id to it.label }, nativeTm, prefs::setNativeToneMapping)
        ChipStrip(GamutMappingMode.entries.map { it.id to it.label }, gamutMode, prefs::setGamutMappingMode)
        SliderRow("Pic lumineux cible (nits, 0 = auto)", targetPeak.toFloat(), 0f..2000f, if (targetPeak == 0) "Auto" else "$targetPeak nits") {
            prefs.setTargetPeak(it.toInt())
        }
        ToggleRow("HDR Compute Peak", "Mesure dynamique de pic par image", computePeak, onChange = prefs::setHdrComputePeak)
        ToggleRow("Inverse Tone Mapping", "Expansion SDR vers pic HDR", inverseTm, onChange = prefs::setInverseToneMapping)
        SliderRow("Netteté native du moteur", mpvSharpen, 0f..2f, "%.2f".format(mpvSharpen)) { prefs.setMpvSharpen(it) }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        dev.endlesssea.app.i18n.t(text),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
internal fun ChipStrip(
    items: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (id, label) ->
            FilterChip(
                selected = selectedId == id,
                enabled = enabled,
                onClick = { onSelect(id) },
                label = { Text(label, maxLines = 1, softWrap = false) },
            )
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(dev.endlesssea.app.i18n.t(title), style = MaterialTheme.typography.bodyMedium)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

@Composable
internal fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    enabled: Boolean = true,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range, enabled = enabled)
    }
}
