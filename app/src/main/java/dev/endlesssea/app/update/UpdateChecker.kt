package dev.endlesssea.app.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import java.io.File
import dev.endlesssea.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Information sur une version publiée sur GitHub Releases. */
data class AppUpdateInfo(
    val tag: String,            // ex. "v0.3.0"
    val name: String,           // titre de la release
    val notes: String,          // changelog Markdown
    val apkUrl: String?,        // asset .apk direct (browser_download_url)
    val apkFileName: String? = null,
    val sha256SumsUrl: String? = null,
)

/**
 * Vérification des mises à jour (mise à jour automatique dès l'ouverture,
 * spec : « mis à jour auto ») : compare la dernière release GitHub à la version installée.
 */
@Singleton
class UpdateChecker @Inject constructor(
    private val http: OkHttpClient,
) {

    companion object {
        const val RELEASES_API =
            "https://api.github.com/repos/Darkshado4321/Endlessea/releases/latest"
        const val RELEASES_PAGE = "https://github.com/Darkshado4321/Endlessea/releases/latest"
    }

    /** Dernière version publiée, ou null si la requête échoue (hors-ligne…). */
    suspend fun latest(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(
                Request.Builder()
                    .url(RELEASES_API)
                    .header("Accept", "application/vnd.github+json")
                    .build(),
            ).execute().use { res ->
                if (!res.isSuccessful) {
                    dev.endlesssea.core.diag.EsLog.e("Update", "UpdateChecker", "GitHub API : HTTP ${res.code}")
                    return@withContext null
                }
                val body = res.body?.string() ?: return@withContext null
                val json = JSONObject(body)
                val assets = json.optJSONArray("assets")
                // On prend le premier .apk NON « debug » : la release publie les
                // deux, et le debug fait 37 Mo contre 12 pour la version
                // normale. Prendre le premier venu servait le mauvais fichier.
                var apkUrl: String? = null
                var apkFileName: String? = null
                var fallbackApkUrl: String? = null
                var fallbackApkFileName: String? = null
                var sha256SumsUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        val url = asset.optString("browser_download_url", null) ?: continue
                        if (name.equals("SHA256SUMS.txt", ignoreCase = true)) {
                            sha256SumsUrl = url
                            continue
                        }
                        if (!name.endsWith(".apk", ignoreCase = true)) continue
                        if (name.contains("debug", ignoreCase = true)) {
                            if (fallbackApkUrl == null) {
                                fallbackApkUrl = url
                                fallbackApkFileName = name
                            }
                        } else if (apkUrl == null) {
                            apkUrl = url
                            apkFileName = name
                        }
                    }
                }
                if (apkUrl == null) {
                    apkUrl = fallbackApkUrl
                    apkFileName = fallbackApkFileName
                }
                AppUpdateInfo(
                    tag = json.optString("tag_name", ""),
                    name = json.optString("name", ""),
                    notes = json.optString("body", ""),
                    apkUrl = apkUrl,
                    apkFileName = apkFileName,
                    sha256SumsUrl = sha256SumsUrl,
                )
            }
        }.getOrNull()
    }

    /** §5 : lance le téléchargement in-app (progression visible via [UpdateDownloadState]). */
    suspend fun downloadUpdate(context: Context, info: AppUpdateInfo) =
        AppUpdateInstaller.download(context.applicationContext, info, http)

    /** `true` si [remoteTag] est strictement plus récent que la version installée. */
    fun isNewer(remoteTag: String): Boolean {
        val installed = BuildConfig.VERSION_NAME
        return compareSemver(remoteTag.trimStart('v'), installed.trimStart('v')) > 0
    }

    /** Comparaison sémantique segmentée « major.minor.patch » (segments manquants = 0). */
    fun compareSemver(a: String, b: String): Int {
        val pa = a.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}

// ---------------------------------------------------------------- état partagé

/** États du téléchargement de MAJ in-app (§5 : tout reste DANS l'app, visible). */
sealed class UpdateDl {
    data object Idle : UpdateDl()
    data class Downloading(val progress: Float, val doneKb: Long, val totalKb: Long) : UpdateDl()
    data class Ready(val file: java.io.File, val info: AppUpdateInfo) : UpdateDl()
    data class Failed(val message: String, val technical: String, val file: java.io.File? = null) : UpdateDl()
}

