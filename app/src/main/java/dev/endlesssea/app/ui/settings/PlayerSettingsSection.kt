package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.details.AudioLanguageChoices
import dev.endlesssea.player.HoldAction
import dev.endlesssea.player.TapAction
import dev.endlesssea.player.probeMedia3AudioCapabilities

@Composable
internal fun PlayerSettingsContent(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    playPart: String,
    onSelectPart: (String) -> Unit,
    onOpenSpeedDialog: () -> Unit,
    onOpenSkipDialog: () -> Unit,
) {
    val upscale by viewModel.upscaleTarget.collectAsStateWithLifecycle()
    val a4k by viewModel.extra.anime4kMode.collectAsStateWithLifecycle()
    val renderMode by viewModel.videoRender.collectAsStateWithLifecycle()
    val mediacodecEmbed by viewModel.mediacodecEmbed.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGlassCard(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t("Profil actif du lecteur"), style = MaterialTheme.typography.titleSmall)
                    Text(
                        buildList {
                            add(if (renderMode == "surface") "Surface (HDR natif, sans effets GPU)" else "Texture GPU")
                            // §inventaire-F : en Surface ou MediaCodec intégré,
                            // la chaîne OpenGL ne tourne pas (PlayerViewModel
                            // shouldUseGpu) : ne pas annoncer upscale/Anime4K
                            // comme actifs alors qu'ils sont neutralisés.
                            val glActive = renderMode != "surface" && !mediacodecEmbed
                            if (upscale > 0) {
                                add(if (glActive) "Upscale ${upscale}p" else "Upscale ${upscale}p (inactif)")
                            } else {
                                add("Résolution native")
                            }
                            if (a4k != "off") {
                                add(if (glActive) "Anime4K $a4k" else "Anime4K $a4k (inactif)")
                            }
                            add("${state.defaultSpeed}×")
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "lecture" to "Contrôles & Gestes",
                "decodeur" to "Moteur & Décodeur",
                "deband" to "Upscale & Deband",
                "shaders" to "Shaders",
                "hdr" to "HDR & Tone Map",
                "extra" to "Anime4K, Audio & HUD",
                "langues" to "Audio & Sous-titres",
            ).forEach { (id, label) ->
                FilterChip(
                    selected = playPart == id,
                    onClick = { onSelectPart(id) },
                    modifier = Modifier.testTag("player_tab_$id"),
                    label = { Text(t(label), maxLines = 1, softWrap = false) },
                )
            }
        }

        when (playPart) {
            "decodeur" -> PlayerDecoderAndEnginePart(viewModel)
            "deband", "image" -> PlayerDebandAndUpscalePart(viewModel)
            "shaders" -> PlayerShaderChainPart(viewModel)
            "hdr" -> PlayerHdrAndHdrToysPart(viewModel)
            "extra" -> PlayerExtraSettingsSection(viewModel)
            "langues" -> PlayerAudioAndSubtitlesPart(viewModel, state)
            else -> PlayerControlsAndSkipPart(viewModel, state, onOpenSpeedDialog, onOpenSkipDialog)
        }
    }
}

@Composable
private fun PlayerControlsAndSkipPart(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    onOpenSpeedDialog: () -> Unit,
    onOpenSkipDialog: () -> Unit,
) {
    var controlsPart by remember { mutableStateOf("behavior") }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            "behavior" to "Lecture",
            "skip" to "Sauts",
            "gestures" to "Gestes & barre",
        ).forEach { (id, label) ->
            FilterChip(
                selected = controlsPart == id,
                onClick = { controlsPart = id },
                label = { Text(t(label), maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("player_controls_part_$id"),
            )
        }
    }
    when (controlsPart) {
        "skip" -> PlayerSkipSettingsPart(viewModel, state, onOpenSkipDialog)
        "gestures" -> PlayerGestureSettingsPart(viewModel)
        else -> PlayerBehaviorSettingsPart(viewModel, state, onOpenSpeedDialog)
    }
}

