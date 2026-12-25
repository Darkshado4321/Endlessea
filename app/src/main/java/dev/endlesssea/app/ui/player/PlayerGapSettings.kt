@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.player.DecoderMode
import dev.endlesssea.player.DiagnosticAction
import dev.endlesssea.player.DiagnosticInput
import dev.endlesssea.player.DiagnosticSeverity
import dev.endlesssea.player.PlayerContext
import dev.endlesssea.player.SkipSilenceMode
import dev.endlesssea.player.SubtitleEncodingChoice
import dev.endlesssea.player.contextProfileSettings
import dev.endlesssea.player.decoderSwitchNeedsConfirmation
import dev.endlesssea.player.decoderSwitchWarning
import dev.endlesssea.player.diagnosePlayback
import dev.endlesssea.player.skipSilenceExplanation
import dev.endlesssea.player.subtitleSpeedLabel
import kotlin.math.roundToInt

/**
 * Tranche 14-N — sections de réglages des écarts lecteur, appelées
 * depuis les onglets existants du hub. Chaque réglage exposé agit
 * réellement (Media3) ou dit pourquoi il est limité ; aucun réglage
 * du moteur avancé non branché n'est promis ici.
 */

@Composable
internal fun DecoderAndDiagnosticSection(
    viewModel: PlayerViewModel,
    onOpenQuality: () -> Unit,
) {
    val stats by viewModel.engineStats.collectAsState()
    val matchRefresh by PlayerUiPrefs.matchRefreshRate.collectAsState()
    val decoderBadge by PlayerUiPrefs.decoderBadge.collectAsState()
    var pendingSoftware by remember { mutableStateOf(false) }

    SectionLabel("Décodeur (Media3 réel)")
    Text(
        "En cours : ${stats.decoderLabel}" +
            if (stats.audioDecoderName.isNotBlank()) {
                " · audio ${stats.audioDecoderLabel}"
            } else {
                ""
            },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DecoderMode.entries.forEach { mode ->
            FilterChip(
                selected = stats.decoderMode == mode,
                onClick = {
                    if (mode == DecoderMode.SOFTWARE &&
                        decoderSwitchNeedsConfirmation(
                            mode, stats.width, stats.height,
                            stats.hdrMode != "SDR", stats.bitrate,
                        )
                    ) {
                        pendingSoftware = true
                    } else {
                        viewModel.setDecoderMode(mode)
                    }
                },
                label = { Text(mode.label, maxLines = 1) },
            )
        }
    }
    Text(
        "Logiciel = décodeurs logiciels du système (aucune extension " +
            "native embarquée). Le choix est mémorisé pour ce titre ; " +
            "un décodeur en échec est évité ensuite pour ce codec.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { viewModel.forgetDecoderModeForTitle() }) {
            Text("Oublier pour ce titre")
        }
        OutlinedButton(onClick = { viewModel.clearDecoderFailures() }) {
            Text("Effacer les échecs connus")
        }
    }
    ToggleRow(
        "Pastille décodeur",
        "Affiche le décodeur vivant sur la vidéo",
        decoderBadge,
        onChange = PlayerUiPrefs::setDecoderBadge,
    )
    ToggleRow(
        "Accorder la cadence d'écran",
        "Choisit le mode d'affichage multiple de la cadence vidéo " +
            "quand l'appareil le propose ; dit dans les statistiques",
        matchRefresh,
        onChange = PlayerUiPrefs::setMatchRefreshRate,
    )

    if (pendingSoftware) {
        AlertDialog(
            onDismissRequest = { pendingSoftware = false },
            title = { Text("Décodage logiciel ?") },
            text = {
                Text(
                    decoderSwitchWarning(
                        stats.width, stats.height, stats.hdrMode != "SDR",
                    ),
                )
            },
            confirmButton = {
                Button(onClick = {
                    pendingSoftware = false
                    viewModel.setDecoderMode(DecoderMode.SOFTWARE)
                }) { Text("Passer en logiciel") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSoftware = false }) { Text("Annuler") }
            },
        )
    }

    SectionLabel("Pourquoi ça rame / pourquoi c'est flou")
    val configuration = LocalConfiguration.current
    val findings = remember(stats, matchRefresh) {
        diagnosePlayback(
            DiagnosticInput(
                width = stats.width,
                height = stats.height,
                bitrateBps = stats.bitrate,
                bandwidthEstimateBps = stats.bandwidthEstimateBps,
                bufferedAheadMs = stats.bufferedMs,
                droppedFrames = stats.droppedFrames,
                playbackStateBuffering = stats.playbackState == 2,
                decoderName = stats.decoderName,
                decoderMode = stats.decoderMode,
                hdrSource = stats.hdrMode,
                gpuEffectsActive = stats.gpuEffectsActive,
                upscaleHeight = stats.upscaleHeight,
                frameRate = stats.frameRate,
                displayRefreshHz = stats.displayRefreshHz,
                adaptiveBitrateEnabled = viewModel.adaptiveBitrateEnabled.value,
                speed = stats.speed,
                engineFallbackNotice = stats.engineFallbackNotice,
                displayWidthPx = configuration.screenWidthDp * 3,
            ),
        )
    }
    findings.forEach { finding ->
        Surface(
            color = when (finding.severity) {
                DiagnosticSeverity.PROBLEM -> MaterialTheme.colorScheme.errorContainer
                DiagnosticSeverity.WARNING -> MaterialTheme.colorScheme.secondaryContainer
                DiagnosticSeverity.INFO -> MaterialTheme.colorScheme.surfaceVariant
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(finding.title, style = MaterialTheme.typography.titleSmall)
                Text(finding.explanation, style = MaterialTheme.typography.bodySmall)
                if (finding.action != DiagnosticAction.NONE &&
                    finding.actionLabel.isNotBlank()
                ) {
                    Button(onClick = {
                        if (finding.action == DiagnosticAction.OPEN_QUALITY) {
                            onOpenQuality()
                        } else {
                            viewModel.applyDiagnosticAction(finding.action)
                        }
                    }) { Text(finding.actionLabel) }
                }
            }
        }
    }
}

