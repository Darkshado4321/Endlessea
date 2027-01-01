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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.player.AmbientStyle
import dev.endlesssea.player.Anime4KMode
import dev.endlesssea.player.Anime4KTier
import dev.endlesssea.player.AudioVisualizerStyle
import dev.endlesssea.player.AutoEqProfile
import dev.endlesssea.player.ColorFilterPreset
import dev.endlesssea.player.EqPreset
import dev.endlesssea.player.PostProcessingFx

internal fun playerExtraPartForHighlight(tag: String?): String = when {
    tag == null -> "video"
    "audio" in tag || "visualizer" in tag -> "audio"
    "subtitle" in tag || "screenshot" in tag -> "subtitles"
    "hud" in tag || "gesture" in tag || "watched" in tag || "still_watching" in tag -> "hud"
    "mpv" in tag -> "advanced"
    else -> "video"
}

@Composable
internal fun PlayerExtraSettingsSection(viewModel: SettingsViewModel) {
    val highlightedSetting = LocalSettingsHighlight.current
    var extraPart by remember {
        mutableStateOf(playerExtraPartForHighlight(highlightedSetting))
    }
    LaunchedEffect(highlightedSetting) {
        highlightedSetting?.let { extraPart = playerExtraPartForHighlight(it) }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            "video" to "Image & ambiance",
            "audio" to "Audio",
            "hud" to "HUD & gestes",
            "subtitles" to "Sous-titres",
            "advanced" to "Lecteur avancé",
        ).forEach { (id, label) ->
            FilterChip(
                selected = extraPart == id,
                onClick = { extraPart = id },
                label = { Text(t(label), maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("player_extra_part_$id"),
            )
        }
    }
    when (extraPart) {
        "audio" -> PlayerExtraAudioSettings(viewModel)
        "hud" -> PlayerHudSettingsPart(viewModel)
        "subtitles" -> PlayerExtraSubtitleSettings(viewModel)
        "advanced" -> PlayerExtraMpvSettings(viewModel)
        else -> PlayerExtraVideoSettings(viewModel)
    }
}

@Composable
private fun PlayerExtraVideoSettings(viewModel: SettingsViewModel) {
    val extra = viewModel.extra
    val renderMode by viewModel.videoRender.collectAsStateWithLifecycle()
    val mediacodecEmbed by viewModel.mediacodecEmbed.collectAsStateWithLifecycle()
    val surface = renderMode == "surface"
    val glChainActive = !mediacodecEmbed && !surface
    val a4kMode by extra.anime4kMode.collectAsStateWithLifecycle()
    val a4kTier by extra.anime4kTier.collectAsStateWithLifecycle()
    val a4k4k by extra.anime4k4k.collectAsStateWithLifecycle()
    val colorPreset by extra.colorFilterPreset.collectAsStateWithLifecycle()
    val postFx by extra.postProcessingFx.collectAsStateWithLifecycle()
    val flowOn by extra.flowEnabled.collectAsStateWithLifecycle()
    val flowFps by extra.flowTargetFps.collectAsStateWithLifecycle()
    val ambientOn by extra.ambientEnabled.collectAsStateWithLifecycle()
    val ambientStyle by extra.ambientStyle.collectAsStateWithLifecycle()
    // §fantomes (tranche 1) : les presets ShaderPreset et les réglages
    // PlayerFlow qualité/API/tscale étaient exposés sans moteur ; retirés de
    // l'UI, valeurs stockées conservées. Le seul effet réel de flow_* est la
    // demande de fréquence d'affichage, renommée honnêtement ci-dessous.
    GlChainRequiredBanner(glChainActive, surface)
    SettingsSectionTitle("Anime4K & Filtres Post-FX")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Mode Anime4K (approximation shader)"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Reconstruction en une passe inspirée d'Anime4K dans le shader du moteur intégré, pas les réseaux Anime4K d'origine. Texture requise."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Anime4KMode.entries.forEach { m ->
                    FilterChip(
                        selected = a4kMode == m.id,
                        enabled = glChainActive,
                        onClick = { extra.setAnime4kMode(m.id) },
                        modifier = Modifier.testTag("settings_anime4k_${m.id}"),
                        label = { Text(m.label, maxLines = 1, softWrap = false) },
                    )
                }
            }
            Text(t("Force Anime4K (sans effet si le mode est désactivé)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Anime4KTier.entries.forEach { tier ->
                    FilterChip(selected = a4kTier == tier.id, enabled = glChainActive && a4kMode != "off", onClick = { extra.setAnime4kTier(tier.id) }, label = { Text(t(tier.label), maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Préréglage couleur (12 profils)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorFilterPreset.entries.forEach { cp ->
                    FilterChip(selected = colorPreset == cp.id, enabled = glChainActive, onClick = { extra.setColorFilterPreset(cp.id) }, label = { Text(t(cp.label), maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Post-FX vidéo (14 effets)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PostProcessingFx.entries.forEach { fx ->
                    FilterChip(selected = postFx == fx.id, enabled = glChainActive, onClick = { extra.setPostProcessingFx(fx.id) }, label = { Text(t(fx.label), maxLines = 1, softWrap = false) })
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "Agrandir jusqu'en 4K", subtitle = "Force une cible d'upscale 2160p, même Anime4K désactivé et même si une cible plus basse est réglée. Texture requise.", checked = a4k4k, enabled = glChainActive, onCheckedChange = extra::setAnime4k4k)
    }

    SettingsSectionTitle("Cadence d'écran & Mode Ambiant")
    SettingsGlassCard {
        SettingsSwitchRow(title = "Cadence d'écran élevée pendant la lecture", subtitle = "Demande au système une fréquence d'affichage plus haute (48–144 Hz, plafonnée au Hz de l'écran). Aucune interpolation d'images.", checked = flowOn, onCheckedChange = extra::setFlowEnabled)
        if (flowOn) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Fréquence demandée : $flowFps Hz", style = MaterialTheme.typography.labelMedium)
                Slider(value = flowFps.toFloat(), onValueChange = { extra.setFlowTargetFps(it.toInt()) }, valueRange = 48f..144f)
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "Mode Ambiant (halo décoratif)", subtitle = "Halo aux couleurs du thème autour de la vidéo. Il ne lit pas les couleurs de l'image.", checked = ambientOn, onCheckedChange = extra::setAmbientEnabled)
        if (ambientOn) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmbientStyle.entries.forEach { st ->
                        FilterChip(selected = ambientStyle == st.id, onClick = { extra.setAmbientStyle(st.id) }, label = { Text(t(st.label), maxLines = 1, softWrap = false) })
                    }
                }
                // §inventaire-F : profil ambiant et économie batterie
                // n'étaient lus par aucun rendu (AmbientBackdropOverlay ne
                // consomme que style/intensité/étendue) ; contrôles retirés,
                // valeurs conservées.
            }
        }
    }


}

@Composable
private fun PlayerExtraAudioSettings(viewModel: SettingsViewModel) {
    val extra = viewModel.extra
    val eqOn by extra.eqEnabled.collectAsStateWithLifecycle()
    val eqPreset by extra.eqPreset.collectAsStateWithLifecycle()
    val autoEqId by extra.autoEqId.collectAsStateWithLifecycle()
    val drc by extra.audioDrcEnabled.collectAsStateWithLifecycle()
    val spatial by extra.audioSpatialEnabled.collectAsStateWithLifecycle()
    val pitch by extra.audioPitchCorrection.collectAsStateWithLifecycle()
    val visStyle by extra.audioVisualizerStyle.collectAsStateWithLifecycle()
    SettingsSectionTitle("Audio Pro, Égaliseur & Visualiseur")
    SettingsGlassCard {
        SettingsSwitchRow(title = "Égaliseur 7 bandes (EQ)", subtitle = "17 préréglages intégrés + courbes personnalisées", checked = eqOn, onCheckedChange = extra::setEqEnabled)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EqPreset.entries.forEach { p ->
                    FilterChip(selected = eqPreset == p.id, enabled = eqOn, onClick = { extra.setEqPreset(p.id) }, label = { Text(t(p.label), maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Profil AutoEq casque / IEM (agit même EQ éteint)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = autoEqId == "off", onClick = { extra.setAutoEqId("off") }, label = { Text(t("Désactivé"), maxLines = 1, softWrap = false) })
                AutoEqProfile.BUILT_INS.forEach { profile ->
                    FilterChip(selected = autoEqId == profile.id, onClick = { extra.setAutoEqId(profile.id) }, label = { Text(profile.name, maxLines = 1, softWrap = false) })
                }
            }
            Text(t("Visualiseur décoratif (ne réagit pas au son)"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioVisualizerStyle.entries.forEach { vs ->
                    FilterChip(selected = visStyle == vs.id, onClick = { extra.setAudioVisualizerStyle(vs.id) }, label = { Text(t(vs.label), maxLines = 1, softWrap = false) })
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "Compression dynamique (DRC)", subtitle = "Équilibre les voix faibles et explosions fortes (mode nuit). Android 9+ et effet accepté par l'appareil requis.", checked = drc, onCheckedChange = extra::setAudioDrcEnabled)
        SettingsDivider()
        SettingsSwitchRow(title = "Spatialiseur audio / Virtualizer", subtitle = "Élargit la scène stéréo au casque, si l'appareil fournit l'effet Virtualizer.", checked = spatial, onCheckedChange = extra::setAudioSpatialEnabled)
        SettingsDivider()
        SettingsSwitchRow(title = "Correction de hauteur (Pitch)", subtitle = "Préserve la tonalité naturelle lors du changement de vitesse", checked = pitch, onCheckedChange = extra::setAudioPitchCorrection)
    }


}

@Composable
private fun PlayerExtraMpvSettings(viewModel: SettingsViewModel) {
    // §mpv-a-la-demande : les bibliotheques natives du lecteur avance ne sont
    // plus embarquees (88,9 Mo pour quatre architectures). On ne telecharge que
    // celle de l'appareil, et seulement si l'utilisateur la demande.
    val mpv by viewModel.mpv.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshMpvState() }

    SettingsSectionTitle(t("Lecteur avancé (moteur mpv, inactif)"))
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t(
                    "libmpv n'est pas branché au chemin de lecture : le " +
                        "télécharger ne change ni le décodage ni les sous-titres " +
                        "ASS. La lecture est assurée par Media3.",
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
                    Text(t("Téléchargé, mais inactif"), style = MaterialTheme.typography.bodyMedium)
                    TextButton(
                        onClick = viewModel::removeMpv,
                        modifier = Modifier.testTag("settings_mpv_remove"),
                    ) { Text(t("Supprimer et libérer de la place")) }
                }
                // §inventaire-F : pas de bouton de téléchargement tant que
                // le moteur n'est pas branché (promesse sans effet).
                else -> Text(
                    t("Téléchargement désactivé tant que le moteur mpv n'est pas branché à la lecture."),
                    style = MaterialTheme.typography.bodyMedium,
                )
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


}

@Composable
private fun PlayerExtraSubtitleSettings(viewModel: SettingsViewModel) {
    val extra = viewModel.extra
    val persistentHud by extra.persistentHud.collectAsStateWithLifecycle()
    val hudOpacity by extra.hudOpacity.collectAsStateWithLifecycle()
    val hudAutoHideSec by extra.hudAutoHideSec.collectAsStateWithLifecycle()
    val hudCompactMode by extra.hudCompactMode.collectAsStateWithLifecycle()
    val danmakuOn by extra.danmakuEnabled.collectAsStateWithLifecycle()
    val assMode by extra.assOverrideMode.collectAsStateWithLifecycle()
    val shotFmt by extra.screenshotFormat.collectAsStateWithLifecycle()
    val wyzieKey by extra.wyzieApiKey.collectAsStateWithLifecycle()
    val includeAiSubs by extra.includeAiSubtitles.collectAsStateWithLifecycle()
    val osKey by extra.openSubtitlesApiKey.collectAsStateWithLifecycle()
    val subdlKey by extra.subdlApiKey.collectAsStateWithLifecycle()
    val subsourceKey by extra.subsourceApiKey.collectAsStateWithLifecycle()
    val betaKey by extra.betaSeriesApiKey.collectAsStateWithLifecycle()
    val transProvider by extra.subTranslateProvider.collectAsStateWithLifecycle()
    val transKey by extra.subTranslateApiKey.collectAsStateWithLifecycle()
    SettingsSectionTitle("Sous-titres : ASS & fournisseurs")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // §inventaire-F : ass_override_mode n'atteint que le pont
            // libmpv, jamais initialisé ni appelé ; chips retirées, valeur
            // conservée. Le style ASS Media3 se règle dans le lecteur.
            Text(t("Surcharge des sous-titres ASS : inactive"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Réglage mpv conservé") + " (" + assMode + ") : " +
                    t("sans effet tant que le moteur mpv n'est pas branché à la lecture."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                "${t("Masquage automatique")} : ${hudAutoHideSec}s" +
                    if (persistentHud) " " + t("(sans effet : HUD persistant)") else "",
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 5, 8, 12).forEach { sec ->
                    FilterChip(
                        selected = hudAutoHideSec == sec,
                        enabled = !persistentHud,
                        onClick = { extra.setHudAutoHideSec(sec) },
                        modifier = Modifier.testTag("settings_hud_autohide_$sec"),
                        label = { Text("${sec}s", maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "Danmaku (commentaires défilants)", subtitle = "Affiche les commentaires importés dans le lecteur (XML/JSON). Aucun commentaire n'est fourni par défaut.", checked = danmakuOn, onCheckedChange = extra::setDanmakuEnabled)
        SettingsDivider()
        SettingsSwitchRow(title = "Inclure les sous-titres traduits par IA", subtitle = "Autorise les pistes générées automatiquement dans la recherche de sous-titres en ligne", checked = includeAiSubs, onCheckedChange = extra::setIncludeAiSubtitles)
    }

    val configuredKeysCount = listOf(wyzieKey, osKey, subdlKey, subsourceKey, betaKey, transKey).count { it.isNotBlank() }
    SettingsExpandableCard(
        title = "Clés API sous-titres & traducteur",
        subtitle = if (configuredKeysCount == 0) "Optionnel · aucune clé configurée" else "$configuredKeysCount clé(s) configurée(s) · Traduction : $transProvider",
        tag = "settings_subtitle_keys_card",
        initiallyExpanded = false,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t("Ces clés sont des secrets : elles restent sur cet appareil, sont masquées à l'écran et exclues des sauvegardes en clair. Ne les partagez jamais."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("subtitle_keys_secret_warning"),
            )
            OutlinedTextField(value = wyzieKey, onValueChange = extra::setWyzieApiKey, label = { Text("Wyzie API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = osKey, onValueChange = extra::setOpenSubtitlesApiKey, label = { Text("OpenSubtitles REST API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = subdlKey, onValueChange = extra::setSubdlApiKey, label = { Text("SubDL API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = subsourceKey, onValueChange = extra::setSubsourceApiKey, label = { Text("Subsource API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = betaKey, onValueChange = extra::setBetaSeriesApiKey, label = { Text("BetaSeries API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            Text(t("Moteur de traduction de sous-titres"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("google" to "Google (gratuit)", "gemini" to "Gemini (clé)", "openai" to "OpenAI (clé)", "deepl" to "DeepL (clé)").forEach { (id, label) ->
                    FilterChip(selected = transProvider == id, onClick = { extra.setSubTranslateProvider(id) }, label = { Text(t(label), maxLines = 1, softWrap = false) })
                }
            }
            if (transProvider == "libre") {
                // §inventaire-F : l'ancien choix LibreTranslate n'existe pas
                // dans SubtitleTranslationProvider et retombait sur Google.
                Text(
                    t("Ancien choix « libre » conservé : il équivaut à Google. Choisissez un moteur ci-dessus pour le remplacer."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (transProvider != "google" && transProvider != "libre") {
                OutlinedTextField(value = transKey, onValueChange = extra::setSubTranslateApiKey, label = { Text(t("Clé API traduction")) }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            }
        }
    }

}
