package dev.endlesssea.app.ui.player

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.endlesssea.app.ui.player.themes.CinemaHudTokens
import dev.endlesssea.player.LiveVideoSettings
import kotlin.math.roundToInt

/**
 * Aperçu interactif Avant / Après en temps réel de l'image cinéma.
 * - Si [previewBitmap] est fourni (capture du film en cours), l'affiche directement.
 * - Sinon, affiche une scène cinéma de démonstration riche en dégradés, ombres et hautes lumières.
 * - L'utilisateur peut glisser le curseur central pour comparer instantanément Avant et Après.
 */
@Composable
fun CinemaPreviewCard(
    settings: LiveVideoSettings,
    previewBitmap: Bitmap? = null,
    modifier: Modifier = Modifier,
) {
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var cardWidthPx by remember { mutableFloatStateOf(1f) }

    val colorFilter = remember(settings) {
        buildLiveColorFilter(settings)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(152.dp)
            .clip(CinemaHudTokens.CardShape)
            .border(1.dp, CinemaHudTokens.GlassBorder, CinemaHudTokens.CardShape)
            .background(Color(0xFF0A0E17))
            .onSizeChanged { cardWidthPx = it.width.coerceAtLeast(1).toFloat() }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    splitFraction = (offset.x / cardWidthPx).coerceIn(0.08f, 0.92f)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    splitFraction = (change.position.x / cardWidthPx).coerceIn(0.08f, 0.92f)
                }
            },
    ) {
        // Côté GAUCHE : Image originale ("AVANT")
        PreviewSceneCanvas(
            previewBitmap = previewBitmap,
            colorFilter = null,
            vignette = 0f,
            sharpnessPreview = 0f,
            modifier = Modifier.fillMaxSize(),
        )

        // Côté DROIT : Image traitée ("APRÈS") découpée au curseur
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val splitX = size.width * splitFraction
                    clipRect(left = splitX, top = 0f, right = size.width, bottom = size.height) {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            PreviewSceneCanvas(
                previewBitmap = previewBitmap,
                colorFilter = colorFilter,
                vignette = settings.vignette,
                sharpnessPreview = settings.sharpness,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Ligne verticale de séparation + poignée draggable
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(2.dp)
                .offset { IntOffset((cardWidthPx * splitFraction).roundToInt() - 1, 0) }
                .background(Color.White.copy(alpha = 0.85f)),
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset((cardWidthPx * splitFraction).roundToInt() - 16, 0) }
                .size(32.dp)
                .clip(CircleShape)
                .background(CinemaHudTokens.GlassSurfaceElevated)
                .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.CompareArrows,
                contentDescription = "Comparer avant et après",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }

        // Badges Avant / Après
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PreviewBadge(text = "AVANT", color = Color(0x99000000))
            PreviewBadge(
                text = if (settings.targetHeight > 0) "APRÈS · ${settings.targetHeight}p" else "APRÈS",
                color = CinemaHudTokens.AccentCinema.copy(alpha = 0.85f),
            )
        }

        // Indicateur de netteté discret en bas à droite
        if (settings.sharpness > 0.05f || settings.debandMode > 0) {
            val detailText = buildList {
                if (settings.sharpness > 0.05f) add("Netteté ${(settings.sharpness * 100).roundToInt()}%")
                if (settings.debandMode > 0) add("Deband")
            }.joinToString(" · ")
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(CinemaHudTokens.PillShape)
                    .background(Color(0xA606080D))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = detailText,
                    color = CinemaHudTokens.TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun PreviewBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(CinemaHudTokens.PillShape)
            .background(color)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PreviewSceneCanvas(
    previewBitmap: Bitmap?,
    colorFilter: ColorFilter?,
    vignette: Float,
    sharpnessPreview: Float,
    modifier: Modifier = Modifier,
) {
    val imageBitmap = remember(previewBitmap) { previewBitmap?.asImageBitmap() }
    Canvas(modifier = modifier) {
        if (imageBitmap != null) {
            drawImage(
                image = imageBitmap,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                colorFilter = colorFilter,
            )
        } else {
            // Scène cinéma de référence : ciel crépusculaire, halo solaire, reliefs, reflets sur l'eau
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF14213D),
                        Color(0xFF283E66),
                        Color(0xFF6A4E6E),
                        Color(0xFFD68964),
                        Color(0xFFF3C68F),
                    ),
                ),
                colorFilter = colorFilter,
            )

            // Soleil / haute lumière cinéma
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFF3D4), Color(0xAAFFAE66), Color.Transparent),
                    center = Offset(size.width * 0.68f, size.height * 0.56f),
                    radius = size.height * 0.42f,
                ),
                radius = size.height * 0.42f,
                center = Offset(size.width * 0.68f, size.height * 0.56f),
                colorFilter = colorFilter,
            )

            // Montagnes lointaines (ombres moyennes)
            val farHill = Path().apply {
                moveTo(0f, size.height * 0.72f)
                lineTo(size.width * 0.18f, size.height * 0.52f)
                lineTo(size.width * 0.36f, size.height * 0.65f)
                lineTo(size.width * 0.56f, size.height * 0.48f)
                lineTo(size.width * 0.78f, size.height * 0.64f)
                lineTo(size.width, size.height * 0.54f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(farHill, color = Color(0xFF202A44), colorFilter = colorFilter)

            // Relief avant-plan (noirs profonds)
            val nearHill = Path().apply {
                moveTo(0f, size.height * 0.80f)
                lineTo(size.width * 0.25f, size.height * 0.67f)
                lineTo(size.width * 0.48f, size.height * 0.78f)
                lineTo(size.width * 0.72f, size.height * 0.70f)
                lineTo(size.width, size.height * 0.76f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(nearHill, color = Color(0xFF0E1422), colorFilter = colorFilter)

            // Lignes d'horizon et reflets fins (visualisation de la netteté)
            val lineAlpha = (0.18f + sharpnessPreview * 0.22f).coerceIn(0.18f, 0.55f)
            drawRect(
                color = Color(0xFFF6D2A2).copy(alpha = lineAlpha),
                topLeft = Offset(size.width * 0.55f, size.height * 0.82f),
                size = Size(size.width * 0.26f, 2.dp.toPx()),
                colorFilter = colorFilter,
            )
            drawRect(
                color = Color(0xFFF6D2A2).copy(alpha = lineAlpha * 0.65f),
                topLeft = Offset(size.width * 0.60f, size.height * 0.87f),
                size = Size(size.width * 0.16f, 1.5.dp.toPx()),
                colorFilter = colorFilter,
            )
        }

        // Vignette cinéma temps réel
        if (vignette > 0.01f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = (vignette * 0.85f).coerceIn(0f, 0.75f))),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = size.width * 0.68f,
                ),
            )
        }
    }
}

private fun buildLiveColorFilter(s: LiveVideoSettings): ColorFilter {
    val sat = (1f + s.saturation).coerceIn(0f, 2f)
    val c = s.contrast.coerceIn(0.2f, 2f)
    val b = s.brightness * 120f + (1f - s.gamma) * 24f
    val t = s.temperature * 26f
    val translate = (1f - c) * 128f + b

    val matrix = ColorMatrix(
        floatArrayOf(
            c, 0f, 0f, 0f, translate + t,
            0f, c, 0f, 0f, translate,
            0f, 0f, c, 0f, translate - t,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    val satMatrix = ColorMatrix().apply { setToSaturation(sat) }
    matrix.timesAssign(satMatrix)
    return ColorFilter.colorMatrix(matrix)
}