@Composable
internal fun AudioGapSection(viewModel: PlayerViewModel) {
    val mode by PlayerUiPrefs.skipSilenceMode.collectAsState()
    val gapSec by PlayerUiPrefs.skipSilenceMinGapSec.collectAsState()
    val ignoreSdh by PlayerUiPrefs.skipSilenceIgnoreSdh.collectAsState()
    val boostCap by PlayerUiPrefs.boostCapPercent.collectAsState()
    val userPresets by viewModel.extra.eqUserPresets.collectAsState()
    var presetName by remember { mutableStateOf("") }
    var visibleUserPresets by remember(userPresets.size) {
        mutableStateOf(minOf(8, userPresets.size))
    }
    val orderedUserPresets = userPresets.asReversed()

    SectionLabel("Passer les silences (opt-in)")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SkipSilenceMode.entries.forEach { entry ->
            FilterChip(
                selected = mode == entry.id,
                onClick = { PlayerUiPrefs.setSkipSilenceMode(entry.id) },
                label = { Text(entry.label, maxLines = 1) },
            )
        }
    }
    Text(
        skipSilenceExplanation(PlayerUiPrefs.skipSilenceConfig()),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (mode == SkipSilenceMode.CUE_GAPS.id) {
        SliderRow(
            "Trou minimal entre répliques",
            gapSec.toFloat(),
            1f..15f,
            "$gapSec s",
        ) { PlayerUiPrefs.setSkipSilenceMinGapSec(it.roundToInt()) }
        ToggleRow(
            "Ignorer les pistes malentendantes",
            "Les descriptions sonores sont du contenu, pas du silence",
            ignoreSdh,
            onChange = PlayerUiPrefs::setSkipSilenceIgnoreSdh,
        )
    }

    SectionLabel("Plafond de boost volume")
    SliderRow(
        "Boost maximal autorisé",
        boostCap.toFloat(),
        100f..200f,
        "$boostCap %",
    ) { viewModel.setBoostCapPercent(it.roundToInt()) }

    SectionLabel("Mes presets d'égaliseur")
    if (userPresets.isEmpty()) {
        Text(
            "Réglez les bandes ci-dessus, nommez le preset, il sera " +
                "conservé ici (téléphone et TV).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    orderedUserPresets.take(visibleUserPresets).forEach { preset ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = false,
                onClick = { viewModel.extra.applyEqUserPreset(preset.name) },
                label = { Text(preset.name, maxLines = 1) },
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = { viewModel.extra.deleteEqUserPreset(preset.name) }) {
                Text("Supprimer")
            }
        }
    }
    if (visibleUserPresets < orderedUserPresets.size) {
        TextButton(
            onClick = {
                visibleUserPresets = (visibleUserPresets + 8)
                    .coerceAtMost(orderedUserPresets.size)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(t("Afficher la suite") +
                " (${orderedUserPresets.size - visibleUserPresets})")
        }
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = presetName,
            onValueChange = { presetName = it.take(40) },
            label = { Text("Nom du preset") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = {
                if (presetName.isNotBlank()) {
                    viewModel.extra.saveEqUserPreset(presetName)
                    presetName = ""
                }
            },
        ) { Text("Enregistrer") }
    }
}

