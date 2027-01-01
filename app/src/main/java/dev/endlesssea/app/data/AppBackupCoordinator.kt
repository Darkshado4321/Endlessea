package dev.endlesssea.app.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.branding.AppLogoManager
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.ui.theme.PaletteStyle
import dev.endlesssea.app.ui.theme.ThemeConfig
import dev.endlesssea.app.ui.theme.ThemeContrastLevel
import dev.endlesssea.app.ui.theme.ThemeDataStore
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
    val locationLabel: String = "Interne",
)

@Singleton
class AppBackupCoordinator @Inject constructor(
    private val backupRepo: DataBackupRepository,
    private val prefs: AppPrefs,
    private val extSettingsStore: ExtensionSettingsStore,
    private val themeDataStore: ThemeDataStore,
    private val appLogoManager: AppLogoManager,
    @ApplicationContext private val context: Context,
) {
    // §p6 : préférences dédiées bibliothèque/profils, incluses dans la
    // sauvegarde sous des clés préfixées (aucun secret : tris, vues,
    // verrous de catégories, attributs d'espace de profil).
    private val libraryPrefs = dev.endlesssea.app.ui.library.LibraryPrefs(context)
    private val profileExtras = dev.endlesssea.app.profiles.ProfileExtrasStore(context)

    private fun withP6Entries(prefsMap: Map<String, Any?>): Map<String, Any?> =
        prefsMap + mapOf(
            "es_p6_library" to org.json.JSONObject(libraryPrefs.exportEntries()).toString(),
            "es_p6_profiles" to org.json.JSONObject(profileExtras.exportEntries()).toString(),
        )

    private fun restoreP6Entries(values: Map<String, Any?>, merge: Boolean): Map<String, Any?> {
        fun entries(key: String): Map<String, String> {
            val raw = values[key] as? String ?: return emptyMap()
            return runCatching {
                val obj = org.json.JSONObject(raw)
                val out = mutableMapOf<String, String>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    (obj.opt(k) as? String)?.let { out[k] = it }
                }
                out
            }.getOrDefault(emptyMap())
        }
        if (values.containsKey("es_p6_library")) {
            libraryPrefs.importEntries(entries("es_p6_library"), merge)
        }
        if (values.containsKey("es_p6_profiles")) {
            profileExtras.importEntries(entries("es_p6_profiles"), merge)
        }
        return values - "es_p6_library" - "es_p6_profiles"
    }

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
            // §backup-3-magasins (ES-010) : DataStore thème + profils
            // (profils lus dans Room par le dépôt). Les secrets ne
            // partent que dans l'export chiffré (ES-012).
            themeEntries = if (includePreferences) exportThemeEntries() else emptyMap(),
        )
        val payload = backupRepo.exportJson(
            portablePrefs = if (includePreferences) {
                withP6Entries(
                    prefs.exportPortablePrefs(includeSecrets = !password.isNullOrBlank()),
                )
            } else {
                emptyMap()
            },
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
            // Auto-backup toujours en clair : aucun secret (ES-012),
            // le dépôt filtre en plus au point d'écriture.
            val json = backupRepo.exportJson(
                portablePrefs = withP6Entries(
                    prefs.exportPortablePrefs(includeSecrets = false),
                ),
                options = BackupExportOptions(
                    extensionSettings = extSettingsStore.exportAll(),
                    themeEntries = exportThemeEntries(),
                ),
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
            error("Aucune sauvegarde locale valide trouvée (interne ou dossier choisi)")
        }
    }

    fun isEncryptedBackup(raw: String): Boolean = PortableBackupCrypto.isEncryptedEnvelope(raw)

    fun inspect(raw: String, password: String? = null): Result<BackupPreview> =
        backupRepo.inspectBackup(raw, password = password)

    suspend fun restore(raw: String, merge: Boolean, password: String? = null): Result<BackupPreview> {
        val result = backupRepo.restore(
            rawInput = raw,
            merge = merge,
            password = password,
            onRestoreExtensionSettings = { settings, doMerge ->
                extSettingsStore.importAll(settings, doMerge)
            },
            onRestorePrefs = { restoredPrefs, doMerge, allowSecrets ->
                prefs.importPortablePrefs(
                    restoreP6Entries(restoredPrefs, doMerge),
                    doMerge,
                    allowSecrets,
                )
            },
            onRestoreThemeEntries = { entries, doMerge ->
                restoreThemeEntries(entries, doMerge)
            },
        )
        if (result.isSuccess) {
            // §backup-restauration (ES-011) : l'alias launcher suit le
            // logo restauré, sans attendre un redémarrage. Un refus du
            // lanceur ne doit pas faire échouer une restauration réussie.
            // §backup-restauration : les flux PlayerUiPrefs (même fichier,
            // magasin séparé) relisent les valeurs restaurées, sans
            // redémarrage — comme AppPrefs/extra/net.
            dev.endlesssea.app.ui.player.PlayerUiPrefs.reload(context)
            appLogoManager.select(prefs.appLogo.value).onFailure { err ->
                EsLog.e(
                    "Backup", "LauncherAlias",
                    "Alias launcher non réappliqué après restauration",
                    err.message ?: "", recoverable = true,
                )
            }
            refreshStatus()
        }
        return result
    }

    /**
     * Entrées brutes du DataStore thème, relues depuis les StateFlow
     * publics de ThemeDataStore (aucune API d'export brut n'existe et
     * ouvrir un second DataStore sur le même fichier planterait).
     * Couverture : toutes les clés persistées connues, y compris
     * thèmes nommés et thème JSON importé.
     */
    private fun exportThemeEntries(): Map<String, Any?> {
        val config = themeDataStore.themeConfig.value
        val entries = linkedMapOf<String, Any?>(
            "theme_mode" to config.themeMode,
            "preferred_dark_mode" to themeDataStore.preferredDarkMode.value,
            "dynamic_color" to config.dynamicColor,
            "accent_key" to config.accentKey,
            "palette_id" to config.paletteId,
            "palette_style" to config.paletteStyle.id,
            "contrast_level" to config.contrastLevel.id,
            "ui_brightness" to config.uiBrightness,
            "text_outline" to config.textOutline,
            "font_id" to config.fontId,
            "custom_themes_json" to themeDataStore.customThemesJson.value,
            "imported_theme_json" to config.customThemeJson,
            "poster_color_intensity" to config.posterColorIntensity,
        )
        config.customAccentArgb?.let { entries["custom_accent_argb"] = it }
        return entries
    }

    /**
     * Réapplique les entrées thème validées par le dépôt. En fusion, on
     * part de la configuration actuelle et on ne remplace que les clés
     * présentes ; en remplacement, on part des défauts pour retrouver
     * exactement le thème sauvegardé.
     */
    private fun restoreThemeEntries(entries: Map<String, Any?>, merge: Boolean) {
        val base = if (merge) themeDataStore.themeConfig.value else ThemeConfig()
        val config = base.copy(
            themeMode = (entries["theme_mode"] as? Int) ?: base.themeMode,
            dynamicColor = (entries["dynamic_color"] as? Boolean) ?: base.dynamicColor,
            accentKey = (entries["accent_key"] as? String) ?: base.accentKey,
            customAccentArgb = when {
                entries.containsKey("custom_accent_argb") ->
                    (entries["custom_accent_argb"] as? Number)?.toLong()
                merge -> base.customAccentArgb
                else -> null
            },
            paletteId = (entries["palette_id"] as? String) ?: base.paletteId,
            paletteStyle = (entries["palette_style"] as? String)
                ?.let(PaletteStyle::of) ?: base.paletteStyle,
            contrastLevel = (entries["contrast_level"] as? String)
                ?.let(ThemeContrastLevel::of) ?: base.contrastLevel,
            uiBrightness = (entries["ui_brightness"] as? Int) ?: base.uiBrightness,
            textOutline = (entries["text_outline"] as? Boolean) ?: base.textOutline,
            fontId = (entries["font_id"] as? String) ?: base.fontId,
            customThemeJson = (entries["imported_theme_json"] as? String)
                ?: if (merge) base.customThemeJson else "",
            posterColorIntensity = (entries["poster_color_intensity"] as? Number)
                ?.toFloat() ?: base.posterColorIntensity,
        )
        themeDataStore.applyFullConfig(config)
        val customThemes = entries["custom_themes_json"] as? String
        when {
            customThemes != null -> themeDataStore.setCustomThemesJson(customThemes)
            !merge -> themeDataStore.setCustomThemesJson("[]")
        }
        // Tranche 2 : setter dedie (validation bornee cote ThemeDataStore),
        // applique meme si le mode restaure est clair/systeme.
        (entries["preferred_dark_mode"] as? Int)?.let {
            themeDataStore.setPreferredDarkMode(it)
        }
    }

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
        // Tranche 15 F (vie privée) : fini le miroir EN CLAIR dans les
        // Documents publics (bibliothèque et historique lisibles hors de
        // l'application). Clair = interne uniquement ; l'extérieur ne se
        // fait que vers le dossier que l'utilisateur a lui-même choisi
        // (SAF ci-dessous) ou par export chiffré manuel. Les anciennes
        // copies publiques restent lisibles en restauration (migration).
        val safOk = mirrorToSafTree(json)
        val status = readDiskStatus(externalSyncedOverride = safOk)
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
            hasCustom -> "Dossier choisi par vous + interne"
            else -> "Interne uniquement (jamais en clair dans les Documents publics)"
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
