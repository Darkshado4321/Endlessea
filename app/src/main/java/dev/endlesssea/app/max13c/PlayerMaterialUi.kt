@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.max13c

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

/**
 * Rendu Compose des matériaux lecteur. Le même [PlayerMaterialSpec] sert au
 * HUD réel et aux aperçus : pas d'aperçu mensonger.
 *
 * Pas de flou d'arrière-plan de la vidéo (SurfaceView séparée, voir
 * [PlayerMaterials]) : base fumée + spéculaire + bord + halo borné.
 * Le reflet animé (liquide) est un dégradé qui glisse lentement, coupé en
 * mouvement réduit / économie d'énergie par [PlayerMaterials.resolve].
 */
val LocalPlayerMaterial = compositionLocalOf {
    PlayerMaterials.resolve(PlayerMaterialKind.LIQUID_GLASS, PlayerMaterials.DEFAULT_INTENSITY)
}

/** Couleur de base du matériau (fumée sombre, jamais blanche translucide). */
fun PlayerMaterialSpec.baseColor(): Color = Color(0xFF0B111C).copy(alpha = baseAlpha)

/** Conteneur de feuille/menu : quasi opaque pour rester lisible. */
fun PlayerMaterialSpec.sheetColor(): Color =
    Color(0xFF0D131E).copy(alpha = maxOf(baseAlpha, 0.94f))

/**
 * Surface matériau : halo (si autorisé), base fumée, reflet spéculaire en
 * haut, bord lumineux teinté accent pour le néon.
 */
@Composable
fun Modifier.materialSurface(
    spec: PlayerMaterialSpec,
    shape: Shape,
    accent: Color,
): Modifier {
    val specularShift = if (spec.animatedSpecular) {
        val transition = rememberInfiniteTransition(label = "liquid-specular")
        val shift by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6_000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "liquid-specular-shift",
        )
        shift
    } else {
        0.35f
    }
    val borderColor = when (spec.kind) {
        PlayerMaterialKind.NEON -> accent.copy(alpha = spec.borderAlpha)
        else -> Color.White.copy(alpha = spec.borderAlpha)
    }
    val specular = Brush.verticalGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = spec.specularAlpha * (0.55f + 0.45f * specularShift)),
            0.45f to Color.White.copy(alpha = spec.specularAlpha * 0.18f),
            1f to Color.Transparent,
        ),
    )
    return this
        .then(
            if (spec.glowAlpha > 0f) {
                Modifier.shadow(
                    elevation = (10f * spec.glowAlpha + 2f).dp,
                    shape = shape,
                    ambientColor = accent.copy(alpha = spec.glowAlpha),
                    spotColor = accent.copy(alpha = spec.glowAlpha),
                )
            } else {
                Modifier
            },
        )
        .clip(shape)
        .background(spec.baseColor())
        .background(specular)
        .border(1.dp, borderColor, shape)
}

/**
 * Aperçu fidèle d'un matériau : vidéo factice moitié claire / moitié
 * sombre, dock + pastilles + lecture dessinés avec la même spécification
 * que le HUD. Une seule description TalkBack, rien de cliquable.
 */
@Composable
fun PlayerMaterialPreview(
    spec: PlayerMaterialSpec,
    label: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .clearAndSetSemantics {
                contentDescription = "Aperçu matériau $label, intensité ${spec.intensity} %"
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFD8DEE6)))
            Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF10151D)))
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(26.dp)
                        .materialSurface(spec, CircleShape, accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White))
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.width(64.dp).height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.9f)),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).materialSurface(spec, CircleShape, accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth()
                    .materialSurface(spec, RoundedCornerShape(16.dp), accent)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(5) { index ->
                    Box(
                        Modifier.size(12.dp).clip(CircleShape)
                            .background(if (index == 1) accent else Color.White),
                    )
                }
            }
        }
    }
}

/** Libellé FR d'un matériau (passé à t par l'appelant si besoin). */
fun PlayerMaterialKind.labelFr(): String = when (this) {
    PlayerMaterialKind.SMOKED -> "Fumé"
    PlayerMaterialKind.LIQUID_GLASS -> "Liquide verre"
    PlayerMaterialKind.FROSTED -> "Verre dépoli"
    PlayerMaterialKind.NEON -> "Néon"
    PlayerMaterialKind.CLEAR -> "Clair lisible"
}

fun PlayerMaterialKind.descriptionFr(): String = when (this) {
    PlayerMaterialKind.SMOKED -> "Base sombre translucide, reflet discret. Le plus lisible."
    PlayerMaterialKind.LIQUID_GLASS ->
        "Reflet liquide qui glisse lentement (coupé si mouvement réduit), bord lumineux, halo doux."
    PlayerMaterialKind.FROSTED ->
        "Aspect dépoli statique : base mate, reflet diffus. Aucun flou de la vidéo (impossible sans capturer chaque image)."
    PlayerMaterialKind.NEON -> "Bord et halo teintés de la couleur d'accent."
    PlayerMaterialKind.CLEAR ->
        "Le plus transparent possible sans perdre la lisibilité sur vidéo claire."
}

/**
 * Couleurs de feuille/menu selon le thème clair/sombre de l'app : verre
 * fumé sombre + texte blanc en thème sombre, verre dépoli clair + texte
 * sombre en thème clair. Jamais de texte blanc sur cartes claires.
 */
@Composable
fun materialSheetColors(spec: PlayerMaterialSpec): Pair<Color, Color> {
    val surface = MaterialTheme.colorScheme.surface
    val dark = (0.299f * surface.red + 0.587f * surface.green + 0.114f * surface.blue) < 0.5f
    return if (dark) {
        spec.sheetColor() to Color.White
    } else {
        Color(0xFFF4F7FB).copy(alpha = maxOf(spec.baseAlpha, 0.96f)) to Color(0xFF10151D)
    }
}
