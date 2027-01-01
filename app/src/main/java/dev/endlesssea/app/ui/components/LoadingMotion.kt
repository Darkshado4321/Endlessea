package dev.endlesssea.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.endlesssea.app.branding.ActiveAppLogo
import dev.endlesssea.app.branding.AppLogos
import dev.endlesssea.app.max13f.esLiveStatus
import dev.endlesssea.app.ui.motion.rememberMotionPhase
import kotlin.math.PI
import kotlin.math.sin

/**
 * Indicateur de chargement inspiré par Endless Sea :
 * - À taille standard (>= 36.dp) : emblème de l'application avec pulsation océanique et vague animée.
 * - En format compact (< 36.dp, boutons/lignes) : double vague animée au lieu d'un rond générique.
 */
@Composable
fun EsLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    strokeWidth: Dp = 3.dp,
) {
    val phase = rememberMotionPhase(1500)
    val logoId by ActiveAppLogo.currentId.collectAsStateWithLifecycle()
    val logoRes = AppLogos.resolve(logoId).drawable

    BoxWithConstraints(
        modifier = modifier
            .size(48.dp)
            .progressSemantics()
            .semantics { contentDescription = "Endless Sea — Chargement en cours" }
            .esLiveStatus(),
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxWidth < 36.dp || maxHeight < 36.dp
        if (compact) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val stroke = strokeWidth.toPx().coerceAtMost(h / 5f)
                val shift = phase.value * 2f * PI.toFloat()
                val crest = Path()
                val wake = Path()
                val steps = 28
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val x = t * w
                    val y1 = h * 0.40f + sin(t * 2.2f * PI.toFloat() + shift) * (h * 0.14f)
                    val y2 = h * 0.68f + sin(t * 2.2f * PI.toFloat() + shift + 1.4f) * (h * 0.11f)
                    if (i == 0) {
                        crest.moveTo(x, y1)
                        wake.moveTo(x, y2)
                    } else {
                        crest.lineTo(x, y1)
                        wake.lineTo(x, y2)
                    }
                }
                drawPath(crest, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
                drawPath(wake, color = color.copy(alpha = 0.45f), style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round))
            }
        } else {
            // Chantier F : phase lue en phase layer/dessin, plus en
            // composition (recomposition à chaque frame avant).
            val logoSize = (minOf(maxWidth, maxHeight) * 0.72f).coerceIn(28.dp, 60.dp)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = color.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.34f)),
                    modifier = Modifier
                        .size(logoSize)
                        .graphicsLayer {
                            val pulse = 0.94f + 0.06f * sin(phase.value * 2f * PI.toFloat())
                            scaleX = pulse
                            scaleY = pulse
                        },
                ) {
                    Image(
                        painter = painterResource(logoRes),
                        contentDescription = null, // décoratif : le parent annonce le chargement
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
                Canvas(Modifier.size(width = logoSize, height = 8.dp)) {
                    val shift = phase.value * 2f * PI.toFloat()
                    val wave = Path()
                    val steps = 24
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val x = t * size.width
                        val y = size.height * 0.5f + sin(t * 2.4f * PI.toFloat() + shift) * (size.height * 0.32f)
                        if (i == 0) wave.moveTo(x, y) else wave.lineTo(x, y)
                    }
                    drawPath(
                        wave,
                        color = color.copy(alpha = 0.85f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
        }
    }
}

/** One drawing clock for the whole placeholder, rather than one animation per poster. */
@Composable
fun CatalogLoadingSkeleton(modifier: Modifier = Modifier) {
    val phase = rememberMotionPhase(1800, resting = 0.45f)
    val base = MaterialTheme.colorScheme.surfaceVariant
    val glow = MaterialTheme.colorScheme.primary
    Canvas(
        modifier
            .fillMaxWidth()
            .height(280.dp)
            .padding(16.dp)
            .clipToBounds()
            .progressSemantics()
            .semantics { contentDescription = "Endless Sea — Chargement du catalogue" },
    ) {
        val gap = 12.dp.toPx()
        val width = ((size.width - gap * 2) / 3).coerceAtLeast(0f)
        val posterHeight = (size.height * 0.72f).coerceAtLeast(0f)
        val sweep = phase.value * size.width * 2 - size.width
        val brush = Brush.linearGradient(
            listOf(base.copy(alpha = 0.55f), glow.copy(alpha = 0.16f), base.copy(alpha = 0.55f)),
            start = Offset(sweep, 0f),
            end = Offset(sweep + size.width, size.height),
        )
        repeat(3) { column ->
            val x = column * (width + gap)
            drawRoundRect(brush, Offset(x, 0f), Size(width, posterHeight), CornerRadius(14.dp.toPx()))
            drawRoundRect(brush, Offset(x, posterHeight + gap), Size(width * 0.86f, 10.dp.toPx()), CornerRadius(5.dp.toPx()))
            drawRoundRect(brush, Offset(x, posterHeight + gap + 18.dp.toPx()), Size(width * 0.58f, 8.dp.toPx()), CornerRadius(4.dp.toPx()))
        }
    }
}