@Composable
private fun PlayerBehaviorSettingsPart(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    onOpenSpeedDialog: () -> Unit,
) {
    val brightness by viewModel.playerScreenBrightness.collectAsStateWithLifecycle()
    val orient by viewModel.playerOrientation.collectAsStateWithLifecycle()
    val playConfirm by viewModel.playConfirm.collectAsStateWithLifecycle()
    val privatePlay by viewModel.privatePlayback.collectAsStateWithLifecycle()
    SettingsSectionTitle("Comportement & reprise")
    SettingsGlassCard {
        UiSettingsSection(viewModel, state, "playback")
        SettingsDivider()
        SettingsActionRow(
            title = "Vitesse par défaut",
            subtitle = "${state.defaultSpeed}×",
            tag = "player_default_speed_row",
            onClick = onOpenSpeedDialog,
        )
        SettingsDivider()
        SettingsSwitchRow(title = "Reprendre les téléchargements après coupure", subtitle = "Relance les téléchargements en pause quand les conditions reviennent. Ne concerne pas la reprise de lecture, toujours mémorisée.", checked = state.autoResume, onCheckedChange = viewModel::setAutoResume)
        SettingsDivider()
        SettingsSwitchRow(title = "Confirmer avant de lire", subtitle = "Demande confirmation avant de lancer une vidéo.", checked = playConfirm, onCheckedChange = viewModel::setPlayConfirm)
        SettingsDivider()
        SettingsSwitchRow(title = "Lecture privée", subtitle = "Ne compte pas la lecture dans l'historique ou les trackers.", checked = privatePlay, onCheckedChange = viewModel::setPrivatePlayback)
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t("Luminosité au démarrage"), style = MaterialTheme.typography.bodyLarge)
            Text(
                "$brightness % — ${t("Le geste pendant la lecture ne change que la lecture en cours.")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(value = brightness.toFloat(), onValueChange = { viewModel.setPlayerScreenBrightness(it.toInt()) }, valueRange = 10f..100f)
            Text(t("Orientation du lecteur"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = orient == "video",
                    onClick = { viewModel.setPlayerOrientation("video") },
                    label = { Text(t("Selon la vidéo"), maxLines = 1, softWrap = false) },
                )
                FilterChip(
                    selected = orient == "auto",
                    onClick = { viewModel.setPlayerOrientation("auto") },
                    label = { Text(t("Capteur auto"), maxLines = 1, softWrap = false) },
                )
                FilterChip(
                    selected = orient == "landscape",
                    onClick = { viewModel.setPlayerOrientation("landscape") },
                    label = { Text(t("Paysage"), maxLines = 1, softWrap = false) },
                )
                FilterChip(
                    selected = orient == "portrait",
                    onClick = { viewModel.setPlayerOrientation("portrait") },
                    label = { Text(t("Portrait"), maxLines = 1, softWrap = false) },
                )
            }
        }
    }
}

