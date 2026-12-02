package dev.endlesssea.app.scene

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageSearchSheet(onDismiss: () -> Unit, onPickTitle: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val lensReady = remember { lensPackage(context) != null }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            loading = true
            error = null
            val jpeg = runCatching {
                withContext(Dispatchers.IO) {
                    val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Image illisible")
                    jpegUnder(raw)
                }
            }
            loading = false
            jpeg.onSuccess { bytes ->
                if (!openLens(context, bytes)) {
                    error = "Google Lens n'est pas disponible sur cet appareil"
                } else {
                    onDismiss()
                }
            }.onFailure { error = it.message ?: "Image illisible" }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(dev.endlesssea.app.i18n.t("Chercher depuis une image"), style = MaterialTheme.typography.titleMedium)
            Text(
                if (lensReady) {
                    dev.endlesssea.app.i18n.t("L'image s'ouvre dans Google Lens, si l'application Google est installée.")
                } else {
                    dev.endlesssea.app.i18n.t("Google Lens n'est pas disponible sur cet appareil.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Button(onClick = { picker.launch("image/*") }, enabled = !loading && lensReady) {
                Text(dev.endlesssea.app.i18n.t("Ouvrir dans Google Lens"), maxLines = 1, softWrap = false)
            }
            if (loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        }
    }
}

private fun jpegUnder(bytes: ByteArray, maxEdgeTarget: Int = 480, quality: Int = 70): ByteArray {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    val edge = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
    while (edge / sample > maxEdgeTarget) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: error("Image illisible")
    val maxEdge = maxOf(decoded.width, decoded.height).coerceAtLeast(1)
    val bitmap = if (maxEdge <= maxEdgeTarget) decoded else {
        val scale = maxEdgeTarget.toFloat() / maxEdge
        android.graphics.Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true,
        ).also { decoded.recycle() }
    }
    val out = ByteArrayOutputStream()
    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, out)
    bitmap.recycle()
    return out.toByteArray()
}

private fun lensPackage(context: android.content.Context): String? {
    val manager = context.packageManager
    return listOf("com.google.ar.lens", "com.google.android.googlequicksearchbox").firstOrNull { pkg ->
        runCatching {
            @Suppress("DEPRECATION")
            manager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }
}

/** Hands the picture to the installed Google app. There is no in-app Lens engine. */
private fun openLens(context: android.content.Context, jpeg: ByteArray?): Boolean {
    val pkg = lensPackage(context) ?: return false
    if (jpeg != null && jpeg.isNotEmpty() && sendImage(context, jpeg, pkg)) return true
    val view = android.content.Intent(
        android.content.Intent.ACTION_VIEW,
        android.net.Uri.parse("google://lens"),
    ).apply {
        setPackage(pkg)
        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(view)
        true
    }.getOrDefault(false)
}

private fun sendImage(context: android.content.Context, jpeg: ByteArray, pkg: String): Boolean {
    val file = java.io.File(context.cacheDir, "lens-search.jpg")
    file.writeBytes(jpeg)
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "dev.endlesssea.fileprovider", file)
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        clipData = android.content.ClipData.newUri(context.contentResolver, "image", uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        setPackage(pkg)
    }
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
