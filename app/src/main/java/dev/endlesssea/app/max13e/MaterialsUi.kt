package dev.endlesssea.app.max13e

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t

/**
 * Studio des matériaux (chantier 13-E) : choisir, voir avant/après, puis
 * appliquer. L'aperçu est une maquette honnête (navigation, carte, menu,
 * barre du lecteur) dessinée avec les valeurs du matériau candidat —
 * étiquetée « Aperçu », jamais présentée comme l'écran réel.
 *
 * [onApply] écrit les réglages réels existants ; rien n'est appliqué
 * tant que l'utilisateur n'a pas touché « Appliquer ».
 */
@Composable
fun MaterialsStudioCard(
    current: MaterialSnapshot,
    onApply: (MaterialSnapshot, String?, String?) -> Unit,
    onLiveChange: (MaterialSnapshot) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedId by remember { mutableStateOf(Materials.matching(current)?.id ?: Materials.all.first().id) }
    var fallback by remember { mutableStateOf<MaterialFallback?>(null) }
    val preset = Materials.byId(selectedId) ?: Materials.all.first()
    val candidate = fallback?.let { MaterialGuard.fallback(preset.snapshot, it) } ?: preset.snapshot
    val cost = MaterialCosting.of(candidate)
    val diff = MaterialDiff.between(current, candidate)
    val warnings = MaterialGuard.warnings(candidate)

    Surface(
        modifier = modifier.fillMaxWidth().testTag("materials_studio_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(t("Matériaux : verre, liquide, néon…"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                t("Choisissez un rendu, comparez avant/après, puis appliquez. Vos réglages fins restent modifiables ensuite."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Materials.all.forEach { item ->
                    FilterChip(
                        selected = item.id == selectedId,
                        onClick = { selectedId = item.id; fallback = null },
                        modifier = Modifier.testTag("material_${item.id}"),
                        label = { Text(t(item.name), maxLines = 1, softWrap = false) },
                    )
                }
            }
            Text(t(preset.description), style = MaterialTheme.typography.bodyMedium)
            Text(
                t("Se voit surtout sur : ") + t(preset.surfaces),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Avant / après, côte à côte. Sur écran étroit ou à 115 %
            // d'échelle, chaque maquette garde une largeur lisible et le
            // texte reste court.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MaterialPreview(
                    title = t("Avant (actuel)"),
                    snapshot = current,
                    tag = "material_preview_before",
                )
                MaterialPreview(
                    title = t("Après (aperçu)"),
                    snapshot = candidate,
                    tag = "material_preview_after",
                )
            }

            Text(
                t("Effort pour l'appareil : ") + t(cost.gpuLabel) +
                    " · " + t("Lisibilité du texte : ") + t(cost.readabilityLabel),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("material_cost_label"),
            )
            warnings.forEach { warning ->
                Text(
                    t(warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (diff.isEmpty()) {
                Text(
                    t("C'est déjà votre rendu actuel."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(t("Ce qui changera :"), style = MaterialTheme.typography.labelLarge)
                diff.take(6).forEach { line ->
                    Text(
                        "• " + t(line.label) + " : " + line.before + " → " + line.after,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (diff.size > 6) {
                    Text(
                        "+ " + (diff.size - 6) + " " + t("autre(s) réglage(s)"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(t("Si c'est trop lourd ou peu lisible :"), style = MaterialTheme.typography.labelLarge)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = fallback == MaterialFallback.PERFORMANCE,
                    onClick = {
                        fallback = if (fallback == MaterialFallback.PERFORMANCE) null else MaterialFallback.PERFORMANCE
                    },
                    modifier = Modifier.testTag("material_fallback_perf"),
                    label = { Text(t("Plus léger"), maxLines = 1, softWrap = false) },
                )
                FilterChip(
                    selected = fallback == MaterialFallback.CONTRAST,
                    onClick = {
                        fallback = if (fallback == MaterialFallback.CONTRAST) null else MaterialFallback.CONTRAST
                    },
                    modifier = Modifier.testTag("material_fallback_contrast"),
                    label = { Text(t("Texte plus lisible"), maxLines = 1, softWrap = false) },
                )
                FilterChip(
                    selected = fallback == MaterialFallback.REDUCED_MOTION,
                    onClick = {
                        fallback = if (fallback == MaterialFallback.REDUCED_MOTION) null else MaterialFallback.REDUCED_MOTION
                    },
                    modifier = Modifier.testTag("material_fallback_motion"),
                    label = { Text(t("Moins d'animations"), maxLines = 1, softWrap = false) },
                )
            }

            Button(
                onClick = {
                    onApply(
                        candidate,
                        if (fallback == null) preset.backgroundStyle else null,
                        if (fallback == null) preset.surfaceStyle else null,
                    )
                },
                enabled = diff.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().testTag("material_apply_button"),
            ) {
                Text(t("Appliquer ce matériau"))
            }

            // Réglages fins du verre, enfin exposés : ils agissent tout de
            // suite sur le rendu réel (consommés par les surfaces en verre).
            Text(t("Réglages fins du verre (effet immédiat)"), style = MaterialTheme.typography.labelLarge)
            Text(
                t("Voile clair du verre : ") + current.glassOverlay + " %",
                style = MaterialTheme.typography.bodySmall,
            )
            Slider(
                value = current.glassOverlay.toFloat(),
                onValueChange = { onLiveChange(current.copy(glassOverlay = it.toInt())) },
                valueRange = 0f..30f,
                modifier = Modifier.testTag("material_glass_overlay_slider"),
            )
            Text(
                t("Assombrissement derrière le texte : ") + current.glassScrim + " %",
                style = MaterialTheme.typography.bodySmall,
            )
            Slider(
                value = current.glassScrim.toFloat(),
                onValueChange = { onLiveChange(current.copy(glassScrim = it.toInt())) },
                valueRange = 0f..100f,
                modifier = Modifier.testTag("material_glass_scrim_slider"),
            )
            Text(
                t("Plus l'assombrissement est fort, plus le texte reste lisible sur les images claires."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Maquette d'un matériau : fond, carte, menu, navigation, lecteur. */
@Composable
private fun MaterialPreview(title: String, snapshot: MaterialSnapshot, tag: String) {
    val v = snapshot.coerced()
    val backdrop = if (v.glassEnabled) {
        Brush.verticalGradient(
            listOf(Color(0xFF1B3A5C), Color(0xFF3E7CB1), Color(0xFF9FD8EF)),
        )
    } else {
        Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF101418)))
    }
    // Surface en verre effective : voile clair + assombrissement.
    val glassAlpha = if (v.glassEnabled) {
        (0.18f + v.glassScrim / 130f).coerceIn(0.12f, 0.92f)
    } else {
        1f
    }
    val glassColor = Color.White.copy(alpha = v.glassOverlay / 100f)
        .compositeOver(Color.Black.copy(alpha = glassAlpha))
    val borderAlpha = (v.borderStrength / 60f).coerceIn(0.05f, 0.9f)
    val glow = if (v.bloom || v.glowMultiplier > 1.2f) Color(0xFF7FD4FF) else Color.White

    Column(
        Modifier.width(168.dp).testTag(tag),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Box(
            Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(backdrop)
                .padding(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Carte (affiche + titre)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(glassColor)
                        .border(1.dp, glow.copy(alpha = borderAlpha), RoundedCornerShape(12.dp))
                        .padding(8.dp),
                ) {
                    Column {
                        Text(
                            t("Titre de l'anime"),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (v.liquid > 0) t("Reflet liquide") + " " + v.liquid + " %" else t("Sans reflet"),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
                // Menu
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(glassColor)
                        .border(1.dp, Color.White.copy(alpha = borderAlpha), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Text(
                        t("Menu · Lire · Détails"),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Barre du lecteur
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.35f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.45f)
                            .height(8.dp)
                            .background(glow.copy(alpha = 0.9f)),
                    )
                }
                // Navigation
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (v.translucentNav) glassColor else Color(0xFF14181D),
                        )
                        .border(1.dp, Color.White.copy(alpha = borderAlpha), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        t("Accueil · Explorer · Bibliothèque"),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        val cost = MaterialCosting.of(v)
        Text(
            t(cost.gpuLabel) + " · " + t(cost.readabilityLabel),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
        )
    }
}

private fun Color.compositeOver(background: Color): Color {
    val a = alpha + background.alpha * (1f - alpha)
    if (a <= 0f) return Color.Transparent
    fun channel(fg: Float, bg: Float) = (fg * alpha + bg * background.alpha * (1f - alpha)) / a
    return Color(
        red = channel(red, background.red),
        green = channel(green, background.green),
        blue = channel(blue, background.blue),
        alpha = a,
    )
}
