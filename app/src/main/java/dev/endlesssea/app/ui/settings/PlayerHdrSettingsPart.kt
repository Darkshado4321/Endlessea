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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import dev.endlesssea.player.HdrToysConfigGenerator
import dev.endlesssea.player.HdrToysGamutMapper
import dev.endlesssea.player.HdrToysToneMapper
import dev.endlesssea.player.PlayerRenderPolicy
import dev.endlesssea.player.RequestedDecoder

@Composable
internal fun PlayerDecoderAndEnginePart(viewModel: SettingsViewModel) {
    val tryHwDec by viewModel.tryHwDec.collectAsStateWithLifecycle()
    val requestedDecoder by viewModel.requestedDecoder.collectAsStateWithLifecycle()
    val mediacodecEmbed by viewModel.mediacodecEmbed.collectAsStateWithLifecycle()
    val dovi7 by viewModel.doviProfile7.collectAsStateWithLifecycle()
    val renderMode by viewModel.videoRender.collectAsStateWithLifecycle()
    val autoFps by viewModel.autoFrameRate.collectAsStateWithLifecycle()
    // Anciens réglages mpv conservés en stockage, sans contrôle : ils sont
    // seulement lus ici pour signaler une valeur non par défaut.
    val profile by viewModel.playerProfile.collectAsStateWithLifecycle()
    val engineChoice by viewModel.playbackEngine.collectAsStateWithLifecycle()
    val gpuNext by viewModel.gpuNext.collectAsStateWithLifecycle()
    val useVulkan by viewModel.useVulkan.collectAsStateWithLifecycle()
    val vulkanImport by viewModel.vulkanFrameImport.collectAsStateWithLifecycle()
    val dvDirect by viewModel.dolbyVisionDirect.collectAsStateWithLifecycle()
    val keepFrame by viewModel.keepVideoFrameBetweenFiles.collectAsStateWithLifecycle()
    val yuv420p by viewModel.useYuv420p.collectAsStateWithLifecycle()
    var showConfDialog by remember { mutableStateOf(false) }

    val config = viewModel.currentRenderConfig()
    val resolved = PlayerRenderPolicy.resolve(config, viewModel.isVulkanSupported)

    SettingsSectionTitle("Moteur & rendu (moteur intégré)")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t(
                    "La lecture est assurée par Media3. Le moteur libmpv n'est " +
                        "pas branché au chemin de lecture : les anciens réglages " +
                        "mpv (profil, gpu-next, Vulkan, Dolby Vision direct, " +
                        "YUV420P…) ont été retirés de cet écran, valeurs " +
                        "conservées, plutôt que de promettre un effet absent.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val storedMpv = buildList {
                if (profile != "fast") add("profil=$profile")
                if (engineChoice != "auto") add("moteur=$engineChoice")
                if (gpuNext) add("gpu-next")
                if (useVulkan) add("Vulkan")
                if (vulkanImport != "auto") add("import Vulkan=$vulkanImport")
                if (dvDirect) add("DV direct")
                if (!keepFrame) add("keep-open=non")
                if (yuv420p) add("YUV420P")
            }
            if (storedMpv.isNotEmpty()) {
                Text(
                    t("Valeurs mpv conservées, sans effet sur le moteur intégré : ") +
                        storedMpv.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(t("Rendu vidéo"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t(
                    "Texture : chaîne d'effets GPU (Anime4K, shaders, deband, " +
                        "HDR-toys, upscale). Surface : HDR natif, aucun effet " +
                        "GPU ne s'applique.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
            subtitle = "Adapte la fréquence d'affichage à la vidéo. La cadence élevée (onglet Anime4K & HUD), si elle est active, prend le dessus.",
            checked = autoFps,
            tag = "player_auto_fps_switch",
            onCheckedChange = viewModel::setAutoFrameRate,
        )
    }

    SettingsSectionTitle("Décodeur MediaCodec")
    SettingsGlassCard {
        SettingsSwitchRow(
            title = "Essayer le décodage matériel",
            subtitle = "Préfère les décodeurs MediaCodec matériels, repli logiciel si aucun ne convient. Désactivé : décodeurs logiciels seulement.",
            checked = tryHwDec,
            enabled = !mediacodecEmbed,
            tag = "try_hw_dec_switch",
            onCheckedChange = viewModel::setTryHwDec,
        )
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Décodeur demandé"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t(
                    "Media3 ne distingue que logiciel / matériel : les anciennes " +
                        "valeurs auto, auto-copy et HW+ sont conservées mais " +
                        "équivalent à Auto ou Matériel.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "" to "Auto",
                    RequestedDecoder.SW.id to "Logiciel (SW)",
                    RequestedDecoder.HW.id to "Matériel (HW)",
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = requestedDecoder == id,
                        enabled = !mediacodecEmbed,
                        onClick = { viewModel.setRequestedDecoder(id) },
                        modifier = Modifier.testTag("requested_decoder_${id.ifBlank { "policy" }}"),
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            if (requestedDecoder !in setOf("", RequestedDecoder.SW.id, RequestedDecoder.HW.id)) {
                Text(
                    t("Valeur conservée : ") + requestedDecoder,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "MediaCodec intégré (direct)",
            subtitle = "Coupe la chaîne d'effets GPU : Anime4K, shaders, deband, HDR-toys et upscale deviennent inactifs. Force le décodage matériel.",
            checked = mediacodecEmbed,
            tag = "mediacodec_embed_switch",
            onCheckedChange = viewModel::setMediacodecEmbed,
        )
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Dolby Vision Profile 7"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t(
                    "Seul « Base HDR10 seule » agit sur Media3 (décodeur Dolby " +
                        "Vision écarté). Les anciennes valeurs preserve / " +
                        "profile81 sont conservées, sans effet distinct.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    DoviProfile7Mode.AUTOMATIC to "Automatique",
                    DoviProfile7Mode.HDR10 to "Base HDR10 seule",
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = dovi7 == mode.id,
                        onClick = { viewModel.setDoviProfile7(mode.id) },
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            if (dovi7 !in setOf(DoviProfile7Mode.AUTOMATIC.id, DoviProfile7Mode.HDR10.id)) {
                Text(
                    t("Valeur conservée : ") + dovi7,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        SettingsDivider()
        SettingsActionRow(
            title = "Aperçu player.conf & hdr-toys.conf (diagnostic)",
            subtitle = "Texte généré seulement : le moteur mpv ne le lit pas, il ne change pas la lecture du moteur intégré.",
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
internal fun GlChainRequiredBanner(active: Boolean, surface: Boolean = false) {
    if (active) return
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                t("Réglages inactifs"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                t(
                    if (surface) {
                        "Rendu Surface (HDR natif) : la chaîne d'effets GPU ne " +
                            "tourne pas, ces réglages sont inactifs. Choisissez " +
                            "Texture dans « Moteur & Décodeur » pour les appliquer."
                    } else {
                        "Le rendu MediaCodec intégré affiche l'image directement, " +
                            "sans passer par la chaîne d'effets. Désactivez-le " +
                            "pour retrouver le debanding, le tone-mapping et la netteté."
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun PlayerDebandAndUpscalePart(viewModel: SettingsViewModel) {
    val deband by viewModel.debanding.collectAsStateWithLifecycle()
    val iterations by viewModel.debandIterations.collectAsStateWithLifecycle()
    val threshold by viewModel.debandThreshold.collectAsStateWithLifecycle()
    val range by viewModel.debandRange.collectAsStateWithLifecycle()
    val grain by viewModel.debandGrain.collectAsStateWithLifecycle()
    val mediacodecEmbed by viewModel.mediacodecEmbed.collectAsStateWithLifecycle()
    val renderMode by viewModel.videoRender.collectAsStateWithLifecycle()

    // §inventaire-F : ces réglages ne dépendent pas de mpv (shader OpenGL
    // Media3). Ce qui les neutralise : MediaCodec intégré OU rendu Surface
    // (PlayerViewModel.shouldUseGpu), plus économie d'énergie et repli
    // pilote pendant la lecture, signalés dans le lecteur.
    val surface = renderMode == "surface"
    val glChainActive = !mediacodecEmbed && !surface

    val target by viewModel.upscaleTarget.collectAsStateWithLifecycle()
    val guard by viewModel.thermalGuard.collectAsStateWithLifecycle()
    val sharpen by viewModel.videoSharpen.collectAsStateWithLifecycle()
    val mpvSharpen by viewModel.mpvSharpen.collectAsStateWithLifecycle()
    val enh by viewModel.videoEnhance.collectAsStateWithLifecycle()
    val contrast by viewModel.videoContrast.collectAsStateWithLifecycle()
    val gamma by viewModel.videoGamma.collectAsStateWithLifecycle()
    val sharp by viewModel.videoSharp.collectAsStateWithLifecycle()
    val temp by viewModel.videoTemp.collectAsStateWithLifecycle()

    GlChainRequiredBanner(glChainActive, surface)
    SettingsSectionTitle("Deband (lissage des dégradés 8-bit)")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Mode de debanding"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Doux et Fort tournent tous deux dans le shader GPU du moteur intégré (anciennes valeurs cpu/gpu conservées) : seule la force change."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    DebandMode.NONE to "Désactivé",
                    DebandMode.CPU to "Doux",
                    DebandMode.GPU to "Fort",
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = deband == mode.id,
                        enabled = glChainActive,
                        onClick = { viewModel.setDebanding(mode.id) },
                        modifier = Modifier.testTag("deband_mode_${mode.id}"),
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            if (deband != DebandMode.NONE.id) {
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
                        enabled = glChainActive,
                        onClick = { viewModel.setUpscaleTarget(value) },
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            Text(t("Renforcement des contours CAS : %d %%").format((sharpen * 100).toInt()), style = MaterialTheme.typography.labelLarge)
            Text(
                t("Avec une cible d'upscale, agit tel quel. En natif, seul l'excédent au-delà de 60 % agit."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(value = sharpen, enabled = glChainActive, onValueChange = viewModel::setVideoSharpen, valueRange = 0f..2f)
            Text("Netteté supplémentaire (shader du moteur intégré) : ${"%.2f".format(mpvSharpen)}", style = MaterialTheme.typography.labelLarge)
            Text(
                t("Ancienne clé mpv_sharpen, appliquée par le shader du moteur intégré. Les nettetés se combinent par maximum, pas par addition."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(value = mpvSharpen, enabled = glChainActive, onValueChange = viewModel::setMpvSharpen, valueRange = 0f..2f)
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Réduire si l'appareil chauffe",
            subtitle = "En cas de chauffe, baisse la qualité Anime4K et réécrit durablement la cible d'upscale à la baisse (à re-régler ensuite).",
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
                    FilterChip(selected = enh == key, enabled = glChainActive, onClick = { viewModel.setVideoEnhance(key) }, label = { Text(t(label), maxLines = 1, softWrap = false) })
                }
            }
            SettingsDivider()
            Text(t("Contraste : %.2f").format(contrast), style = MaterialTheme.typography.labelMedium)
            Slider(enabled = glChainActive, value = contrast, onValueChange = { viewModel.setVideoAdvanced(it, gamma, sharp, temp) }, valueRange = 0.5f..1.8f)
            Text(t("Gamma : %.2f").format(gamma), style = MaterialTheme.typography.labelMedium)
            Slider(enabled = glChainActive, value = gamma, onValueChange = { viewModel.setVideoAdvanced(contrast, it, sharp, temp) }, valueRange = 0.5f..1.8f)
            Text(t("Netteté fine : %.2f").format(sharp), style = MaterialTheme.typography.labelMedium)
            Slider(enabled = glChainActive, value = sharp, onValueChange = { viewModel.setVideoAdvanced(contrast, gamma, it, temp) }, valueRange = 0f..1f)
            Text(t("Température : %.2f").format(temp), style = MaterialTheme.typography.labelMedium)
            Slider(enabled = glChainActive, value = temp, onValueChange = { viewModel.setVideoAdvanced(contrast, gamma, sharp, it) }, valueRange = -1f..1f)
            TextButton(onClick = { viewModel.setVideoAdvanced(1f, 1f, 0f, 0f) }) { Text(t("Réinitialiser les filtres")) }
        }
    }
}

@Composable
internal fun PlayerHdrAndHdrToysPart(viewModel: SettingsViewModel) {
    val hdrOut by viewModel.hdrScreenOutput.collectAsStateWithLifecycle()
    val hdrMode by viewModel.hdrScreenMode.collectAsStateWithLifecycle()
    val renderMode by viewModel.videoRender.collectAsStateWithLifecycle()
    val boostSdr by viewModel.boostSdrToHdr.collectAsStateWithLifecycle()
    val enableHdrToys by viewModel.enableHdrToys.collectAsStateWithLifecycle()
    val toysTone by viewModel.hdrToysToneMapping.collectAsStateWithLifecycle()
    val toysGamut by viewModel.hdrToysGamutMapping.collectAsStateWithLifecycle()
    val astraEv by viewModel.astraExposureValue.collectAsStateWithLifecycle()
    val astraShadow by viewModel.astraShadowWeight.collectAsStateWithLifecycle()
    val inverseTm by viewModel.inverseToneMapping.collectAsStateWithLifecycle()
    // Meme correction : HDR-toys passe par le shader OpenGL, pas par mpv.
    val mediacodecEmbed by viewModel.mediacodecEmbed.collectAsStateWithLifecycle()
    val surface = renderMode == "surface"
    val glChainActive = !mediacodecEmbed && !surface

    SettingsSectionTitle("Boost SDR (shader)")
    SettingsGlassCard {
        // §inventaire-F : hdr_screen_mode (PQ/HLG/BT.2020…) n'est lu par
        // aucun consommateur ; chips retirées, valeur conservée. Le switch
        // ci-dessous ne pilote aucun mode d'écran : il autorise seulement
        // le boost SDR du shader, avec l'interrupteur suivant.
        SettingsSwitchRow(
            title = "Autoriser le boost SDR",
            subtitle = "Condition du boost ci-dessous. N'active aucun mode HDR d'écran" +
                if (hdrMode != "off") " (ancien mode conservé : $hdrMode, sans effet)." else ".",
            checked = hdrOut,
            tag = "hdr_screen_output_switch",
            onCheckedChange = viewModel::setHdrScreenOutput,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Booster SDR vers HDR (shader)",
            subtitle = if (hdrOut) {
                "Relève les hautes lumières SDR dans le shader GPU (Texture requise). Ce n'est pas du HDR natif."
            } else {
                "Sans effet tant que « Autoriser le boost SDR » est éteint."
            },
            checked = boostSdr,
            enabled = glChainActive,
            onCheckedChange = viewModel::setBoostSdrToHdr,
        )
        // §fantomes (tranche 1) : le switch « Liquid Glass en HDR »
        // (liquidGlassInHdr) n'avait aucun consommateur ; retiré de l'UI,
        // valeur stockée conservée dans AppPrefs.
    }

    GlChainRequiredBanner(glChainActive, surface)
    SettingsSectionTitle("Shaders hdr-toys & Tone mapping ASTRA")
    SettingsGlassCard {
        SettingsSwitchRow(
            title = "Shaders hdr-toys (enable_hdr_toys)",
            subtitle = "Tone/gamut mapping approchés dans le shader du moteur intégré (ASTRA, BT.2390, Reinhard, Linear ; Bottosson, Clip, Jedypod). Pas la chaîne hdr-toys du moteur mpv.",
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
                    FilterChip(selected = toysTone == tm.id, enabled = glChainActive && enableHdrToys, onClick = { viewModel.setHdrToysToneMapping(tm.id) }, label = { Text(tm.label, maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Gamut mapping hdr-toys"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HdrToysGamutMapper.entries.forEach { gm ->
                    FilterChip(selected = toysGamut == gm.id, enabled = glChainActive && enableHdrToys, onClick = { viewModel.setHdrToysGamutMapping(gm.id) }, label = { Text(gm.label, maxLines = 1, softWrap = false) })
                }
            }
            if (enableHdrToys && toysTone == HdrToysToneMapper.ASTRA.id) {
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
                // §inventaire-F : le shader borne l'exposition à ±4 EV ;
                // l'ancien curseur ±12 avait deux tiers de course morte.
                Text("ASTRA — Valeur d'exposition (EV) : ${"%.1f".format(astraEv.coerceIn(-4f, 4f))}", style = MaterialTheme.typography.labelMedium)
                Slider(value = astraEv.coerceIn(-4f, 4f), enabled = glChainActive, onValueChange = viewModel::setAstraExposureValue, valueRange = -4f..4f)
                Text("ASTRA — Poids des ombres : ${"%.2f".format(astraShadow)}", style = MaterialTheme.typography.labelMedium)
                Slider(value = astraShadow, enabled = glChainActive, onValueChange = viewModel::setAstraShadowWeight, valueRange = 0f..1f)
            }
        }
    }

    // §reglages-morts : le tone mapping natif, la luminance cible, le mode de
    // gamut et le calcul du pic HDR ont ete retires de cet ecran. Aucun de ces
    // quatre reglages n'atteignait le lecteur : ils n'alimentaient qu'un texte
    // de configuration reaffiche ici meme. Le tone mapping inverse, lui, agit
    // reellement sur l'image et reste donc en place.
    SettingsSectionTitle("Boost SDR alternatif")
    SettingsGlassCard {
        SettingsSwitchRow(
            title = "Tone mapping inversé (shader)",
            subtitle = "Relève les hautes lumières SDR dans le shader GPU, seulement si le boost SDR ci-dessus n'est pas déjà actif. Texture requise, ce n'est pas du HDR natif.",
            checked = inverseTm,
            enabled = glChainActive,
            onCheckedChange = viewModel::setInverseToneMapping,
        )
    }
}
