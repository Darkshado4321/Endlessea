package dev.endlesssea.app.local

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
import java.io.File

/**
 * §stockage-public — où atterrissent les téléchargements.
 *
 * Objectif utilisateur : « je ne veux pas que ce soit stocké en privé » et
 * « ça doit marcher à partir d'Android 8 ». On reprend une arborescence par série,
 * que les gestionnaires de fichiers (et l'app elle-même, hors ligne) savent lire :
 *
 * ```
 * <dossier choisi>/
 *   downloads/<Source>/<Titre de la série>/<Épisode>/<Épisode>.mp4
 *   localanime/<Titre de la série>/cover.jpg · details.json · ep01.mp4
 * ```
 *
 * Trois chemins, par ordre de préférence :
 *  1. dossier SAF choisi par l'utilisateur (API 21+, donc Android 8 inclus) ;
 *  2. dossier public « Movies/EndlessSea » en accès direct (API ≤ 28) ;
 *  3. dossier public via MediaStore (API 29+) si aucun dossier n'a été choisi.
 */
object DownloadStorage {

    // §optimisation-vitesse : Regex pré-compilés une fois. [sanitize] est
    // appelé très fréquemment (nom de fichiers, côté téléchargement et scan).
    private val reInvalidChars = Regex("""[\\/:*?"<>|\u0000]""")

    const val DOWNLOADS_DIR = "downloads"
    const val LOCAL_DIR = "localanime"
    const val PUBLIC_ROOT = "EndlessSea"

    fun sanitize(name: String): String {
        val cleaned = name.replace(reInvalidChars, "_").trim()
        if (cleaned.length <= 120) return cleaned.ifBlank { "sans-titre" }
        // La troncature préserve l'extension (avant, elle pouvait la
        // couper et produire un fichier illisible par extension).
        val extension = cleaned.substringAfterLast('.', "")
            .takeIf { it.length in 1..8 && !it.contains(' ') }
        return if (extension != null) {
            cleaned.dropLast(extension.length + 1).take(120 - extension.length - 1) +
                "." + extension
        } else {
            cleaned.take(120)
        }.ifBlank { "sans-titre" }
    }

    /** Racine SAF choisie par l'utilisateur, si elle est toujours accessible. */
    fun root(context: Context, rootUri: String?): DocumentFile? {
        val uri = rootUri?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { DocumentFile.fromTreeUri(context, Uri.parse(uri)) }
            .getOrNull()?.takeIf { it.canWrite() }
    }

    /** Crée (ou retrouve) une chaîne de sous-dossiers. */
    fun mkdirs(parent: DocumentFile, segments: List<String>): DocumentFile? {
        var cur: DocumentFile? = parent
        for (seg in segments) {
            val name = sanitize(seg)
            val existing = cur?.findFile(name)
            cur = if (existing != null && existing.isDirectory) existing else cur?.createDirectory(name)
            if (cur == null) return null
        }
        return cur
    }

