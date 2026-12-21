package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.player.DebandMode
import dev.endlesssea.player.DoviProfile7Mode
import dev.endlesssea.player.HdrScreenMode
import dev.endlesssea.player.HdrToysConfigGenerator
import dev.endlesssea.player.HdrToysGamutMapper
import dev.endlesssea.player.HdrToysToneMapper
import dev.endlesssea.player.PlaybackEngineChoice
import dev.endlesssea.player.PlayerProfile
import dev.endlesssea.player.PlayerRenderPolicy
import dev.endlesssea.player.RequestedDecoder
import dev.endlesssea.player.VulkanFrameImport

@Composable
internal fun PlayerDecoderAndEnginePart(viewModel: SettingsViewModel) {
    val profile by viewModel.playerProfile.collectAsState()
    val tryHwDec by viewModel.tryHwDec.collectAsState()
    val requestedDecoder by viewModel.requestedDecoder.collectAsState()
    val mediacodecEmbed by viewModel.mediacodecEmbed.collectAsState()
    val gpuNext by viewModel.gpuNext.collectAsState()
    val useVulkan by viewModel.useVulkan.collectAsState()
    val vulkanImport by viewModel.vulkanFrameImport.collectAsState()
    val dvDirect by viewModel.dolbyVisionDirect.collectAsState()
    val dovi7 by viewModel.doviProfile7.collectAsState()
    val keepFrame by viewModel.keepVideoFrameBetweenFiles.collectAsState()
    val yuv420p by viewModel.useYuv420p.collectAsState()
    val engineChoice by viewModel.playbackEngine.collectAsState()
    val renderMode by viewModel.videoRender.collectAsState()
    val autoFps by viewModel.autoFrameRate.collectAsState()
    val vulkanSupported = viewModel.isVulkanSupported
    var showConfDialog by remember { mutableStateOf(false) }

    val config = viewModel.currentRenderConfig()
    val resolved = PlayerRenderPolicy.resolve(config, vulkanSupported)

    SettingsSectionTitle("Profil, Moteur & Smart Render Backend")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                resolved.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            if (resolved.purpleScreenWarning) {
                Text(
                    t("Avertissement : gpu-next sans Vulkan peut produire un écran violet — opengl-pbo=no appliqué dans player.conf et Anime4K désactivé."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(t("Profil player (player_profile)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerProfile.entries.forEach { entry ->
                    FilterChip(
                        selected = profile == entry.id,
                        onClick = { viewModel.setPlayerProfile(entry.id) },
                        modifier = Modifier.testTag("player_profile_${entry.id}"),
                        label = { Text(entry.label, maxLines = 1, softWrap = false) },
                    )
                }
            }
            SettingsDivider()
            Text(t("Moteur de lecture (playback_engine)"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Routage Auto : Media3/Native pour Dolby Vision et flux HLS/DASH ; PLAYER pour les fichiers ordinaires."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaybackEngineChoice.entries.forEach { entry ->
                    FilterChip(
                        selected = engineChoice == entry.id,
                        onClick = { viewModel.setPlaybackEngine(entry.id) },
                        modifier = Modifier.testTag("playback_engine_${entry.id}"),
                        label = { Text(t(entry.label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            SettingsDivider()
            Text(t("Rendu vidéo"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = renderMode != "surface",
                    onClick = { viewModel.setVideoRender("texture") },
                    label = { Text(t("Texture (filtres GPU & CAS)"), maxLines = 1, softWrap = false) },
                )
                FilterChip(
                    selected = renderMode == "surface",
                    onClick = { viewModel.setVideoRender("surface") },
                    label = { Text(t("Surface (HDR natif · 0 lag)"), maxLines = 1, softWrap = false) },
                )
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Fréquence d'images auto (Hz)",
            subtitle = "Adapte la fréquence d'affichage à la vidéo (24 / 30 / 60 / 120 fps)",
            checked = autoFps,
            tag = "player_auto_fps_switch",
            onCheckedChange = viewModel::setAutoFrameRate,
        )
    }

    SettingsSectionTitle("Décodeur & GPU (MediaCodec / gpu-next / Vulkan)")
    SettingsGlassCard {
        SettingsSwitchRow(
            title = "Essayer le décodage matériel (try_hw_dec)",
            subtitle = "Préfère les décodeurs MediaCodec matériels avec repli logiciel automatique",
            checked = tryHwDec,
            enabled = !mediacodecEmbed,
            tag = "try_hw_dec_switch",
            onCheckedChange = viewModel::setTryHwDec,
        )
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Décodeur demandé (requested_decoder)"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("HW+ (zéro-copie) n'est engagé qu'avec gpu-next + Vulkan."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RequestedDecoder.entries.forEach { dec ->
                    val enabledChip = dec != RequestedDecoder.HW_PLUS || (gpuNext && useVulkan && vulkanSupported) || mediacodecEmbed
                    FilterChip(
                        selected = requestedDecoder == dec.id,
                        enabled = enabledChip,
                        onClick = { viewModel.setRequestedDecoder(dec.id) },
                        modifier = Modifier.testTag("requested_decoder_${dec.id.ifBlank { "policy" }}"),
                        label = { Text(dec.label, maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "MediaCodec embed (mediacodec_embed)",
            subtitle = "Vidéo directe à l'écran : force HW ON & DV direct ON ; bloque gpu-next, Vulkan, deband, YUV420P et Anime4K",
            checked = mediacodecEmbed,
            tag = "mediacodec_embed_switch",
            onCheckedChange = viewModel::setMediacodecEmbed,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Utiliser gpu-next (vo=gpu-next)",
            subtitle = if (mediacodecEmbed) "Bloqué par MediaCodec embed" else "Pipeline moderne ; sans Vulkan désactive Anime4K et applique opengl-pbo=no",
            checked = gpuNext,
            enabled = !mediacodecEmbed,
            tag = "gpu_next_switch",
            onCheckedChange = viewModel::setGpuNext,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Vulkan expérimental (use_vulkan)",
            subtitle = if (!vulkanSupported) "Indisponible sur cet appareil (repli OpenGL)" else if (mediacodecEmbed) "Bloqué par MediaCodec embed" else "Active le chemin zéro-copie HW+ avec gpu-next",
            checked = useVulkan,
            enabled = vulkanSupported && !mediacodecEmbed,
            tag = "use_vulkan_switch",
            onCheckedChange = viewModel::setUseVulkan,
        )
        if (useVulkan && vulkanSupported && !mediacodecEmbed) {
            SettingsDivider()
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("Import des images Vulkan (vulkan_frame_import)"), style = MaterialTheme.typography.bodyLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VulkanFrameImport.entries.forEach { mode ->
                        FilterChip(
                            selected = vulkanImport == mode.id,
                            onClick = { viewModel.setVulkanFrameImport(mode.id) },
                            label = { Text(mode.label, maxLines = 1, softWrap = false) },
                        )
                    }
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Dolby Vision direct (dolby_vision_direct)",
            subtitle = "Dolby Vision direct vers MediaCodec avec sous-titres/OSD sur overlay",
            checked = dvDirect,
            enabled = !mediacodecEmbed,
            onCheckedChange = viewModel::setDolbyVisionDirect,
        )
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Dolby Vision Profile 7 (dovi_profile7)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DoviProfile7Mode.entries.forEach { mode ->
                    FilterChip(
                        selected = dovi7 == mode.id,
                        onClick = { viewModel.setDoviProfile7(mode.id) },
                        label = { Text(mode.label, maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Garder la dernière image entre fichiers",
            subtitle = "Évite l'écran noir lors des transitions d'épisodes",
            checked = keepFrame,
            onCheckedChange = viewModel::setKeepVideoFrameBetweenFiles,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Utiliser le format YUV420P (use_yuv420p)",
            subtitle = if (mediacodecEmbed) "Bloqué par MediaCodec embed" else "Corrige les écrans noirs sur certains décodeurs",
            checked = yuv420p,
            enabled = !mediacodecEmbed,
            onCheckedChange = viewModel::setUseYuv420p,
        )
        SettingsDivider()
        SettingsActionRow(
            title = "Aperçu player.conf & hdr-toys.conf",
            subtitle = "Backend actif : ${resolved.voBackend} · API : ${resolved.gpuApi}",
            tag = "player_conf_preview_row",
            onClick = { showConfDialog = true },
        )
    }

    if (showConfDialog) {
        val confText = remember(config, resolved) {
            HdrToysConfigGenerator.buildPlayerConf(config, resolved) + "\n---\n" +
                HdrToysConfigGenerator.buildHdrToysConf(config)
        }
        AlertDialog(
            onDismissRequest = { showConfDialog = false },
            confirmButton = { TextButton(onClick = { showConfDialog = false }) { Text(t("Fermer")) } },
            title = { Text("player.conf & hdr-toys.conf") },
            text = {
                Text(
                    confText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                )
            },
        )
    }
}

/**
 * §image — bandeau affiché quand les réglages d'image ne peuvent rien faire.
 *
 * ERREUR CORRIGEE : ce bandeau annonçait « réglages inactifs sans mpv » pour
 * le debanding et HDR-toys. C'était FAUX, et je l'avais introduit moi-même.
 * `PlayerVideoSettingsHelper` recopie `debandMode`, `debandThreshold`,
 * `debandGrain`, `hdrToneMapMode`, `gamutMode` et les paramètres ASTRA dans
 * `LiveVideoSettings`, et le shader `live_video_es2.glsl` les implémente
 * réellement. Ces réglages fonctionnent donc sur Media3, sans mpv.
 *
 * La vraie condition d'inactivité n'est pas « mpv éteint » mais « la chaîne
 * OpenGL n'est pas utilisée » : le rendu MediaCodec embarqué court-circuite
 * les effets, ce que le helper dit explicitement par ses
 * `if (cfg.mediacodecEmbed)`.
 */
@Composable
private fun GlChainRequiredBanner(active: Boolean) {
    if (active) return
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                t("Réglages inactifs"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                t("Le rendu MediaCodec embarqué affiche l'image directement, sans passer par la chaîne d'effets. Désactivez-le pour retrouver le debanding, le tone-mapping et la netteté."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun PlayerDebandAndUpscalePart(viewModel: SettingsViewModel) {
    val deband by viewModel.debanding.collectAsState()
    val iterations by viewModel.debandIterations.collectAsState()
    val threshold by viewModel.debandThreshold.collectAsState()
    val range by viewModel.debandRange.collectAsState()
    val grain by viewModel.debandGrain.collectAsState()
    val mediacodecEmbed by viewModel.mediacodecEmbed.collectAsState()
    val requestedDecoder by viewModel.requestedDecoder.collectAsState()

    // §image — CORRECTION : ces reglages ne dependent PAS de mpv. Ils sont
    // recopies dans LiveVideoSettings par PlayerVideoSettingsHelper et
    // appliques par le shader OpenGL. Ce qui les neutralise reellement, c'est
    // le rendu MediaCodec embarque, qui court-circuite la chaine d'effets.
    val glChainActive = !mediacodecEmbed

    val target by viewModel.upscaleTarget.collectAsState()
    val guard by viewModel.thermalGuard.collectAsState()
    val sharpen by viewModel.videoSharpen.collectAsState()
    val mpvSharpen by viewModel.mpvSharpen.collectAsState()
    val enh by viewModel.videoEnhance.collectAsState()
    val contrast by viewModel.videoContrast.collectAsState()
    val gamma by viewModel.videoGamma.collectAsState()
    val sharp by viewModel.videoSharp.collectAsState()
    val temp by viewModel.videoTemp.collectAsState()

    GlChainRequiredBanner(glChainActive)
    SettingsSectionTitle("Deband (lissage des dégradés 8-bit)")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Mode de debanding (debanding)"), style = MaterialTheme.typography.bodyLarge)
            if (mediacodecEmbed) {
                Text(
                    t("Désactivé tant que MediaCodec embed est actif."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DebandMode.entries.forEach { mode ->
                    val blockedCpu = mode == DebandMode.CPU && requestedDecoder == RequestedDecoder.HW_PLUS.id
                    FilterChip(
                        selected = deband == mode.id,
                        enabled = glChainActive && !blockedCpu,
                        onClick = { viewModel.setDebanding(mode.id) },
                        modifier = Modifier.testTag("deband_mode_${mode.id}"),
                        label = { Text(t(mode.label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            if (deband == DebandMode.GPU.id) {
                SettingsDivider()
                Text("Itérations : $iterations", style = MaterialTheme.typography.labelMedium)
                Slider(value = iterations.toFloat(), enabled = glChainActive, onValueChange = { viewModel.setDebandIterations(it.toInt()) }, valueRange = 0f..16f, steps = 15)
                Text("Seuil : $threshold", style = MaterialTheme.typography.labelMedium)
                Slider(value = threshold.toFloat(), enabled = glChainActive, onValueChange = { viewModel.setDebandThreshold(it.toInt()) }, valueRange = 0f..200f)
                Text("Portée : $range", style = MaterialTheme.typography.labelMedium)
                Slider(value = range.toFloat(), enabled = glChainActive, onValueChange = { viewModel.setDebandRange(it.toInt()) }, valueRange = 1f..64f)
                Text("Grain : $grain", style = MaterialTheme.typography.labelMedium)
                Slider(value = grain.toFloat(), enabled = glChainActive, onValueChange = { viewModel.setDebandGrain(it.toInt()) }, valueRange = 0f..200f)
            }
        }
    }

    SettingsSectionTitle("Upscale CAS GPU & Netteté")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Cible d'upscaling CAS (texture)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Natif", 720 to "720p", 1080 to "1080p", 1440 to "1440p", 2160 to "4K").forEach { (value, label) ->
                    FilterChip(
                        selected = target == value,
                        enabled = !mediacodecEmbed,
                        onClick = { viewModel.setUpscaleTarget(value) },
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            Text(t("Renforcement des contours CAS : %d %%").format((sharpen * 100).toInt()), style = MaterialTheme.typography.labelLarge)
            Slider(value = sharpen, onValueChange = viewModel::setVideoSharpen, valueRange = 0f..2f)
            Text("Netteté shader (mpv sharpen) : ${"%.2f".format(mpvSharpen)}", style = MaterialTheme.typography.labelLarge)
            // §image : « mpv sharpen » porte bien son nom — sans mpv, rien.
            Slider(value = mpvSharpen, enabled = glChainActive, onValueChange = viewModel::setMpvSharpen, valueRange = 0f..2f)
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Réduire si l'appareil chauffe",
            subtitle = "Abaisse automatiquement l'upscale et la netteté en cas de pression thermique sévère",
            checked = guard,
            onCheckedChange = viewModel::setThermalGuard,
        )
    }

    SettingsSectionTitle("Préréglages & calibrage couleur")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "none" to "Aucun", "propre" to "Plus net", "anime" to "Anime",
                    "anime_fort" to "Anime fort", "net" to "Netteté douce", "eclat" to "Éclat",
                    "doux" to "Anti-grain", "cinema" to "Cinéma", "nuit" to "Nuit",
                ).forEach { (key, label) ->
                    FilterChip(selected = enh == key, onClick = { viewModel.setVideoEnhance(key) }, label = { Text(t(label), maxLines = 1, softWrap = false) })
                }
            }
            SettingsDivider()
            Text(t("Contraste : %.2f").format(contrast), style = MaterialTheme.typography.labelMedium)
            Slider(value = contrast, onValueChange = { viewModel.setVideoAdvanced(it, gamma, sharp, temp) }, valueRange = 0.5f..1.8f)
            Text(t("Gamma : %.2f").format(gamma), style = MaterialTheme.typography.labelMedium)
            Slider(value = gamma, onValueChange = { viewModel.setVideoAdvanced(contrast, it, sharp, temp) }, valueRange = 0.5f..1.8f)
            Text(t("Netteté fine : %.2f").format(sharp), style = MaterialTheme.typography.labelMedium)
            Slider(value = sharp, onValueChange = { viewModel.setVideoAdvanced(contrast, gamma, it, temp) }, valueRange = 0f..1f)
            Text(t("Température : %.2f").format(temp), style = MaterialTheme.typography.labelMedium)
            Slider(value = temp, onValueChange = { viewModel.setVideoAdvanced(contrast, gamma, sharp, it) }, valueRange = -1f..1f)
            TextButton(onClick = { viewModel.setVideoAdvanced(1f, 1f, 0f, 0f) }) { Text(t("Réinitialiser les filtres")) }
        }
    }
}

@Composable
internal fun PlayerHdrAndHdrToysPart(viewModel: SettingsViewModel) {
    val hdrOut by viewModel.hdrScreenOutput.collectAsState()
    val hdrMode by viewModel.hdrScreenMode.collectAsState()
    val boostSdr by viewModel.boostSdrToHdr.collectAsState()
    val liquidHdr by viewModel.liquidGlassInHdr.collectAsState()
    val enableHdrToys by viewModel.enableHdrToys.collectAsState()
    val toysTone by viewModel.hdrToysToneMapping.collectAsState()
    val toysGamut by viewModel.hdrToysGamutMapping.collectAsState()
    val astraEv by viewModel.astraExposureValue.collectAsState()
    val astraShadow by viewModel.astraShadowWeight.collectAsState()
    val inverseTm by viewModel.inverseToneMapping.collectAsState()
    // Meme correction : HDR-toys passe par le shader OpenGL, pas par mpv.
    val mediacodecEmbed by viewModel.mediacodecEmbed.collectAsState()
    val glChainActive = !mediacodecEmbed

    SettingsSectionTitle("Sortie écran HDR")
    SettingsGlassCard {
        SettingsSwitchRow(
            title = "Sortie écran HDR (hdr_screen_output)",
            subtitle = "Active le profil HDR écran et mémorise le dernier mode choisi",
            checked = hdrOut,
            tag = "hdr_screen_output_switch",
            onCheckedChange = viewModel::setHdrScreenOutput,
        )
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Mode HDR écran (hdr_screen_mode)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HdrScreenMode.entries.forEach { mode ->
                    FilterChip(selected = hdrMode == mode.id, onClick = { viewModel.setHdrScreenMode(mode.id) }, label = { Text(mode.label, maxLines = 1, softWrap = false) })
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "Booster SDR vers HDR", subtitle = "Augmente la dynamique des vidéos SDR sur dalle HDR compatible", checked = boostSdr, onCheckedChange = viewModel::setBoostSdrToHdr)
        SettingsDivider()
        SettingsSwitchRow(title = "Liquid Glass en HDR", subtitle = "Conserve les effets de verre liquide en mode HDR", checked = liquidHdr, onCheckedChange = viewModel::setLiquidGlassInHdr)
    }

    // §image : la chaine hdr-toys passe entierement par libmpv.
    GlChainRequiredBanner(glChainActive)
    SettingsSectionTitle("Shaders hdr-toys & Tone mapping ASTRA")
    SettingsGlassCard {
        SettingsSwitchRow(
            title = "Shaders hdr-toys (enable_hdr_toys)",
            subtitle = "Chaîne GLSL hdr-toys (PQ/HLG, ASTRA, Bottosson)",
            checked = enableHdrToys,
            tag = "enable_hdr_toys_switch",
            enabled = glChainActive,
            onCheckedChange = viewModel::setEnableHdrToys,
        )
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Tone mapping hdr-toys"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HdrToysToneMapper.entries.forEach { tm ->
                    FilterChip(selected = toysTone == tm.id, enabled = glChainActive, onClick = { viewModel.setHdrToysToneMapping(tm.id) }, label = { Text(tm.label, maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Gamut mapping hdr-toys"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HdrToysGamutMapper.entries.forEach { gm ->
                    FilterChip(selected = toysGamut == gm.id, enabled = glChainActive, onClick = { viewModel.setHdrToysGamutMapping(gm.id) }, label = { Text(gm.label, maxLines = 1, softWrap = false) })
                }
            }
            if (toysTone == HdrToysToneMapper.ASTRA.id) {
                SettingsDivider()
                // §reglages-morts : blanc de reference, ratio de contraste,
                // ancre et limites d'auto-exposition ont ete retires. Ces six
                // curseurs n'atteignaient aucun lecteur : ils ne servaient qu'a
                // composer un texte de configuration reaffiche dans cet ecran.
                // Seules l'exposition et le poids des ombres parviennent
                // reellement au nuancier (LiveVideoSettings).
                // Ces deux curseurs-ci NE passent PAS par mpv : ils
                // alimentent le nuancier OpenGL (LiveVideoSettings) et
                // agissent donc reellement. Ils restent actifs.
                Text("ASTRA — Valeur d'exposition (EV) : ${"%.1f".format(astraEv)}", style = MaterialTheme.typography.labelMedium)
                Slider(value = astraEv, onValueChange = viewModel::setAstraExposureValue, valueRange = -12f..12f)
                Text("ASTRA — Poids des ombres : ${"%.2f".format(astraShadow)}", style = MaterialTheme.typography.labelMedium)
                Slider(value = astraShadow, onValueChange = viewModel::setAstraShadowWeight, valueRange = 0f..1f)
            }
        }
    }

    // §reglages-morts : le tone mapping natif, la luminance cible, le mode de
    // gamut et le calcul du pic HDR ont ete retires de cet ecran. Aucun de ces
    // quatre reglages n'atteignait le lecteur : ils n'alimentaient qu'un texte
    // de configuration reaffiche ici meme. Le tone mapping inverse, lui, agit
    // reellement sur l'image et reste donc en place.
    SettingsSectionTitle("Rendu HDR natif")
    SettingsGlassCard {
        SettingsSwitchRow(title = "Tone mapping inversé (inverse_tone_mapping)", subtitle = "Étend les contenus SDR sur écran HDR lors du rendu natif", checked = inverseTm, onCheckedChange = viewModel::setInverseToneMapping)
    }
}
