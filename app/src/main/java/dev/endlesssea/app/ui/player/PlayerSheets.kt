@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.endlesssea.app.ui.player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.details.OpenKind
import dev.endlesssea.app.ui.details.openKind
import dev.endlesssea.app.ui.details.viewExternal
import dev.endlesssea.app.ui.player.themes.ALL_PLAYER_BUTTONS
import dev.endlesssea.app.ui.player.themes.PlayerButtonPresets
import dev.endlesssea.app.ui.player.themes.fmtTime
import dev.endlesssea.player.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val PLAYER_HUB_TABS = listOf(
    "Vidéo & Éco",
    "Image & Upscale",
    "Audio & Paroles",
    "HUD & Outils",
)

/**
 * Hub unifié de réglages du lecteur vidéo Material 3.
 * Remplace les anciens onglets fragmentés en 4 sections claires avec cibles tactiles >= 48 dp.
 */
@Composable
internal fun PlayerSettingsHubSheet(
    viewModel: PlayerViewModel,
    initialTab: Int = 0,
    videoRotation: Int,
    onRotationRestored: (Int) -> Unit,
    onOpenButtonCustomizer: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onOpenFraming: () -> Unit,
    onOpenSubtitleStyle: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenSkipEditor: () -> Unit,
    onOpenMegaPicker: () -> Unit = {},
    onOpenExternalPlayer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val mappedInitial = when (initialTab) {
        0 -> 0
        1 -> 1
        2 -> 2
        else -> 3
    }.coerceIn(0, PLAYER_HUB_TABS.lastIndex)
    var selectedTab by remember(initialTab) { mutableIntStateOf(mappedInitial) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.88f)
                .padding(bottom = 20.dp),
        ) {
            PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 16.dp) {
                PLAYER_HUB_TABS.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("player_hub_tab_$idx"),
                    )
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                when (selectedTab) {
                    0 -> VideoAndBatterySaverTab(viewModel, videoRotation, onRotationRestored)
                    1 -> ImageUpscaleAndAmbientTab(viewModel)
                    2 -> AudioEqualizerAndLyricsTab(viewModel)
                    3 -> HudToolsAndSleepTab(
                        viewModel = viewModel,
                        onOpenButtonCustomizer = { onDismiss(); onOpenButtonCustomizer() },
                        onCaptureScreenshot = onCaptureScreenshot,
                        onOpenFraming = { onDismiss(); onOpenFraming() },
                        onOpenSubtitleStyle = { onDismiss(); onOpenSubtitleStyle() },
                        onOpenPlaylist = { onDismiss(); onOpenPlaylist() },
                        onOpenSkipEditor = { onDismiss(); onOpenSkipEditor() },
                        onOpenMegaPicker = { onDismiss(); onOpenMegaPicker() },
                        onOpenExternalPlayer = { onDismiss(); onOpenExternalPlayer() },
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoAndBatterySaverTab(
    viewModel: PlayerViewModel,
    videoRotation: Int,
    onRotationRestored: (Int) -> Unit,
) {
    val prefs = viewModel.appPrefs
    val resolvedBackend by viewModel.resolvedBackend.collectAsState()
    val batterySaver by viewModel.batterySaverState.collectAsState()
    val profile by prefs.playerProfile.collectAsState()
    val tryHwDec by prefs.tryHwDec.collectAsState()
    val reqDecoder by prefs.requestedDecoder.collectAsState()
    val abrEnabled by viewModel.adaptiveBitrateEnabled.collectAsState()
    val embedOn by prefs.mediacodecEmbed.collectAsState()
    val gpuNext by prefs.gpuNext.collectAsState()
    val useVulkan by prefs.useVulkan.collectAsState()
    val dvDirect by prefs.dolbyVisionDirect.collectAsState()
    val dvP7 by prefs.doviProfile7.collectAsState()
    val debandMode by prefs.debanding.collectAsState()
    val debandThresh by prefs.debandThreshold.collectAsState()
    val debandGrain by prefs.debandGrain.collectAsState()
    val hdrScreenOut by prefs.hdrScreenOutput.collectAsState()
    val hdrMode by prefs.hdrScreenMode.collectAsState()
    val boostSdr by prefs.boostSdrToHdr.collectAsState()
    val enableHdrToys by prefs.enableHdrToys.collectAsState()
    val hdrToysTm by prefs.hdrToysToneMapping.collectAsState()
    val hdrToysGm by prefs.hdrToysGamutMapping.collectAsState()
    val inverseTm by prefs.inverseToneMapping.collectAsState()

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // §effets-invisibles : quand le pilote de l'appareil refuse notre
        // shader complet, on se rabat sur un palier reduit. Avant, cela se
        // faisait sans rien dire et l'utilisateur croyait a des reglages
        // cases qui ne font rien. On l'ecrit maintenant noir sur blanc.
        val shaderTier = dev.endlesssea.player.LiveVideoEffect.currentTier()
        if (shaderTier != dev.endlesssea.player.LiveVideoEffect.Tier.FULL) {
            val reduced = shaderTier == dev.endlesssea.player.LiveVideoEffect.Tier.MID
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        dev.endlesssea.app.i18n.t("Effets limités par votre appareil"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        if (reduced) {
                            dev.endlesssea.app.i18n.t("Le processeur graphique a refusé nos effets complets. L'agrandissement, la netteté et les couleurs fonctionnent ; le lissage de dégradés, les modes animation, le HDR et les effets d'image sont sans effet.")
                        } else {
                            dev.endlesssea.app.i18n.t("Le processeur graphique a refusé nos effets. Seules les couleurs fonctionnent : l'agrandissement et tous les autres réglages de cette page restent sans effet.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    dev.endlesssea.player.LiveVideoEffect.lastShaderError()?.let { err ->
                        Text(
                            err,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.75f),
                            maxLines = 3,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Battery Saver Card
        Surface(
            color = if (batterySaver.active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("player_battery_saver_card"),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        Icons.Filled.BatterySaver,
                        contentDescription = null,
                        tint = if (batterySaver.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Économie d'énergie lecteur", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (batterySaver.active) {
                                "Actif (${batterySaver.trigger.label}) · Plafond 720p, shaders GPU coupés, sondes 2,5 s"
                            } else {
                                "Auto sous 20 % ou mode économie système · Qualité maximale"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = batterySaver.active,
                        onCheckedChange = { viewModel.setBatterySaverOverride(it) },
                        modifier = Modifier.testTag("player_battery_saver_switch"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = batterySaver.trigger == BatterySaverTrigger.SYSTEM_POWER_SAVE ||
                            batterySaver.trigger == BatterySaverTrigger.LOW_BATTERY ||
                            (batterySaver.trigger == BatterySaverTrigger.OFF && !batterySaver.active),
                        onClick = { viewModel.setBatterySaverOverride(null) },
                        label = { Text("Auto") },
                    )
                    FilterChip(
                        selected = batterySaver.trigger == BatterySaverTrigger.USER && batterySaver.active,
                        onClick = { viewModel.setBatterySaverOverride(true) },
                        label = { Text("Forcer actif") },
                    )
                    FilterChip(
                        selected = !batterySaver.active && batterySaver.systemPowerSave,
                        onClick = { viewModel.setBatterySaverOverride(false) },
                        label = { Text("Désactivé") },
                    )
                }
            }
        }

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

        SectionLabel("Rendu Media3 & Décodeur")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                PlaybackEngineChoice.PLAYER to "Media3 GPU",
                PlaybackEngineChoice.NATIVE to "Media3 natif",
            ).forEach { (choice, label) ->
                FilterChip(
                    selected = resolvedBackend.activeEngine == choice,
                    onClick = { viewModel.switchEnginePerVideo(choice, videoRotation, onRotationRestored) },
                    label = { Text(label, maxLines = 1, softWrap = false) },
                )
            }
        }
        ChipStrip(PlayerProfile.entries.map { it.id to it.label }, profile, prefs::setPlayerProfile)
        ChipStrip(RequestedDecoder.entries.map { it.id to it.label }, reqDecoder, prefs::setRequestedDecoder, enabled = !embedOn)

        ToggleRow(
            "Débit adaptatif (ABR)",
            "Sélection auto HLS/DASH selon la bande passante",
            abrEnabled,
            onChange = viewModel::setAdaptiveBitrateEnabled,
        )
        ToggleRow("Décodage matériel (HW)", "Accélération GPU MediaCodec", tryHwDec, enabled = !embedOn, onChange = prefs::setTryHwDec)
        ToggleRow("MediaCodec direct (DV)", "Chemin direct zéro-copie", embedOn, onChange = prefs::setMediacodecEmbed)
        ToggleRow("Rendu GPU Next", "Pipeline graphique avancé", gpuNext, enabled = !embedOn, onChange = prefs::setGpuNext)
        ToggleRow(
            "Vulkan HW+",
            if (viewModel.isVulkanSupported) "Supporté sur cet appareil" else "Non supporté sur cet appareil",
            useVulkan,
            enabled = viewModel.isVulkanSupported && !embedOn,
            onChange = prefs::setUseVulkan,
        )
        ToggleRow("Dolby Vision direct", "Priorise la sortie DV native", dvDirect, onChange = prefs::setDolbyVisionDirect)
        ChipStrip(DoviProfile7Mode.entries.map { it.id to it.label }, dvP7, prefs::setDoviProfile7)

        HorizontalDivider()
        SectionLabel("Dégradés et plage de couleurs")
        ChipStrip(DebandMode.entries.map { it.id to it.label }, debandMode, prefs::setDebanding, enabled = !embedOn)
        if (debandMode == "gpu" && !embedOn) {
            SliderRow("Force du lissage des dégradés", debandThresh.toFloat(), 0f..200f, "$debandThresh") { prefs.setDebandThreshold(it.toInt()) }
            SliderRow("Grain ajouté au lissage", debandGrain.toFloat(), 0f..200f, "$debandGrain") { prefs.setDebandGrain(it.toInt()) }
        }
        ToggleRow("Sortie écran HDR", "Demande un signal HDR à l'écran (PQ / HLG / BT.2020)", hdrScreenOut, onChange = prefs::setHdrScreenOutput)
        if (hdrScreenOut) {
            ChipStrip(HdrScreenMode.entries.filter { it != HdrScreenMode.OFF }.map { it.id to it.label }, hdrMode, prefs::setHdrScreenMode)
            ToggleRow("Étirer le SDR vers le HDR", "Éclaircit les hautes lumières d'une vidéo normale", boostSdr, onChange = prefs::setBoostSdrToHdr)
        }
        ToggleRow("Ramener le HDR sur écran normal", "Évite les images délavées ou trop sombres (ASTRA, Bottosson)", enableHdrToys, enabled = !embedOn, onChange = prefs::setEnableHdrToys)
        if (enableHdrToys && !embedOn) {
            ChipStrip(HdrToysToneMapper.entries.map { it.id to it.label }, hdrToysTm, prefs::setHdrToysToneMapping)
            ChipStrip(HdrToysGamutMapper.entries.map { it.id to it.label }, hdrToysGm, prefs::setHdrToysGamutMapping)
        }
        ToggleRow("Simuler du HDR sur une source normale", "Pousse les blancs vers le pic HDR de l'écran", inverseTm, onChange = prefs::setInverseToneMapping)
    }
}

@Composable
private fun ImageUpscaleAndAmbientTab(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val prefs = viewModel.appPrefs
    val extra = viewModel.extra
    val state by viewModel.uiState.collectAsState()
    val stats by viewModel.engineStats.collectAsState()
    val batterySaver by viewModel.batterySaverState.collectAsState()
    val renderMode by viewModel.videoRender.collectAsState()
    val upscaleTarget by viewModel.upscaleTarget.collectAsState()
    val embedOn by viewModel.mediacodecEmbed.collectAsState()
    val thermal by viewModel.thermalStatus.collectAsState()
    val autoFps by viewModel.autoFrameRate.collectAsState()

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
    val cfSharp by extra.colorSharpness.collectAsState()
    val cfTemp by extra.colorTemperature.collectAsState()
    val postFx by extra.postProcessingFx.collectAsState()
    val fxBloom by extra.fxBloom.collectAsState()
    val fxVignette by extra.fxVignette.collectAsState()
    val flowOn by extra.flowEnabled.collectAsState()
    val flowFps by extra.flowTargetFps.collectAsState()
    val ambientOn by extra.ambientEnabled.collectAsState()
    val ambientStyle by extra.ambientStyle.collectAsState()

    val shaderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val raw = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            val sanitized = GlslSanitizer.sanitizeForAndroid(raw)
            extra.setCustomShaderSource(sanitized)
            extra.setShaderPreset(ShaderPreset.CUSTOM.id)
            viewModel.showBriefToast("Shader GLSL chargé (${sanitized.lines().size} lignes)")
        }
    }

    val shadersLocked = embedOn || batterySaver.suppressGpuShaders
    val effectiveTier = UpscalingLevel.recommendUpscaleTier(Anime4KTier.of(a4kTier), thermal)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val outSize = dev.endlesssea.player.upscaledOutputSize(
            stats.width.coerceAtLeast(1),
            stats.height.coerceAtLeast(1),
            upscaleTarget,
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (stats.gpuEffectsActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().testTag("player_gpu_pipeline_banner"),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (stats.gpuEffectsActive) "Pipeline GPU actif · Shaders & Upscale en direct" else "Pipeline natif (aucun shader actif)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (stats.width > 0 && stats.height > 0) {
                        val arrow = if (stats.gpuEffectsActive && outSize.height > stats.height) " → ${outSize.width}×${outSize.height}" else " (natif)"
                        "Source ${stats.width}×${stats.height}$arrow · Anime4K : ${Anime4KMode.of(a4kMode).label}"
                    } else {
                        "Lecture en attente de flux · Anime4K : ${Anime4KMode.of(a4kMode).label}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (batterySaver.suppressGpuShaders) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(
                    "Économie d'énergie active : l'upscaling et les shaders GPU sont suspendus pour préserver la batterie.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        // Sortie de secours : un reglage refuse par l'appareil laissait l'ecran
        // noir ou fige, sans moyen simple de revenir en arriere.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Image noire ou figée ? Tout remettre d'origine.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { viewModel.resetVideoEffectSettings() },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) { Text("Réinitialiser") }
        }

        SectionLabel("Pipeline de rendu")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = renderMode == "surface",
                onClick = { viewModel.setVideoRender("surface", retryEffects = true) },
                label = { Text("HDR Natif (0 lag)", maxLines = 1, softWrap = false) },
            )
            FilterChip(
                selected = renderMode != "surface",
                onClick = { viewModel.setVideoRender("texture", retryEffects = true) },
                label = { Text("Texture GPU (Shaders)", maxLines = 1, softWrap = false) },
            )
        }

        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionLabel("Agrandissement de l'image (Anime4K)")
            if (thermal >= 2) {
                Text("Thermique : ${effectiveTier.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
        }
        ChipStrip(Anime4KMode.entries.map { it.id to it.label }, a4kMode, {
            extra.setAnime4kMode(it)
            if (it != "off" && renderMode == "surface") viewModel.setVideoRender("texture")
        }, enabled = !shadersLocked)
        Text(Anime4KMode.of(a4kMode).description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ChipStrip(Anime4KTier.entries.map { it.id to it.label }, a4kTier, extra::setAnime4kTier, enabled = !shadersLocked)
        ChipStrip(
            listOf(0 to "Natif", 720 to "720p", 1080 to "1080p", 1440 to "1440p", 2160 to "4K").map { it.first.toString() to it.second },
            upscaleTarget.toString(),
            { viewModel.setUpscaleTarget(it.toIntOrNull() ?: 0) },
            enabled = !shadersLocked,
        )
        ToggleRow("Agrandir jusqu'en 4K", "Recalcule l'image en 2160p si l'appareil suit", a4k4k, enabled = !shadersLocked) {
            extra.setAnime4k4k(it)
            if (it && renderMode == "surface") viewModel.setVideoRender("texture")
        }
        SliderRow("Netteté de l'agrandissement", state.videoSharpen, 0f..2f, "${(state.videoSharpen * 100).toInt()} %", enabled = !shadersLocked) {
            viewModel.setVideoSharpen(it)
        }

        HorizontalDivider()
        SectionLabel("Shaders (filtres d'image avancés)")
        ChipStrip(ShaderPreset.entries.map { it.id to it.label }, shaderPreset, {
            extra.setShaderPreset(it)
            if (it != "none" && renderMode == "surface") viewModel.setVideoRender("texture")
        }, enabled = !shadersLocked)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { shaderPicker.launch(arrayOf("*/*")) }, enabled = !shadersLocked, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Importer .glsl")
            }
            if (customShader.isNotBlank()) {
                TextButton(onClick = { extra.setCustomShaderSource(""); extra.setShaderPreset("none") }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                    Text("Effacer shader")
                }
            }
        }
        // §image : les sept prereglages de CinemaPicturePreset n'etaient
        // references que par deux ecrans jamais appeles. Pour obtenir un
        // rendu « Cinema », il fallait regler six curseurs a la main en
        // devinant les valeurs. Les voici en un appui.
        SectionLabel("Préréglages d'image")
        val valeursCourantes = CinemaPresetApplier.PrefValues(
            brightness = cfBright, contrast = cfContrast, saturation = cfSat,
            gamma = cfGamma, temperature = cfTemp, sharpness = cfSharp, vignette = fxVignette,
        )
        val presetActif = CinemaPresetApplier.activePreset(valeursCourantes)
        ChipStrip(
            dev.endlesssea.player.CinemaPicturePreset.entries.map { it.id to it.label },
            presetActif?.id.orEmpty(),
            { id ->
                val choisi = dev.endlesssea.player.CinemaPicturePreset.entries.first { it.id == id }
                val v = CinemaPresetApplier.valuesFor(choisi)
                extra.setColorBrightness(v.brightness)
                extra.setColorContrast(v.contrast)
                extra.setColorSaturation(v.saturation)
                extra.setColorGamma(v.gamma)
                extra.setColorTemperature(v.temperature)
                extra.setColorSharpness(v.sharpness)
                extra.setFxVignette(v.vignette)
                if (choisi != dev.endlesssea.player.CinemaPicturePreset.ORIGINAL && renderMode == "surface") {
                    viewModel.setVideoRender("texture")
                }
            },
            enabled = !shadersLocked,
        )
        Text(
            "Les préréglages touchent la couleur, la netteté et la vignette. " +
                "Ils ne modifient ni le HDR ni le deband, qui ont leurs propres réglages.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionLabel("Couleurs de l'image")
        ChipStrip(ColorFilterPreset.entries.map { it.id to it.label }, cfPreset, {
            extra.setColorFilterPreset(it)
            if (it != ColorFilterPreset.NATURAL.id && renderMode == "surface") viewModel.setVideoRender("texture")
        }, enabled = !shadersLocked)
        SliderRow("Luminosité", cfBright, -1f..1f, "%+.0f %%".format(cfBright * 100), enabled = !shadersLocked) { extra.setColorBrightness(it) }
        SliderRow("Contraste", cfContrast, 0.2f..2f, "%.2f".format(cfContrast), enabled = !shadersLocked) { extra.setColorContrast(it) }
        SliderRow("Saturation", cfSat, -1f..1f, "%+.0f %%".format(cfSat * 100), enabled = !shadersLocked) { extra.setColorSaturation(it) }
        SliderRow("Gamma", cfGamma, 0.3f..3f, "%.2f".format(cfGamma), enabled = !shadersLocked) { extra.setColorGamma(it) }
        SliderRow("Netteté des contours", cfSharp, 0f..2f, "%.2f".format(cfSharp), enabled = !shadersLocked) { extra.setColorSharpness(it) }

        SectionLabel("Effets ajoutés par-dessus l'image")
        ChipStrip(PostProcessingFx.entries.map { it.id to it.label }, postFx, {
            extra.setPostProcessingFx(it)
            if (it != "none" && renderMode == "surface") viewModel.setVideoRender("texture")
        }, enabled = !shadersLocked)
        SliderRow("Halo lumineux (bloom)", fxBloom, 0f..1f, "${(fxBloom * 100).toInt()} %", enabled = !shadersLocked) { extra.setFxBloom(it) }
        SliderRow("Coins assombris (vignette)", fxVignette, 0f..1f, "${(fxVignette * 100).toInt()} %", enabled = !shadersLocked) { extra.setFxVignette(it) }

        HorizontalDivider()
        SectionLabel("Fluidité (PlayerFlow) & Ambient")
        ToggleRow("PlayerFlow", "Synchronisation cadence écran (${stats.displayRefreshHz.toInt().takeIf { it > 0 } ?: 60} Hz)", flowOn, onChange = extra::setFlowEnabled)
        if (flowOn) {
            SliderRow("FPS cible", flowFps.toFloat(), 48f..144f, "$flowFps fps") { extra.setFlowTargetFps(it.toInt()) }
        }
        ToggleRow("Synchro FPS natif écran", "Adapte Surface.setFrameRate (24/30/60 fps)", autoFps, onChange = viewModel::setAutoFrameRate)
        ToggleRow("Mode Ambient", "Halo coloré derrière la vidéo", ambientOn, onChange = extra::setAmbientEnabled)
        if (ambientOn) {
            ChipStrip(AmbientStyle.entries.map { it.id to it.label }, ambientStyle, extra::setAmbientStyle)
        }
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
        ) { Text("Réinitialiser Image & Upscale") }
    }
}

