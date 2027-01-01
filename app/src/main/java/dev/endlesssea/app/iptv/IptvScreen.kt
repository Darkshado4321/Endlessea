package dev.endlesssea.app.iptv

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import dev.endlesssea.core.net.readBoundedText
import dev.endlesssea.core.diag.DiagnosticRedactor
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsButtonState
import dev.endlesssea.app.ui.components.EsChipAction
import dev.endlesssea.app.ui.components.EsFeedbackHost
import dev.endlesssea.app.ui.components.EsFeedbackKind
import dev.endlesssea.app.ui.components.EsIconButton
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.components.rememberEsFeedbackController
import dev.endlesssea.app.ui.downloads.DownloadsUi15Logic
import dev.endlesssea.app.ui.downloads.ExternalDownloadChoiceSheet
import dev.endlesssea.app.ui.downloads.ExternalDownloadRequest
import androidx.hilt.navigation.compose.hiltViewModel
import dev.endlesssea.app.ui.player.PlayerActivity
import dev.endlesssea.app.ui.player.PlayerLaunchStore
import dev.endlesssea.core.net.HttpClients
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import dev.endlesssea.core.util.DateFormats

@Composable
fun IptvScreen(onBack: () -> Unit, downloadViewModel: IptvDownloadViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(dev.endlesssea.app.PrefsFiles.FILE, android.content.Context.MODE_PRIVATE) }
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
    var loading by remember { mutableStateOf(false) }
    var loadGeneration by remember { mutableIntStateOf(0) }
    var expandedKey by remember { mutableStateOf<String?>(null) }
    // §tranche15-B : favoris (empreintes d'URL, jamais les URL), groupe, extérieur.
    var favorites by remember {
        mutableStateOf(
            prefs.getString("iptv_favorites", "").orEmpty()
                .split(",").filter { it.isNotBlank() }.toSet(),
        )
    }
    var favoritesOnly by remember { mutableStateOf(false) }
    var groupFilter by remember { mutableStateOf<String?>(null) }
    var externalChannel by remember { mutableStateOf<IptvChannel?>(null) }
    val feedback = rememberEsFeedbackController()
    // Horloge now/next : avant, le programme affiché ne changeait jamais
    // tant que l'écran restait ouvert.
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            nowMs = now
            delay(60_000L - (now % 60_000L) + 250L)
        }
    }
    var saved by remember { mutableStateOf(prefs.getString("iptv_lists", "").orEmpty().lines().filter { it.isNotBlank() }) }

    val filteredChannels = remember(channels, channelFilter, favorites, favoritesOnly, groupFilter) {
        channels.filter { channel ->
            (channelFilter.isBlank() ||
                DownloadsUi15Logic.fold(channel.name).contains(DownloadsUi15Logic.fold(channelFilter)) ||
                DownloadsUi15Logic.fold(channel.group).contains(DownloadsUi15Logic.fold(channelFilter))) &&
                (!favoritesOnly || DownloadsUi15Logic.channelKey(channel.url) in favorites) &&
                (groupFilter == null || channel.group == groupFilter)
        }
    }
    val channelGroups = remember(channels) {
        DownloadsUi15Logic.channelGroups(channels.map { it.group })
    }

    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                EsIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = t("Retour"),
                    onClick = onBack,
                    modifier = Modifier.testTag("iptv_back_button"),
                )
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
                                EsButton(
                                    label = t(if (loading) "Chargement…" else "Charger la liste"),
                                    state = if (loading) EsButtonState.Loading else EsButtonState.Normal,
                                    loadingLabel = t("Chargement…"),
                                    enabled = !loading && address.isNotBlank(),
                                    disabledReason = when {
                                        loading -> null
                                        address.isBlank() -> t("Colle d'abord une adresse ou une liste")
                                        else -> null
                                    },
                                    role = EsButtonRole.Primary,
                                    onClick = {
                                        val generation = ++loadGeneration
                                        loading = true
                                        scope.launch {
                                            status = "Chargement…"
                                            val result = withContext(Dispatchers.IO) { loadPlaylistWithEpg(address, epgUrl) }
                                            // Un résultat périmé (nouveau chargement
                                            // lancé entre-temps) ne doit pas écraser l'écran.
                                            if (generation != loadGeneration) return@launch
                                            loading = false
                                            result.fold(
                                                onSuccess = { loaded ->
                                                    channels = loaded.channels
                                                    epgMap = loaded.epg
                                                    if (loaded.detectedEpgUrl != null && epgUrl.isBlank()) {
                                                        epgUrl = loaded.detectedEpgUrl
                                                    }
                                                    // Une URL EPG portant un mot de passe
                                                    // n'est pas persistée en clair.
                                                    if (epgUrl.isNotBlank() && !DiagnosticRedactor.urlCarriesSecret(epgUrl)) {
                                                        prefs.edit().putString("iptv_epg_url", epgUrl.trim()).apply()
                                                    }
                                                    status = "${loaded.channels.size} chaînes chargées" +
                                                        if (loaded.epg.isNotEmpty()) " · EPG (${loaded.epg.size} chaînes)" else "" +
                                                        (loaded.epgError?.let { " · $it" } ?: "")
                                                    if (IptvPlaylist.playable(address.trim()) && !address.trim().contains("\n")) {
                                                        val next = (listOf(address.trim()) + saved).distinct().take(12)
                                                        saved = next
                                                        prefs.edit().putString("iptv_lists", next.joinToString("\n")).apply()
                                                    }
                                                },
                                                onFailure = { status = DiagnosticRedactor.redactMessage(it.message).ifBlank { "Liste illisible." } },
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("iptv_load_button"),
                                )
                                EsButton(
                                    label = t("Vider l'écran"),
                                    enabled = channels.isNotEmpty() && !loading,
                                    disabledReason = if (channels.isEmpty()) {
                                        t("Aucune chaîne chargée")
                                    } else {
                                        null
                                    },
                                    role = EsButtonRole.Secondary,
                                    onClick = {
                                        channels = emptyList()
                                        epgMap = emptyMap()
                                        channelFilter = ""
                                        status = "Liste effacée de l'écran. Les adresses enregistrées restent."
                                    },
                                    modifier = Modifier.testTag("iptv_clear_button"),
                                )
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
                            EsButton(
                                label = t(if (loading) "Connexion…" else "Charger le bouquet"),
                                state = if (loading) EsButtonState.Loading else EsButtonState.Normal,
                                loadingLabel = t("Connexion…"),
                                enabled = !loading && xtreamServer.isNotBlank() &&
                                    xtreamUser.isNotBlank() && xtreamPass.isNotBlank(),
                                disabledReason = if (
                                    xtreamServer.isBlank() || xtreamUser.isBlank() ||
                                    xtreamPass.isBlank()
                                ) {
                                    t("Serveur, nom d'utilisateur et mot de passe requis")
                                } else {
                                    null
                                },
                                role = EsButtonRole.Primary,
                                onClick = {
                                    val generation = ++loadGeneration
                                    loading = true
                                    scope.launch {
                                        status = "Connexion Xtream…"
                                        prefs.edit()
                                            .putString("iptv_xtream_server", xtreamServer.trim())
                                            .putString("iptv_xtream_user", xtreamUser.trim())
                                            .apply()
                                        val res = withContext(Dispatchers.IO) {
                                            XtreamCodesClient.fetchLiveChannelsWithWarnings(
                                                httpClient,
                                                XtreamCredentials(xtreamServer.trim(), xtreamUser.trim(), xtreamPass),
                                            )
                                        }
                                        if (generation != loadGeneration) return@launch
                                        loading = false
                                        res.fold(
                                            onSuccess = { result ->
                                                channels = result.channels
                                                var epgNote = ""
                                                if (epgUrl.isBlank() && xtreamServer.isNotBlank() && xtreamUser.isNotBlank() && xtreamPass.isNotBlank()) {
                                                    // Identifiants encodés (un mot de passe
                                                    // avec & ou # cassait l'URL) et jamais
                                                    // persistés : cette URL reste en mémoire.
                                                    val autoEpg = "${xtreamServer.trim().trimEnd('/')}/xmltv.php" +
                                                        "?username=${URLEncoder.encode(xtreamUser.trim(), "UTF-8")}" +
                                                        "&password=${URLEncoder.encode(xtreamPass, "UTF-8")}"
                                                    val xmltv = withContext(Dispatchers.IO) { loadXmltv(autoEpg) }
                                                    epgMap = xmltv.programs
                                                    epgNote = xmltv.error?.let { " · $it" }
                                                        ?: if (xmltv.programs.isNotEmpty()) " · EPG (${xmltv.programs.size} chaînes)" else ""
                                                }
                                                status = "${result.channels.size} chaînes Xtream chargées." +
                                                    result.warnings.joinToString("") { " · $it" } + epgNote
                                            },
                                            onFailure = { err ->
                                                status = DiagnosticRedactor.redactMessage(err.message).ifBlank { "Connexion Xtream échouée." }
                                            },
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("iptv_xtream_connect"),
                            )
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
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        // Affichage expurgé : ces URL portent souvent
                                        // identifiant/mot de passe en requête.
                                        DiagnosticRedactor.redactUrl(url),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                            .clickable { address = url }
                                            .padding(vertical = 14.dp),
                                    )
                                    EsIconButton(
                                        icon = Icons.Filled.Delete,
                                        contentDescription = t("Oublier cette adresse"),
                                        onClick = {
                                            val next = saved - url
                                            saved = next
                                            prefs.edit()
                                                .putString("iptv_lists", next.joinToString("\n"))
                                                .apply()
                                            feedback.show(
                                                t("Adresse oubliée."),
                                                EsFeedbackKind.Success,
                                            )
                                        },
                                        modifier = Modifier.testTag(
                                            "iptv_saved_delete_${DownloadsUi15Logic.channelKey(url)}",
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (channels.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = channelFilter,
                        onValueChange = { channelFilter = it },
                        placeholder = { Text(t("Filtrer les chaînes")) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().testTag("iptv_channel_search"),
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EsChipAction(
                            label = t("Toutes") + " (${channels.size})",
                            selected = !favoritesOnly && groupFilter == null,
                            onClick = { favoritesOnly = false; groupFilter = null },
                            modifier = Modifier.testTag("iptv_filter_all"),
                        )
                        EsChipAction(
                            label = t("Favoris") + " (${channels.count {
                                DownloadsUi15Logic.channelKey(it.url) in favorites
                            }})",
                            icon = Icons.Filled.Star,
                            selected = favoritesOnly,
                            onClick = { favoritesOnly = !favoritesOnly },
                            modifier = Modifier.testTag("iptv_filter_favorites"),
                        )
                        channelGroups.forEach { group ->
                            EsChipAction(
                                label = group,
                                selected = groupFilter == group,
                                onClick = {
                                    groupFilter = if (groupFilter == group) null else group
                                },
                                modifier = Modifier.testTag(
                                    "iptv_filter_group_${DownloadsUi15Logic.channelKey(group)}",
                                ),
                            )
                        }
                    }
                    Text(
                        "${filteredChannels.size} " + t("chaîne(s) affichée(s)"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("iptv_channel_count"),
                    )
                    }
                }
                if (filteredChannels.isEmpty()) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                t("Aucune chaîne ne correspond à ce filtre."),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            EsButton(
                                label = t("Réinitialiser les filtres"),
                                onClick = {
                                    channelFilter = ""
                                    favoritesOnly = false
                                    groupFilter = null
                                },
                                role = EsButtonRole.Secondary,
                                modifier = Modifier.testTag("iptv_filter_reset"),
                            )
                        }
                    }
                }
            }

            items(filteredChannels, key = { "${it.name}|${it.url}" }) { channel ->
                val channelKey = "${channel.name}|${channel.url}"
                // nowMs dans la clé : le programme suit l'horloge (tick minute).
                val epgNowNext = remember(epgMap, channel, nowMs) {
                    XmltvParser.currentAndNext(epgMap, channel, nowMs)
                }
                val expanded = expandedKey == channelKey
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
                                    "▶ ${prog.title} · ${formatEpgTime(prog.startMs)}–${formatEpgTime(prog.stopMs)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                LinearProgressIndicator(
                                    progress = { prog.progressAt(nowMs) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            epgNowNext.next?.let { next ->
                                Text(
                                    "${t("À suivre")} ${formatEpgTime(next.startMs)} : ${next.title}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (expanded) {
                                // Programmes à venir déjà chargés (pas la
                                // grille complète ES-185, hors périmètre).
                                DownloadsUi15Logic.iptvDownloadRefusal(channel.url)?.let { refusal ->
                                    Text(
                                        t(refusal),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                val upcoming = XmltvParser.upcoming(epgMap, channel, nowMs)
                                if (upcoming.isEmpty()) {
                                    Text(
                                        t("Aucun programme à venir dans le guide chargé."),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                upcoming.forEach { prog ->
                                    Text(
                                        "${formatEpgTime(prog.startMs)}–${formatEpgTime(prog.stopMs)}  ${prog.title}",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (prog.description.isNotBlank()) {
                                        Text(
                                            prog.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        val favoriteKey = DownloadsUi15Logic.channelKey(channel.url)
                        val isFavorite = favoriteKey in favorites
                        EsIconButton(
                            icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                            contentDescription = if (isFavorite) {
                                t("Retirer des favoris")
                            } else {
                                t("Ajouter aux favoris")
                            },
                            selected = isFavorite,
                            onClick = {
                                favorites = DownloadsUi15Logic.toggle(favorites, favoriteKey)
                                prefs.edit()
                                    .putString("iptv_favorites", favorites.joinToString(","))
                                    .apply()
                            },
                            modifier = Modifier.testTag("iptv_favorite_$favoriteKey"),
                        )
                        if (DownloadsUi15Logic.iptvDownloadable(channel.url)) {
                            EsIconButton(
                                icon = Icons.Filled.Download,
                                contentDescription = t("Télécharger ce fichier"),
                                onClick = { externalChannel = channel },
                                modifier = Modifier.testTag("iptv_download_$favoriteKey"),
                            )
                        }
                        if (epgMap.isNotEmpty()) {
                            EsIconButton(
                                icon = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = t("Programmes"),
                                selected = expanded,
                                onClick = { expandedKey = if (expanded) null else channelKey },
                                modifier = Modifier.testTag("iptv_epg_expand_$favoriteKey"),
                            )
                        }
                        EsIconButton(
                            icon = Icons.Filled.PlayArrow,
                            contentDescription = t("Lire") + " " + channel.name,
                            onClick = { playChannel(context, channel) },
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("iptv_play_$favoriteKey"),
                        )
                    }
                }
            }
        }
    }
    externalChannel?.let { channel ->
        ExternalDownloadChoiceSheet(
            request = ExternalDownloadRequest(
                title = channel.name,
                description = channel.group,
                url = channel.url,
                streamType = "DIRECT_FILE",
                fileName = channel.name,
                onInternal = {
                    downloadViewModel.enqueue(
                        channel,
                        onDone = { fileName ->
                            feedback.show(
                                t("En file dans EndlessSea") + " : $fileName",
                                EsFeedbackKind.Success,
                            )
                        },
                        onError = { message ->
                            feedback.show(message, EsFeedbackKind.Error)
                        },
                    )
                },
            ),
            onDismiss = { externalChannel = null },
        )
    }
    EsFeedbackHost(controller = feedback)
}

private data class LoadedPlaylist(
    val channels: List<IptvChannel>,
    val epg: Map<String, List<EpgProgram>>,
    val detectedEpgUrl: String?,
    val epgError: String? = null,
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
        val looksLikePlaylist = path.endsWith(".m3u") ||
            text.contains("m3u_plus", true) || text.contains("type=m3u", true) ||
            (path.endsWith(".m3u8") && text.contains("type=m3u", true))
        if (looksLikePlaylist) {
            val m3uBody = fetchText(text, IptvLimits.M3U_MAX_BYTES)
            autoEpg = IptvPlaylist.extractEpgUrl(m3uBody)
            val parsed = IptvPlaylist.parse(m3uBody)
            if (parsed.isEmpty()) error("La liste ne contient aucun flux lisible.")
            parsed
        } else {
            listOf(IptvChannel(name = "Flux", url = text))
        }
    }
    val effectiveEpg = manualEpgUrl.trim()
        .takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) } ?: autoEpg
    // Échec EPG visible : avant, loadXmltv avalait tout et l'écran
    // affichait simplement des chaînes sans guide, sans cause.
    val xmltv = if (!effectiveEpg.isNullOrBlank()) loadXmltv(effectiveEpg) else XmltvResult()
    LoadedPlaylist(parsedChannels, xmltv.programs, autoEpg, xmltv.error)
}

private fun loadXmltv(url: String): XmltvResult = runCatching {
    XmltvParser.parseResult(fetchText(url, IptvLimits.EPG_MAX_BYTES))
}.getOrElse { err ->
    XmltvResult(error = "Guide TV non chargé : ${DiagnosticRedactor.redactMessage(err.message ?: err.javaClass.simpleName, 160)}")
}

/**
 * Récupération texte bornée : plafond d'octets, statut HTTP vérifié,
 * charset annoncé honoré. Avant : readText sans plafond ni contrôle
 * de statut (une page d'erreur HTML était « analysée » comme liste).
 */
private fun fetchText(url: String, maxBytes: Long): String {
    // §chantier-M : HttpURLConnection contourne l'intercepteur OkHttp.
    // Hors-ligne strict : hôte public refusé tout de suite, liste/guide
    // sur le réseau domestique toujours possibles.
    if (dev.endlesssea.core.net.OfflinePolicy.blocksUrl(
            dev.endlesssea.core.net.EsNet.strictOffline, url,
        )
    ) {
        error(dev.endlesssea.core.net.OfflinePolicy.blockedMessage(url))
    }
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 15_000
    connection.readTimeout = 25_000
    connection.instanceFollowRedirects = true
    connection.setRequestProperty("User-Agent", "EndlessSea")
    try {
        val code = connection.responseCode
        if (code !in 200..299) error("HTTP $code en récupérant ${DiagnosticRedactor.redactUrl(url)}")
        val charset = connection.contentType
            ?.substringAfter("charset=", "")
            ?.substringBefore(';')?.trim()
            ?.let { runCatching { charset(it) }.getOrNull() }
            ?: Charsets.UTF_8
        return connection.inputStream.use { readBoundedText(it, maxBytes, charset) }
    } finally {
        connection.disconnect()
    }
}

private fun formatEpgTime(ms: Long): String =
    DateFormats.format(ms, "HH:mm", Locale.getDefault())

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
