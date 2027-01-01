package dev.endlesssea.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * §verre-liquide-fond : le fond AMOLED/sombre devient une surface de « verre liquide » —
 * trois nappes lumineuses aux couleurs de l'accent dérivent lentement (InfiniteTransition,
 * 26 s / 34 s / 47 s, linéaires), estompées par des dégradés radiaux mis en cache via
 * `drawWithCache` + `translate` (aucune allocation de Shader par frame à 60/120 Hz).
 */
@Composable
fun LiquidBackground(modifier: Modifier = Modifier) {
    val liquid by UiTuning.liquid.collectAsStateWithLifecycle()
    val bloom by UiTuning.bloom.collectAsStateWithLifecycle()
    // §chantier-C : le multiplicateur de flou diffuse réellement les
    // halos (rayon élargi, opacité diluée) ; défaut 1 = rendu inchangé.
    val blurMult by UiTuning.blur.collectAsStateWithLifecycle()
    val base = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary
    val second = MaterialTheme.colorScheme.secondary
    val third = MaterialTheme.colorScheme.tertiary

    if (liquid <= 0) {
        Canvas(modifier.fillMaxSize()) { drawRect(base) }
        return
    }

    val budget = dev.endlesssea.app.max13f.rememberMaterialBudget()
    val isDark = base.luminance() < 0.45f
    // §theme : le mode Bloom amplifie les halos (~1,6×) sans changer la durée.
    val modeScale = if (isDark) 1f else 0.42f
    // Chantier F : intensité plafonnée par palier, bloom coupé hors
    // palier plein (TV/faible RAM), halos figés si non animé.
    val strength = dev.endlesssea.app.max13f.MaterialBudgetLogic
        .cappedLiquidStrength(liquid, budget) * modeScale *
        (if (bloom && budget.bloomAllowed) 1.6f else 1f) *
        HaloBlurLogic.alphaScale(blurMult)
    val haloRadiusScale = HaloBlurLogic.radiusScale(blurMult)
    val p1 = dev.endlesssea.app.ui.motion.rememberMotionPhase(26_000, 0.2f, budget.liquidAnimated)
    val p2 = dev.endlesssea.app.ui.motion.rememberMotionPhase(34_000, 0.4f, budget.liquidAnimated)
    val p3 = dev.endlesssea.app.ui.motion.rememberMotionPhase(47_000, 0.6f, budget.liquidAnimated)

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val maxDim = maxOf(size.width, size.height).coerceAtLeast(1f)
                val r1 = 0.72f * maxDim * haloRadiusScale
                val r2 = 0.80f * maxDim * haloRadiusScale
                val r3 = 0.62f * maxDim * haloRadiusScale

                fun makeBrush(color: Color, alpha: Float, radius: Float): Brush {
                    val c = color.copy(alpha = (alpha * strength).coerceIn(0f, 1f))
                    return Brush.radialGradient(
                        colorStops = arrayOf(0f to c, 1f to c.copy(alpha = 0f)),
                        center = Offset.Zero,
                        radius = radius,
                    )
                }

                val b1 = makeBrush(accent, 0.240f, r1)
                val b2 = makeBrush(second, 0.176f, r2)
                val b3 = makeBrush(third, 0.152f, r3)

                onDrawBehind {
                    val w = size.width
                    val h = size.height
                    val tau = 2f * PI.toFloat()
                    drawRect(base)

                    translate(
                        left = (0.30f + 0.28f * cos(p1.value * tau)) * w,
                        top = (0.24f + 0.18f * sin(p1.value * tau * 0.9f + 0.6f)) * h,
                    ) {
                        drawCircle(brush = b1, radius = r1, center = Offset.Zero)
                    }
                    translate(
                        left = (0.72f + 0.24f * cos(p2.value * tau + 2.1f)) * w,
                        top = (0.52f + 0.22f * sin(p2.value * tau * 1.1f)) * h,
                    ) {
                        drawCircle(brush = b2, radius = r2, center = Offset.Zero)
                    }
                    translate(
                        left = (0.42f + 0.30f * sin(p3.value * tau * 0.8f)) * w,
                        top = (0.86f + 0.14f * cos(p3.value * tau + 4.0f)) * h,
                    ) {
                        drawCircle(brush = b3, radius = r3, center = Offset.Zero)
                    }
                }
            },
    )
}
