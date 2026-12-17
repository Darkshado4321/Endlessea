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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.player.PlayerActivity
import dev.endlesssea.app.ui.player.PlayerLaunchStore
import dev.endlesssea.core.net.HttpClients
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
    val httpClient = remember { HttpClients.baseBuilder().build() }
    var modeIndex by remember { mutableIntStateOf(0) } // 0 = M3U/Flux, 1 = Xtream Codes
    var address by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf(prefs.getString("iptv_epg_url", "").orEmpty()) }
    var xtreamServer by remember { mutableStateOf(prefs.getString("iptv_xtream_server", "").orEmpty()) }
    var xtreamUser by remember { mutableStateOf(prefs.getString("iptv_xtream_user", "").orEmpty()) }
    var xtreamPass by remember { mutableStateOf("") }

    val initialStatus = t("Colle une liste M3U, un flux HTTP / HLS / UDP / RTP / RTSP ou connecte un compte Xtream.")
    var status by remember { mutableStateOf(initialStatus) }
    var channels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var epgMap by remember { mutableStateOf<Map<String, List<EpgProgram>>>(emptyMap()) }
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
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("iptv_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                }
                Icon(Icons.Filled.LiveTv, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    t("Listes IPTV & EPG"),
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
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth().testTag("iptv_mode_row"),
                ) {
                    SegmentedButton(
                        selected = modeIndex == 0,
                        onClick = { modeIndex = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("iptv_tab_m3u"),
                        label = { Text(t("M3U & Flux"), maxLines = 1) },
                    )
                    SegmentedButton(
                        selected = modeIndex == 1,
                        onClick = { modeIndex = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("iptv_tab_xtream"),
                        label = { Text("Xtream Codes", maxLines = 1) },
                    )
                }
            }

            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (modeIndex == 0) {
                            OutlinedTextField(
                                value = address,
                                onValueChange = { address = it },
                                label = { Text(t("Adresse M3U ou flux (HTTP, UDP, RTP, RTSP)")) },
                                modifier = Modifier.fillMaxWidth().testTag("iptv_address_input"),
                                shape = RoundedCornerShape(16.dp),
                                minLines = 2,
                            )
                            OutlinedTextField(
                                value = epgUrl,
                                onValueChange = { epgUrl = it },
                                label = { Text(t("Guide TV XMLTV / EPG (optionnel)")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("iptv_epg_input"),
                                shape = RoundedCornerShape(16.dp),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            status = "Chargement…"
                                            val result = withContext(Dispatchers.IO) { loadPlaylistWithEpg(address, epgUrl) }
                                            result.fold(
                                                onSuccess = { loaded ->
                                                    channels = loaded.channels
                                                    epgMap = loaded.epg
                                                    if (loaded.detectedEpgUrl != null && epgUrl.isBlank()) {
                                                        epgUrl = loaded.detectedEpgUrl
                                                    }
                                                    if (epgUrl.isNotBlank()) {
                                                        prefs.edit().putString("iptv_epg_url", epgUrl.trim()).apply()
                                                    }
                                                    status = "${loaded.channels.size} chaînes chargées" +
                                                        if (loaded.epg.isNotEmpty()) " · EPG (${loaded.epg.size} chaînes)" else ""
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
                                        epgMap = emptyMap()
                                        channelFilter = ""
                                        status = "Liste effacée de l'écran. Les adresses enregistrées restent."
                                    },
                                    modifier = Modifier.testTag("iptv_clear_button"),
                                ) { Text(t("Vider")) }
                            }
                        } else {
                            OutlinedTextField(
                                value = xtreamServer,
                                onValueChange = { xtreamServer = it },
                                label = { Text(t("Serveur Xtream (https://...)")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("iptv_xtream_server"),
                                shape = RoundedCornerShape(16.dp),
                            )
                            OutlinedTextField(
                                value = xtreamUser,
                                onValueChange = { xtreamUser = it },
                                label = { Text(t("Nom d'utilisateur")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("iptv_xtream_user"),
                                shape = RoundedCornerShape(16.dp),
                            )
                            OutlinedTextField(
                                value = xtreamPass,
                                onValueChange = { xtreamPass = it },
                                label = { Text(t("Mot de passe")) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth().testTag("iptv_xtream_pass"),
                                shape = RoundedCornerShape(16.dp),
                            )
                            Button(
                                onClick = {
                                    scope.launch {
                                        status = "Connexion Xtream…"
                                        prefs.edit()
                                            .putString("iptv_xtream_server", xtreamServer.trim())
                                            .putString("iptv_xtream_user", xtreamUser.trim())
                                            .apply()
                                        val res = withContext(Dispatchers.IO) {
                                            XtreamCodesClient.fetchLiveChannels(
                                                httpClient,
                                                XtreamCredentials(xtreamServer.trim(), xtreamUser.trim(), xtreamPass),
                                            )
                                        }
                                        res.fold(
                                            onSuccess = { list ->
                                                channels = list
                                                if (epgUrl.isBlank() && xtreamServer.isNotBlank() && xtreamUser.isNotBlank() && xtreamPass.isNotBlank()) {
                                                    val autoEpg = "${xtreamServer.trim().trimEnd('/')}/xmltv.php?username=${xtreamUser.trim()}&password=$xtreamPass"
                                                    epgMap = withContext(Dispatchers.IO) { loadXmltv(autoEpg) }
                                                }
                                                status = "${list.size} chaînes Xtream chargées."
                                            },
                                            onFailure = { err ->
                                                status = err.message ?: "Connexion Xtream échouée."
                                            },
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("iptv_xtream_connect"),
                            ) { Text(t("Charger le bouquet Xtream")) }
                        }
                    }
                }
            }

            if (saved.isNotEmpty() && modeIndex == 0) {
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

            items(filteredChannels, key = { "${it.name}|${it.url}" }) { channel ->
                val epgNowNext = remember(epgMap, channel) { XmltvParser.currentAndNext(epgMap, channel) }
                GlassCard(
                    modifier = Modifier.fillMaxWidth().clickable { playChannel(context, channel) },
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (channel.logoUrl.isNotBlank()) {
                            AsyncImage(
                                model = channel.logoUrl,
                                contentDescription = channel.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    channel.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Text(
                                        IptvPlaylist.protocolTag(channel.url),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            if (channel.group.isNotBlank()) {
                                Text(channel.group, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            epgNowNext.current?.let { prog ->
                                Text(
                                    "▶ ${prog.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            epgNowNext.next?.let { next ->
                                Text(
                                    "${t("À suivre")} : ${next.title}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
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

private data class LoadedPlaylist(
    val channels: List<IptvChannel>,
    val epg: Map<String, List<EpgProgram>>,
    val detectedEpgUrl: String?,
)

private fun loadPlaylistWithEpg(raw: String, manualEpgUrl: String): Result<LoadedPlaylist> = runCatching {
    val text = raw.trim()
    if (text.isEmpty()) error("Colle une adresse ou le texte d'une liste.")
    var autoEpg: String? = null
    val parsedChannels = if (text.startsWith("#EXTM3U", ignoreCase = true) || text.contains("\n")) {
        autoEpg = IptvPlaylist.extractEpgUrl(text)
        val parsed = IptvPlaylist.parse(text)
        if (parsed.isEmpty()) error("Aucun flux lisible dans cette liste.")
        parsed
    } else {
        if (!IptvPlaylist.playable(text)) error("Protocole non pris en charge (utilisez HTTP, HTTPS, UDP, RTP ou RTSP).")
        val path = text.substringBefore('?').lowercase()
        if (path.endsWith(".m3u") || path.endsWith(".m3u8") && text.contains("type=m3u", true) ||
            text.contains("m3u_plus", true) || text.contains("type=m3u", true)
        ) {
            val m3uBody = fetchText(text)
            autoEpg = IptvPlaylist.extractEpgUrl(m3uBody)
            val parsed = IptvPlaylist.parse(m3uBody)
            if (parsed.isEmpty()) error("La liste ne contient aucun flux lisible.")
            parsed
        } else {
            listOf(IptvChannel(name = "Flux", url = text))
        }
    }
    val effectiveEpg = manualEpgUrl.trim().takeIf { it.startsWith("http", true) } ?: autoEpg
    val epg = if (!effectiveEpg.isNullOrBlank()) loadXmltv(effectiveEpg) else emptyMap()
    LoadedPlaylist(parsedChannels, epg, autoEpg)
}

private fun loadXmltv(url: String): Map<String, List<EpgProgram>> = runCatching {
    val xml = fetchText(url)
    XmltvParser.parse(xml)
}.getOrDefault(emptyMap())

private fun fetchText(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 15_000
    connection.readTimeout = 25_000
    connection.instanceFollowRedirects = true
    connection.setRequestProperty("User-Agent", "EndlessSea")
    return connection.inputStream.bufferedReader().use { it.readText() }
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
                server = "IPTV (${IptvPlaylist.protocolTag(channel.url)})",
            ),
        ),
        startIndex = 0,
    )
    dev.endlesssea.app.ui.player.PlayConfirm.request(channel.name) {
        context.startActivity(Intent(context, PlayerActivity::class.java))
    }
}