@Composable
internal fun GestureSubtitleSection(viewModel: PlayerViewModel) {
    val seekSens by PlayerUiPrefs.seekSensitivity.collectAsState()
    val volumeSens by PlayerUiPrefs.volumeSensitivity.collectAsState()
    val brightnessSens by PlayerUiPrefs.brightnessSensitivity.collectAsState()
    val cancelSeek by PlayerUiPrefs.cancelSeekOnRelease.collectAsState()
    val precise by PlayerUiPrefs.preciseDoubleTapSeek.collectAsState()
    val chapterTap by PlayerUiPrefs.doubleTapChapter.collectAsState()
    val fourFinger by PlayerUiPrefs.fourFingerMore.collectAsState()
    val holdSlide by PlayerUiPrefs.longPressSlideSpeed.collectAsState()
    val subSpeed by PlayerUiPrefs.subtitleSpeed.collectAsState()
    val subEncoding by PlayerUiPrefs.subtitleEncoding.collectAsState()
    val subDrag by PlayerUiPrefs.subtitleDragEnabled.collectAsState()
    val subScaleMult by PlayerUiPrefs.subtitleScaleMultiplier.collectAsState()
    val subBottom by PlayerUiPrefs.subtitleBottomOverride.collectAsState()

    SectionLabel("Gestes fins")
    SliderRow("Sensibilité du seek", seekSens, 0.25f..3f, "×${trim(seekSens)}") {
        PlayerUiPrefs.setSeekSensitivity(it)
    }
    SliderRow("Sensibilité du volume", volumeSens, 0.25f..3f, "×${trim(volumeSens)}") {
        PlayerUiPrefs.setVolumeSensitivity(it)
    }
    SliderRow(
        "Sensibilité de la luminosité",
        brightnessSens,
        0.25f..3f,
        "×${trim(brightnessSens)}",
    ) { PlayerUiPrefs.setBrightnessSensitivity(it) }
    ToggleRow(
        "Annuler le seek au relâcher",
        "Pendant un seek gestuel, glisser vers le haut puis relâcher annule",
        cancelSeek,
        onChange = PlayerUiPrefs::setCancelSeekOnRelease,
    )
    ToggleRow(
        "Double-appui précis",
        "Petit pas de 2 s au lieu du saut normal",
        precise,
        onChange = PlayerUiPrefs::setPreciseDoubleTapSeek,
    )
    ToggleRow(
        "Double-appui = chapitre voisin",
        "Gauche/droite saute au chapitre précédent/suivant quand il y en a",
        chapterTap,
        onChange = PlayerUiPrefs::setDoubleTapChapter,
    )
    ToggleRow(
        "Glisser pendant l'appui long",
        "Ajuste la vitesse ; glisser jusqu'au bord haut la verrouille",
        holdSlide,
        onChange = PlayerUiPrefs::setLongPressSlideSpeed,
    )
    ToggleRow(
        "Quatre doigts = feuille « plus »",
        "Posez quatre doigts pour ouvrir les réglages du lecteur",
        fourFinger,
        onChange = PlayerUiPrefs::setFourFingerMore,
    )

    SectionLabel("Sous-titres atelier")
    Text(
        "Vitesse et encodage agissent sur les pistes externes et le " +
            "second sous-titre. Une piste embarquée dans la vidéo est " +
            "décodée par Media3 : sa vitesse ne peut pas être changée ici.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SliderRow(
        "Vitesse propre des sous-titres",
        subSpeed,
        dev.endlesssea.player.MIN_SUBTITLE_SPEED..dev.endlesssea.player.MAX_SUBTITLE_SPEED,
        subtitleSpeedLabel(subSpeed),
    ) { PlayerUiPrefs.setSubtitleSpeed(it) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { PlayerUiPrefs.setSubtitleSpeed(1f) }) {
            Text("Vitesse normale")
        }
    }
    Text(
        "Encodage du fichier de sous-titres",
        style = MaterialTheme.typography.labelMedium,
    )
    ChipStrip(
        SubtitleEncodingChoice.entries.map { it.id to it.label },
        subEncoding,
        PlayerUiPrefs::setSubtitleEncoding,
    )
    ToggleRow(
        "Déplacer les sous-titres au doigt",
        "Glisser verticalement sur les sous-titres change leur hauteur, " +
            "pincer change leur taille",
        subDrag,
        onChange = PlayerUiPrefs::setSubtitleDragEnabled,
    )
    SliderRow(
        "Taille des sous-titres (multiplicateur)",
        subScaleMult,
        0.6f..2.2f,
        "×${trim(subScaleMult)}",
    ) { PlayerUiPrefs.setSubtitleScaleMultiplier(it) }
    SliderRow(
        "Hauteur des sous-titres",
        if (subBottom >= 0f) subBottom else 0.10f,
        0f..0.5f,
        if (subBottom >= 0f) "${(subBottom * 100).roundToInt()} % depuis le bas"
        else "position réglée globale",
    ) { PlayerUiPrefs.setSubtitleBottomOverride(it) }
    OutlinedButton(onClick = { PlayerUiPrefs.resetSubtitlePlacement() }) {
        Text("Réinitialiser position et taille")
    }
}

