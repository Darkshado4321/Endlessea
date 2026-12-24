package dev.endlesssea.app.ui.downloads

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.R
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsChipAction
import dev.endlesssea.app.ui.components.EsToggleButton
import dev.endlesssea.app.local.OfflineInventory
import dev.endlesssea.app.max13d.AuditIssue
import dev.endlesssea.app.max13d.DeletionProposal
import dev.endlesssea.app.max13d.DlItem
import dev.endlesssea.app.max13d.DownloadPreflight
import dev.endlesssea.app.max13d.DuplicatePlanner
import dev.endlesssea.app.max13d.KeepNextPlanner
import dev.endlesssea.app.max13d.Max13dSettings
import dev.endlesssea.app.max13d.OfflineAuditEngine
import dev.endlesssea.app.max13d.PreflightBlocker
import dev.endlesssea.app.max13d.QuotaPlanner
import dev.endlesssea.app.max13d.TripPackPlanner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * §max13d (chantier D) — carte « Prêt hors-ligne ». Opt-in maître
 * désactivé par défaut : désactivée, elle montre un aperçu sur données
 * d'exemple (même rendu, mêmes calculs) ; activée, elle audite les
 * vraies lignes. Aucune suppression sans confirmation en deux temps,
 * éléments épinglés jamais proposés.
 */
