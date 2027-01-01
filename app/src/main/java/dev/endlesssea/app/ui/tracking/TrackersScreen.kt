package dev.endlesssea.app.ui.tracking

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.tracking.TrackerRegistry
import dev.endlesssea.app.ui.components.GlassCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackersScreen(
    onBack: () -> Unit,
    viewModel: TrackersViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val defaultService by viewModel.defaultService.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pendingCount = state.links.count { it.pendingSync }
    var visibleConflicts by remember(
        state.conflicts.size,
        state.conflicts.firstOrNull()?.mediaId,
    ) { mutableStateOf(minOf(3, state.conflicts.size)) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("trackers_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(t("Comptes & suivi"), style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${state.accounts.count { it.enabled && it.userName.isNotBlank() }} ${t("service(s) actif(s)")} · ${state.links.size} ${t("fiche(s) suivie(s)")}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = { viewModel.syncNow() },
                    enabled = !state.busy,
                    modifier = Modifier.testTag("trackers_sync_now_button"),
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (pendingCount > 0) "${t("Synchroniser")} ($pendingCount)" else t("Synchroniser"))
                }
            }
        }

        state.notice?.let { notice ->
            item {
                Surface(
                    color = if (state.isErrorNotice) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable { viewModel.clearNotice() },
                ) {
                    Text(
                        notice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.isErrorNotice) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        // §p6 : conflits présentés + file hors ligne + pause scrobbling.
        if (state.conflicts.isNotEmpty() || state.queueSize > 0 || state.scrobblingPaused) {
            item {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            t("Synchronisation du suivi"),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (state.queueSize > 0) {
                            Text(
                                "${state.queueSize} " +
                                    t("mutation(s) en file hors ligne, rejouée(s) au retour du réseau"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        state.conflicts.take(visibleConflicts).forEach { conflict ->
                            Column(
                                Modifier.fillMaxWidth()
                                    .testTag("tracker_conflict_${conflict.mediaId}"),
                            ) {
                                Text(
                                    conflict.title.ifBlank { conflict.mediaId },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    "Ici : ${conflict.localProgress} · " +
                                        "${conflict.service} : ${conflict.remoteProgress}" +
                                        " — rien n'a été écrasé",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = {
                                            viewModel.resolveConflict(
                                                conflict.mediaId, keepLocal = true,
                                            )
                                        },
                                    ) { Text(t("Garder ici")) }
                                    TextButton(
                                        onClick = {
                                            viewModel.resolveConflict(
                                                conflict.mediaId, keepLocal = false,
                                            )
                                        },
                                    ) { Text(t("Garder le distant")) }
                                }
                            }
                        }
                        if (visibleConflicts < state.conflicts.size) {
                            TextButton(
                                onClick = {
                                    visibleConflicts =
                                        (visibleConflicts + 3).coerceAtMost(state.conflicts.size)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tracker_conflicts_show_more"),
                            ) {
                                Text(
                                    t("Afficher la suite") +
                                        " (${state.conflicts.size - visibleConflicts})",
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("Pause du suivi (scrobbling)"), style = MaterialTheme.typography.titleSmall)
                            Text(
                                t("Les progressions sont mises en file, rien n'est envoyé."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.scrobblingPaused,
                            onCheckedChange = { viewModel.setScrobblingPaused(it) },
                            modifier = Modifier.testTag("trackers_pause_switch"),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("Marquer automatiquement les épisodes vus"), style = MaterialTheme.typography.titleSmall)
                            Text(
                                t("À 90 % de lecture, la progression est envoyée au tracker associé."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = state.autoMark, onCheckedChange = { viewModel.setAutoMark(it) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("Compléter les fiches avec TMDB"), style = MaterialTheme.typography.titleSmall)
                            Text(
                                t("Affiche, bannière et bande-annonce quand l'extension n'en fournit pas."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = state.enrichTmdb, onCheckedChange = { viewModel.setEnrichTmdb(it) })
                    }
                    Text(t("Langue des métadonnées TMDB"), style = MaterialTheme.typography.titleSmall)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "fr-FR" to "Français",
                            "en-US" to "English",
                            "es-ES" to "Español",
                            "pt-BR" to "Português",
                            "de-DE" to "Deutsch",
                            "it-IT" to "Italiano",
                            "ja-JP" to "日本語",
                            "ar-SA" to "العربية",
                        ).forEach { (code, label) ->
                            FilterChip(
                                selected = state.metadataLanguage == code,
                                onClick = { viewModel.setMetadataLanguage(code) },
                                label = { Text(label, maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                    val activeTrackers = state.accounts.filter { it.enabled && it.userName.isNotBlank() && it.service != "TMDB" }
                    if (activeTrackers.isNotEmpty()) {
                        Text(t("Tracker préféré par défaut"), style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            activeTrackers.forEach { account ->
                                FilterChip(
                                    selected = defaultService == account.service,
                                    onClick = { viewModel.setDefaultService(account.service) },
                                    label = { Text(viewModel.label(account.service)) },
                                )
                            }
                        }
                    }
                }
            }
        }

        viewModel.services.forEach { id ->
            val account = viewModel.account(id)
            item(key = id) {
                GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(viewModel.label(id), style = MaterialTheme.typography.titleMedium)
                                    if (account != null && account.enabled && account.userName.isNotBlank()) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = t("Connecté"),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Text(
                                    when {
                                        account == null -> t("Non connecté")
                                        !account.enabled -> "${t("Connecté")} · ${account.userName} (${t("désactivé")})"
                                        else -> "${t("Connecté")} · ${account.userName}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (account != null) FontWeight.Medium else FontWeight.Normal,
                                    color = if (account != null && account.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (account != null) {
                                Switch(checked = account.enabled, onCheckedChange = { viewModel.setEnabled(id, it) })
                            }
                        }
                        Text(
                            viewModel.hint(id),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        // §tranche15-E : capacités réelles du service, en puces.
                        dev.endlesssea.app.tracking.TrackerCapabilities.of(id)
                            ?.labelsFr()?.let { labels ->
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(top = 6.dp),
                                ) {
                                    labels.forEach { label ->
                                        Surface(
                                            color = MaterialTheme.colorScheme
                                                .secondaryContainer,
                                            shape = RoundedCornerShape(8.dp),
                                        ) {
                                            Text(
                                                t(label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme
                                                    .onSecondaryContainer,
                                                modifier = Modifier.padding(
                                                    horizontal = 8.dp, vertical = 3.dp,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        account?.lastError?.let { err ->
                            Text(
                                "${t("Dernière erreur")} : $err",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (id == "LOCAL") {
                                Button(
                                    onClick = { viewModel.connectLocal() },
                                    enabled = !state.busy,
                                    modifier = Modifier.testTag("tracker_connect_local"),
                                ) {
                                    Text(if (account == null) t("Activer LocalList (sans compte)") else t("Réactiver LocalList"))
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { if (state.editing == id) viewModel.closeForm() else viewModel.openForm(id) },
                                    modifier = Modifier.testTag("tracker_connect_${id.lowercase()}"),
                                ) {
                                    Text(if (account == null) t("Connecter") else t("Modifier"))
                                }
                            }
                            if (account != null) {
                                OutlinedButton(
                                    onClick = { viewModel.verifyAccount(id) },
                                    enabled = state.verifyingService != id,
                                    modifier = Modifier.testTag("tracker_verify_${id.lowercase()}"),
                                ) {
                                    if (state.verifyingService == id) {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(6.dp))
                                    } else {
                                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(t("Vérifier"))
                                }
                                TextButton(onClick = { viewModel.disconnect(id) }) {
                                    Text(t("Déconnecter"), color = MaterialTheme.colorScheme.error)
                                }
                            }
                            TrackerRegistry.TOKEN_PAGES[id]?.takeIf { it.isNotBlank() }?.let { page ->
                                TextButton(onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(page)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                }) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(t("Site officiel"))
                                }
                            }
                        }

                        if (state.editing == id && id != "LOCAL") {
                            var showManual by remember(id) { mutableStateOf(false) }
                            val hasPrimaryFlow = id in setOf("SIMKL", "ANILIST", "MAL", "KITSU", "SHIKIMORI", "TRAKT")
                            when (id) {
                                "SIMKL" -> SimklConnectForm(
                                    savedClientId = viewModel.savedClientId(id),
                                    code = state.simklCode,
                                    url = state.simklUrl,
                                    busy = state.busy,
                                    onStart = viewModel::startSimklPin,
                                )
                                "ANILIST" -> AniListBrowserConnect(
                                    savedClientId = viewModel.savedClientId(id),
                                    busy = state.busy,
                                    onPrepareExternal = { cid, redir ->
                                        viewModel.savePendingOAuth("ANILIST", cid, redirectUri = redir)
                                    },
                                ) { clientId, token ->
                                    viewModel.rememberClientId(id, clientId)
                                    viewModel.connect(id, token, "", clientId, "")
                                }
                                "MAL" -> MalPkceBrowserConnect(
                                    savedClientId = viewModel.savedClientId(id),
                                    busy = state.busy,
                                    onPrepareExternal = { cid, verifier, redir ->
                                        viewModel.savePendingOAuth("MAL", cid, codeVerifier = verifier, redirectUri = redir)
                                    },
                                ) { clientId, code, verifier, redirectUri ->
                                    viewModel.connectMalPkce(clientId, code, verifier, redirectUri)
                                }
                                "KITSU" -> KitsuPasswordConnect(
                                    busy = state.busy,
                                    onLogin = viewModel::loginKitsu,
                                )
                                "SHIKIMORI" -> CodeFlowOAuthConnect(
                                    serviceId = "SHIKIMORI",
                                    title = "Shikimori",
                                    savedClientId = viewModel.savedClientId("SHIKIMORI"),
                                    busy = state.busy,
                                    authorizeUrlBuilder = ::shikimoriAuthorizeUrl,
                                    onPrepareExternal = { cid, sec, redir ->
                                        viewModel.savePendingOAuth("SHIKIMORI", cid, clientSecret = sec, redirectUri = redir)
                                    },
                                    onCode = viewModel::connectShikimoriOAuth,
                                )
                                "TRAKT" -> CodeFlowOAuthConnect(
                                    serviceId = "TRAKT",
                                    title = "Trakt",
                                    savedClientId = viewModel.savedClientId("TRAKT"),
                                    busy = state.busy,
                                    authorizeUrlBuilder = ::traktAuthorizeUrl,
                                    onPrepareExternal = { cid, sec, redir ->
                                        viewModel.savePendingOAuth("TRAKT", cid, clientSecret = sec, redirectUri = redir)
                                    },
                                    onCode = viewModel::connectTraktOAuth,
                                )
                            }
                            if (hasPrimaryFlow) {
                                TextButton(onClick = { showManual = !showManual }) {
                                    Text(if (showManual) t("Masquer le jeton manuel") else t("Mode avancé : coller un jeton"))
                                }
                            }
                            if (!hasPrimaryFlow || showManual) {
                                ConnectForm(
                                    serviceId = id,
                                    isTmdb = id == "TMDB",
                                    savedClientId = viewModel.savedClientId(id),
                                    busy = state.busy,
                                    onSubmit = { token, apiKey, clientId, refresh ->
                                        viewModel.connect(id, token, apiKey, clientId, refresh)
                                    },
                                )
                            }
                        }

                        val followed = viewModel.linksFor(id)
                        var visibleFollowed by remember(id, followed.size) {
                            mutableStateOf(minOf(12, followed.size))
                        }
                        if (followed.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(t("Fiches suivies") + " (${followed.size})", style = MaterialTheme.typography.titleSmall)
                            followed.take(visibleFollowed).forEach { link ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(link.title.ifBlank { link.mediaId }, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                        Text(
                                            "${link.progress}" +
                                                (link.totalEpisodes.takeIf { it > 0 }?.let { " / $it" } ?: "") +
                                                " · " + link.status.lowercase() +
                                                (if (link.pendingSync) " · en attente" else ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(onClick = { viewModel.unlink(link.mediaId) }) {
                                        Text(t("Retirer"), color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            if (visibleFollowed < followed.size) {
                                TextButton(
                                    onClick = {
                                        visibleFollowed =
                                            (visibleFollowed + 12).coerceAtMost(followed.size)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                        .testTag("tracker_followed_show_more_$id"),
                                ) {
                                    Text(t("Afficher la suite") + " (${followed.size - visibleFollowed})")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
