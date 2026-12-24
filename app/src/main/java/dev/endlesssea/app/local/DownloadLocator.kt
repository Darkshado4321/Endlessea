package dev.endlesssea.app.local

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/**
 * §emplacement : retrouve un fichier téléchargé même si l'emplacement de
 * téléchargement a changé depuis.
 *
 * Un téléchargement enregistre une URI absolue. Si l'utilisateur déplace son
 * dossier (interne → carte SD, par exemple), cette URI peut ne plus répondre.
 * On cherche alors le même nom de fichier dans tous les emplacements connus,
 * pour que lecture, pastille « hors ligne » et suppression se comportent
 * EXACTEMENT de la même façon qu'avant le changement.
 */
object DownloadLocator {

    /**
     * Vrai si l'URI est encore lisible telle quelle ET non vide : un
     * fichier tronqué à zéro octet (téléchargement interrompu, copie
     * ratée) s'ouvrait sans erreur puis échouait dans le lecteur avec un
     * message générique, au lieu d'être écarté dès la sélection.
     */
    fun exists(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return runCatching {
            val uri = Uri.parse(uriString)
            when (uri.scheme) {
                "content" -> {
                    val size = runCatching {
                        context.contentResolver.query(
                            uri,
                            arrayOf(android.provider.OpenableColumns.SIZE),
                            null, null, null,
                        )?.use { cursor ->
                            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
                        }
                    }.getOrNull()
                    if (size != null) {
                        size > 0L
                    } else {
                        context.contentResolver.openInputStream(uri)?.use { it.read() >= 0 } ?: false
                    }
                }
                "file", null -> java.io.File(uri.path ?: uriString)
                    .let { it.isFile && it.canRead() && it.length() > 0L }
                else -> false
            }
        }.getOrDefault(false)
    }

    /** Un fichier `.part` est un téléchargement en cours : jamais lisible. */
    fun isPartial(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val clean = uriString.substringBefore('?').substringBefore('#')
        return clean.endsWith(".part", ignoreCase = true)
    }

    /** Lisible et complet : ce qu'un chemin de lecture hors-ligne exige. */
    fun isPlayable(context: Context, uriString: String?): Boolean =
        !isPartial(uriString) && exists(context, uriString)

    /**
     * URI réellement lisible pour ce téléchargement : l'originale si elle
     * répond, sinon le même nom de fichier retrouvé dans un emplacement connu.
     */
    fun resolve(context: Context, targetUri: String?, fileName: String, roots: List<String>): String? {
        if (exists(context, targetUri)) return targetUri
        val wanted = fileName.removeSuffix(".part")
        roots.filter { it.isNotBlank() }.forEach { root ->
            val found = runCatching { search(context, Uri.parse(root), wanted, 0) }.getOrNull()
            if (found != null && exists(context, found)) return found
        }
        // Introuvable : le dire (null) plutôt que rendre l'URI morte, que
        // les appelants prenaient pour un fichier retrouvé.
        return null
    }

    private fun search(context: Context, treeUri: Uri, fileName: String, depth: Int): String? {
        if (depth > 3) return null
        val doc = runCatching {
            if (android.provider.DocumentsContract.isTreeUri(treeUri)) {
                DocumentFile.fromTreeUri(context, treeUri)
            } else {
                DocumentFile.fromSingleUri(context, treeUri)
            }
        }.getOrNull() ?: return null
        doc.listFiles().forEach { child ->
            if (child.isDirectory) {
                search(context, child.uri, fileName, depth + 1)?.let { return it }
            } else if (child.name.equals(fileName, ignoreCase = true) &&
                child.length() > 0L
            ) {
                return child.uri.toString()
            }
        }
        return null
    }
}
