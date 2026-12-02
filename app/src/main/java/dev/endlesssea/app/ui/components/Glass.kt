package dev.endlesssea.app.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * « Verre » façon glassmorphism compatible Android 8+ :
 * fond translucide + bord lumineux 1 dp (+ halo léger). Le vrai flou d'arrière-plan
 * est appliqué uniquement sur Android 12+ via [Modifier.blur] sur le contenu d'arrière-plan.
 */
@Composable
fun Modifier.glass(
    cornerRadius: Dp = 20.dp,
    dark: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.45f,
): Modifier {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    if (!UiTuning.glassEnabled.collectAsState().value) {
        return this.clip(shape).background(MaterialTheme.colorScheme.surface)
    }
    val overlay = UiTuning.glassOverlay.collectAsState().value / 100f
    val scrim = UiTuning.glassScrim.collectAsState().value / 100f
    val tintArgb = UiTuning.glassTint.collectAsState().value
    val liquid = (UiTuning.liquid.collectAsState().value / 100f).coerceIn(0f, 1f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    return if (tintArgb != null) {
        val tint = Color(tintArgb)
        // Base contrastée : surface sombre en mode nuit (ou verre dépoli clair en mode jour)
        // avant d'ajouter la teinte d'accent, pour éviter tout texte bleu-sur-bleu ou noir-sur-sombre.
        val veilColor = if (dark) {
            surfaceColor.copy(alpha = (0.64f + scrim * 0.24f).coerceIn(0.62f, 0.88f))
        } else {
            Color.White.copy(alpha = (0.78f + scrim * 0.14f).coerceIn(0.76f, 0.94f))
        }
        val tintTop = if (dark) (0.18f + overlay * 0.50f).coerceIn(0.12f, 0.30f) else (0.12f + overlay * 0.30f).coerceIn(0.08f, 0.20f)
        val tintMid = (tintTop * 0.52f)
        val tintBot = (tintTop * 0.72f)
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
                        Color.White.copy(alpha = if (dark) 0.13f else 0.28f),
                        Color.Transparent,
                    ),
                    start = androidx.compose.ui.geometry.Offset(0f, 0f),
                    end = androidx.compose.ui.geometry.Offset(420f, 420f),
                ),
            )
            .background(
                Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = (0.14f * liquid).coerceAtMost(0.16f)),
                        Color.Transparent,
                    ),
                    center = androidx.compose.ui.geometry.Offset(70f, 50f),
                    radius = 620f,
                ),
            )
            .background(
                Brush.radialGradient(
                    listOf(
                        tint.copy(alpha = 0.10f * liquid),
                        Color.Transparent,
                    ),
                    center = androidx.compose.ui.geometry.Offset.Infinite,
                    radius = 700f,
                ),
            )
    } else {
        val baseHi = if (dark) (overlay * 0.9f).coerceIn(0.06f, 0.24f) else (0.68f + overlay * 0.4f).coerceIn(0.65f, 0.88f)
        val baseLo = if (dark) (baseHi * 0.45f) else (baseHi * 0.78f)
        val veilAlpha = if (dark) (0.48f + scrim * 0.30f).coerceIn(0.45f, 0.82f) else 0.10f
        this
            .clip(shape)
            .background(if (dark) surfaceColor.copy(alpha = veilAlpha) else Color.White.copy(alpha = 0.72f))
            .background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = baseHi), Color.White.copy(alpha = baseLo)),
                ),
            )
            .background(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.18f * liquid), Color.Transparent),
                    center = androidx.compose.ui.geometry.Offset(70f, 50f),
                    radius = 620f,
                ),
            )
    }
}

/** Carte en verre : Surface translucide + bord lumineux + LocalContentColor garanti. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val radiusMult = UiTuning.radius.collectAsState().value
    val resolvedRadius = cornerRadius * radiusMult.coerceIn(0.2f, 3f)
    val shape = RoundedCornerShape(resolvedRadius)
    val tintArgb = UiTuning.glassTint.collectAsState().value
    val strength = UiTuning.borders.collectAsState().value / 100f
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val edgeColor = tintArgb?.let { Color(it) } ?: if (dark) Color.White else MaterialTheme.colorScheme.outline
    val edge = edgeColor.copy(alpha = (if (dark) 0.46f else 0.34f) * strength)
    Surface(
        modifier = modifier.glass(resolvedRadius, dark = dark),
        shape = shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (strength <= 0.01f) null else BorderStroke(1.dp, edge),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) {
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
