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

data class CustomScriptButton(
    val id: String,
    val label: String,
    val scriptCommand: String,
)

object PlayerMediaHelpers {

    fun parseCustomScriptButtons(json: String): List<CustomScriptButton> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").ifBlank { "script_$i" }
            val label = o.optString("label").ifBlank { return@mapNotNull null }
            val cmd = o.optString("cmd").ifBlank { return@mapNotNull null }
            CustomScriptButton(id, label, cmd)
        }
    }.getOrDefault(emptyList())

    fun encodeCustomScriptButtons(list: List<CustomScriptButton>): String = JSONArray().apply {
        list.forEach { b ->
            put(JSONObject().put("id", b.id).put("label", b.label).put("cmd", b.scriptCommand))
        }
    }.toString()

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
            val txt = match.groupValues[2]
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .trim()
            if (txt.isBlank()) null
            else DanmakuComment("xml_$idx", (sec * 1000.0).toLong().coerceAtLeast(0L), txt, 0xFF000000L or rgb)
        }.sortedBy { it.timeMs }.toList()
    }

    suspend fun captureVideoScreenshot(
        context: Context,
        videoSurface: View?,
        format: String,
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
                val fileName = "EndlessSea_${System.currentTimeMillis()}.$safeFmt"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, mime)
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/EndlessSea")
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
}
