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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
 * Verre translucide.
 *
 * §verre-la référence : le voile ne masque plus le fond, il le laisse passer.
 * L'ancienne version posait un voile de 0,70 a 0,90 d'opacite qui *simulait*
 * le flou en cachant tout ce qu'il y avait derriere : le resultat etait une
 * surface opaque teintee, pas du verre. On passe a un voile degrade en deux
 * arretes, de [SCRIM_TOP] a [SCRIM_BOTTOM], qui laisse reellement voir le
 * fond, avec une legere remontee de luminosite tenant lieu de saturation.
 *
 * Le repli reste disponible : [GlassSnapshot.glassScrim] remonte l'opacite
 * pour qui veut davantage de contraste, et les styles « epure M3 » et
 * « minimal » gardent leur surface pleine.
 */
@Composable
fun Modifier.glass(
    cornerRadius: Dp = 20.dp,
    dark: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.45f,
    scaleRadiusWithTuning: Boolean = true,
): Modifier {
    val snap = UiTuning.glassSnapshot.collectAsStateWithLifecycle().value
    // Chantier F : budget matériaux (TV/faible RAM/économie d'énergie).
    // Plafonne couches et flou, relève le plancher de lisibilité ;
    // ne modifie jamais le réglage utilisateur stocké.
    val budget = dev.endlesssea.app.max13f.rememberMaterialBudget()
    val radiusMult = snap.radius
    val effectiveRadius = if (scaleRadiusWithTuning) {
        cornerRadius * radiusMult.coerceIn(0.2f, 3f)
    } else {
        cornerRadius
    }
    val shape: Shape = RoundedCornerShape(effectiveRadius)
    val style = snap.interfaceStyle
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainer

    if (style == "epure_m3") {
        return this.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow)
    }
    if (style == "minimal") {
        val tintAlpha = if (dark) 0.72f else 0.84f
        return this.clip(shape).background(surfaceColor.copy(alpha = tintAlpha))
    }
    if (!snap.glassEnabled) {
        return this.clip(shape).background(surfaceColor)
    }
    val overlay = snap.glassOverlay / 100f
    val scrim = snap.glassScrim / 100f
    val tintArgb = snap.glassTint
    val liquid = (snap.liquid / 100f).coerceIn(0f, 1f)

    // Voile en deux arretes : le haut laisse passer le fond, le bas s'epaissit
    // pour que le texte pose en bas de la surface reste lisible. Le reglage
    // utilisateur ne fait que RAJOUTER de l'opacite, il n'en retire jamais.
    // Plancher de contraste pire cas : avant, 0,30 en haut rendait le
    // texte illisible sur affiche claire derrière le verre.
    val top = (SCRIM_TOP + scrim * 0.22f).coerceIn(budget.scrimFloorTop, 0.97f)
    val bottom = (SCRIM_BOTTOM + scrim * 0.24f).coerceIn(budget.scrimFloorBottom, 0.98f)

    val veil = Brush.verticalGradient(
        listOf(surfaceColor.copy(alpha = top), surfaceColor.copy(alpha = bottom)),
    )

    // Faute de vrai filtre de saturation sur l'arriere-plan, une nappe blanche
    // tres faible en mode sombre (noire en clair) redonne du relief au fond
    // vu au travers, ce que fait la remontee de saturation du verre etudie.
    val lift = if (dark) {
        Color.White.copy(alpha = (0.06f * SATURATION_LIFT).coerceAtMost(0.10f))
    } else {
        Color.Black.copy(alpha = (0.03f * SATURATION_LIFT).coerceAtMost(0.06f))
    }

    var m = this.clip(shape).background(veil).background(lift)

    // Teinte dominante (couche supplémentaire : coupée en palier réduit).
    if (tintArgb != null && budget.tintLayerAllowed) {
        val tint = Color(tintArgb)
        val tintTop = if (dark) (0.10f + overlay * 0.26f).coerceIn(0.08f, 0.20f)
        else (0.06f + overlay * 0.16f).coerceIn(0.05f, 0.14f)
        m = m.background(
            Brush.verticalGradient(
                listOf(tint.copy(alpha = tintTop), tint.copy(alpha = tintTop * 0.55f)),
            ),
        )
    }

    if (!budget.specularAllowed) return m
    // Reflet spéculaire : conserve, c'est lui qui donne l'arete de verre.
    return m
        .background(
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = if (dark) 0.09f else 0.20f), Color.Transparent),
                start = Offset(0f, 0f),
                end = Offset(420f, 420f),
            ),
        )
        .background(
            Brush.radialGradient(
                listOf(
                    Color.White.copy(
                        alpha = (0.10f * liquid * HaloBlurLogic.alphaScale(snap.blur))
                            .coerceAtMost(0.16f),
                    ),
                    Color.Transparent,
                ),
                center = Offset(70f, 50f),
                // §chantier-C : le multiplicateur de flou diffuse ce halo.
                radius = 620f * HaloBlurLogic.radiusScale(snap.blur),
            ),
        )
}

/** Opacite du voile en haut de la surface : le fond doit rester visible. */
const val SCRIM_TOP = 0.30f

/** Opacite du voile en bas, la ou se pose le texte. */
const val SCRIM_BOTTOM = 0.58f

/** Rayon de flou du fond, en dp, la ou la plateforme sait le faire. */
val GLASS_BLUR_RADIUS: Dp = 14.dp

/** Intensite de la remontee de relief du fond vu au travers. */
const val SATURATION_LIFT = 1.45f

/** Carte en verre ou tonal M3 : Surface harmonisée + bordure optionnelle + LocalContentColor garanti. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val snap = UiTuning.glassSnapshot.collectAsStateWithLifecycle().value
    val style = snap.interfaceStyle
    val radiusMult = snap.radius
    val resolvedRadius = cornerRadius * radiusMult.coerceIn(0.2f, 3f)
    val shape = RoundedCornerShape(resolvedRadius)
    val tintArgb = snap.glassTint
    val strength = snap.borders / 100f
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

/**
 * Floutage securise : inoperant avant Android 12 (RenderEffect).
 *
 * §verre-la référence : a defaut d'argument, prend le rayon du verre
 * ([GLASS_BLUR_RADIUS]) pour que tout l'habillage floute de la meme facon.
 */
fun Modifier.blurIfSupported(radius: Dp = GLASS_BLUR_RADIUS): Modifier =
    // Plafond dur : un flou plein écran à grand rayon est le poste GPU
    // le plus cher des matériaux ; avant Android 12, no-op assumé et
    // compensé par le plancher de voile du verre (chantier F).
    if (Build.VERSION.SDK_INT >= 31) this.blur(radius.coerceIn(0.dp, 24.dp)) else this

/** §fond-flou : flou utilisable comme Modifier (inoperant avant Android 12). */
fun blurModifier(radius: Dp = GLASS_BLUR_RADIUS): Modifier =
    if (Build.VERSION.SDK_INT >= 31) Modifier.blur(radius.coerceIn(0.dp, 24.dp)) else Modifier
