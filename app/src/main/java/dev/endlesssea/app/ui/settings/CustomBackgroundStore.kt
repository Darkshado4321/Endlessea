package dev.endlesssea.app.ui.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * §es-040 — copie locale de l'image de fond personnalisée.
 *
 * Avant : `bg_image_uri` pointait l'URI SAF choisie ; permission révoquée
 * ou fichier déplacé = fond perdu en silence. Désormais, au choix dans les
 * réglages, l'image est copiée dans le stockage interne de l'application :
 *  - bornée à [CustomBackgroundLogic.MAX_DIMENSION_PX] px de plus grand côté ;
 *  - réencodée (JPEG, ou PNG si transparence), ce qui retire les
 *    métadonnées EXIF (dont la géolocalisation) sans bibliothèque nouvelle ;
 *  - orientation EXIF appliquée avant réencodage, pour ne pas coucher
 *    les photos prises en portrait ;
 *  - nom stable par profil ([CustomBackgroundLogic.fileNameFor]), écrasé
 *    au nouveau choix ; écriture atomique (fichier temporaire + renommage).
 *
 * `bg_image_uri` pointe ensuite la copie locale (`file://…`). Une ancienne
 * URI SAF continue de fonctionner jusqu'au prochain choix (rétrocompat) ;
 * le rendu du fond (agent B) ne lit que `bg_image_uri`, inchangé.
 *
 * Aucun envoi réseau, aucune télémétrie : la copie ne quitte pas l'appareil.
 */
internal object CustomBackgroundStore {

    private fun directory(context: Context): File =
        File(context.filesDir, CustomBackgroundLogic.DIRECTORY_NAME)

    /**
     * Copie [source] en local pour [profileId] (null = global).
     * Échec = [Result.failure], aucun fichier partiel conservé et
     * l'appelant garde l'ancien fond.
     */
    fun copyFromUri(context: Context, source: Uri, profileId: String?): Result<Uri> =
        runCatching {
            val resolver = context.contentResolver

            // 1. Bornes d'abord : ne jamais décoder pleine résolution à l'aveugle.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(source)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            } ?: error("Image illisible")
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Image illisible" }

            // 2. Orientation EXIF (lue avant réencodage, qui la supprime).
            val orientation = runCatching {
                resolver.openInputStream(source)?.use {
                    ExifInterface(it).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            // 3. Décodage échantillonné puis redimensionnement fin borné.
            val options = BitmapFactory.Options().apply {
                inSampleSize = CustomBackgroundLogic.sampleSizeFor(
                    bounds.outWidth,
                    bounds.outHeight,
                )
            }
            val decoded = resolver.openInputStream(source)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: error("Image illisible")

            var bitmap = rotate(decoded, orientation)
            val (targetW, targetH) = CustomBackgroundLogic.boundedDimensions(
                bitmap.width,
                bitmap.height,
            )
            if (targetW != bitmap.width || targetH != bitmap.height) {
                val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
                if (scaled !== bitmap) bitmap.recycle()
                bitmap = scaled
            }

            // 4. Réencodage (EXIF retiré) en écriture atomique.
            val dir = directory(context)
            check(dir.exists() || dir.mkdirs()) { "Stockage interne indisponible" }
            val hasAlpha = bitmap.hasAlpha()
            val target = File(dir, CustomBackgroundLogic.fileNameFor(profileId, hasAlpha))
            val tmp = File(dir, target.name + ".tmp")
            try {
                FileOutputStream(tmp).use { out ->
                    val ok = if (hasAlpha) {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } else {
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    }
                    check(ok) { "Réencodage impossible" }
                }
                if (target.exists()) target.delete()
                check(tmp.renameTo(target)) { "Copie locale impossible" }
            } finally {
                if (tmp.exists()) tmp.delete()
                bitmap.recycle()
            }
            // L'autre extension du même profil ne doit pas survivre : un
            // seul fond par profil, sinon « retirer » laisserait un orphelin.
            val sibling = File(
                dir,
                CustomBackgroundLogic.fileNameFor(profileId, !hasAlpha),
            )
            if (sibling.exists()) sibling.delete()

            Uri.fromFile(target)
        }

    private fun rotate(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    /** Vrai si [uri] est une copie locale de l'atelier (voir logique pure). */
    fun isLocalCopy(uri: String?): Boolean = CustomBackgroundLogic.isLocalCopyUri(uri)

    /**
     * Existence de la copie locale : `true`/`false` pour une copie locale,
     * `null` si l'URI n'en est pas une (ancienne URI SAF, par exemple).
     */
    fun localCopyExists(uri: String?): Boolean? {
        if (!isLocalCopy(uri)) return null
        val path = runCatching { Uri.parse(uri).path }.getOrNull() ?: return false
        return File(path).exists()
    }

    /** Supprime la copie locale désignée par [uri]; sans effet sinon. */
    fun deleteLocalCopy(uri: String?): Boolean {
        if (!isLocalCopy(uri)) return false
        val path = runCatching { Uri.parse(uri).path }.getOrNull() ?: return false
        val file = File(path)
        // Ne jamais supprimer hors du dossier des fonds, même si l'URI
        // persistée a été altérée.
        if (file.parentFile?.name != CustomBackgroundLogic.DIRECTORY_NAME) return false
        return file.exists() && file.delete()
    }
}