object UpdateDownloadState {
    val state = kotlinx.coroutines.flow.MutableStateFlow<UpdateDl>(UpdateDl.Idle)
    fun reset() { state.value = UpdateDl.Idle }
}

/**
 * §5 : téléchargement + validation + installation **entièrement dans l'application**.
 * Plus d'intent navigateur ni de bascule hors app au clic « Mettre à jour ».
 */
object AppUpdateInstaller {

    /** Lance (ou relance) le téléchargement de l'APK. Jamais appelé sur le thread UI. */
    suspend fun download(context: Context, info: AppUpdateInfo, http: OkHttpClient) =
        withContext(Dispatchers.IO) {
            val url = info.apkUrl ?: run {
                UpdateDownloadState.state.value = UpdateDl.Failed(
                    "Aucun fichier d'installation dans la release ${info.tag}.",
                    "apkUrl null",
                ); return@withContext
            }
            val dir = File(context.getExternalFilesDir(null), "updates").apply { mkdirs() }
            val target = File(dir, "endless-sea-${info.tag}.apk")
            runCatching {
                UpdateDownloadState.state.value = UpdateDl.Downloading(0f, 0, 0)
                http.newCall(Request.Builder().url(url).header("User-Agent", "EndlessSea").header("Accept", "application/octet-stream").build()).execute().use { res ->
                    if (!res.isSuccessful) {
                        error("HTTP ${res.code} — réessaie dans quelques minutes")
                    }
                    val body = res.body ?: error("flux de téléchargement vide")
                    val total = body.contentLength()
                    val magic = java.io.ByteArrayOutputStream()
                    var doneTotal = 0L
                    val input = body.byteStream()
                    target.outputStream().buffered().use { out ->
                        val buf = ByteArray(65_536)
                        var first = true
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            if (first) {
                                first = false
                                magic.write(buf, 0, minOf(n, 4))
                            }
                            out.write(buf, 0, n)
                            doneTotal += n
                            if (total > 0) {
                                UpdateDownloadState.state.value =
                                    UpdateDl.Downloading(doneTotal.toFloat() / total, doneTotal / 1024, total / 1024)
                            }
                        }
                        out.flush()
                    }
                    if (doneTotal < 100_000) {
                        target.delete()
                        error("Fichier trop petit (${doneTotal / 1024} Ko) — page d'erreur du réseau ?")
                    }
                    if (total > 0 && doneTotal != total) {
                        target.delete()
                        error("Téléchargement incomplet (${doneTotal / 1024}/${total / 1024} Ko)")
                    }
                }
                // Vérifie automatiquement l'empreinte publiée avec la release.
                // Les anciennes releases sans SHA256SUMS restent compatibles.
                info.sha256SumsUrl?.let { sumsUrl ->
                    val assetName = info.apkFileName
                        ?: error("Le nom de l'APK publié est absent : vérification impossible.")
                    val sums = http.newCall(
                        Request.Builder()
                            .url(sumsUrl)
                            .header("User-Agent", "EndlessSea")
                            .header("Accept", "text/plain")
                            .build(),
                    ).execute().use { response ->
                        if (!response.isSuccessful) error("SHA256SUMS.txt : HTTP ${response.code}")
                        val source = response.body?.source()
                            ?: error("SHA256SUMS.txt : réponse vide")
                        val maxBytes = 256L * 1024L
                        if (source.request(maxBytes + 1L)) {
                            error("SHA256SUMS.txt dépasse 256 Kio")
                        }
                        source.readUtf8()
                    }
                    val expected = expectedSha256FromSums(sums, assetName)
                        ?: error("SHA256SUMS.txt ne contient pas l'APK $assetName.")
                    val actual = sha256Of(target)
                    if (!actual.equals(expected, ignoreCase = true)) {
                        target.delete()
                        error("L'empreinte SHA-256 de la mise à jour est invalide : fichier refusé.")
                    }
                }
                // ---- Validation §5 : magic bytes APK (ZIP : « PK ») + package attendu
                val header = target.inputStream().use { it.readBytecode4() }
                if (header == null || header[0] != 0x50.toByte() || header[1] != 0x4B.toByte()) {
                    target.delete()
                    error("Le fichier reçu n'est pas un paquet Android valide.")
                }
                val pm = context.packageManager
                val pkgInfo = pm.getPackageArchiveInfo(target.absolutePath, 0)
                if (pkgInfo == null || pkgInfo.packageName != context.packageName) {
                    target.delete()
                    error("Le paquet téléchargé ne correspond pas à Endless Sea.")
                }
                dev.endlesssea.core.diag.EsLog.e(
                    "Update", "Installer", "Mise à jour ${info.tag} téléchargée et validée",
                )
                UpdateDownloadState.state.value = UpdateDl.Ready(target, info)
            }.onFailure { e ->
                target.delete()
                dev.endlesssea.core.diag.EsLog.e(
                    "Update", "Installer", "MAJ impossible : ${e.message}",
                    details = e.javaClass.simpleName, recoverable = true,
                )
                UpdateDownloadState.state.value = UpdateDl.Failed(
                    "Le téléchargement de la mise à jour a échoué. ${e.message.orEmpty().ifBlank { "" }}",
                    e.javaClass.simpleName + ": " + (e.message ?: ""),
                )
            }
        }

    private fun sha256Of(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(65_536).use { input ->
            val buffer = ByteArray(65_536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun expectedSha256FromSums(raw: String, fileName: String): String? {
        val hex = Regex("^[0-9a-fA-F]{64}$")
        return raw.lineSequence().mapNotNull { line ->
            val clean = line.trim()
            if (clean.length < 66) return@mapNotNull null
            val first = clean.take(64)
            if (hex.matches(first)) {
                val listedName = clean.drop(64).trim().removePrefix("*")
                if (listedName == fileName) first.lowercase() else null
            } else {
                val parts = clean.split(Regex("\\s+"), limit = 2)
                if (parts.size == 2 && parts[0] == fileName && hex.matches(parts[1])) {
                    parts[1].lowercase()
                } else null
            }
        }.firstOrNull()
    }

    /**
     * Installation par session PackageInstaller. L'ancienne voie FileProvider
     * demandait l'autorité packageName + ".fileprovider", alors que le manifeste
     * déclare dev.endlesssea.fileprovider : le système répondait « introuvable ».
     */
    fun install(context: Context, file: File) {
        if (!file.isFile || file.length() < 64 * 1024) {
            UpdateDownloadState.state.value = UpdateDl.Failed(
                "Le fichier d'installation est introuvable ou incomplet. Il devrait être dans le dossier privé updates.",
                file.absolutePath,
                file.takeIf { it.isFile },
            )
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            UpdateDownloadState.state.value = UpdateDl.Failed(
                "Autorise l'installation depuis Endless Sea, puis reviens toucher Installer. Le fichier reste dans ${file.parent}.",
                "canRequestPackageInstalls=false",
                file,
            )
            runCatching {
                context.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
        runCatching { commitSession(context, file) }
            .onFailure { sessionError ->
                runCatching { openWithFileProvider(context, file) }
                    .onFailure { viewError ->
                        dev.endlesssea.core.diag.EsLog.e(
                            "Update", "Installer", "Installation impossible : ${sessionError.message}",
                            details = sessionError.javaClass.simpleName, recoverable = true,
                        )
                        UpdateDownloadState.state.value = UpdateDl.Failed(
                            "L'installateur n'a pas pu ouvrir le fichier. Il est toujours dans ${file.parent}.",
                            "${sessionError.javaClass.simpleName}: ${sessionError.message} / ${viewError.message}",
                            file,
                        )
                    }
            }
    }

    private fun commitSession(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = android.content.pm.PackageInstaller.SessionParams(
            android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL,
        )
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(android.content.pm.PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, file.length()).use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
                session.fsync(out)
            }
            val intent = android.content.Intent(UpdateInstallReceiver.ACTION).setPackage(context.packageName)
            var flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                flags = flags or android.app.PendingIntent.FLAG_MUTABLE
            }
            val pending = android.app.PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
        }
    }

    private fun openWithFileProvider(context: Context, file: File) {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, "dev.endlesssea.fileprovider", file,
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = android.content.ClipData.newRawUri("update", uri)
        }
        context.startActivity(intent)
    }

    private fun java.io.InputStream.readBytecode4(): ByteArray? {
        val b = ByteArray(4)
        var got = 0
        while (got < 4) {
            val n = read(b, got, 4 - got)
            if (n < 0) return if (got == 0) null else b
            got += n
        }
        return b
    }
}
