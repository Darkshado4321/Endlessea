package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.di.AssOverrideMode
import dev.endlesssea.app.i18n.t
import dev.endlesssea.player.AmbientProfile
import dev.endlesssea.player.AmbientStyle
import dev.endlesssea.player.Anime4KMode
import dev.endlesssea.player.Anime4KTier
import dev.endlesssea.player.AudioVisualizerStyle
import dev.endlesssea.player.AutoEqProfile
import dev.endlesssea.player.ColorFilterPreset
import dev.endlesssea.player.EqPreset
import dev.endlesssea.player.PostProcessingFx
import dev.endlesssea.player.ShaderPreset

@Composable
internal fun PlayerExtraSettingsSection(viewModel: SettingsViewModel) {
    val extra = viewModel.extra
    val a4kMode by extra.anime4kMode.collectAsState()
    val a4kTier by extra.anime4kTier.collectAsState()
    val a4k4k by extra.anime4k4k.collectAsState()
    val shaderPreset by extra.shaderPreset.collectAsState()
    val colorPreset by extra.colorFilterPreset.collectAsState()
    val postFx by extra.postProcessingFx.collectAsState()

    val flowOn by extra.flowEnabled.collectAsState()
    val flowFps by extra.flowTargetFps.collectAsState()
    val flowQuality by extra.flowQuality.collectAsState()
    val flowApi by extra.flowComputeApi.collectAsState()
    val flowTscale by extra.flowTscale.collectAsState()

    val ambientOn by extra.ambientEnabled.collectAsState()
    val ambientStyle by extra.ambientStyle.collectAsState()
    val ambientProfile by extra.ambientProfile.collectAsState()
    val ambientBattery by extra.ambientBatterySaver.collectAsState()

    val eqOn by extra.eqEnabled.collectAsState()
    val eqPreset by extra.eqPreset.collectAsState()
    val autoEqId by extra.autoEqId.collectAsState()
    val drc by extra.audioDrcEnabled.collectAsState()
    val spatial by extra.audioSpatialEnabled.collectAsState()
    val pitch by extra.audioPitchCorrection.collectAsState()
    val visStyle by extra.audioVisualizerStyle.collectAsState()

    val persistentHud by extra.persistentHud.collectAsState()
    val hudOpacity by extra.hudOpacity.collectAsState()
    val hudAutoHideSec by extra.hudAutoHideSec.collectAsState()
    val hudCompactMode by extra.hudCompactMode.collectAsState()
    val danmakuOn by extra.danmakuEnabled.collectAsState()
    val assMode by extra.assOverrideMode.collectAsState()
    val shotFmt by extra.screenshotFormat.collectAsState()

    val wyzieKey by extra.wyzieApiKey.collectAsState()
    val includeAiSubs by extra.includeAiSubtitles.collectAsState()
    val osKey by extra.openSubtitlesApiKey.collectAsState()
    val subdlKey by extra.subdlApiKey.collectAsState()
    val subsourceKey by extra.subsourceApiKey.collectAsState()
    val betaKey by extra.betaSeriesApiKey.collectAsState()
    val transProvider by extra.subTranslateProvider.collectAsState()
    val transKey by extra.subTranslateApiKey.collectAsState()

    SettingsSectionTitle("Anime4K, Shaders GLSL & Filtres Post-FX")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Mode Anime4K"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Anime4KMode.entries.forEach { m ->
                    FilterChip(
                        selected = a4kMode == m.id,
                        onClick = { extra.setAnime4kMode(m.id) },
                        modifier = Modifier.testTag("settings_anime4k_${m.id}"),
                        label = { Text(m.label, maxLines = 1, softWrap = false) },
                    )
                }
            }
            Text(t("Qualité GPU Anime4K"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Anime4KTier.entries.forEach { tier ->
                    FilterChip(selected = a4kTier == tier.id, onClick = { extra.setAnime4kTier(tier.id) }, label = { Text(t(tier.label), maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Shaders intégrés"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShaderPreset.entries.forEach { s ->
                    FilterChip(selected = shaderPreset == s.id, onClick = { extra.setShaderPreset(s.id) }, label = { Text(t(s.label), maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Préréglage couleur (12 profils)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorFilterPreset.entries.forEach { cp ->
                    FilterChip(selected = colorPreset == cp.id, onClick = { extra.setColorFilterPreset(cp.id) }, label = { Text(t(cp.label), maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Post-FX vidéo (14 effets)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PostProcessingFx.entries.forEach { fx ->
                    FilterChip(selected = postFx == fx.id, onClick = { extra.setPostProcessingFx(fx.id) }, label = { Text(t(fx.label), maxLines = 1, softWrap = false) })
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "Mode Anime4K 4K haute résolution", subtitle = "Échelle étendue pour dalles 1440p/4K", checked = a4k4k, onCheckedChange = extra::setAnime4k4k)
    }

    SettingsSectionTitle("PlayerFlow (Interpolation FPS) & Mode Ambiant")
    SettingsGlassCard {
        SettingsSwitchRow(title = "Activer PlayerFlow (interpolation FPS)", subtitle = "Fluidité 48–144 fps plafonnée automatiquement au Hz de l'écran", checked = flowOn, onCheckedChange = extra::setFlowEnabled)
        if (flowOn) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("FPS cible : $flowFps fps · Qualité : $flowQuality %", style = MaterialTheme.typography.labelMedium)
                Slider(value = flowFps.toFloat(), onValueChange = { extra.setFlowTargetFps(it.toInt()) }, valueRange = 48f..144f)
                Slider(value = flowQuality.toFloat(), onValueChange = { extra.setFlowQuality(it.toInt()) }, valueRange = 0f..100f)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("auto", "opencl", "vulkan").forEach { api ->
                        FilterChip(selected = flowApi == api, onClick = { extra.setFlowComputeApi(api) }, label = { Text(api.uppercase(), maxLines = 1, softWrap = false) })
                    }
                    listOf("oversample", "mitchell", "catmull_rom", "linear").forEach { ts ->
                        FilterChip(selected = flowTscale == ts, onClick = { extra.setFlowTscale(ts) }, label = { Text(ts, maxLines = 1, softWrap = false) })
                    }
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "Mode Ambiant (halo adaptatif)", subtitle = "Projette les couleurs de la vidéo autour du cadre", checked = ambientOn, onCheckedChange = extra::setAmbientEnabled)
        if (ambientOn) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmbientStyle.entries.forEach { st ->
                        FilterChip(selected = ambientStyle == st.id, onClick = { extra.setAmbientStyle(st.id) }, label = { Text(t(st.label), maxLines = 1, softWrap = false) })
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmbientProfile.entries.forEach { pr ->
                        FilterChip(selected = ambientProfile == pr.id, onClick = { extra.setAmbientProfile(pr.id) }, label = { Text(t(pr.label), maxLines = 1, softWrap = false) })
                    }
                }
            }
            SettingsSwitchRow(title = "Économie batterie Ambiant", subtitle = "Réduit l'échantillonnage sur batterie faible", checked = ambientBattery, onCheckedChange = extra::setAmbientBatterySaver)
        }
    }

    SettingsSectionTitle("Audio Pro, Égaliseur & Visualiseur")
    SettingsGlassCard {
        SettingsSwitchRow(title = "Égaliseur 7 bandes (EQ)", subtitle = "17 préréglages intégrés + courbes personnalisées", checked = eqOn, onCheckedChange = extra::setEqEnabled)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EqPreset.entries.forEach { p ->
                    FilterChip(selected = eqPreset == p.id, onClick = { extra.setEqPreset(p.id) }, label = { Text(t(p.label), maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Profil AutoEq casque / IEM"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = autoEqId == "off", onClick = { extra.setAutoEqId("off") }, label = { Text(t("Désactivé"), maxLines = 1, softWrap = false) })
                AutoEqProfile.BUILT_INS.forEach { profile ->
                    FilterChip(selected = autoEqId == profile.id, onClick = { extra.setAutoEqId(profile.id) }, label = { Text(profile.name, maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Visualiseur audio"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioVisualizerStyle.entries.forEach { vs ->
                    FilterChip(selected = visStyle == vs.id, onClick = { extra.setAudioVisualizerStyle(vs.id) }, label = { Text(t(vs.label), maxLines = 1, softWrap = false) })
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "Compression dynamique (DRC)", subtitle = "Équilibre les voix faibles et explosions fortes (mode nuit)", checked = drc, onCheckedChange = extra::setAudioDrcEnabled)
        SettingsDivider()
        SettingsSwitchRow(title = "Spatialiseur audio / Virtualizer", subtitle = "Élargit la scène stéréo au casque", checked = spatial, onCheckedChange = extra::setAudioSpatialEnabled)
        SettingsDivider()
        SettingsSwitchRow(title = "Correction de hauteur (Pitch)", subtitle = "Préserve la tonalité naturelle lors du changement de vitesse", checked = pitch, onCheckedChange = extra::setAudioPitchCorrection)
    }

    // §mpv-a-la-demande : les bibliotheques natives du lecteur avance ne sont
    // plus embarquees (88,9 Mo pour quatre architectures). On ne telecharge que
    // celle de l'appareil, et seulement si l'utilisateur la demande.
    val mpv by viewModel.mpv.collectAsState()
    LaunchedEffect(Unit) { viewModel.refreshMpvState() }

    SettingsSectionTitle(t("Options libmpv (si les natifs sont actifs)"))
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t(
                    "Décodage natif et sous-titres ASS/SSA stylés. Facultatif : " +
                        "sans lui la lecture passe par Media3, qui convient à la plupart des vidéos.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when {
                !mpv.supported -> Text(
                    t("Architecture non prise en charge par ce composant."),
                    style = MaterialTheme.typography.bodyMedium,
                )
                mpv.progress >= 0f -> {
                    Text(
                        t("Téléchargement") + " ${(mpv.progress * 100).toInt()} %",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearProgressIndicator(
                        progress = { mpv.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                mpv.installed -> {
                    Text(t("Installé"), style = MaterialTheme.typography.bodyMedium)
                    TextButton(
                        onClick = viewModel::removeMpv,
                        modifier = Modifier.testTag("settings_mpv_remove"),
                    ) { Text(t("Supprimer et libérer de la place")) }
                }
                else -> TextButton(
                    onClick = viewModel::installMpv,
                    modifier = Modifier.testTag("settings_mpv_install"),
                ) {
                    Text(t("Télécharger") + " (${mpv.sizeBytes / 1_000_000} Mo)")
                }
            }
            mpv.error?.let {
                Text(
                    t("Échec") + " : " + it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    // §habillages-lecteur : le choix d'habillage etait persiste mais jamais
    // relu par le lecteur, et un seul habillage existait. Les deux sont
    // desormais reels, donc le reglage a un effet visible.
    SettingsSectionTitle("Habillage des commandes")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val playerTheme by viewModel.playerTheme.collectAsState()
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dev.endlesssea.app.ui.player.themes.ThemeProvider.all.values.forEach { theme ->
                    FilterChip(
                        selected = playerTheme == theme.id,
                        onClick = { viewModel.setPlayerTheme(theme.id) },
                        modifier = Modifier.testTag("player_theme_${theme.id}"),
                        label = { Text(t(theme.label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            Text(
                t(
                    when (playerTheme) {
                        "epure" -> "Commandes réduites à l'essentiel, voile léger, barre fine. " +
                            "Les fonctions avancées restent dans les feuilles de réglages."
                        else -> "Habillage complet : rangée d'outils, pastilles d'information et " +
                            "surfaces vitrées."
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    SettingsSectionTitle("Sous-titres : ASS & fournisseurs")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Surcharge des sous-titres ASS"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssOverrideMode.entries.forEach { mode ->
                    FilterChip(selected = assMode == mode.id, onClick = { extra.setAssOverrideMode(mode.id) }, label = { Text(t(mode.label), maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Format de capture d'écran"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("png", "jpg", "webp").forEach { fmt ->
                    FilterChip(selected = shotFmt == fmt, onClick = { extra.setScreenshotFormat(fmt) }, label = { Text(fmt.uppercase(), maxLines = 1, softWrap = false) })
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "HUD persistant", subtitle = "Garde les contrôles visibles en permanence", checked = persistentHud, onCheckedChange = extra::setPersistentHud)
        SettingsDivider()
        SettingsSwitchRow(
            title = "Mode compact HUD",
            subtitle = "Réduit les marges et allège les commandes pour dégager l'image",
            checked = hudCompactMode,
            tag = "settings_hud_compact_switch",
            onCheckedChange = extra::setHudCompactMode,
        )
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "${t("Opacité du HUD")} : ${(hudOpacity * 100).toInt()} %",
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = hudOpacity,
                onValueChange = extra::setHudOpacity,
                valueRange = 0.25f..1.0f,
                modifier = Modifier.testTag("settings_hud_opacity_slider"),
            )
            Text(
                "${t("Masquage automatique")} : ${hudAutoHideSec}s",
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 5, 8, 12).forEach { sec ->
                    FilterChip(
                        selected = hudAutoHideSec == sec,
                        onClick = { extra.setHudAutoHideSec(sec) },
                        modifier = Modifier.testTag("settings_hud_autohide_$sec"),
                        label = { Text("${sec}s", maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "Danmaku (commentaires défilants)", subtitle = "Affiche les commentaires XML/JSON Niconico/Bilibili", checked = danmakuOn, onCheckedChange = extra::setDanmakuEnabled)
        SettingsDivider()
        SettingsSwitchRow(title = "Inclure les sous-titres traduits par IA", subtitle = "Autorise les pistes générées automatiquement (Wyzie / Libre)", checked = includeAiSubs, onCheckedChange = extra::setIncludeAiSubtitles)
    }

    val configuredKeysCount = listOf(wyzieKey, osKey, subdlKey, subsourceKey, betaKey, transKey).count { it.isNotBlank() }
    SettingsExpandableCard(
        title = "Clés API sous-titres & traducteur",
        subtitle = if (configuredKeysCount == 0) "Optionnel · aucune clé configurée" else "$configuredKeysCount clé(s) configurée(s) · Traduction : $transProvider",
        tag = "settings_subtitle_keys_card",
        initiallyExpanded = false,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = wyzieKey, onValueChange = extra::setWyzieApiKey, label = { Text("Wyzie API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = osKey, onValueChange = extra::setOpenSubtitlesApiKey, label = { Text("OpenSubtitles REST API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = subdlKey, onValueChange = extra::setSubdlApiKey, label = { Text("SubDL API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = subsourceKey, onValueChange = extra::setSubsourceApiKey, label = { Text("Subsource API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = betaKey, onValueChange = extra::setBetaSeriesApiKey, label = { Text("BetaSeries API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            Text(t("Moteur de traduction de sous-titres"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("google" to "Google (Gratuit)", "libre" to "LibreTranslate", "deepl" to "DeepL").forEach { (id, label) ->
                    FilterChip(selected = transProvider == id, onClick = { extra.setSubTranslateProvider(id) }, label = { Text(t(label), maxLines = 1, softWrap = false) })
                }
            }
            if (transProvider != "google") {
                OutlinedTextField(value = transKey, onValueChange = extra::setSubTranslateApiKey, label = { Text(t("Clé API traduction")) }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