@Composable
private fun PlayerSkipSettingsPart(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    onOpenSkipDialog: () -> Unit,
) {
    val mega by viewModel.megaSkipSeconds.collectAsStateWithLifecycle()
    val skipIntro by viewModel.skipAutoIntro.collectAsStateWithLifecycle()
    val skipRecap by viewModel.skipAutoRecap.collectAsStateWithLifecycle()
    val skipCredits by viewModel.skipAutoCredits.collectAsStateWithLifecycle()
    val skipPreview by viewModel.skipAutoPreview.collectAsStateWithLifecycle()
    val skipCountdown by viewModel.skipCountdown.collectAsStateWithLifecycle()
    val pTheIntro by viewModel.skipProviderTheIntroDb.collectAsStateWithLifecycle()
    val pIntroDb by viewModel.skipProviderIntroDb.collectAsStateWithLifecycle()
    val pAniSkip by viewModel.skipProviderAniSkip.collectAsStateWithLifecycle()
    val skipShowButton by viewModel.skipShowButton.collectAsStateWithLifecycle()
    val skipButtons by viewModel.skipButtons.collectAsStateWithLifecycle(initialValue = emptyList())
    val megaSide by viewModel.megaSkipSide.collectAsStateWithLifecycle()
    SettingsSectionTitle("MegaSkip & saut automatique (AniSkip / IntroDB)")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Saut du double appui (lecteur)"), style = MaterialTheme.typography.bodyLarge)
            Text("±${state.skipSeconds} s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30, 85).forEach { sec ->
                    FilterChip(selected = state.skipSeconds == sec, onClick = { viewModel.setSkipSeconds(sec) }, label = { Text("$sec s", maxLines = 1, softWrap = false) })
                }
            }
            SettingsDivider()
            Text(t("Grand saut « mégaskip »"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Pastille du lecteur : +%d s. L'appui long ouvre la molette de 0 à 255 s.").format(mega),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(value = mega.toFloat(), onValueChange = { viewModel.setMegaSkipSeconds(it.toInt()) }, valueRange = 0f..255f)
            Text(t("Pastille de grand saut"), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = megaSide != "left", onClick = { viewModel.setMegaSkipSide("right") }, label = { Text(t("À droite"), maxLines = 1, softWrap = false) })
                FilterChip(selected = megaSide == "left", onClick = { viewModel.setMegaSkipSide("left") }, label = { Text(t("À gauche"), maxLines = 1, softWrap = false) })
            }
        }
        SettingsDivider()
        // §inventaire-F : l'ancien interrupteur global auto_skip_markers
        // était collecté dans l'état du lecteur mais jamais lu (seuls les
        // quatre réglages par type ci-dessous décident, SkipSettings.autoFor).
        // Retiré de l'UI, valeur stockée conservée.
        SettingsSwitchRow(title = "Sauter l'intro automatiquement", subtitle = "Intro détectée par TheIntroDB / IntroDB / AniSkip", checked = skipIntro, onCheckedChange = viewModel::setSkipAutoIntro)
        SettingsDivider()
        SettingsSwitchRow(title = "Sauter le récap automatiquement", subtitle = "Résumé de l'épisode précédent", checked = skipRecap, onCheckedChange = viewModel::setSkipAutoRecap)
        SettingsDivider()
        SettingsSwitchRow(title = "Sauter le générique automatiquement", subtitle = "Générique de fin — enchaîne plus vite", checked = skipCredits, onCheckedChange = viewModel::setSkipAutoCredits)
        SettingsDivider()
        SettingsSwitchRow(title = "Sauter les aperçus automatiquement", subtitle = "Bande-annonce de l'épisode suivant", checked = skipPreview, onCheckedChange = viewModel::setSkipAutoPreview)
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Délai avant le saut automatique"), style = MaterialTheme.typography.bodyLarge)
            Text(
                if (skipCountdown == 0) t("Saut immédiat (aucun compte à rebours)") else "Compte à rebours de $skipCountdown s avant le saut automatique.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(value = skipCountdown.toFloat(), onValueChange = { viewModel.setSkipCountdown(it.toInt()) }, valueRange = 0f..10f, steps = 9)
            Text(t("Bases de segments"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = pTheIntro, onClick = { viewModel.setSkipProviderTheIntroDb(!pTheIntro) }, label = { Text("TheIntroDB", maxLines = 1, softWrap = false) })
                FilterChip(selected = pIntroDb, onClick = { viewModel.setSkipProviderIntroDb(!pIntroDb) }, label = { Text("IntroDB", maxLines = 1, softWrap = false) })
                FilterChip(selected = pAniSkip, onClick = { viewModel.setSkipProviderAniSkip(!pAniSkip) }, label = { Text(t("AniSkip (anime)"), maxLines = 1, softWrap = false) })
            }
        }
        SettingsDivider()
        SettingsSwitchRow(title = "Afficher la pastille « Passer »", subtitle = "Même quand le saut automatique est actif", checked = skipShowButton, onCheckedChange = viewModel::setSkipShowButton)
        SettingsDivider()
        SettingsActionRow(
            title = "Boutons de saut personnalisés",
            subtitle = if (skipButtons.isEmpty()) "Ajoutez « +85 s », « Opening », « Filler »…" else skipButtons.joinToString(" · ") { it.label },
            tag = "player_custom_skip_row",
            onClick = onOpenSkipDialog,
        )
        SettingsDivider()
        SettingsActionRow(title = "Vider le cache des segments", subtitle = "Force une nouvelle recherche au prochain épisode", onClick = { viewModel.clearSkipCache() })
    }
}

