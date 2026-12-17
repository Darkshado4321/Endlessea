package dev.endlesssea.app.data

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.data.backup.BackupExportOptions
import dev.endlesssea.data.backup.BackupPreview
import dev.endlesssea.data.backup.DataBackupRepository
import dev.endlesssea.data.backup.PortableBackupCrypto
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
    val slotCount: Int = 0,
    val externalSynced: Boolean = false,
    val customFolderConfigured: Boolean = false,
    val locationLabel: String = "Interne + Documents/EndlessSea",
)

@Singleton
class AppBackupCoordinator @Inject constructor(
    private val backupRepo: DataBackupRepository,
    private val prefs: AppPrefs,
    private val extSettingsStore: ExtensionSettingsStore,
    @ApplicationContext private val context: Context,
) {
    private val backupsDir: File
        get() = File(context.filesDir, "backups")

    private fun internalSlotFile(slot: Int): File =
        File(backupsDir, slotFileName(slot))

    private val legacyInternalFile: File
        get() = File(backupsDir, "endlesssea_autobackup.json")

    private val _autoStatus = MutableStateFlow(readDiskStatus())
    val autoStatus: StateFlow<AutoBackupStatus> = _autoStatus

    suspend fun exportJson(
        writeLocalSnapshot: Boolean = true,
        includeRepos: Boolean = true,
        includeExtensions: Boolean = true,
        includeSkipButtons: Boolean = true,
        includePreferences: Boolean = true,
        password: String? = null,
    ): Result<String> = runCatching {
        val options = BackupExportOptions(
            includeRepos = includeRepos,
            includeExtensions = includeExtensions,
            includeSkipButtons = includeSkipButtons,
            includePreferences = includePreferences,
            extensionSettings = if (includeExtensions) extSettingsStore.exportAll() else emptyMap(),
        )
        val payload = backupRepo.exportJson(
            portablePrefs = if (includePreferences) prefs.exportPortablePrefs() else emptyMap(),
            options = options,
            password = password,
        )
        if (writeLocalSnapshot && prefs.autoLocalBackup.value && password.isNullOrBlank()) {
            writeSnapshot(payload)
        }
        payload
    }

    suspend fun writeLocalBackupNow(): Result<AutoBackupStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val json = backupRepo.exportJson(
                portablePrefs = prefs.exportPortablePrefs(),
                options = BackupExportOptions(extensionSettings = extSettingsStore.exportAll()),
            )
            writeSnapshot(json)
        }
    }

    suspend fun backupIfDue(maxAgeMs: Long = 6L * 3_600_000L) {
        if (!prefs.autoLocalBackup.value) return
        val newest = internalSlotFile(1).takeIf { it.exists() && it.length() > 0L }
            ?: legacyInternalFile.takeIf { it.exists() && it.length() > 0L }
        val due = newest == null || (System.currentTimeMillis() - newest.lastModified() >= maxAgeMs)
        if (!due) return
        runCatching { writeLocalBackupNow().getOrThrow() }.onFailure { err ->
            EsLog.e("Backup", "AutoSnapshot", "Échec sauvegarde auto", err.message ?: "", recoverable = true)
        }
    }

    suspend fun readLatestLocalBackup(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val candidates = collectBackupCandidates()
            for (raw in candidates) {
                if (backupRepo.inspectBackup(raw).isSuccess || isEncryptedBackup(raw)) {
                    return@runCatching raw
                }
            }
            error("Aucune sauvegarde locale valide trouvée (interne ou Documents/EndlessSea)")
        }
    }

    fun isEncryptedBackup(raw: String): Boolean = PortableBackupCrypto.isEncryptedEnvelope(raw)

    fun inspect(raw: String, password: String? = null): Result<BackupPreview> =
        backupRepo.inspectBackup(raw, password = password)

    suspend fun restore(raw: String, merge: Boolean, password: String? = null): Result<BackupPreview> =
        backupRepo.restore(
            rawInput = raw,
            merge = merge,
            password = password,
            onRestoreExtensionSettings = { settings, doMerge ->
                extSettingsStore.importAll(settings, doMerge)
            },
            onRestorePrefs = { restoredPrefs, doMerge ->
                prefs.importPortablePrefs(restoredPrefs, doMerge)
            },
        )

    fun setCustomBackupTreeUri(uriString: String?) {
        prefs.setBackupTreeUri(uriString)
        refreshStatus()
    }

    fun refreshStatus() {
        _autoStatus.value = readDiskStatus()
    }

    private fun writeSnapshot(json: String): AutoBackupStatus {
        // Validation stricte avant rotation pour ne jamais écraser un instantané sain
        backupRepo.inspectBackup(json).getOrThrow()

        writeInternalRotating(json)
        val mediaStoreOk = mirrorToPublicDocuments(json)
        val safOk = mirrorToSafTree(json)
        val status = readDiskStatus(externalSyncedOverride = mediaStoreOk || safOk)
        _autoStatus.value = status
        return status
    }

    private fun writeInternalRotating(json: String) {
        val dir = backupsDir
        dir.mkdirs()
        for (slot in MAX_SLOTS downTo 2) {
            val older = internalSlotFile(slot)
            val prev = internalSlotFile(slot - 1)
            if (prev.exists() && prev.length() > 0L) {
                prev.copyTo(older, overwrite = true)
            }
        }
        val slot1 = internalSlotFile(1)
        val tmp = File(dir, "${slot1.name}.tmp")
        tmp.writeText(json, Charsets.UTF_8)
        if (!tmp.renameTo(slot1)) {
            slot1.writeText(json, Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun mirrorToSafTree(json: String): Boolean {
        val treeRaw = prefs.backupTreeUri.value ?: return false
        return runCatching {
            val treeUri = Uri.parse(treeRaw)
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: return false
            if (!root.canWrite()) return false
            // Rotation 2 -> 3, 1 -> 2, puis écriture de _1
            for (slot in MAX_SLOTS downTo 2) {
                val srcFile = root.findFile(slotFileName(slot - 1)) ?: continue
                val payload = context.contentResolver.openInputStream(srcFile.uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                }?.takeIf { it.isNotBlank() } ?: continue
                writeSafSlot(root, slot, payload)
            }
            writeSafSlot(root, 1, json)
        }.onFailure { err ->
            EsLog.e("Backup", "SafMirror", "Échec copie SAF", err.message ?: "", recoverable = true)
        }.getOrDefault(false)
    }

    private fun writeSafSlot(root: DocumentFile, slot: Int, content: String): Boolean {
        val name = slotFileName(slot)
        val existing = root.findFile(name)
        val target = existing ?: root.createFile("application/json", name) ?: return false
        return context.contentResolver.openOutputStream(target.uri, "wt")?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            true
        } ?: false
    }

    private fun mirrorToPublicDocuments(json: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = MediaStore.Files.getContentUri("external")
                for (slot in MAX_SLOTS downTo 2) {
                    val prev = readMediaStoreSlot(collection, slot - 1)
                    if (!prev.isNullOrBlank()) {
                        writeMediaStoreSlot(collection, slot, prev)
                    }
                }
                writeMediaStoreSlot(collection, 1, json)
            } else {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return false
                @Suppress("DEPRECATION")
                val docsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
                val targetDir = File(docsRoot, EXTERNAL_SUBDIR)
                if (!targetDir.exists()) targetDir.mkdirs()
                for (slot in MAX_SLOTS downTo 2) {
                    val prev = File(targetDir, slotFileName(slot - 1))
                    if (prev.exists() && prev.length() > 0L) {
                        prev.copyTo(File(targetDir, slotFileName(slot)), overwrite = true)
                    }
                }
                val slot1 = File(targetDir, slotFileName(1))
                val tmp = File(targetDir, "${slot1.name}.tmp")
                tmp.writeText(json, Charsets.UTF_8)
                if (!tmp.renameTo(slot1)) {
                    slot1.writeText(json, Charsets.UTF_8)
                    tmp.delete()
                }
                true
            }
        }.onFailure { err ->
            EsLog.e("Backup", "ExternalDocuments", "Copie Documents/EndlessSea ignorée", err.message ?: "", recoverable = true)
        }.getOrDefault(false)
    }

    private fun findMediaStoreSlotUri(collection: Uri, slot: Int): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val relPath = "${Environment.DIRECTORY_DOCUMENTS}/$EXTERNAL_SUBDIR/"
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val args = arrayOf(slotFileName(slot), relPath)
        context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                return Uri.withAppendedPath(collection, id.toString())
            }
        }
        return null
    }

    private fun readMediaStoreSlot(collection: Uri, slot: Int): String? {
        val uri = findMediaStoreSlotUri(collection, slot) ?: return null
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            }
        }.getOrNull()
    }

    private fun writeMediaStoreSlot(collection: Uri, slot: Int, content: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val relPath = "${Environment.DIRECTORY_DOCUMENTS}/$EXTERNAL_SUBDIR"
        val existing = findMediaStoreSlotUri(collection, slot)
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (existing != null) {
            val wrote = runCatching {
                context.contentResolver.openOutputStream(existing, "wt")?.use { out ->
                    out.write(bytes)
                    true
                } ?: false
            }.getOrDefault(false)
            if (wrote) return true
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, slotFileName(slot))
            put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val inserted = context.contentResolver.insert(collection, values) ?: return false
        val ok = runCatching {
            context.contentResolver.openOutputStream(inserted, "w")?.use { out ->
                out.write(bytes)
                true
            } ?: false
        }.getOrDefault(false)
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        runCatching { context.contentResolver.update(inserted, values, null, null) }
        return ok
    }

    private fun collectBackupCandidates(): List<String> {
        val ordered = mutableListOf<Pair<Long, String>>()
        for (slot in 1..MAX_SLOTS) {
            val f = internalSlotFile(slot)
            if (f.exists() && f.length() > 0L) {
                runCatching { f.readText(Charsets.UTF_8) }.getOrNull()?.let { ordered += f.lastModified() to it }
            }
        }
        legacyInternalFile.takeIf { it.exists() && it.length() > 0L }?.let { f ->
            runCatching { f.readText(Charsets.UTF_8) }.getOrNull()?.let { ordered += f.lastModified() to it }
        }
        prefs.backupTreeUri.value?.let { rawTree ->
            runCatching {
                val root = DocumentFile.fromTreeUri(context, Uri.parse(rawTree))
                for (slot in 1..MAX_SLOTS) {
                    val f = root?.findFile(slotFileName(slot)) ?: continue
                    val raw = context.contentResolver.openInputStream(f.uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    }
                    if (!raw.isNullOrBlank()) ordered += f.lastModified() to raw
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Files.getContentUri("external")
            for (slot in 1..MAX_SLOTS) {
                readMediaStoreSlot(collection, slot)?.takeIf { it.isNotBlank() }?.let { raw ->
                    ordered += (System.currentTimeMillis() - slot * 1000L) to raw
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), EXTERNAL_SUBDIR)
            for (slot in 1..MAX_SLOTS) {
                val f = File(dir, slotFileName(slot))
                if (f.exists() && f.length() > 0L) {
                    runCatching { f.readText(Charsets.UTF_8) }.getOrNull()?.let { ordered += f.lastModified() to it }
                }
            }
        }
        return ordered.sortedByDescending { it.first }.map { it.second }.distinct()
    }

    private fun readDiskStatus(externalSyncedOverride: Boolean? = null): AutoBackupStatus {
        val slots = (1..MAX_SLOTS).map { internalSlotFile(it) }.filter { it.exists() && it.length() > 0L }
        val legacy = legacyInternalFile.takeIf { it.exists() && it.length() > 0L }
        val newest = slots.firstOrNull() ?: legacy
        val hasCustom = !prefs.backupTreeUri.value.isNullOrBlank()
        val extPresent = externalSyncedOverride ?: hasExternalMediaStoreCopy()
        val label = when {
            hasCustom && extPresent -> "Dossier choisi + Documents/$EXTERNAL_SUBDIR"
            hasCustom -> "Dossier personnalisé + interne"
            extPresent -> "Documents/$EXTERNAL_SUBDIR + interne"
            else -> "Interne (Documents/$EXTERNAL_SUBDIR au prochain export)"
        }
        return if (newest != null) {
            AutoBackupStatus(
                exists = true,
                updatedAtMs = newest.lastModified(),
                sizeBytes = newest.length(),
                slotCount = slots.size.coerceAtLeast(1),
                externalSynced = extPresent,
                customFolderConfigured = hasCustom,
                locationLabel = label,
            )
        } else {
            AutoBackupStatus(
                exists = false,
                slotCount = 0,
                externalSynced = extPresent,
                customFolderConfigured = hasCustom,
                locationLabel = label,
            )
        }
    }

    private fun hasExternalMediaStoreCopy(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            val slot1 = File(
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), EXTERNAL_SUBDIR),
                slotFileName(1),
            )
            return slot1.exists() && slot1.length() > 0L
        }
        return runCatching {
            findMediaStoreSlotUri(MediaStore.Files.getContentUri("external"), 1) != null
        }.getOrDefault(false)
    }

    companion object {
        const val MAX_SLOTS = 3
        const val EXTERNAL_SUBDIR = "EndlessSea"

        fun slotFileName(slot: Int): String = "endlesssea_autobackup_${slot.coerceIn(1, MAX_SLOTS)}.json"
    }
}
