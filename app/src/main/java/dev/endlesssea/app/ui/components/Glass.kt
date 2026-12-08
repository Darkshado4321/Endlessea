package dev.endlesssea.app.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * « Verre dépoli » à contraste garanti (Android 8+) :
 * voile opalescent calibré + reflet spéculaire + bord lumineux 1 dp afin que
 * les textes `onSurface` restent toujours nets en thème clair, sombre, bleu ou AMOLED.
 * Respecte également le style d'interface M3 épuré / minimal lorsqu'il est choisi.
 */
@Composable
fun Modifier.glass(
    cornerRadius: Dp = 20.dp,
    dark: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.45f,
    scaleRadiusWithTuning: Boolean = true,
): Modifier {
    val radiusMult = UiTuning.radius.collectAsState().value
    val effectiveRadius = if (scaleRadiusWithTuning) {
        cornerRadius * radiusMult.coerceIn(0.2f, 3f)
    } else {
        cornerRadius
    }
    val shape: Shape = RoundedCornerShape(effectiveRadius)
    val style = UiTuning.interfaceStyle.collectAsState().value
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainer

    if (style == "epure_m3") {
        return this.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow)
    }
    if (style == "minimal") {
        val tintAlpha = if (dark) 0.72f else 0.84f
        return this.clip(shape).background(surfaceColor.copy(alpha = tintAlpha))
    }
    if (!UiTuning.glassEnabled.collectAsState().value) {
        return this.clip(shape).background(surfaceColor)
    }
    val overlay = UiTuning.glassOverlay.collectAsState().value / 100f
    val scrim = UiTuning.glassScrim.collectAsState().value / 100f
    val tintArgb = UiTuning.glassTint.collectAsState().value
    val liquid = (UiTuning.liquid.collectAsState().value / 100f).coerceIn(0f, 1f)

    return if (tintArgb != null) {
        val tint = Color(tintArgb)
        val veilColor = if (dark) {
            surfaceColor.copy(alpha = (0.74f + scrim * 0.18f).coerceIn(0.72f, 0.92f))
        } else {
            surfaceColor.copy(alpha = (0.86f + scrim * 0.10f).coerceIn(0.84f, 0.96f))
        }
        val tintTop = if (dark) (0.14f + overlay * 0.35f).coerceIn(0.10f, 0.24f) else (0.08f + overlay * 0.20f).coerceIn(0.06f, 0.16f)
        val tintMid = tintTop * 0.48f
        val tintBot = tintTop * 0.68f
        this
            .clip(shape)
            .background(veilColor)
            .background(
                Brush.verticalGradient(
                    listOf(
                        tint.copy(alpha = tintTop),
                        tint.copy(alpha = tintMid),
                        tint.copy(alpha = tintBot),
                    ),
                ),
            )
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (dark) 0.10f else 0.24f),
                        Color.Transparent,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(420f, 420f),
                ),
            )
            .background(
                Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = (0.11f * liquid).coerceAtMost(0.12f)),
                        Color.Transparent,
                    ),
                    center = Offset(70f, 50f),
                    radius = 620f,
                ),
            )
    } else {
        val baseHi = if (dark) (overlay * 0.45f).coerceIn(0.04f, 0.14f) else (0.28f + overlay * 0.20f).coerceIn(0.24f, 0.45f)
        val baseLo = if (dark) (baseHi * 0.35f) else (baseHi * 0.72f)
        val veilAlpha = if (dark) (0.70f + scrim * 0.22f).coerceIn(0.68f, 0.90f) else 0.88f
        this
            .clip(shape)
            .background(surfaceColor.copy(alpha = veilAlpha))
            .background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = baseHi), Color.White.copy(alpha = baseLo)),
                ),
            )
            .background(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = if (dark) 0.12f * liquid else 0.18f * liquid), Color.Transparent),
                    center = Offset(70f, 50f),
                    radius = 620f,
                ),
            )
    }
}

/** Carte en verre ou tonal M3 : Surface harmonisée + bordure optionnelle + LocalContentColor garanti. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val style = UiTuning.interfaceStyle.collectAsState().value
    val radiusMult = UiTuning.radius.collectAsState().value
    val resolvedRadius = cornerRadius * radiusMult.coerceIn(0.2f, 3f)
    val shape = RoundedCornerShape(resolvedRadius)
    val tintArgb = UiTuning.glassTint.collectAsState().value
    val strength = UiTuning.borders.collectAsState().value / 100f
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.45f

    val borderStroke = when (style) {
        "epure_m3" -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        "minimal" -> if (strength <= 0.01f) null else BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f * strength))
        else -> {
            val edgeColor = tintArgb?.let { Color(it) } ?: if (dark) Color.White else MaterialTheme.colorScheme.outline
            val edge = edgeColor.copy(alpha = (if (dark) 0.34f else 0.30f) * strength)
            if (strength <= 0.01f) null else BorderStroke(1.dp, edge)
        }
    }

    Surface(
        modifier = modifier.glass(resolvedRadius, dark = dark, scaleRadiusWithTuning = false),
        shape = shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = borderStroke,
        tonalElevation = if (style == "epure_m3") 2.dp else 0.dp,
        shadowElevation = 0.dp,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Box(Modifier.padding(contentPadding), content = content)
        }
    }
}

/** Floutage sécurisé : inopérant avant Android 12 (RenderEffect). */
fun Modifier.blurIfSupported(radius: Dp): Modifier =
    if (Build.VERSION.SDK_INT >= 31) this.blur(radius) else this

/** §fond-flou : flou utilisable comme Modifier (inopérant avant Android 12). */
fun blurModifier(radius: Dp): Modifier =
    if (Build.VERSION.SDK_INT >= 31) Modifier.blur(radius) else Modifier