@Composable
private fun PlayerGestureSettingsPart(viewModel: SettingsViewModel) {
    val pinchZoom by viewModel.pinchZoom.collectAsStateWithLifecycle()
    val swapVb by viewModel.swapVolumeBrightness.collectAsStateWithLifecycle()
    val dtLeft by viewModel.doubleTapLeft.collectAsStateWithLifecycle()
    val dtCenter by viewModel.doubleTapCenter.collectAsStateWithLifecycle()
    val dtRight by viewModel.doubleTapRight.collectAsStateWithLifecycle()
    val holdAction by viewModel.longPressAction.collectAsStateWithLifecycle()
    val playerStats by viewModel.playerStats.collectAsStateWithLifecycle()
    val thick by viewModel.progressThickness.collectAsStateWithLifecycle()
    val rounded by viewModel.progressRounded.collectAsStateWithLifecycle()
    SettingsSectionTitle("Gestes, barre & statistiques")
    SettingsGlassCard {
        SettingsSwitchRow(title = "Pincer pour zoomer", subtitle = "Zoom 1×–3× au pincement", checked = pinchZoom, onCheckedChange = viewModel::setPinchZoom)
        SettingsDivider()
        SettingsSwitchRow(title = "Inverser volume et luminosité", subtitle = "Droite = luminosité, gauche = volume", checked = swapVb, onCheckedChange = viewModel::setSwapVolumeBrightness)
        SettingsDivider()
        GestureActionPicker(
            title = "Double appui à gauche",
            subtitle = "Zone gauche de l'écran, deux appuis rapides.",
            options = TapAction.entries.map { it.id to it.label },
            selected = dtLeft,
            tagPrefix = "gesture_dt_left",
            onSelect = viewModel::setDoubleTapLeft,
        )
        SettingsDivider()
        GestureActionPicker(
            title = "Double appui au centre",
            subtitle = "« Sauter » n'a pas de direction au centre : cette zone l'ignore.",
            options = TapAction.entries.map { it.id to it.label },
            selected = dtCenter,
            tagPrefix = "gesture_dt_center",
            onSelect = viewModel::setDoubleTapCenter,
        )
        SettingsDivider()
        GestureActionPicker(
            title = "Double appui à droite",
            subtitle = "Zone droite de l'écran, deux appuis rapides.",
            options = TapAction.entries.map { it.id to it.label },
            selected = dtRight,
            tagPrefix = "gesture_dt_right",
            onSelect = viewModel::setDoubleTapRight,
        )
        SettingsDivider()
        GestureActionPicker(
            title = "Appui long maintenu",
            subtitle = "Action déclenchée tant que le doigt reste posé.",
            options = HoldAction.entries.map { it.id to it.label },
            selected = holdAction,
            tagPrefix = "gesture_longpress",
            onSelect = viewModel::setLongPressAction,
        )
        SettingsDivider()
        SettingsSwitchRow(title = "Statistiques de lecture", subtitle = "Résolution, débit, codec, HDR, FPS et images perdues", checked = playerStats, onCheckedChange = viewModel::setPlayerStats)
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t("Barre de progression — style"), style = MaterialTheme.typography.bodyLarge)
            Text("Épaisseur : $thick dp", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(value = thick.toFloat(), onValueChange = { viewModel.setProgressThickness(it.toInt()) }, valueRange = 2f..14f, steps = 11)
        }
        SettingsSwitchRow(title = "Bouts arrondis", subtitle = "Extrémités arrondies sur la barre de lecture", checked = rounded, onCheckedChange = viewModel::setProgressRounded)
    }
}

/**
 * §gestes-lecteur : sélecteur d'action pour une zone d'appui. Les options sont
 * les actions réellement exécutées par le lecteur (voir `TapAction`/`HoldAction`).
 */
@Composable
private fun GestureActionPicker(
    title: String,
    subtitle: String,
    options: List<Pair<String, String>>,
    selected: String,
    tagPrefix: String,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(t(title), style = MaterialTheme.typography.bodyLarge)
        Text(t(subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (id, label) ->
                FilterChip(
                    selected = selected == id,
                    onClick = { onSelect(id) },
                    label = { Text(t(label), maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("${tagPrefix}_$id"),
                )
            }
        }
    }
}

@Composable
private fun PlayerAudioAndSubtitlesPart(viewModel: SettingsViewModel, state: SettingsUiState) {
    val audioCaps = remember { probeMedia3AudioCapabilities() }
    SettingsSectionTitle("Audio & qualité préférée")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Langue audio préférée"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Trie les serveurs. L'option Toutes garde chaque langue disponible."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioLanguageChoices.preferred.forEach { (key, label) ->
                    FilterChip(selected = state.preferredAudioLang == key, onClick = { viewModel.setPreferredAudioLang(key) }, label = { Text(t(label), maxLines = 1, softWrap = false) })
                }
            }
            SettingsDivider()
            Text(t("Qualité de lecture préférée"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto" to "Auto", "2160" to "4K", "1440" to "1440p", "1080" to "1080p", "720" to "720p", "480" to "480p", "360" to "360p").forEach { (key, label) ->
                    FilterChip(selected = state.preferredPlaybackQuality == key, onClick = { viewModel.setPreferredPlaybackQuality(key) }, label = { Text(t(label), maxLines = 1, softWrap = false) })
                }
            }
            SettingsDivider()
            Text(t("Compatibilité audio du moteur intégré (décodeurs plateforme)"), style = MaterialTheme.typography.bodyLarge)
            audioCaps.forEach { cap ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cap.label, style = MaterialTheme.typography.bodySmall)
                    Text(
                        when {
                            cap.hardwareAccelerated -> "Matériel"
                            cap.supported -> "Logiciel"
                            else -> "Non détecté"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (cap.supported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    SettingsSectionTitle("Sous-titres (dont doubles dialogue + signes) & Jimaku")
    SettingsGlassCard {
        ExperienceSettings(viewModel, "playback")
        SettingsDivider()
        UiSettingsSection(viewModel, state, "langues")
    }
    Spacer(Modifier.padding(bottom = 12.dp))
}