    /** Dossier public historique (visible dans tous les gestionnaires de fichiers). */
    fun publicDir(sub: List<String>): File {
        val base = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            "EndlessSea",
        )
        val target = sub.fold(base) { acc, s -> File(acc, sanitize(s)) }
        target.mkdirs()
        return target
    }

    /**
     * Publie un fichier terminé à son emplacement définitif.
     * Retourne l'URI finale (content:// ou file://), ou null en cas d'échec.
     */
    fun publish(
        context: Context,
        rootUri: String?,
        relativeDirs: List<String>,
        fileName: String,
        source: File,
    ): String? {
        // §carte-sd : on tente le dossier choisi (SAF) ; si la carte refuse
        // l'écriture — cas fréquent des SD externes — on NE renvoie PAS d'échec :
        // on recopie le fichier dans le stockage public.
        val tree = root(context, rootUri)
        if (tree != null) {
            val viaTree = runCatching {
                val dir = mkdirs(tree, relativeDirs) ?: return@runCatching null
                dir.findFile(fileName)?.delete()
                val doc = dir.createFile(mimeFor(fileName), fileName) ?: return@runCatching null
                val written = context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                    source.inputStream().use { it.copyTo(out) }
                }
                if (written == null || written != source.length()) {
                    runCatching { doc.delete() }
                    null
                } else {
                    doc.uri.toString()
                }
            }.getOrNull()
            if (viaTree != null) {
                source.delete()
                return viaTree
            }
            // sinon : on continue sur le stockage public (repli)
        }
        // Pas de dossier choisi (ou carte SD en lecture seule) : stockage public.
        return runCatching {
            if (Build.VERSION.SDK_INT <= 28 || Environment.isExternalStorageLegacy()) {
                val dir = publicDir(relativeDirs)
                val out = File(dir, sanitize(fileName))
                source.copyTo(out, overwrite = true)
                check(out.length() == source.length()) { "Copie publique incomplète" }
                android.media.MediaScannerConnection.scanFile(context, arrayOf(out.absolutePath), arrayOf(mimeFor(fileName)), null)
                source.delete()
                Uri.fromFile(out).toString()
            } else {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Video.Media.IS_PENDING, 1)
                    put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, sanitize(fileName))
                    put(android.provider.MediaStore.Video.Media.MIME_TYPE, mimeFor(fileName))
                    put(
                        android.provider.MediaStore.Video.Media.RELATIVE_PATH,
                        (listOf(Environment.DIRECTORY_MOVIES, "EndlessSea") + relativeDirs.map { sanitize(it) })
                            .joinToString("/"),
                    )
                }
                val uri = context.contentResolver.insert(
                    android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values,
                ) ?: return null
                try {
                    val output = context.contentResolver.openOutputStream(uri)
                        ?: throw java.io.IOException("Impossible d’ouvrir le fichier public")
                    val written = output.use { out ->
                        source.inputStream().use { it.copyTo(out) }
                    }
                    check(written == source.length()) { "Copie publique incomplète" }
                    val ready = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Video.Media.IS_PENDING, 0)
                    }
                    check(context.contentResolver.update(uri, ready, null, null) > 0)
                    source.delete()
                    uri.toString()
                } catch (e: Exception) {
                    context.contentResolver.delete(uri, null, null)
                    throw e
                }
            }
        }.getOrNull()
    }

    /** Écrit un petit fichier texte (details.json) à côté de la série. */
    fun writeText(
        context: Context,
        rootUri: String?,
        relativeDirs: List<String>,
        fileName: String,
        content: String,
    ) {
        val tree = root(context, rootUri)
        runCatching {
            if (tree != null) {
                val dir = mkdirs(tree, relativeDirs) ?: return
                val existing = dir.findFile(fileName)
                val doc = existing ?: dir.createFile("application/json", fileName) ?: return
                context.contentResolver.openOutputStream(doc.uri, "wt")?.use {
                    it.write(content.toByteArray())
                }
            } else {
                File(publicDir(relativeDirs), sanitize(fileName)).writeText(content)
            }
        }
    }

    /** Télécharge l'affiche à côté de la série (cover.jpg). */
    fun writeCover(
        context: Context,
        rootUri: String?,
        relativeDirs: List<String>,
        imageUrl: String?,
    ) {
        val url = imageUrl?.takeIf { it.startsWith("http") } ?: return
        runCatching {
            val client = dev.endlesssea.core.net.HttpClients.baseBuilder().build()
            client.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { res ->
                if (!res.isSuccessful) return
                val body = res.body ?: return
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(32 * 1024)
                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (out.size() + read > 8 * 1024 * 1024) return
                        out.write(buffer, 0, read)
                    }
                }
                val bytes = out.toByteArray()
                if (bytes.isEmpty()) return
                val tree = root(context, rootUri)
                if (tree != null) {
                    val dir = mkdirs(tree, relativeDirs) ?: return
                    if (dir.findFile("cover.jpg") != null) return
                    val doc = dir.createFile("image/jpeg", "cover.jpg") ?: return
                    context.contentResolver.openOutputStream(doc.uri)?.use { it.write(bytes) }
                } else {
                    val f = File(publicDir(relativeDirs), "cover.jpg")
                    if (!f.exists()) f.writeBytes(bytes)
                }
            }
        }
    }

    /**
     * Publie un fichier compagnon (audio séparé, sous-titre) dans le même dossier que la vidéo.
     * Ne passe pas par la collection Vidéo : un.vtt ou.m4a n'est pas une vidéo.
     */
    fun publishSidecar(
        context: Context,
        rootUri: String?,
        relativeDirs: List<String>,
        fileName: String,
        source: File,
    ): String? {
        val safe = sanitize(fileName)
        val mime = mimeFor(safe)
        val tree = root(context, rootUri)
        if (tree != null) {
            val viaTree = runCatching {
                val dir = mkdirs(tree, relativeDirs) ?: return@runCatching null
                dir.findFile(safe)?.delete()
                val doc = dir.createFile(mime, safe) ?: return@runCatching null
                val written = context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                    source.inputStream().use { it.copyTo(out) }
                }
                if (written == null || written != source.length()) {
                    runCatching { doc.delete() }
                    return@runCatching null
                }
                doc.uri.toString()
            }.getOrNull()
            if (viaTree != null) {
                source.delete()
                return viaTree
            }
        }
        return runCatching {
            if (Build.VERSION.SDK_INT <= 28 || Environment.isExternalStorageLegacy()) {
                val out = File(publicDir(relativeDirs), safe)
                source.copyTo(out, overwrite = true)
                check(out.length() == source.length()) { "Copie du sidecar incomplète" }
                source.delete()
                Uri.fromFile(out).toString()
            } else {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, safe)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                    put(
                        android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                        (listOf(Environment.DIRECTORY_MOVIES, PUBLIC_ROOT) + relativeDirs.map { sanitize(it) })
                            .joinToString("/"),
                    )
                }
                val collection = android.provider.MediaStore.Files.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = context.contentResolver.insert(collection, values) ?: return null
                try {
                    val written = context.contentResolver.openOutputStream(uri)?.use { out ->
                        source.inputStream().use { it.copyTo(out) }
                    } ?: throw java.io.IOException("Sidecar public impossible à ouvrir")
                    check(written == source.length()) { "Copie du sidecar incomplète" }
                    val ready = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    check(context.contentResolver.update(uri, ready, null, null) > 0)
                    source.delete()
                    uri.toString()
                } catch (e: Exception) {
                    // Pas d'entrée pending orpheline dans MediaStore.
                    runCatching { context.contentResolver.delete(uri, null, null) }
                    throw e
                }
            }
        }.getOrNull()
    }

    private fun mimeFor(name: String) = when (name.substringAfterLast('.', "").lowercase()) {
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "ts" -> "video/mp2t"
        "m4a", "aac" -> "audio/mp4"
        "srt" -> "application/x-subrip"
        "vtt" -> "text/vtt"
        "ass", "ssa" -> "text/x-ssa"
        "jpg", "jpeg" -> "image/jpeg"
        "json" -> "application/json"
        else -> "video/mp4"
    }
}