@Composable
internal fun PipCaptureLayoutContextSection(viewModel: PlayerViewModel) {
    val pipHome by PlayerUiPrefs.pipAutoHome.collectAsState()
    val pipBack by PlayerUiPrefs.pipAutoBack.collectAsState()
    val pipSpeed by PlayerUiPrefs.pipSpeedAction.collectAsState()
    val pipNext by PlayerUiPrefs.pipNextAction.collectAsState()
    val captureSubs by PlayerUiPrefs.captureWithSubtitles.collectAsState()
    val captureTemplate by PlayerUiPrefs.captureTemplate.collectAsState()
    val activeContext by PlayerUiPrefs.activeContext.collectAsState()
    val clipboard = LocalClipboardManager.current
    var previewContext by remember { mutableStateOf<PlayerContext?>(null) }
    var previewPreset by remember { mutableStateOf<PlayerHudPreset?>(null) }
    var importText by remember { mutableStateOf("") }
    var importMessage by remember { mutableStateOf("") }

    SectionLabel("Image dans l'image (PiP)")
    ToggleRow(
        "PiP automatique au retour accueil",
        "La vidéo continue en fenêtre flottante quand vous quittez l'app",
        pipHome,
        onChange = PlayerUiPrefs::setPipAutoHome,
    )
    ToggleRow(
        "PiP automatique en navigation arrière",
        "Depuis le mini-lecteur, le retour passe en fenêtre flottante",
        pipBack,
        onChange = PlayerUiPrefs::setPipAutoBack,
    )
    ToggleRow(
        "Action PiP vitesse",
        "Bouton dans la fenêtre flottante : 1 → 1,25 → 1,5 → 2",
        pipSpeed,
        onChange = PlayerUiPrefs::setPipSpeedAction,
    )
    ToggleRow(
        "Action PiP épisode suivant",
        "Bouton dans la fenêtre flottante pour enchaîner",
        pipNext,
        onChange = PlayerUiPrefs::setPipNextAction,
    )

    SectionLabel("Capture d'image")
    ToggleRow(
        "Capture avec les sous-titres",
        "La réplique courante est dessinée sur l'image, avec une note " +
            "locale (titre, chapitre, horodatage)",
        captureSubs,
        onChange = PlayerUiPrefs::setCaptureWithSubtitles,
    )
    OutlinedTextField(
        value = captureTemplate,
        onValueChange = { PlayerUiPrefs.setCaptureTemplate(it) },
        label = { Text("Modèle de nom ({titre} {temps} {date})") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    SectionLabel("Profil par contexte")
    Text(
        "Un geste applique un paquet cohérent de réglages, avec aperçu " +
            "avant. Chaque valeur reste modifiable ensuite.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    PlayerContext.entries.forEach { context ->
        FilterChip(
            selected = activeContext == context.id,
            onClick = { previewContext = context },
            label = { Text(context.label, maxLines = 1) },
            modifier = Modifier.padding(vertical = 2.dp),
        )
    }

    SectionLabel("Dispositions du lecteur (partageables)")
    Text(
        "Disposition = donnée : habillage, dock, sous-titres et gestes. " +
            "Export sans secret ni URL, aperçu avant application.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    PlayerHudPreset.BUILT_INS
        .filter { it.name.startsWith("Disposition") }
        .forEach { preset ->
            FilterChip(
                selected = false,
                onClick = { previewPreset = preset },
                label = { Text(preset.name, maxLines = 1) },
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            val preset = viewModel.currentHudPreset("Ma disposition")
            clipboard.setText(AnnotatedString(preset.exportJson()))
            viewModel.showBriefToast("Disposition copiée (sans secret)", 1_800L)
        }) { Text("Exporter ma disposition") }
    }
    OutlinedTextField(
        value = importText,
        onValueChange = { importText = it.take(20_000) },
        label = { Text("Coller une disposition exportée") },
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
        maxLines = 4,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            val (preset, errors) = PlayerHudPreset.importJson(importText)
            if (preset != null) {
                previewPreset = preset
                importMessage = ""
            } else {
                importMessage = errors.firstOrNull() ?: "Disposition illisible"
            }
        }) { Text("Prévisualiser l'import") }
    }
    if (importMessage.isNotBlank()) {
        Text(
            importMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }

    previewContext?.let { context ->
        val settings = contextProfileSettings(context)
        AlertDialog(
            onDismissRequest = { previewContext = null },
            title = { Text(context.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(context.description)
                    settings.previewLines().forEach { line -> Text("• $line") }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.applyContextProfile(context)
                    previewContext = null
                }) { Text("Appliquer") }
            },
            dismissButton = {
                TextButton(onClick = { previewContext = null }) { Text("Annuler") }
            },
        )
    }
    previewPreset?.let { preset ->
        AlertDialog(
            onDismissRequest = { previewPreset = null },
            title = { Text(preset.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    preset.previewLines().forEach { line -> Text("• $line") }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.applyHudPreset(preset)
                    previewPreset = null
                }) { Text("Appliquer") }
            },
            dismissButton = {
                TextButton(onClick = { previewPreset = null }) { Text("Annuler") }
            },
        )
    }
}

