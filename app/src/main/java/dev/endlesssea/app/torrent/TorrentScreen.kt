package dev.endlesssea.app.torrent

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import java.io.File

@Composable
fun TorrentScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(dev.endlesssea.app.PrefsFiles.FILE, android.content.Context.MODE_PRIVATE) }
    var acknowledged by remember { mutableStateOf(prefs.getBoolean("torrent_ack", false)) }
    var rights by remember { mutableStateOf(false) }
    var risks by remember { mutableStateOf(false) }
    var mobile by remember { mutableStateOf(false) }
    var magnet by remember { mutableStateOf("") }
    val state by TorrentHub.state.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val dest = File(context.cacheDir, "incoming.torrent")
        context.contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } }
        val hosts = runCatching { hostsOf(parseTorrent(dest.readBytes()).let { it.trackers + it.webSeeds }) }.getOrDefault(emptyList())
        Toast.makeText(context, if (hosts.isEmpty()) "Torrent sans tracker HTTP/UDP" else "Trackers : ${hosts.take(3).joinToString()}", Toast.LENGTH_LONG).show()
        TorrentService.start(context, null, dest.absolutePath, mobile)
    }

    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("torrent_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                }
                Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    t("Torrent personnel"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!acknowledged) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(t("Avant d'ajouter un torrent"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(t("N'ajoute que des fichiers que tu as le droit de copier. Un torrent peut contenir une œuvre protégée : EndlessSea ne cherche aucun catalogue et n'ajoute aucun site."), style = MaterialTheme.typography.bodyMedium)
                        Text(t("Un torrent peut aussi contenir un logiciel indésirable. Les fichiers qui ne sont pas des vidéos ne sont pas ouverts."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(t("Ton adresse IP est visible des pairs et des trackers. Ce n'est pas un mode anonyme. Le transfert consomme du disque, de la batterie et des données."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(rights, { rights = it }, modifier = Modifier.testTag("torrent_ack_rights"))
                            Text(t("Je ne télécharge que ce que j'ai le droit de copier"))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(risks, { risks = it }, modifier = Modifier.testTag("torrent_ack_risks"))
                            Text(t("Je connais les risques de fichiers, d'adresse IP et d'espace disque"))
                        }
                        Button(
                            onClick = {
                                prefs.edit().putBoolean("torrent_ack", true).apply()
                                acknowledged = true
                            },
                            enabled = rights && risks,
                            modifier = Modifier.fillMaxWidth().testTag("torrent_continue_button"),
                        ) { Text(t("Continuer")) }
                    }
                }
                return@Column
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        t("Colle un magnet ou importe un fichier .torrent que tu possèdes déjà. Rien n'est recherché pour toi."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = magnet,
                        onValueChange = { magnet = it },
                        modifier = Modifier.fillMaxWidth().testTag("torrent_magnet_input"),
                        label = { Text(t("Lien magnet")) },
                        shape = RoundedCornerShape(16.dp),
                        minLines = 2,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                runCatching { parseMagnet(magnet) }.onSuccess {
                                    TorrentService.start(context, magnet.trim(), null, mobile)
                                }.onFailure {
                                    Toast.makeText(context, it.message ?: "Magnet illisible", Toast.LENGTH_LONG).show()
                                }
                            },
                            enabled = magnet.startsWith("magnet:?"),
                            modifier = Modifier.weight(1f).testTag("torrent_magnet_button"),
                        ) { Text(t("Télécharger le magnet"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        OutlinedButton(
                            onClick = { picker.launch(arrayOf("*/*")) },
                            modifier = Modifier.testTag("torrent_file_button"),
                        ) { Text(t("Fichier .torrent")) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(mobile, { mobile = it }, modifier = Modifier.testTag("torrent_mobile_checkbox"))
                        Text(t("Autoriser hors Wi-Fi"))
                    }
                }
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.totalBytes > 0) {
                        LinearProgressIndicator(
                            progress = { state.doneBytes.toFloat() / state.totalBytes.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        state.error ?: "${state.phase}${if (state.peers > 0) " · ${state.peers} pairs" else ""}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    state.warnings.forEach {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.phase != "En attente") {
                        OutlinedButton(
                            onClick = { TorrentService.stop(context); TorrentHub.session?.cancel() },
                            modifier = Modifier.testTag("torrent_stop_button"),
                        ) { Text(t("Arrêter")) }
                    }
                }
            }

            state.videos.forEach { file ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth().clickable { playTorrentVideo(context, file) },
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(file.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Filled.PlayArrow, contentDescription = t("Lire"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

private fun playTorrentVideo(context: android.content.Context, file: File) {
    val link = VideoLink(file.toURI().toString(), StreamType.DIRECT_FILE, Quality.UNKNOWN, "Torrent")
    dev.endlesssea.app.ui.player.PlayerLaunchStore.resolver = null
    dev.endlesssea.app.ui.player.PlayerLaunchStore.set(file.name, null, file.toURI().toString(), listOf(link), 0)
    dev.endlesssea.app.ui.player.PlayConfirm.request(file.name) {
        context.startActivity(android.content.Intent(context, dev.endlesssea.app.ui.player.PlayerActivity::class.java))
    }
}
