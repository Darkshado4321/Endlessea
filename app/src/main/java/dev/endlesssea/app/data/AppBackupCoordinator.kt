package dev.endlesssea.app.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.data.backup.BackupPreview
import dev.endlesssea.data.backup.DataBackupRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class AutoBackupStatus(
    val exists: Boolean = false,
    val updatedAtMs: Long = 0L,
    val sizeBytes: Long = 0L,
)

@Singleton
class AppBackupCoordinator @Inject constructor(
    private val backupRepo: DataBackupRepository,
    private val prefs: AppPrefs,
    @ApplicationContext private val context: Context,
) {
    private val backupFile: File
        get() = File(File(context.filesDir, "backups"), "endlesssea_autobackup.json")

    private val _autoStatus = MutableStateFlow(readDiskStatus())
    val autoStatus: StateFlow<AutoBackupStatus> = _autoStatus

    suspend fun exportJson(writeLocalSnapshot: Boolean = true): Result<String> = runCatching {
        val json = backupRepo.exportJson(prefs.exportPortablePrefs())
        if (writeLocalSnapshot && prefs.autoLocalBackup.value) {
            writeSnapshot(json)
        }
        json
    }

    suspend fun writeLocalBackupNow(): Result<AutoBackupStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val json = backupRepo.exportJson(prefs.exportPortablePrefs())
            writeSnapshot(json)
        }
    }

    suspend fun backupIfDue(maxAgeMs: Long = 6L * 3_600_000L) {
        if (!prefs.autoLocalBackup.value) return
        val file = backupFile
        val due = !file.exists() || (System.currentTimeMillis() - file.lastModified() >= maxAgeMs)
        if (!due) return
        runCatching { writeLocalBackupNow().getOrThrow() }.onFailure { err ->
            EsLog.e("Backup", "AutoSnapshot", "Échec sauvegarde auto locale", err.message ?: "", recoverable = true)
        }
    }

    suspend fun readLatestLocalBackup(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = backupFile
            require(file.exists() && file.length() > 0L) { "Aucune sauvegarde locale enregistrée" }
            file.readText(Charsets.UTF_8)
        }
    }

    fun inspect(raw: String): Result<BackupPreview> = backupRepo.inspectBackup(raw)

    suspend fun restore(raw: String, merge: Boolean): Result<BackupPreview> =
        backupRepo.restore(raw, merge) { restoredPrefs, doMerge ->
            prefs.importPortablePrefs(restoredPrefs, doMerge)
        }

    private fun writeSnapshot(json: String): AutoBackupStatus {
        val target = backupFile
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(json, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(json, Charsets.UTF_8)
            tmp.delete()
        }
        val status = readDiskStatus()
        _autoStatus.value = status
        return status
    }

    fun refreshStatus() {
        _autoStatus.value = readDiskStatus()
    }

    private fun readDiskStatus(): AutoBackupStatus {
        val file = backupFile
        return if (file.exists() && file.length() > 0L) {
            AutoBackupStatus(exists = true, updatedAtMs = file.lastModified(), sizeBytes = file.length())
        } else {
            AutoBackupStatus()
        }
    }
}