@Composable
private fun AudioEqualizerAndLyricsTab(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val extra = viewModel.extra
    val state by viewModel.uiState.collectAsState()
    val audioTracks by viewModel.engine.availableAudio.collectAsState()
    val boostPercent by viewModel.audioBoostPercent.collectAsState()
    val eqEnabled by extra.eqEnabled.collectAsState()
    val eqPresetId by extra.eqPreset.collectAsState()
    val customBands by extra.eqCustomBands.collectAsState()
    val padEnabled by extra.tonePadEnabled.collectAsState()
    val padX by extra.tonePadX.collectAsState()
    val padY by extra.tonePadY.collectAsState()
    val padFocused by extra.tonePadFocused.collectAsState()
    val autoEqId by extra.autoEqId.collectAsState()
    val drcOn by extra.audioDrcEnabled.collectAsState()
    val spatialOn by extra.audioSpatialEnabled.collectAsState()
    val pitchCorr by extra.audioPitchCorrection.collectAsState()
    val visStyle by extra.audioVisualizerStyle.collectAsState()
    val lyricsOverlay by extra.showLyricsOverlay.collectAsState()
    val lyricsResults by viewModel.lyricsResults.collectAsState()
    val selectedLyrics by viewModel.selectedLyrics.collectAsState()
    val lyricsLoading by viewModel.lyricsLoading.collectAsState()
    var lyricsQuery by remember(state.title) { mutableStateOf(state.title) }
    var lyricsArtist by remember { mutableStateOf("") }

    val autoEqPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val raw = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            val parsed = AutoEqProfile.parse(raw)
            if (parsed != null) {
                extra.setAutoEqCustomRaw(raw)
                extra.setAutoEqId("custom")
                viewModel.showBriefToast("Profil AutoEq chargé : ${parsed.name}")
            } else {
                viewModel.showBriefToast("Format AutoEq (.txt / .json) non reconnu")
            }
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Boost audio & Pistes")
        SliderRow("Amplification (LoudnessEnhancer)", boostPercent.toFloat(), 100f..200f, "$boostPercent %") {
            viewModel.setAudioBoost(it.toInt())
        }
        audioTracks.forEach { track ->
            Surface(
                onClick = { viewModel.engine.selectAudio(track.id) },
                shape = RoundedCornerShape(12.dp),
                color = if (track.selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (track.selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        listOfNotNull(track.label.ifBlank { null }, track.language).joinToString(" · ").ifBlank { track.id },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (track.selected) {
                        Text("Actif", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        HorizontalDivider()
        SectionLabel("Égaliseur 7 bandes")
        ToggleRow("Activer l'égaliseur", "Applique la courbe EQ sur la sortie audio", eqEnabled, onChange = extra::setEqEnabled)
        if (eqEnabled) {
            ChipStrip(EqPreset.entries.map { it.id to it.label }, eqPresetId, extra::setEqPreset)
            val bandsToShow = if (eqPresetId == EqPreset.CUSTOM.id) customBands else EqPreset.of(eqPresetId).bandsDb
            EqPreset.BAND_LABELS.forEachIndexed { idx, hzLabel ->
                val db = bandsToShow.getOrElse(idx) { 0f }
                SliderRow(hzLabel, db, -15f..15f, "%+.1f dB".format(db)) {
                    extra.setEqCustomBand(idx, it)
                }
            }
        }

        SectionLabel("Tone Pad 2D")
        ToggleRow("Activer le Tone Pad 2D", "Ajuste chaleur, clarté et basses en direct", padEnabled, onChange = extra::setTonePadEnabled)
        if (padEnabled) {
            val primary = MaterialTheme.colorScheme.primary
            val surface = MaterialTheme.colorScheme.surfaceVariant
            val onSurface = MaterialTheme.colorScheme.onSurface
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.radialGradient(listOf(primary.copy(alpha = 0.22f), surface)))
                    .pointerInput(padFocused) {
                        detectTapGestures { pos ->
                            val nx = ((pos.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                            val ny = (1f - (pos.y / size.height) * 2f).coerceIn(-1f, 1f)
                            extra.setTonePad(nx, ny, padFocused)
                        }
                    }
                    .pointerInput(padFocused) {
                        detectDragGestures { change, _ ->
                            val nx = ((change.position.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                            val ny = (1f - (change.position.y / size.height) * 2f).coerceIn(-1f, 1f)
                            extra.setTonePad(nx, ny, padFocused)
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawLine(onSurface.copy(alpha = 0.2f), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height))
                    drawLine(onSurface.copy(alpha = 0.2f), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f))
                    val px = ((padX + 1f) / 2f) * size.width
                    val py = ((1f - padY) / 2f) * size.height
                    drawCircle(primary.copy(alpha = 0.28f), radius = 30f, center = Offset(px, py))
                    drawCircle(primary, radius = 12f, center = Offset(px, py))
                }
            }
        }

        SectionLabel("AutoEq, Traitement & Visualiseur")
        ChipStrip(AutoEqProfile.BUILT_INS.map { it.id to it.name } + listOf("custom" to "Importé"), autoEqId, extra::setAutoEqId)
        FilledTonalButton(onClick = { autoEqPicker.launch(arrayOf("*/*")) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
            Text("Importer un profil AutoEq")
        }
        ToggleRow("Compression dynamique (DRC)", "Équilibre dialogues et effets", drcOn, onChange = extra::setAudioDrcEnabled)
        ToggleRow("Spatialisation (Virtualizer)", "Élargit la scène stéréo au casque", spatialOn, onChange = extra::setAudioSpatialEnabled)
        ToggleRow("Correction du pitch", "Préserve la tonalité hors 1,0×", pitchCorr, onChange = extra::setAudioPitchCorrection)
        ChipStrip(AudioVisualizerStyle.entries.map { it.id to it.label }, visStyle, extra::setAudioVisualizerStyle)

        HorizontalDivider()
        SectionLabel("Paroles synchronisées (LRCLIB)")
        ToggleRow("Afficher les paroles", "Superposition synchronisée pendant la lecture", lyricsOverlay, onChange = extra::setShowLyricsOverlay)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = lyricsQuery, onValueChange = { lyricsQuery = it }, label = { Text("Titre") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = lyricsArtist, onValueChange = { lyricsArtist = it }, label = { Text("Artiste") }, singleLine = true, modifier = Modifier.weight(0.8f))
        }
        Button(
            onClick = { viewModel.searchLyrics(lyricsQuery, lyricsArtist, force = true) },
            enabled = !lyricsLoading && lyricsQuery.isNotBlank(),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        ) {
            Text(if (lyricsLoading) "Recherche LRCLIB…" else "Rechercher paroles")
        }
        lyricsResults.forEach { trk ->
            val sel = selectedLyrics === trk
            Surface(
                onClick = { viewModel.selectLyricsTrack(if (sel) null else trk) },
                shape = RoundedCornerShape(12.dp),
                color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("${trk.title} — ${trk.artist}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (trk.syncedLines.isNotEmpty()) "${trk.syncedLines.size} lignes LRC" else "Texte brut",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun HudToolsAndSleepTab(
    viewModel: PlayerViewModel,
    onOpenButtonCustomizer: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onOpenFraming: () -> Unit,
    onOpenSubtitleStyle: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenSkipEditor: () -> Unit,
    onOpenMegaPicker: () -> Unit = {},
    onOpenExternalPlayer: () -> Unit,
) {
    val extra = viewModel.extra
    val state by viewModel.uiState.collectAsState()
    val hudOpacity by extra.hudOpacity.collectAsState()
    val hudAutoHideSec by extra.hudAutoHideSec.collectAsState()
    val hudCompactMode by extra.hudCompactMode.collectAsState()
    val persistentHud by extra.persistentHud.collectAsState()
    val progressThick by viewModel.progressThickness.collectAsState()
    val danmakuOn by extra.danmakuEnabled.collectAsState()
    val danmakuOpacity by extra.danmakuOpacity.collectAsState()
    val danmakuList by viewModel.danmakuComments.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val abLoop by viewModel.abLoop.collectAsState()
    val mirrorH by viewModel.mirrorHorizontal.collectAsState()
    val flipV by viewModel.flipVertical.collectAsState()
    val screenshotFmt by extra.screenshotFormat.collectAsState()
    val swapVB by viewModel.swapVolumeBrightness.collectAsState()
    val pinchZoom by viewModel.pinchZoomEnabled.collectAsState()

    val danmakuPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadDanmakuFromUri(uri)
    }

    val sleepState by viewModel.sleepTimerState.collectAsState()
    var noteText by remember { mutableStateOf("") }
    var bookmarkLabel by remember { mutableStateOf("") }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SectionLabel("Minuterie de veille")
            if (sleepState.active) {
                Text(
                    text = if (sleepState.stopAtEndOfItem) {
                        "Fin d'épisode"
                    } else {
                        dev.endlesssea.player.formatSleepRemaining(sleepState.remainingMs)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(0 to "Arrêt", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "60 min", 90 to "90 min").forEach { (min, lbl) ->
                val sel = if (min == 0) {
                    !sleepState.active
                } else {
                    sleepState.active && !sleepState.stopAtEndOfItem && sleepState.durationMinutes == min
                }
                FilterChip(
                    selected = sel,
                    onClick = { viewModel.scheduleSleep(min) },
                    label = { Text(lbl, maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("player_sleep_chip_$min"),
                )
            }
            FilterChip(
                selected = sleepState.stopAtEndOfItem,
                onClick = { viewModel.scheduleSleepEndOfEpisode() },
                label = { Text("Fin d'épisode", maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("player_sleep_chip_eoe"),
            )
            if (sleepState.active && !sleepState.stopAtEndOfItem) {
                FilledTonalButton(
                    onClick = { viewModel.extendSleep(5) },
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                ) { Text("+5 min") }
            }
        }

        HorizontalDivider()
        SectionLabel("Contrôles à l'écran")
        SliderRow("Épaisseur barre", progressThick.toFloat(), 2f..14f, "${progressThick} dp") { viewModel.setProgressThickness(it.toInt()) }
        SliderRow("Opacité du HUD", hudOpacity, 0.25f..1.0f, "${(hudOpacity * 100).toInt()} %") { extra.setHudOpacity(it) }
        SliderRow("Masquage auto HUD", hudAutoHideSec.toFloat(), 1f..15f, "${hudAutoHideSec} s", enabled = !persistentHud) { extra.setHudAutoHideSec(it.toInt()) }
        ToggleRow("Mode compact (vue dégagée)", "Réduit la taille des contrôles pour ne pas gêner la vidéo", hudCompactMode, onChange = extra::setHudCompactMode)
        ToggleRow("HUD persistant", "Garde les contrôles visibles sans masquage auto", persistentHud, onChange = extra::setPersistentHud)
        ToggleRow("Zoom par pincement", "Pincer / déplacer l'image en direct (1,0× – 2,5×)", pinchZoom, onChange = viewModel::setPinchZoom)
        ToggleRow("Inverser Volume / Luminosité", "Glisser à gauche pour le volume, à droite pour la luminosité", swapVB, onChange = viewModel::setSwapVolumeBrightness)

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onOpenButtonCustomizer, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Boutons du HUD")
            }
            FilledTonalButton(onClick = onOpenFraming, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Cadrage & Format")
            }
            FilledTonalButton(onClick = onOpenSubtitleStyle, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Style des sous-titres")
            }
            FilledTonalButton(onClick = onOpenPlaylist, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Épisodes (${state.playlist.size})")
            }
            FilledTonalButton(onClick = onOpenMegaPicker, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Mégasaut (+${state.megaSkipSeconds}s)")
            }
            FilledTonalButton(onClick = onOpenSkipEditor, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Raccourcis de saut")
            }
            TextButton(onClick = onOpenExternalPlayer, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Lecteur externe")
            }
        }

        HorizontalDivider()
        SectionLabel("Boucle A–B, Image/Image, Miroir & Capture")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = abLoop.first != null,
                onClick = { viewModel.engine.setLoopA() },
                label = { Text("Point A : ${abLoop.first?.let(::fmtTime) ?: "—"}", maxLines = 1, softWrap = false) },
            )
            FilterChip(
                selected = abLoop.second != null,
                onClick = { viewModel.engine.setLoopB() },
                label = { Text("Point B : ${abLoop.second?.let(::fmtTime) ?: "—"}", maxLines = 1, softWrap = false) },
            )
            TextButton(onClick = { viewModel.engine.clearAbLoop() }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("RAZ") }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { viewModel.engine.stepFrame(false) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("−1 image") }
            FilledTonalButton(onClick = { viewModel.engine.stepFrame(true) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("+1 image") }
            FilterChip(selected = mirrorH, onClick = { viewModel.engine.setMirrorHorizontal(!mirrorH) }, label = { Text("Miroir H") })
            FilterChip(selected = flipV, onClick = { viewModel.engine.setFlipVertical(!flipV) }, label = { Text("Miroir V") })
        }
        ChipStrip(listOf("png" to "PNG", "jpg" to "JPG", "webp" to "WEBP"), screenshotFmt, extra::setScreenshotFormat)
        Button(onClick = onCaptureScreenshot, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
            Text("Capturer l'image ($screenshotFmt)")
        }

        HorizontalDivider()
        SectionLabel("Signets (${bookmarks.size}) & Danmaku (${danmakuList.size})")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = bookmarkLabel,
                onValueChange = { bookmarkLabel = it.take(40) },
                label = { Text("Nouveau signet") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = { viewModel.addBookmarkHere(bookmarkLabel); bookmarkLabel = "" },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) { Text("Marquer") }
        }
        bookmarks.forEach { (pos, lbl) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { viewModel.engine.seekTo(pos) }, modifier = Modifier.weight(1f)) {
                    Text("${fmtTime(pos)} · $lbl")
                }
                TextButton(onClick = { viewModel.removeBookmark(pos) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                    Text("Supprimer")
                }
            }
        }

        ToggleRow("Activer Danmaku", "Commentaires temporels superposés", danmakuOn, onChange = extra::setDanmakuEnabled)
        SliderRow("Opacité Danmaku", danmakuOpacity, 0.2f..1f, "${(danmakuOpacity * 100).toInt()} %") { extra.setDanmakuOpacity(it) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it.take(80) },
                label = { Text("Note Danmaku") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = { viewModel.addDanmakuNote(noteText); noteText = "" },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) { Text("Ajouter") }
        }
        TextButton(onClick = { danmakuPicker.launch(arrayOf("*/*")) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
            Text("Importer Danmaku (.xml / .json)")
        }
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

@Composable
internal fun ButtonCustomizerDialog(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    val hidden by viewModel.extra.hiddenPlayerButtons.collectAsState()
    val rawOrder by viewModel.playerToolOrder.collectAsState()
    val orderedTools = remember(rawOrder) { dev.endlesssea.app.ui.player.themes.PlayerToolOrder.parse(rawOrder) }
    var tab by remember { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Terminer") } },
        title = { Text("Boutons du HUD") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(440.dp))) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        label = { Text("Visibilité") },
                    )
                    FilterChip(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        label = { Text("Ordre barre basse") },
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (tab == 0) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = hidden == PlayerButtonPresets.ESSENTIEL_HIDDEN,
                            onClick = { viewModel.applyButtonLayoutPreset(PlayerButtonPresets.ESSENTIEL_HIDDEN) },
                            label = { Text("Essentiel") },
                        )
                        FilterChip(
                            selected = hidden == PlayerButtonPresets.COMPLET_HIDDEN,
                            onClick = { viewModel.applyButtonLayoutPreset(PlayerButtonPresets.COMPLET_HIDDEN) },
                            label = { Text("Complet") },
                        )
                        FilterChip(
                            selected = hidden == PlayerButtonPresets.MINIMALISTE_HIDDEN,
                            onClick = { viewModel.applyButtonLayoutPreset(PlayerButtonPresets.MINIMALISTE_HIDDEN) },
                            label = { Text("Minimaliste") },
                        )
                        FilterChip(
                            selected = hidden == PlayerButtonPresets.EPURE_HIDDEN,
                            onClick = { viewModel.applyButtonLayoutPreset(PlayerButtonPresets.EPURE_HIDDEN) },
                            label = { Text("Vue pure") },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ALL_PLAYER_BUTTONS.forEach { (id, label) ->
                            val visible = id !in hidden
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable { viewModel.extra.togglePlayerButtonVisible(id) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(checked = visible, onCheckedChange = { viewModel.extra.togglePlayerButtonVisible(id) })
                            }
                        }
                    }
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        orderedTools.forEachIndexed { idx, id ->
                            val label = dev.endlesssea.app.ui.player.themes.PlayerToolOrder.LABELS[id] ?: id
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${idx + 1}. $label", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        viewModel.appPrefs.setPlayerToolOrder(
                                            dev.endlesssea.app.ui.player.themes.PlayerToolOrder.move(rawOrder, id, -1),
                                        )
                                    },
                                ) {
                                    Text("↑")
                                }
                                IconButton(
                                    enabled = idx < orderedTools.lastIndex,
                                    onClick = {
                                        viewModel.appPrefs.setPlayerToolOrder(
                                            dev.endlesssea.app.ui.player.themes.PlayerToolOrder.move(rawOrder, id, +1),
                                        )
                                    },
                                ) {
                                    Text("↓")
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
internal fun PlayerFramingDialog(
    zoomMode: Int,
    pinchScale: Float,
    panX: Float,
    panY: Float,
    panLimits: VideoFrameBounds,
    videoRotation: Int,
    onSetZoomMode: (Int) -> Unit,
    onSetPinchScale: (Float) -> Unit,
    onSetPan: (Float, Float) -> Unit,
    onSetRotation: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cadrage & Rotation") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Terminé") } },
        text = {
            Column(Modifier.heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(440.dp)).verticalScroll(rememberScrollState())) {
                listOf(
                    0 to "Centrer — proportions conservées",
                    1 to "Recadrer — remplit l'écran",
                    2 to "Étirer — plein écran",
                    4 to "16:9",
                    5 to "4:3",
                    6 to "21:9",
                    7 to "18:9",
                    8 to "2.35:1 — cinémascope",
                    3 to "Fond flou sans rognage",
                ).forEach { (mode, label) ->
                    TextButton(
                        onClick = { onSetZoomMode(mode) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text((if (zoomMode == mode && pinchScale == 1f && videoRotation == 0) "✓ " else "") + label)
                    }
                }
                SectionLabel("Rotation")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 90, 180, 270).forEach { degrees ->
                        FilterChip(
                            selected = videoRotation == degrees,
                            onClick = { onSetRotation(degrees) },
                            label = { Text("${degrees}°") },
                        )
                    }
                }
                SliderRow("Zoom manuel", pinchScale, 1f..3f, "×%.2f".format(pinchScale)) { onSetPinchScale(it) }
                SliderRow(
                    "Position horizontale",
                    if (panLimits.width > 0f) (panX / panLimits.width).coerceIn(-1f, 1f) else 0f,
                    -1f..1f,
                    "",
                    enabled = panLimits.width > 0f,
                ) { onSetPan(it * panLimits.width, panY) }
                SliderRow(
                    "Position verticale",
                    if (panLimits.height > 0f) (panY / panLimits.height).coerceIn(-1f, 1f) else 0f,
                    -1f..1f,
                    "",
                    enabled = panLimits.height > 0f,
                ) { onSetPan(panX, it * panLimits.height) }
                TextButton(onClick = onReset, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Réinitialiser cadrage") }
            }
        },
    )
}

/**
 * Qualite reellement affichable pour un lien.
 *
 * Les fichiers « sur l'appareil » (lecture locale ou telechargement) sont
 * declares `Quality.UNKNOWN` : personne ne connait leur definition au moment
 * ou la file de lecture est construite, et la boite de dialogue affichait donc
 * un « ? ». On la retrouve ici, dans l'ordre :
 *   1. la hauteur reellement decodee par le lecteur, pour la piste en cours —
 *      c'est la seule source exacte ;
 *   2. a defaut, une mention de definition presente dans le nom du fichier
 *      (« Film.1080p.mkv »), utile pour les AUTRES elements de la file, qui ne
 *      sont pas encore decodes.
 * Un lien dont l'extension annonce deja une qualite n'est jamais touche.
 */
internal fun resolvedQuality(
    link: dev.endlesssea.extensions.api.model.VideoLink,
    isActive: Boolean,
    measuredHeight: Int,
): dev.endlesssea.extensions.api.model.Quality {
    if (link.quality != dev.endlesssea.extensions.api.model.Quality.UNKNOWN) return link.quality
    if (isActive && measuredHeight > 0) {
        return dev.endlesssea.extensions.api.model.Quality.fromLabel(measuredHeight.toString())
    }
    val fromName = Regex("""(\d{3,4})[pP]""").find(link.url)?.groupValues?.getOrNull(1)
    if (fromName != null) return dev.endlesssea.extensions.api.model.Quality.fromLabel(fromName)
    return dev.endlesssea.extensions.api.model.Quality.UNKNOWN
}

@Composable
internal fun PlayerQualityDialog(
    state: PlayerUiState,
    abrEnabled: Boolean,
    bandwidthEstimateLabel: String,
    measuredHeight: Int,
    onToggleAbr: (Boolean) -> Unit,
    onSwitchQuality: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        title = { Text("Qualité / Serveur") },
        text = {
            Column(Modifier.heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp)).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onToggleAbr(!abrEnabled) }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Débit adaptatif (ABR)", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Sélection auto selon le réseau · Bande passante : $bandwidthEstimateLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = abrEnabled,
                        onCheckedChange = onToggleAbr,
                        modifier = Modifier.testTag("player_abr_toggle"),
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                state.links.forEachIndexed { i, link ->
                    val active = i == state.currentLinkIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                when (openKind(link.url, link.streamType)) {
                                    OpenKind.PAGE ->
                                        context.startActivity(
                                            android.content.Intent(
                                                context,
                                                dev.endlesssea.app.ui.details.TrailerActivity::class.java,
                                            ).putExtra("url", link.url),
                                        )
                                    OpenKind.TORRENT -> {
                                        val ok = dev.endlesssea.app.torrent.ExtensionTorrent.start(context, link.url, state.title)
                                        android.widget.Toast.makeText(
                                            context,
                                            if (ok) "Lien torrent envoyé vers Téléchargements → Torrents."
                                            else "Données mobiles désactivées (Wi-Fi strict).",
                                            android.widget.Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                    OpenKind.EXTERNAL -> {
                                        if (!viewExternal(context, link.url)) {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Aucune application ne peut ouvrir ce lien",
                                                android.widget.Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    }
                                    OpenKind.PLAYER -> onSwitchQuality(i)
                                }
                                onDismiss()
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            val shownQuality = resolvedQuality(link, active, measuredHeight)
                            Text(
                                "${link.server} — ${shownQuality.label}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            val streamLabel = when (link.streamType.name) {
                                "HLS" -> "Flux adaptatif HLS"
                                "DASH" -> "Flux adaptatif DASH"
                                "EMBED" -> "Lecteur web intégré"
                                "TORRENT" -> "Torrent / Magnet"
                                "MKV", "MP4" -> "Vidéo ${link.streamType.name}"
                                "DIRECT_FILE" -> ""
                                else -> "Flux vidéo (${link.streamType.name})"
                            }
                            if (streamLabel.isNotBlank()) {
                                Text(streamLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (active) Icon(Icons.Filled.Check, "Actif", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
    )
}

@Composable
internal fun PlayerChaptersSheet(
    chapters: List<Media3ChapterSegment>,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp)).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Chapitres & Segments", style = MaterialTheme.typography.titleMedium)
            if (chapters.isEmpty()) {
                Text("Aucun chapitre détecté pour cette vidéo.", style = MaterialTheme.typography.bodySmall)
            } else {
                chapters.forEach { chap ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSeek(chap.startMs); onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(chap.title, style = MaterialTheme.typography.bodyLarge)
                            Text(chap.categoryLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text("${fmtTime(chap.startMs)} → ${fmtTime(chap.endMs)}", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MegaSkipPickerDialog(
    initialSeconds: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
    megaSide: String = "right",
    onSideChange: ((String) -> Unit)? = null,
) {
    var picked by remember(initialSeconds) { mutableIntStateOf(initialSeconds.coerceIn(0, 255)) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = picked)
    val scope = rememberCoroutineScope()
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { kotlin.math.abs((it.offset + it.size / 2) - viewportCenter) }?.index ?: picked
        }.collect { picked = it.coerceIn(0, 255) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Durée du mégasaut") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = {
                            val next = (picked - 5).coerceIn(0, 255)
                            picked = next
                            scope.launch { listState.animateScrollToItem(next) }
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    ) { Text("−5s") }
                    Text(
                        "+${picked}s",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    FilledTonalButton(
                        onClick = {
                            val next = (picked + 5).coerceIn(0, 255)
                            picked = next
                            scope.launch { listState.animateScrollToItem(next) }
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    ) { Text("+5s") }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(15, 30, 60, 85, 90, 120).forEach { preset ->
                        FilterChip(
                            selected = picked == preset,
                            onClick = {
                                picked = preset
                                scope.launch { listState.animateScrollToItem(preset) }
                            },
                            label = { Text("${preset}s", maxLines = 1, softWrap = false) },
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(156.dp)) {
                    Box(
                        Modifier.align(Alignment.Center).fillMaxWidth().height(36.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), RoundedCornerShape(8.dp)),
                    )
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(vertical = 60.dp),
                    ) {
                        items(256) { second ->
                            Text(
                                "${second}s",
                                modifier = Modifier
                                    .height(36.dp)
                                    .clickable {
                                        picked = second
                                        scope.launch { listState.animateScrollToItem(second) }
                                    },
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
                if (onSideChange != null) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Position", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        FilterChip(
                            selected = megaSide == "left",
                            onClick = { onSideChange("left") },
                            label = { Text("Gauche") },
                        )
                        FilterChip(
                            selected = megaSide != "left",
                            onClick = { onSideChange("right") },
                            label = { Text("Droite") },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(picked) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
internal fun PlayerCastDialog(
    devices: List<CastDeviceUi>,
    isCasting: Boolean,
    sdkAvailable: Boolean,
    activeDeviceName: String?,
    statusMessage: String?,
    onSelectDevice: (String) -> Unit,
    onCastCurrent: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(Unit) { onRefresh() }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                if (isCasting) Icons.Filled.CastConnected else Icons.Filled.Cast,
                contentDescription = "Google Cast",
            )
        },
        title = { Text("Diffuser sur Smart TV") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(360.dp)).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!sdkAvailable) {
                    Text(
                        statusMessage ?: "Google Cast nécessite les services Google Play sur cet appareil.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    if (!statusMessage.isNullOrBlank()) {
                        Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (isCasting) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Connecté à ${activeDeviceName ?: "Téléviseur"}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(onClick = onCastCurrent, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                                        Text("Diffuser")
                                    }
                                    OutlinedButton(
                                        onClick = onDisconnect,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_cast_disconnect"),
                                    ) { Text("Déconnecter") }
                                }
                            }
                        }
                    }
                    if (devices.isEmpty()) {
                        Text(
                            "Aucun téléviseur détecté sur le réseau Wi-Fi pour le moment.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        devices.forEach { device ->
                            Surface(
                                onClick = { onSelectDevice(device.id) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (device.isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("player_cast_device_${device.id}"),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Filled.Tv, contentDescription = null)
                                    Column(Modifier.weight(1f)) {
                                        Text(device.name, style = MaterialTheme.typography.bodyLarge)
                                        Text(device.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (device.isSelected) Icon(Icons.Filled.Check, contentDescription = "Sélectionné")
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onRefresh, modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_cast_refresh")) {
                Text("Actualiser")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Fermer")
            }
        },
    )
}
