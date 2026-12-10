package dev.endlesssea.app.local

import android.Manifest
import android.app.AlarmManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import java.util.UUID

data class StorageVolumeInfo(
    val id: String,
    val label: String,
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val state: String,
    val totalBytes: Long,
    val availableBytes: Long,
    val rootDocumentPrefix: String?,
)

data class PersistedFolderGrant(
    val uriString: String,
    val displayName: String,
    val canRead: Boolean,
    val canWrite: Boolean,
    val isRemovableHint: Boolean,
)

data class PermissionStatusSnapshot(
    val notificationsGranted: Boolean,
    val notificationsRequiredRuntime: Boolean,
    val legacyStorageGranted: Boolean,
    val legacyStorageNeeded: Boolean,
    val installPackagesGranted: Boolean,
    val batteryUnrestricted: Boolean,
    val exactAlarmsGranted: Boolean,
    val safFolders: List<PersistedFolderGrant>,
    val activeStorageWritable: Boolean,
    val activeStorageUri: String?,
    val volumes: List<StorageVolumeInfo>,
) {
    val hasSdOrRemovableVolume: Boolean
        get() = volumes.any { it.isRemovable }

    val hasWritableSafFolder: Boolean
        get() = safFolders.any { it.canWrite }

    val missingRecommendedCount: Int
        get() = listOf(
            !notificationsGranted,
            legacyStorageNeeded && !legacyStorageGranted,
            !installPackagesGranted,
            !batteryUnrestricted,
            !hasWritableSafFolder && (hasSdOrRemovableVolume || activeStorageUri.isNullOrBlank()),
        ).count { it }
}

object StoragePermissionsHelper {