private fun trim(value: Float): String =
    if (value == value.toInt().toFloat()) {
        value.toInt().toString()
    } else {
        "%.2f".format(java.util.Locale.FRANCE, value).trimEnd('0').trimEnd(',')
    }

/**
 * Tranche 15-D — file, audio seul, direct, réparation et pistes
 * recommandées. Chaque contrôle agit immédiatement et dit son effet ;
 * l'aperçu audio seul montre l'état réel, pas une maquette.
 */
@Composable
internal fun Player15Section(viewModel: PlayerViewModel) {
    val stats by viewModel.engineStats.collectAsState()
    val shuffle by PlayerUiPrefs.queueShuffle.collectAsState()
    val repeatAll by PlayerUiPrefs.queueRepeatAll.collectAsState()
    val audioOnly by PlayerUiPrefs.audioOnly.collectAsState()
    val notice by viewModel.engine.subtitleNotice.collectAsState()
    val profile = remember(viewModel.uiState.collectAsState().value.title) {
        viewModel.suggestedContentProfile()
    }

    SectionLabel("File de lecture")
    ToggleRow(
        "Ordre aléatoire",
        "Chaque élément une fois, sans répétition, puis fin ou boucle",
        shuffle,
        onChange = viewModel::setQueueShuffle,
    )
    ToggleRow(
        "Boucler la file",
        "Après le dernier élément, repartir au premier",
        repeatAll,
        onChange = viewModel::setQueueRepeatAll,
    )

    SectionLabel("Audio seul et direct")
    // Aperçu fidèle : même état que le moteur (pastille + libellé).
    Surface(
        color = if (audioOnly) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (audioOnly) "● Audio seul actif" else "○ Vidéo active",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                if (audioOnly) {
                    "Piste vidéo désactivée dans le moteur : données et " +
                        "batterie économisées, audio et sous-titres gardés."
                } else {
                    "Activez pour couper la vidéo sans perdre l'audio " +
                        "ni les sous-titres."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (stats.isLive) {
                Text(
                    stats.liveLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
    ToggleRow(
        "Audio seul",
        "Coupe la piste vidéo dans le moteur, réversible sans recharger",
        audioOnly,
        onChange = viewModel::setAudioOnly,
    )
    if (stats.isLive) {
        OutlinedButton(onClick = viewModel::seekToLiveEdge) {
            Text("Revenir au direct (${stats.liveLabel})")
        }
    } else {
        Text(
            "Direct : ce flux n'est pas un direct, aucun retard à rattraper.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    SectionLabel("Sous-titres : formats et réparation")
    Text(
        "Fichiers locaux acceptés : srt, vtt, ass, ssa, ttml, sbv, smi, " +
            "sub (MicroDVD/SubViewer), mpl, lrc. Les formats hérités sont " +
            "convertis et réparés en SRT lisible, en local.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = viewModel::repairExternalSubtitle) {
            Text("Réparer les répliques")
        }
        OutlinedButton(onClick = viewModel::applyRecommendedTracks) {
            Text("Pistes recommandées")
        }
    }
    if (notice.isNotBlank()) {
        Text(
            notice,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    Text(
        "Profil détecté pour ce titre : ${profile.label} " +
            "(égaliseur ${profile.defaultEqPreset.label}). Suggestion " +
            "seulement, rien n'est appliqué sans votre geste.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = viewModel::applySuggestedContentProfile) {
        Text("Appliquer le profil ${profile.label}")
    }
}
