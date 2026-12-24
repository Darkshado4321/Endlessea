package dev.endlesssea.player

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.File

data class LocalSidecar(val uri: String, val name: String, val role: String)

/**
 * Names written beside a downloaded video : `film.audio.m4a`, `film.fr.vtt`.
 * Also accepts the language-first spellings other tools write
 * (`film.fr.audio.m4a`, `film.audio.fr.m4a`) and a bare `film.srt`.
 * A `.part` suffix (download still in progress) never matches : its
 * extension is `part`, so a partial sidecar is not offered as a track.
 */
fun sidecarRole(videoName: String, candidate: String): String? {
    val stem = videoName.substringBeforeLast('.').lowercase()
    if (stem.isBlank()) return null
    val other = candidate.substringAfterLast('/').lowercase()
    if (!other.startsWith("$stem.")) return null
    val ext = other.substringAfterLast('.')
    val middle = other.removePrefix("$stem.").substringBeforeLast('.')
    val parts = middle.split('.')
    val isAudioName = parts.any { it == "audio" || it.startsWith("audio-") }
    return when {
        isAudioName && ext in setOf("m4a", "mp4", "webm", "aac", "ts", "mp3", "opus", "ogg", "flac") -> "audio"
        ext in setOf("srt", "vtt", "ass", "ssa", "ttml", "dfxp", "lrc", "sbv", "smi", "sami", "sub", "mpl", "mpl2") -> "subtitle"
        else -> null
    }
}

/** Best-effort lookup of audio and subtitle files saved next to a local video. Never throws. */
fun discoverLocalSidecars(context: Context, videoUri: String): List<LocalSidecar> = runCatching {
    val uri = Uri.parse(videoUri)
    val names = when (uri.scheme) {
        "file", null -> fileSiblings(uri)
        "content" -> contentSiblings(context, uri)
        else -> emptyList()
    }
    val videoName = names.firstOrNull { it.second == videoUri }?.first
        ?: if (uri.scheme == "file" || uri.scheme == null) {
            File(uri.path ?: videoUri).name.takeIf { it.isNotBlank() }
        } else {
            uri.lastPathSegment?.substringAfterLast('/')
        }
        ?: return emptyList()
    names.mapNotNull { (name, found) ->
        if (found == videoUri) return@mapNotNull null
        sidecarRole(videoName, name)?.let { LocalSidecar(found, name, it) }
    }
        .distinctBy { it.uri }
        // Deterministic order : the caller picks the first audio sidecar,
        // and directory listing order must not choose the language.
        .sortedWith(compareBy({ it.role }, { it.name.lowercase() }))
}.getOrDefault(emptyList())

private fun fileSiblings(uri: Uri): List<Pair<String, String>> {
    val file = File(uri.path ?: return emptyList())
    val parent = file.parentFile ?: return emptyList()
    // Files only, non-empty : a directory or a zero-byte leftover named
    // like a sidecar would otherwise be offered as a track and fail
    // silently in the player.
    return parent.listFiles()
        ?.filter { it.isFile && it.length() > 0L }
        ?.map { it.name to Uri.fromFile(it).toString() }
        .orEmpty() + (file.name to uri.toString())
}

private fun contentSiblings(context: Context, uri: Uri): List<Pair<String, String>> {
    val found = linkedMapOf<String, String>()
    val name = queryName(context, uri) ?: uri.lastPathSegment?.substringAfterLast('/')
    if (name != null) found[name] = uri.toString()
    documentSiblings(context, uri).forEach { found[it.first] = it.second }
    // MediaStore matches by name across every folder : it only fills gaps.
    // Letting it overwrite a same-folder document sibling could attach
    // another episode's subtitles (same file name, different folder).
    mediaStoreSiblings(context, name).forEach { found.putIfAbsent(it.first, it.second) }
    return found.map { it.key to it.value }
}

private fun queryName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

private fun documentSiblings(context: Context, uri: Uri): List<Pair<String, String>> = runCatching {
    val docId = DocumentsContract.getDocumentId(uri)
    val parent = docId.substringBeforeLast('/')
    if (parent == docId || uri.authority == null) return emptyList()
    val children = DocumentsContract.buildChildDocumentsUri(uri.authority, parent)
    context.contentResolver.query(
        children,
        arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        ),
        null, null, null,
    )?.use { cursor ->
        val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        buildList {
            while (cursor.moveToNext()) {
                val childName = cursor.getString(nameCol) ?: continue
                val childId = cursor.getString(idCol) ?: continue
                if (mimeCol >= 0 &&
                    cursor.getString(mimeCol) == DocumentsContract.Document.MIME_TYPE_DIR
                ) continue
                if (sizeCol >= 0 && !cursor.isNull(sizeCol) && cursor.getLong(sizeCol) == 0L) continue
                val child = DocumentsContract.buildDocumentUri(uri.authority, childId)
                add(childName to child.toString())
            }
        }
    }.orEmpty()
}.getOrDefault(emptyList())

private fun mediaStoreSiblings(context: Context, videoName: String?): List<Pair<String, String>> {
    if (videoName.isNullOrBlank()) return emptyList()
    val stem = videoName.substringBeforeLast('.')
    val volume = if (android.os.Build.VERSION.SDK_INT >= 29) MediaStore.VOLUME_EXTERNAL else "external"
    val collection = MediaStore.Files.getContentUri(volume)
    return runCatching {
        context.contentResolver.query(
            collection,
            arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
            ),
            // Escape LIKE wildcards : "_" is common in episode names and
            // would otherwise match any character (other episodes).
            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\'",
            arrayOf(stem.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + ".%"),
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            buildList {
                while (cursor.moveToNext()) {
                    val childName = cursor.getString(nameCol) ?: continue
                    if (sizeCol >= 0 && !cursor.isNull(sizeCol) && cursor.getLong(sizeCol) == 0L) continue
                    val id = cursor.getLong(idCol)
                    add(childName to android.content.ContentUris.withAppendedId(collection, id).toString())
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())
}
