package dev.endlesssea.app.ui.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.local.StoragePermissionsHelper
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.downloads.DownloadsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsAndSdModalSheet(
    activeStorageUri: String?,
    onStorageAuthorized: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Security, null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        t("Autorisations & Carte SD"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = onDismiss) { Text(t("Fermer")) }
            }
            PermissionsAndSdContent(
                activeStorageUri = activeStorageUri,
                onStorageAuthorized = onStorageAuthorized,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun PermissionsAndSdContent(
    activeStorageUri: String?,
    onStorageAuthorized: (String) -> Unit,
    onGrantCompleted: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var visibleSafFolders by remember { mutableIntStateOf(8) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snapshot = remember(refreshTick, activeStorageUri) {
        StoragePermissionsHelper.inspect(context, activeStorageUri)
    }

    val permsGrantedMsg = t("Autorisations accordées")
    val permsPartialMsg = t("Certaines autorisations restent à valider dans les paramètres")
    val safGrantedMsg = t("Dossier / carte SD autorisé en lecture-écriture")
    val safFailedMsg = t("Impossible de conserver l'accès à ce dossier")
    val allActiveMsg = t("Toutes les autorisations recommandées sont déjà actives")

    val runtimePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        refreshTick++
        onGrantCompleted()
        val grantedAll = results.values.all { it }
        Toast.makeText(
            context,
            if (grantedAll) permsGrantedMsg else permsPartialMsg,
            Toast.LENGTH_SHORT,
        ).show()
    }

    val volumeTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data
        if (uri != null) {
            val ok = StoragePermissionsHelper.takePersistableTreeGrant(context, uri)
            if (ok) {
                onStorageAuthorized(uri.toString())
                Toast.makeText(context, safGrantedMsg, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, safFailedMsg, Toast.LENGTH_SHORT).show()
            }
            refreshTick++
            onGrantCompleted()
        }
    }

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        refreshTick++
        onGrantCompleted()
    }

    fun launchGrantAll() {
        val runtimeNeeded = buildList {
            if (snapshot.notificationsRequiredRuntime && !snapshot.notificationsGranted) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (snapshot.legacyStorageNeeded && !snapshot.legacyStorageGranted) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        if (runtimeNeeded.isNotEmpty()) {
            runtimePermLauncher.launch(runtimeNeeded.toTypedArray())
            return
        }
        val sdVol = snapshot.volumes.firstOrNull { it.isRemovable } ?: snapshot.volumes.firstOrNull()
        if (!snapshot.hasWritableSafFolder && sdVol != null) {
            volumeTreeLauncher.launch(StoragePermissionsHelper.createVolumeTreeIntent(context, sdVol.id))
            return
        }
        if (!snapshot.installPackagesGranted) {
            runCatching { settingsLauncher.launch(StoragePermissionsHelper.unknownSourcesIntent(context)) }
            return
        }
        if (!snapshot.batteryUnrestricted) {
            runCatching { settingsLauncher.launch(StoragePermissionsHelper.batteryOptimizationIntent(context)) }
            return
        }
        Toast.makeText(context, allActiveMsg, Toast.LENGTH_SHORT).show()
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (snapshot.missingRecommendedCount == 0) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = if (snapshot.missingRecommendedCount == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            t(
                                if (snapshot.missingRecommendedCount == 0) "Toutes les autorisations essentielles sont actives"
                                else "${snapshot.missingRecommendedCount} autorisation(s) recommandée(s)",
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            t("Pour télécharger sur carte SD / stockage externe, installer les extensions et éviter l'arrêt en arrière-plan."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { launchGrantAll() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("permissions_grant_all_button"),
                    ) {
                        Text(t("Tout autoriser"), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching { settingsLauncher.launch(StoragePermissionsHelper.appDetailsIntent(context)) }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("permissions_app_settings_button"),
                    ) {
                        Text(t("Réglages app"), maxLines = 1)
                    }
                }
            }
        }

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    t("Volumes & Cartes SD détectés (${snapshot.volumes.size})"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                snapshot.volumes.forEach { vol ->
                    val prefix = vol.rootDocumentPrefix
                    val isAuthorized = snapshot.safFolders.any { grant ->
                        grant.canWrite && (
                            (prefix != null && grant.uriString.contains(prefix, ignoreCase = true)) ||
                                (vol.isRemovable && grant.isRemovableHint)
                            )
                    }
                    val usedFrac = if (vol.totalBytes > 0L) {
                        ((vol.totalBytes - vol.availableBytes).toFloat() / vol.totalBytes).coerceIn(0f, 1f)
                    } else 0f

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (vol.isRemovable) Icons.Default.SdCard else Icons.Default.Storage,
                                    contentDescription = null,
                                    tint = if (vol.isRemovable) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        vol.label + if (vol.isRemovable) " · Carte SD / Externe" else "",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val spaceTxt = if (vol.totalBytes > 0L) {
                                        "${DownloadsViewModel.formatBytes(vol.availableBytes)} libre(s) sur ${DownloadsViewModel.formatBytes(vol.totalBytes)}"
                                    } else {
                                        t("Volume monté — sélectionnez un dossier pour autoriser l'accès")
                                    }
                                    Text(
                                        spaceTxt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusChip(
                                    granted = isAuthorized,
                                    grantedLabel = t("Autorisé"),
                                    missingLabel = t("À choisir"),
                                )
                            }
                            if (vol.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { usedFrac },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        val intent = StoragePermissionsHelper.createVolumeTreeIntent(context, vol.id)
                                        runCatching { volumeTreeLauncher.launch(intent) }
                                            .onFailure {
                                                volumeTreeLauncher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE))
                                            }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("authorize_volume_${vol.id}"),
                                ) {
                                    Icon(Icons.Default.FolderOpen, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        t(if (vol.isRemovable) "Autoriser la carte SD" else "Choisir dossier"),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                if (snapshot.safFolders.isNotEmpty()) {
                    Text(
                        t("Dossiers autorisés (SAF) :"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val orderedSafFolders = snapshot.safFolders.sortedByDescending {
                        it.uriString == activeStorageUri
                    }
                    orderedSafFolders.take(visibleSafFolders).forEach { grant ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    grant.displayName + if (grant.isRemovableHint) " (Carte SD/USB)" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (grant.canWrite) t("Lecture + Écriture") else t("Lecture seule"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (grant.canWrite && grant.uriString != activeStorageUri) {
                                TextButton(
                                    onClick = {
                                        onStorageAuthorized(grant.uriString)
                                        refreshTick++
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text(t("Utiliser")) }
                            } else if (grant.uriString == activeStorageUri) {
                                StatusChip(granted = true, grantedLabel = t("Actif"), missingLabel = "")
                            }
                        }
                    }
                    if (visibleSafFolders < orderedSafFolders.size) {
                        TextButton(
                            onClick = {
                                visibleSafFolders =
                                    (visibleSafFolders + 8).coerceAtMost(orderedSafFolders.size)
                            },
                            modifier = Modifier.fillMaxWidth()
                                .testTag("permissions_saf_folders_show_more"),
                        ) {
                            Text(t("Afficher la suite") +
                                " (${orderedSafFolders.size - visibleSafFolders})")
                        }
                    }
                }
            }
        }

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    t("Autorisations système"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (snapshot.notificationsRequiredRuntime) {
                    PermissionActionRow(
                        icon = Icons.Default.NotificationsActive,
                        title = t("Notifications"),
                        subtitle = t("Progression des téléchargements et sorties d'épisodes"),
                        granted = snapshot.notificationsGranted,
                        tag = "perm_notifications_btn",
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                runtimePermLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                            }
                        },
                    )
                }
                if (snapshot.legacyStorageNeeded) {
                    PermissionActionRow(
                        icon = Icons.Default.Storage,
                        title = t("Stockage Android 8–9"),
                        subtitle = t("Écriture directe dans Movies/EndlessSea"),
                        granted = snapshot.legacyStorageGranted,
                        tag = "perm_legacy_storage_btn",
                        onAction = {
                            runtimePermLauncher.launch(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE))
                        },
                    )
                }
                PermissionActionRow(
                    icon = Icons.Default.InstallMobile,
                    title = t("Installer extensions & mises à jour"),
                    subtitle = t("Autoriser l'installation depuis cette source"),
                    granted = snapshot.installPackagesGranted,
                    tag = "perm_install_packages_btn",
                    onAction = {
                        runCatching { settingsLauncher.launch(StoragePermissionsHelper.unknownSourcesIntent(context)) }
                    },
                )
                PermissionActionRow(
                    icon = Icons.Default.BatteryChargingFull,
                    title = t("Arrière-plan sans restriction batterie"),
                    subtitle = t("Empêche Realme/ColorOS de couper les téléchargements"),
                    granted = snapshot.batteryUnrestricted,
                    tag = "perm_battery_btn",
                    onAction = {
                        runCatching { settingsLauncher.launch(StoragePermissionsHelper.batteryOptimizationIntent(context)) }
                    },
                )
                PermissionActionRow(
                    icon = Icons.Default.Alarm,
                    title = t("Alarmes exactes"),
                    subtitle = t("Rappels précis des nouveaux épisodes"),
                    granted = snapshot.exactAlarmsGranted,
                    tag = "perm_exact_alarms_btn",
                    onAction = {
                        runCatching { settingsLauncher.launch(StoragePermissionsHelper.exactAlarmIntent(context)) }
                    },
                )
            }
        }
    }
}

@Composable
private fun PermissionActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    tag: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (granted) {
            StatusChip(granted = true, grantedLabel = t("Accordée"), missingLabel = "")
        } else {
            FilledTonalButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = 48.dp).testTag(tag),
            ) {
                Text(t("Autoriser"), maxLines = 1)
            }
        }
    }
}

@Composable
private fun StatusChip(granted: Boolean, grantedLabel: String, missingLabel: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (granted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.tertiaryContainer
        },
        contentColor = if (granted) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onTertiaryContainer
        },
    ) {
        Text(
            text = if (granted) grantedLabel else missingLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