    fun inspect(context: Context, activeStorageUri: String?): PermissionStatusSnapshot {
        val notificationsRequiredRuntime = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val notificationsGranted = !notificationsRequiredRuntime ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        val legacyStorageNeeded = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
        val legacyStorageGranted = !legacyStorageNeeded || (
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
            )

        val installPackagesGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryUnrestricted = runCatching {
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        }.getOrDefault(true)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val exactAlarmsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarmManager?.canScheduleExactAlarms() ?: true }.getOrDefault(true)
        } else {
            true
        }

        val safFolders = persistedGrants(context)
        val activeWritable = activeStorageUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
            safFolders.any { it.uriString == uriStr && it.canWrite } ||
                DownloadStorage.root(context, uriStr)?.canWrite() == true
        } ?: false

        return PermissionStatusSnapshot(
            notificationsGranted = notificationsGranted,
            notificationsRequiredRuntime = notificationsRequiredRuntime,
            legacyStorageGranted = legacyStorageGranted,
            legacyStorageNeeded = legacyStorageNeeded,
            installPackagesGranted = installPackagesGranted,
            batteryUnrestricted = batteryUnrestricted,
            exactAlarmsGranted = exactAlarmsGranted,
            safFolders = safFolders,
            activeStorageWritable = activeWritable,
            activeStorageUri = activeStorageUri,
            volumes = inspectVolumes(context),
        )
    }

    fun persistedGrants(context: Context): List<PersistedFolderGrant> {
        val perms = runCatching { context.contentResolver.persistedUriPermissions }.getOrDefault(emptyList())
        return perms.map { p ->
            val uri = p.uri
            val uriStr = uri.toString()
            val decoded = Uri.decode(uriStr)
            val docName = runCatching {
                DocumentFile.fromTreeUri(context, uri)?.name
            }.getOrNull()
            val tail = decoded.substringAfterLast(':').substringAfterLast('/').ifBlank { "Dossier autorisé" }
            val isRemovable = !decoded.contains("primary:", ignoreCase = true)
            PersistedFolderGrant(
                uriString = uriStr,
                displayName = docName?.takeIf { it.isNotBlank() } ?: tail,
                canRead = p.isReadPermission,
                canWrite = p.isWritePermission,
                isRemovableHint = isRemovable,
            )
        }
    }

    fun inspectVolumes(context: Context): List<StorageVolumeInfo> {
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        val volumes = runCatching { sm?.storageVolumes.orEmpty() }.getOrDefault(emptyList())
        if (volumes.isEmpty()) {
            val dataDir = context.getExternalFilesDir(null) ?: Environment.getDataDirectory()
            val stat = runCatching { StatFs(dataDir.absolutePath) }.getOrNull()
            return listOf(
                StorageVolumeInfo(
                    id = "primary",
                    label = "Stockage interne",
                    isPrimary = true,
                    isRemovable = false,
                    state = Environment.MEDIA_MOUNTED,
                    totalBytes = stat?.totalBytes ?: 0L,
                    availableBytes = stat?.availableBytes ?: 0L,
                    rootDocumentPrefix = "primary:",
                ),
            )
        }

        return volumes.filter { it.state == Environment.MEDIA_MOUNTED || it.state == Environment.MEDIA_MOUNTED_READ_ONLY }
            .mapIndexed { idx, vol ->
                val (total, avail) = measureVolumeBytes(context, vol)
                val desc = runCatching { vol.getDescription(context) }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: if (vol.isPrimary) "Stockage interne" else if (vol.isRemovable) "Carte SD / USB" else "Volume ${idx + 1}"
                val uuid = vol.uuid
                StorageVolumeInfo(
                    id = uuid ?: if (vol.isPrimary) "primary" else "vol_$idx",
                    label = desc,
                    isPrimary = vol.isPrimary,
                    isRemovable = vol.isRemovable,
                    state = vol.state,
                    totalBytes = total,
                    availableBytes = avail,
                    rootDocumentPrefix = if (vol.isPrimary) "primary:" else uuid?.let { "$it:" },
                )
            }
    }

    private fun measureVolumeBytes(context: Context, volume: StorageVolume): Pair<Long, Long> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val dir = runCatching { volume.directory }.getOrNull()
            if (dir != null) {
                val stat = runCatching { StatFs(dir.absolutePath) }.getOrNull()
                if (stat != null && stat.totalBytes > 0L) {
                    return stat.totalBytes to stat.availableBytes
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && volume.isPrimary) {
            runCatching {
                val stats = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
                if (stats != null) {
                    val uuid: UUID = StorageManager.UUID_DEFAULT
                    return stats.getTotalBytes(uuid) to stats.getFreeBytes(uuid)
                }
            }
        }
        if (volume.isPrimary) {
            val root = context.getExternalFilesDir(null) ?: Environment.getDataDirectory()
            val stat = runCatching { StatFs(root.absolutePath) }.getOrNull()
            if (stat != null) return stat.totalBytes to stat.availableBytes
        }
        return 0L to 0L
    }

    fun takePersistableTreeGrant(context: Context, uri: Uri): Boolean {
        val rw = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        return runCatching {
            context.contentResolver.takePersistableUriPermission(uri, rw)
            true
        }.recoverCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            true
        }.getOrDefault(false)
    }

    fun createVolumeTreeIntent(context: Context, volumeId: String?): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !volumeId.isNullOrBlank()) {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            val match = runCatching { sm?.storageVolumes }.getOrNull()?.firstOrNull {
                (it.uuid ?: if (it.isPrimary) "primary" else null) == volumeId
            }
            val direct = runCatching { match?.createOpenDocumentTreeIntent() }.getOrNull()
            if (direct != null) return direct
        }
        return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )
        }
    }

    fun unknownSourcesIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        } else {
            appDetailsIntent(context)
        }

    fun batteryOptimizationIntent(context: Context): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).takeIf {
            it.resolveActivity(context.packageManager) != null
        } ?: appDetailsIntent(context)

    fun exactAlarmIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        } else {
            appDetailsIntent(context)
        }

    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
}
