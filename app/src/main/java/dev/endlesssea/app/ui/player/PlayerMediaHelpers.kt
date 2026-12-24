package dev.endlesssea.app.ui.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

data class DanmakuComment(
    val id: String,
    val timeMs: Long,
    val text: String,
    val colorArgb: Long = 0xFFFFFFFFL,
)

object PlayerMediaHelpers {

    // Tranche 15-D : boutons script personnalisés retirés (aucun
    // moteur, aucune UI, scripts arbitraires écartés) ; la clé de
    // stockage historique reste conservée telle quelle.

    /** Parses Bilibili/Niconico XML (`<d p="timeSec,mode,size,decColor,...">text</d>`) or JSON danmaku list. */
    fun parseDanmakuPayload(raw: String): List<DanmakuComment> {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return emptyList()
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            return runCatching {
                val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed).optJSONArray("comments") ?: JSONArray()
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val time = (o.optDouble("timeMs", -1.0)).takeIf { it >= 0 }
                        ?: ((o.optDouble("time", 0.0)) * 1000.0)
                    val txt = o.optString("text").ifBlank { o.optString("m") }.trim()
                    if (txt.isBlank()) return@mapNotNull null
                    DanmakuComment(
                        id = "dm_$i",
                        timeMs = time.toLong().coerceAtLeast(0L),
                        text = txt,
                        colorArgb = o.optLong("color", 0xFFFFFFFFL),
                    )
                }.sortedBy { it.timeMs }
            }.getOrDefault(emptyList())
        }
        val rx = Regex("""<d\s+p="([^"]+)"[^>]*>(.*?)</d>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return rx.findAll(trimmed).mapIndexedNotNull { idx, match ->
            val parts = match.groupValues[1].split(',')
            val sec = parts.getOrNull(0)?.toDoubleOrNull() ?: return@mapIndexedNotNull null
            val rgb = parts.getOrNull(3)?.toLongOrNull()?.and(0xFFFFFFL) ?: 0xFFFFFFL
            val txt = dev.endlesssea.core.text.HtmlEntities.decodeRequired(match.groupValues[2]).trim()
            if (txt.isBlank()) null
            else DanmakuComment("xml_$idx", (sec * 1000.0).toLong().coerceAtLeast(0L), txt, 0xFF000000L or rgb)
        }.sortedBy { it.timeMs }.toList()
    }

    /**
     * Capture d'image. Tranche 14-N : nom de fichier modèle, réplique
     * courante dessinée sur l'image si demandée, note locale en
     * description MediaStore. Sans ces options, comportement historique.
     */
    suspend fun captureVideoScreenshot(
        context: Context,
        videoSurface: View?,
        format: String,
        fileName: String? = null,
        subtitleText: String? = null,
        note: String? = null,
    ): Result<String> = withContext(Dispatchers.Main) {
        runCatching {
            val bitmap = when (videoSurface) {
                is TextureView -> videoSurface.bitmap ?: error("Surface vidéo indisponible")
                is SurfaceView -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || !videoSurface.holder.surface.isValid) {
                        error("Capture SurfaceView requiert Android 7+ pendant la lecture")
                    }
                    val w = videoSurface.width.coerceAtLeast(1)
                    val h = videoSurface.height.coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val copyOk = suspendCancellableCoroutine { cont ->
                        PixelCopy.request(
                            videoSurface,
                            bmp,
                            { code -> cont.resume(code == PixelCopy.SUCCESS) },
                            Handler(Looper.getMainLooper()),
                        )
                    }
                    if (!copyOk) {
                        bmp.recycle()
                        error("Impossible de capturer l'image GPU")
                    }
                    bmp
                }
                else -> error("Activez le rendu texture ou lisez une vidéo pour capturer")
            }

            // Dessiner la réplique avant écriture, sur le fil principal.
            if (!subtitleText.isNullOrBlank()) {
                drawSubtitleOnBitmap(bitmap, subtitleText)
            }
            withContext(Dispatchers.IO) {
                val safeFmt = format.lowercase().takeIf { it in setOf("png", "jpg", "webp") } ?: "png"
                val compressFormat = when (safeFmt) {
                    "jpg" -> Bitmap.CompressFormat.JPEG
                    "webp" -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                    else -> Bitmap.CompressFormat.PNG
                }
                val mime = when (safeFmt) {
                    "jpg" -> "image/jpeg"
                    "webp" -> "image/webp"
                    else -> "image/png"
                }
                val fileName = fileName?.takeIf { it.isNotBlank() }
                    ?: "EndlessSea_${System.currentTimeMillis()}.$safeFmt"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, mime)
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/EndlessSea")
                        if (!note.isNullOrBlank()) {
                            put(MediaStore.Images.Media.DESCRIPTION, note.take(500))
                        }
                    }
                    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("MediaStore indisponible")
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(compressFormat, 95, out)
                    } ?: error("Écriture capture impossible")
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "EndlessSea").apply { mkdirs() }
                    FileOutputStream(File(dir, fileName)).use { out ->
                        bitmap.compress(compressFormat, 95, out)
                    }
                }
                bitmap.recycle()
                fileName
            }
        }
    }

    /**
     * Dessine la réplique en bas de l'image : fond sombre translucide,
     * texte blanc centré, taille proportionnelle à la largeur.
     */
    private fun drawSubtitleOnBitmap(bitmap: Bitmap, text: String) {
        runCatching {
            val canvas = android.graphics.Canvas(bitmap)
            val width = bitmap.width.toFloat()
            val height = bitmap.height.toFloat()
            if (width <= 0f || height <= 0f) return
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = (width * 0.032f).coerceIn(14f, 72f)
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.create(
                    android.graphics.Typeface.SANS_SERIF,
                    android.graphics.Typeface.BOLD,
                )
                setShadowLayer(4f, 0f, 2f, android.graphics.Color.BLACK)
            }
            val lines = text.lines().filter { it.isNotBlank() }.take(3)
            if (lines.isEmpty()) return
            val lineHeight = paint.textSize * 1.25f
            val blockHeight = lineHeight * lines.size + paint.textSize * 0.7f
            val bottom = height - height * 0.045f
            val top = bottom - blockHeight
            val bgPaint = android.graphics.Paint().apply {
                color = android.graphics.Color.argb(150, 0, 0, 0)
            }
            val maxTextWidth = lines.maxOf { paint.measureText(it) }
            val padX = paint.textSize * 0.7f
            val left = (width - maxTextWidth) / 2f - padX
            val right = (width + maxTextWidth) / 2f + padX
            canvas.drawRoundRect(
                left.coerceAtLeast(0f), top,
                right.coerceAtMost(width), bottom,
                18f, 18f, bgPaint,
            )
            lines.forEachIndexed { index, line ->
                val y = top + paint.textSize * 0.55f + lineHeight * (index + 0.8f)
                canvas.drawText(line, width / 2f, y, paint)
            }
        }
    }
}
