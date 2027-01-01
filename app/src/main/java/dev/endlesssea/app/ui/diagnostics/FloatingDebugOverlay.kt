package dev.endlesssea.app.ui.diagnostics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.BuildConfig
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.util.CrashReporter
import dev.endlesssea.core.diag.EsLog
import kotlin.math.roundToInt

/**
 * Overlay debug flottant activable dans Réglages / Diagnostics.
 * Permet de copier rapidement les traces et plantages depuis n'importe quel écran.
 */
@Composable
fun FloatingDebugOverlay(
    onOpenDiagnostics: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val entries by EsLog.entriesFlow.collectAsStateWithLifecycle()
    val crashTrace = remember(entries.size) { CrashReporter.lastCrash(context) }
    var expanded by remember { mutableStateOf(false) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val fullPayload = remember(entries, crashTrace) {
        EsLog.exportReport(
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            deviceSummary = buildDeviceDiagnosticsSummary(context),
            crashTrace = crashTrace,
            installDiagnostics = buildInstallDiagnostics(context),
        )
    }

    Surface(
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 56.dp, end = 12.dp, start = 12.dp)
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .widthIn(max = if (expanded) 340.dp else 256.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX += dragAmount.x
                    offsetY += dragAmount.y
                }
            }
            .testTag("floating_debug_overlay"),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xEB0E1822),
        contentColor = Color.White,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, Color(0xFF8CD3FA).copy(alpha = 0.45f)),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Icon(
                    Icons.Default.BugReport,
                    contentDescription = null,
                    tint = if (crashTrace != null || entries.any { !it.recoverable }) MaterialTheme.colorScheme.error else Color(0xFF8CD3FA),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    text = "Debug (${entries.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                val logsCopiedMsg = t("Logs et traces copiés")
                IconButton(
                    onClick = { copyToClipboard(context, fullPayload, logsCopiedMsg) },
                    modifier = Modifier.size(38.dp).testTag("floating_debug_copy_btn"),
                ) {
                    Icon(Icons.Default.ContentCopy, t("Copier les logs"), tint = Color(0xFF8CD3FA), modifier = Modifier.size(17.dp))
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.size(38.dp).testTag("floating_debug_expand_btn"),
                ) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        t(if (expanded) "Réduire" else "Déplier"),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(38.dp).testTag("floating_debug_close_btn"),
                ) {
                    Icon(Icons.Default.Close, t("Fermer l'overlay debug"), tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(17.dp))
                }
            }

            val latest = entries.firstOrNull()
            if (!expanded && latest != null) {
                Text(
                    text = "[${latest.category}] ${latest.message}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }

            if (expanded) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!crashTrace.isNullOrBlank()) {
                        Text(
                            "CRASH: ${crashTrace.lines().take(5).joinToString(" | ")}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = Color(0xFFFF8A80),
                        )
                    }
                    if (entries.isEmpty()) {
                        Text(t("Aucune erreur enregistrée."), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    } else {
                        entries.take(15).forEach { e ->
                            Text(
                                e.format(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color.White.copy(alpha = 0.9f),
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { EsLog.clear() }) {
                        Icon(Icons.Default.DeleteOutline, null, Modifier.size(15.dp), tint = Color(0xFFFF8A80))
                        Spacer(Modifier.size(4.dp))
                        Text(t("Vider"), color = Color(0xFFFF8A80))
                    }
                    TextButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.OpenInFull, null, Modifier.size(15.dp), tint = Color(0xFF8CD3FA))
                        Spacer(Modifier.size(4.dp))
                        Text(t("Diagnostics"), color = Color(0xFF8CD3FA))
                    }
                }
            }
        }
    }
}
