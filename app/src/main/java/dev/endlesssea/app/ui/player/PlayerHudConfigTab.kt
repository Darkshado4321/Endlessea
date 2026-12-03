@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.di.PlayerControlTheme
import dev.endlesssea.app.ui.player.themes.SEEKBAR_STYLE_LABELS
import dev.endlesssea.app.ui.player.themes.fmtTime

@Composable
internal fun PlayerHudConfigTab(
    viewModel: PlayerViewModel,
    onOpenButtonCustomizer: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onOpenFraming: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenSkipEditor: () -> Unit,
    onOpenExternalPlayer: () -> Unit,
) {
    val extra = viewModel.extra
    val state by viewModel.uiState.collectAsState()
    val hudTheme by extra.playerControlTheme.collectAsState()
    val seekStyle by extra.seekbarStyle.collectAsState()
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
    val playerConf by extra.playerConfExtra.collectAsState()
    val inputConf by extra.inputConfExtra.collectAsState()
    val scriptsJson by extra.customScriptButtonsJson.collectAsState()

    val danmakuPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadDanmakuFromUri(uri)
    }

    var noteText by remember { mutableStateOf("") }
    var bookmarkLabel by remember { mutableStateOf("") }
    var scriptLabel by remember { mutableStateOf("") }
    var scriptCmd by remember { mutableStateOf("seek 85") }
    var confText by remember(playerConf) { mutableStateOf(playerConf) }
    var inputText by remember(inputConf) { mutableStateOf(inputConf) }

    val customScripts = remember(scriptsJson) { PlayerMediaHelpers.parseCustomScriptButtons(scriptsJson) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Apparence HUD du lecteur")
        ChipStrip(PlayerControlTheme.entries.map { it.id to it.label }, hudTheme, extra::setPlayerControlTheme)

        SectionLabel("8 Styles de barre de progression")
        ChipStrip(SEEKBAR_STYLE_LABELS.mapIndexed { idx, lbl -> idx.toString() to lbl }, seekStyle.toString(), {
            extra.setSeekbarStyle(it.toIntOrNull() ?: 0)
        })
        SliderRow("Épaisseur barre", progressThick.toFloat(), 2f..14f, "${progressThick} dp") {
            viewModel.setProgressThickness(it.toInt())
        }
        ToggleRow("HUD persistant", "Ne masque pas les contrôles automatiquement après 3 s", persistentHud, onChange = extra::setPersistentHud)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onOpenButtonCustomizer, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Personnaliser 36 boutons")
            }
            FilledTonalButton(onClick = onOpenFraming, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Cadrage & Rotation")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onOpenPlaylist, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Playlist (${state.playlist.size})")
            }
            FilledTonalButton(onClick = onOpenSkipEditor, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Sauts personnalisés")
            }
        }

        HorizontalDivider()
        SectionLabel("Boucle A–B, Image/Image, Miroir & Capture")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            TextButton(onClick = { viewModel.engine.clearAbLoop() }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("RAZ A–B")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { viewModel.engine.stepFrame(false) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("−1 image")
            }
            FilledTonalButton(onClick = { viewModel.engine.stepFrame(true) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("+1 image")
            }
            FilterChip(selected = mirrorH, onClick = { viewModel.engine.setMirrorHorizontal(!mirrorH) }, label = { Text("Miroir H") })
            FilterChip(selected = flipV, onClick = { viewModel.engine.setFlipVertical(!flipV) }, label = { Text("Miroir V") })
        }

        ChipStrip(listOf("png" to "PNG", "jpg" to "JPG", "webp" to "WEBP"), screenshotFmt, extra::setScreenshotFormat)
        Button(onClick = onCaptureScreenshot, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
            Text("Capturer l'image actuelle ($screenshotFmt)")
        }

        HorizontalDivider()
        SectionLabel("Signets vidéo (${bookmarks.size})")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = bookmarkLabel,
                onValueChange = { bookmarkLabel = it.take(40) },
                label = { Text("Libellé du signet") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(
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

        HorizontalDivider()
        SectionLabel("Danmaku (${danmakuList.size} commentaires)")
        ToggleRow("Activer Danmaku", "Commentaires temporels superposés à l'écran", danmakuOn, onChange = extra::setDanmakuEnabled)
        SliderRow("Opacité Danmaku", danmakuOpacity, 0.2f..1f, "${(danmakuOpacity * 100).toInt()} %") { extra.setDanmakuOpacity(it) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it.take(80) },
                label = { Text("Ajouter un Danmaku ici") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = { viewModel.addDanmakuNote(noteText); noteText = "" },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) { Text("Ajouter") }
        }
        TextButton(onClick = { danmakuPicker.launch(arrayOf("*/*")) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
            Text("Charger un fichier Danmaku (.xml / .json)")
        }

        HorizontalDivider()
        SectionLabel("Boutons & Scripts personnalisés")
        if (customScripts.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                customScripts.forEach { b ->
                    FilledTonalButton(onClick = { viewModel.executeScriptCommand(b.scriptCommand) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                        Text(b.label)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = scriptLabel, onValueChange = { scriptLabel = it }, label = { Text("Bouton") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = scriptCmd, onValueChange = { scriptCmd = it }, label = { Text("Commande (seek 85…)") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        TextButton(
            onClick = {
                if (scriptLabel.isNotBlank() && scriptCmd.isNotBlank()) {
                    val next = customScripts + CustomScriptButton("btn_${System.currentTimeMillis()}", scriptLabel.trim(), scriptCmd.trim())
                    extra.setCustomScriptButtonsJson(PlayerMediaHelpers.encodeCustomScriptButtons(next))
                    scriptLabel = ""
                }
            },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) { Text("Ajouter bouton script") }

        SectionLabel("Éditeur player.conf & input.conf")
        OutlinedTextField(
            value = confText,
            onValueChange = { confText = it },
            label = { Text("Directives player.conf personnalisées") },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = inputText,
            onValueChange = { inputText = it },
            label = { Text("Raccourcis input.conf personnalisés") },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = {
                extra.setPlayerConfExtra(confText)
                extra.setInputConfExtra(inputText)
                viewModel.showBriefToast("Configurations player.conf / input.conf enregistrées")
            }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Enregistrer configs")
            }
            TextButton(onClick = onOpenExternalPlayer, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Lecteur externe")
            }
        }

        HorizontalDivider()
        SectionLabel("Minuterie de veille")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Arrêt", 15 to "15'", 30 to "30'", 45 to "45'", 60 to "60'").forEach { (min, lbl) ->
                val sel = if (min == 0) state.sleepEndAt == null else state.sleepEndAt != null
                FilterChip(selected = sel, onClick = { viewModel.scheduleSleep(min) }, label = { Text(lbl, maxLines = 1, softWrap = false) })
            }
        }
    }
}