@Composable
internal fun DownloadsMax13dCard(
    settings: Max13dSettings,
    rows: List<DownloadRowUi>,
    freeBytes: Long,
    strictOffline: Boolean,
    wifiOnly: Boolean,
    networkConnected: Boolean,
    unmeteredWifi: Boolean,
    onEnabled: (Boolean) -> Unit,
    onQuotaGb: (Int) -> Unit,
    onKeepPerSeries: (Int) -> Unit,
    onStaleDays: (Int) -> Unit,
    onPinned: (String, Boolean) -> Unit,
    onDeleteProposal: (List<String>, String) -> Unit,
    onApplyTripPack: (List<String>) -> Unit,
    onClearJournal: () -> Unit,
    inventoryText: () -> String,
    onInventoryCopied: () -> Unit,
) {
    val items = remember(rows, settings.enabled) {
        if (settings.enabled) rows.map { it.toDlItem() } else sampleItems()
    }
    val now = remember(rows) { System.currentTimeMillis() }
    val audit = remember(items, settings.staleDays, freeBytes) {
        OfflineAuditEngine.audit(items, now, settings.staleDays, freeBytes)
    }
    val duplicates = remember(items, settings.pinnedIds) {
        DuplicatePlanner.propose(items, settings.pinnedIds)
    }
    val quota = remember(items, settings.quotaGb, settings.pinnedIds) {
        QuotaPlanner.propose(items, settings.quotaGb * 1_000_000_000L, settings.pinnedIds)
    }
    val keep = remember(items, settings.keepPerSeries, settings.pinnedIds) {
        KeepNextPlanner.propose(items, settings.keepPerSeries, settings.pinnedIds)
    }
    var tripBudgetGb by remember { mutableIntStateOf(2) }
    val trip = remember(items, tripBudgetGb, freeBytes) {
        TripPackPlanner.plan(items, tripBudgetGb * 1_000_000_000L, freeBytes)
    }
    val preflight = remember(audit, strictOffline, networkConnected, unmeteredWifi, wifiOnly, freeBytes) {
        DownloadPreflight.check(
            pendingCount = audit.pendingCount,
            pendingRemainingBytes = audit.pendingRemainingBytes,
            freeBytes = freeBytes,
            strictOffline = strictOffline,
            networkConnected = networkConnected,
            unmeteredWifi = unmeteredWifi,
            wifiOnly = wifiOnly,
        )
    }
    var confirmKey by remember { mutableStateOf<String?>(null) }
    val offLabel = stringResource(R.string.max13d_off)
    val daysFormat = stringResource(R.string.max13d_days, 0)
    val daysLabel: (Int) -> String = { days -> daysFormat.replace("0", days.toString()) }
    val clipboard = LocalClipboardManager.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
        modifier = Modifier.fillMaxWidth().testTag("downloads_max13d_card"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.max13d_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.max13d_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = onEnabled,
                    modifier = Modifier.testTag("downloads_max13d_enable"),
                )
            }
            Text(
                stringResource(R.string.max13d_enable),
                style = MaterialTheme.typography.bodySmall,
            )
            if (!settings.enabled) {
                Text(
                    stringResource(R.string.max13d_preview),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                stringResource(
                    R.string.max13d_score,
                    audit.readinessScore,
                    audit.readyCount,
                    OfflineInventory.formatBytes(audit.readyBytes),
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (audit.pendingCount > 0) {
                Text(
                    stringResource(
                        R.string.max13d_pending,
                        audit.pendingCount,
                        OfflineInventory.formatBytes(audit.pendingRemainingBytes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            audit.issues.forEach { (issue, count) ->
                val text = when (issue) {
                    AuditIssue.MISSING_URI ->
                        stringResource(R.string.max13d_issue_missing_uri, count)
                    AuditIssue.PARTIAL_FILE ->
                        stringResource(R.string.max13d_issue_partial, count)
                    AuditIssue.NO_LOCAL_SUBTITLES ->
                        stringResource(R.string.max13d_issue_no_subs, count)
                    AuditIssue.NO_SHA256 ->
                        stringResource(R.string.max13d_issue_no_sha, count)
                    AuditIssue.STALE_COMPLETED ->
                        stringResource(R.string.max13d_issue_stale, count)
                    AuditIssue.FAILED_PRESENT ->
                        stringResource(R.string.max13d_issue_failed, count)
                    AuditIssue.STORAGE_TIGHT ->
                        stringResource(R.string.max13d_issue_storage)
                    AuditIssue.DUPLICATE, AuditIssue.PENDING_PRESENT,
                    AuditIssue.UNKNOWN_SIZE_PENDING -> null
                }
                if (text != null) {
                    Text(
                        "• $text",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (settings.enabled) {
                Text(
                    if (preflight.canStart) {
                        stringResource(R.string.max13d_preflight_ok)
                    } else {
                        stringResource(
                            R.string.max13d_preflight_blocked,
                            preflight.blockers.map { blocker ->
                                when (blocker) {
                                    PreflightBlocker.STRICT_OFFLINE ->
                                        stringResource(R.string.max13d_block_strict)
                                    PreflightBlocker.NO_NETWORK ->
                                        stringResource(R.string.max13d_block_network)
                                    PreflightBlocker.WIFI_ONLY_BUT_MOBILE ->
                                        stringResource(R.string.max13d_block_wifi)
                                    PreflightBlocker.STORAGE_TOO_LOW ->
                                        stringResource(R.string.max13d_block_storage)
                                    PreflightBlocker.NOTHING_PENDING ->
                                        stringResource(R.string.max13d_block_nothing)
                                }
                            }.joinToString(", "),
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                )

                ChoiceRow(
                    label = stringResource(R.string.max13d_quota),
                    options = listOf(0, 5, 10, 20, 50),
                    selected = settings.quotaGb,
                    labelOf = { if (it == 0) offLabel else "$it Go" },
                    onSelect = onQuotaGb,
                )
                ChoiceRow(
                    label = stringResource(R.string.max13d_keep),
                    options = listOf(0, 3, 5, 10),
                    selected = settings.keepPerSeries,
                    labelOf = { if (it == 0) offLabel else "$it" },
                    onSelect = onKeepPerSeries,
                )
                ChoiceRow(
                    label = stringResource(R.string.max13d_stale),
                    options = listOf(0, 30, 90, 180),
                    selected = settings.staleDays,
                    labelOf = { if (it == 0) offLabel else daysLabel(it) },
                    onSelect = onStaleDays,
                )

                ProposalRow(
                    key = "duplicates",
                    text = stringResource(
                        R.string.max13d_propose_duplicates,
                        duplicates.ids.size,
                        OfflineInventory.formatBytes(duplicates.releasableBytes),
                    ),
                    proposal = duplicates,
                    confirmKey = confirmKey,
                    onConfirmKey = { confirmKey = it },
                    onDelete = { onDeleteProposal(duplicates.ids, "doublons") },
                    onPinned = onPinned,
                    pinnedIds = settings.pinnedIds,
                )
                ProposalRow(
                    key = "quota",
                    text = stringResource(
                        R.string.max13d_propose_quota,
                        quota.ids.size,
                        OfflineInventory.formatBytes(quota.releasableBytes),
                    ),
                    proposal = quota,
                    confirmKey = confirmKey,
                    onConfirmKey = { confirmKey = it },
                    onDelete = { onDeleteProposal(quota.ids, "quota") },
                    onPinned = onPinned,
                    pinnedIds = settings.pinnedIds,
                )
                ProposalRow(
                    key = "keep",
                    text = stringResource(
                        R.string.max13d_propose_keep,
                        keep.ids.size,
                        OfflineInventory.formatBytes(keep.releasableBytes),
                    ),
                    proposal = keep,
                    confirmKey = confirmKey,
                    onConfirmKey = { confirmKey = it },
                    onDelete = { onDeleteProposal(keep.ids, "garder-N") },
                    onPinned = onPinned,
                    pinnedIds = settings.pinnedIds,
                )

                ChoiceRow(
                    label = stringResource(R.string.max13d_trip),
                    options = listOf(1, 2, 5, 10),
                    selected = tripBudgetGb,
                    labelOf = { "$it Go" },
                    onSelect = { tripBudgetGb = it },
                )
                Text(
                    stringResource(
                        R.string.max13d_trip_plan,
                        trip.orderedIds.size,
                        OfflineInventory.formatBytes(trip.plannedBytes),
                        trip.skippedIds.size,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (trip.orderedIds.isNotEmpty()) {
                    EsButton(
                        label = stringResource(R.string.max13d_trip_apply),
                        onClick = { onApplyTripPack(trip.orderedIds) },
                        role = EsButtonRole.Secondary,
                    )
                }

                EsButton(
                    label = stringResource(R.string.max13d_inventory),
                    onClick = {
                        clipboard.setText(AnnotatedString(inventoryText()))
                        onInventoryCopied()
                    },
                    role = EsButtonRole.Ghost,
                )

                Text(
                    stringResource(R.string.max13d_journal),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (settings.journal.isEmpty()) {
                    Text(
                        stringResource(R.string.max13d_journal_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val format = remember {
                        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
                    }
                    settings.journal.takeLast(5).reversed().forEach { entry ->
                        Text(
                            "${format.format(Date(entry.atMs))} · ${entry.action} · ${entry.title}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                        )
                    }
                    EsButton(
                        label = stringResource(R.string.max13d_journal_clear),
                        onClick = onClearJournal,
                        role = EsButtonRole.Ghost,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    label: String,
    options: List<Int>,
    selected: Int,
    labelOf: (Int) -> String,
    onSelect: (Int) -> Unit,
) {
    Text(label, style = MaterialTheme.typography.bodySmall)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { option ->
            EsChipAction(
                label = labelOf(option),
                selected = option == selected,
                onClick = { onSelect(option) },
            )
        }
    }
}

@Composable
private fun ProposalRow(
    key: String,
    text: String,
    proposal: DeletionProposal,
    confirmKey: String?,
    onConfirmKey: (String?) -> Unit,
    onDelete: () -> Unit,
    onPinned: (String, Boolean) -> Unit,
    pinnedIds: Set<String>,
) {
    if (proposal.isEmpty) return
    Text(text, style = MaterialTheme.typography.bodySmall)
    proposal.ids.zip(proposal.titles).take(5).forEach { (id, title) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "• $title",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            EsToggleButton(
                label = stringResource(R.string.max13d_pin),
                selectedLabel = stringResource(R.string.max13d_unpin),
                selected = id in pinnedIds,
                onClick = { onPinned(id, id !in pinnedIds) },
            )
        }
    }
    if (confirmKey == key) {
        EsButton(
            label = stringResource(R.string.max13d_confirm_delete),
            onClick = {
                onConfirmKey(null)
                onDelete()
            },
            role = EsButtonRole.Danger,
        )
    } else {
        EsButton(
            label = stringResource(R.string.max13d_delete),
            onClick = { onConfirmKey(key) },
            role = EsButtonRole.Danger,
        )
    }
}

private fun DownloadRowUi.toDlItem(): DlItem = DlItem(
    id = id,
    title = title,
    seriesKey = seriesKey,
    seriesTitle = seriesTitle,
    status = status,
    totalBytes = totalBytes,
    fraction = fraction,
    createdAt = createdAt,
    targetUri = targetUri,
    episodeId = episodeId,
    quality = quality,
    hasLocalSubtitles = hasLocalSubtitles,
    hasSha256 = hasSha256,
    error = error,
    watchedFraction = watchedFraction,
    updatedAt = updatedAt,
)

/** Aperçu : exemples synthétiques, aucun contenu réel ni par défaut. */
private fun sampleItems(): List<DlItem> {
    val now = System.currentTimeMillis()
    return listOf(
        DlItem(
            id = "preview-1", title = "Exemple S01E01", seriesKey = "ex",
            seriesTitle = "Exemple", status = "COMPLETED",
            totalBytes = 700_000_000L, fraction = 1f, createdAt = now - 86_400_000L,
            targetUri = "file:///preview/exemple-1.mkv", episodeId = "ex-1",
            quality = "1080p", hasLocalSubtitles = true, hasSha256 = true, error = null,
        ),
        DlItem(
            id = "preview-2", title = "Exemple S01E02", seriesKey = "ex",
            seriesTitle = "Exemple", status = "COMPLETED",
            totalBytes = 650_000_000L, fraction = 1f, createdAt = now - 172_800_000L,
            targetUri = "file:///preview/exemple-2.mkv", episodeId = "ex-2",
            quality = "1080p", hasLocalSubtitles = false, hasSha256 = false, error = null,
        ),
        DlItem(
            id = "preview-3", title = "Exemple S01E03", seriesKey = "ex",
            seriesTitle = "Exemple", status = "QUEUED",
            totalBytes = 0L, fraction = 0f, createdAt = now,
            targetUri = "", episodeId = "ex-3",
            quality = "720p", hasLocalSubtitles = false, hasSha256 = false, error = null,
        ),
    )
}
