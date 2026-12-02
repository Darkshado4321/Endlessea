package dev.endlesssea.app.iptv

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import dev.endlesssea.app.ui.player.PlayerActivity
import dev.endlesssea.app.ui.player.PlayerLaunchStore
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun IptvScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("endless_sea_prefs", android.content.Context.MODE_PRIVATE) }
    var address by remember { mutableStateOf("") }
    val initialStatus = t("Colle une liste M3U ou un flux HTTP / HLS. UDP n'est pas pris en charge.")
    var status by remember { mutableStateOf(initialStatus) }
    var channels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var channelFilter by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(prefs.getString("iptv_lists", "").orEmpty().lines().filter { it.isNotBlank() }) }

    val filteredChannels = remember(channels, channelFilter) {
        if (channelFilter.isBlank()) channels
        else channels.filter {
            it.name.contains(channelFilter, ignoreCase = true) ||
                it.group.contains(channelFilter, ignoreCase = true)
        }
    }

    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("iptv_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                }
                Icon(Icons.Filled.LiveTv, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    t("Listes IPTV"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text(t("Adresse M3U ou flux")) },
                            modifier = Modifier.fillMaxWidth().testTag("iptv_address_input"),
                            shape = RoundedCornerShape(16.dp),
                            minLines = 2,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        status = "Chargement…"
                                        val result = withContext(Dispatchers.IO) { loadPlaylist(address) }
                                        result.fold(
                                            onSuccess = {
                                                channels = it
                                                status = "${it.size} flux HTTP lisibles."
                                                if (IptvPlaylist.playable(address.trim()) && !address.trim().contains("\n")) {
                                                    val next = (listOf(address.trim()) + saved).distinct().take(12)
                                                    saved = next
                                                    prefs.edit().putString("iptv_lists", next.joinToString("\n")).apply()
                                                }
                                            },
                                            onFailure = { status = it.message ?: "Liste illisible." },
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("iptv_load_button"),
                            ) { Text(t("Charger")) }
                            OutlinedButton(
                                onClick = {
                                    channels = emptyList()
                                    channelFilter = ""
                                    status = "Liste effacée de l'écran. Les adresses enregistrées restent."
                                },
                                modifier = Modifier.testTag("iptv_clear_button"),
                            ) { Text(t("Vider")) }
                        }
                    }
                }
            }

            if (saved.isNotEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(t("Adresses enregistrées"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            saved.forEach { url ->
                                Text(
                                    url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth().clickable { address = url }.padding(vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (channels.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = channelFilter,
                        onValueChange = { channelFilter = it },
                        placeholder = { Text(t("Filtrer les chaînes")) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().testTag("iptv_channel_search"),
                    )
                }
            }

            items(filteredChannels, key = { it.url }) { channel ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth().clickable { playChannel(context, channel) },
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            if (channel.group.isNotBlank()) {
                                Text(channel.group, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = t("Lire"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun loadPlaylist(raw: String): Result<List<IptvChannel>> = runCatching {
    val text = raw.trim()
    if (text.isEmpty()) error("Colle une adresse ou le texte d'une liste.")
    if (text.startsWith("#EXTM3U", ignoreCase = true) || text.contains("\n")) {
        val parsed = IptvPlaylist.parse(text)
        if (parsed.isEmpty()) error("Aucun flux HTTP dans ce texte. Les adresses UDP sont ignorées.")
        return@runCatching parsed
    }
    if (!IptvPlaylist.playable(text)) error("Seuls les flux http et https sont acceptés.")
    val path = text.substringBefore('?').lowercase()
    if (path.endsWith(".m3u") || text.contains("m3u_plus", true) || text.contains("type=m3u", true)) {
        return@runCatching fetchM3u(text)
    }
    listOf(IptvChannel(name = "Flux", url = text))
}

private fun fetchM3u(url: String): List<IptvChannel> {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 15_000
    connection.readTimeout = 20_000
    connection.instanceFollowRedirects = true
    connection.setRequestProperty("User-Agent", "EndlessSea")
    connection.inputStream.bufferedReader().use { reader ->
        val parsed = IptvPlaylist.parse(reader.readText())
        if (parsed.isEmpty()) error("La liste ne contient aucun flux HTTP.")
        return parsed
    }
}

private fun playChannel(context: android.content.Context, channel: IptvChannel) {
    val hls = channel.url.contains(".m3u8", ignoreCase = true)
    PlayerLaunchStore.set(
        title = channel.name,
        mediaId = "iptv",
        episodeId = channel.url,
        links = listOf(
            VideoLink(
                url = channel.url,
                streamType = if (hls) StreamType.HLS else StreamType.DIRECT_FILE,
                quality = Quality.UNKNOWN,
                server = "IPTV",
            ),
        ),
        startIndex = 0,
    )
    dev.endlesssea.app.ui.player.PlayConfirm.request(channel.name) {
        context.startActivity(Intent(context, PlayerActivity::class.java))
    }
}
