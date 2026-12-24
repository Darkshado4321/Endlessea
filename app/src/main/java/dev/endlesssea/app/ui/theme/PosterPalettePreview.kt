package dev.endlesssea.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t

/**
 * Aperçu fidèle de la couleur d'affiche (tranche 14-M) : la vraie
 * [PosterPalette.fromSeed] sur des graines fictives étiquetées, avec
 * l'intensité et l'activation courantes. Ce qui est montré — fond,
 * accent, chip sélectionné/repère, verre — est calculé par le même
 * code que la fiche et le lecteur ; seules les graines sont factices.
 * Intensité 0 ou désactivé = thème de l'utilisateur, dit honnêtement.
 */
@Composable
fun PosterPalettePreview(
    intensity: Float,
    enabled: Boolean,
    dark: Boolean,
    amoled: Boolean,
    modifier: Modifier = Modifier,
) {
    val seeds = remember {
        listOf(
            0xFF3E7CB1.toInt(),
            0xFFC8553D.toInt(),
            0xFF588157.toInt(),
            0xFF7B5EA7.toInt(),
        )
    }
    var seed by remember { mutableStateOf(seeds.first()) }
    val scheme = MaterialTheme.colorScheme
    val base = remember(scheme) {
        PosterBaseColors(
            primary = scheme.primary.toArgb(),
            background = scheme.background.toArgb(),
            surface = scheme.surface.toArgb(),
            surfaceContainer = scheme.surfaceContainer.toArgb(),
            onSurface = scheme.onSurface.toArgb(),
        )
    }
    val spec = remember(seed, intensity, enabled, dark, amoled, base) {
        PosterPalette.fromSeed(seed, base, dark, amoled, intensity, enabled)
    }
    val background = spec?.backgroundTintColor ?: scheme.background
    val accent = spec?.accentColor ?: scheme.primary
    val onAccent = spec?.onAccentColor ?: scheme.onPrimary
    val container = spec?.accentContainerColor ?: scheme.primaryContainer
    val onContainer = spec?.onAccentContainerColor ?: scheme.onPrimaryContainer
    val glass = spec?.glassColor ?: scheme.surfaceVariant

    Column(
        modifier.testTag("poster_palette_preview"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                t("Affiche fictive :"),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            seeds.forEach { candidate ->
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(candidate))
                        .border(
                            width = if (candidate == seed) 3.dp else 1.dp,
                            color = if (candidate == seed) {
                                scheme.onSurface
                            } else {
                                scheme.outlineVariant
                            },
                            shape = CircleShape,
                        )
                        .clickable { seed = candidate }
                        .testTag("poster_palette_seed_$candidate"),
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(background)
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    t("Titre fictif d'aperçu"),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(accent)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            t("Lire"),
                            style = MaterialTheme.typography.labelLarge,
                            color = onAccent,
                        )
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(container)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            t("Ma liste"),
                            style = MaterialTheme.typography.labelLarge,
                            color = onContainer,
                        )
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(glass)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            t("Verre"),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurface,
                        )
                    }
                }
                // Barre de progression : lue (accent) + tampon.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(spec?.seekBufferedColor ?: scheme.surfaceVariant),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.45f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(spec?.seekPlayedColor ?: accent),
                    )
                }
                Text(
                    when {
                        !enabled -> t(
                            "Désactivé : votre thème reste seul, " +
                                "l'affiche ne teinte rien.",
                        )
                        spec == null -> t(
                            "Intensité 0 : aucune teinte, votre thème reste seul.",
                        )
                        else -> t(
                            "Fond, accent, chips et verre suivent l'affiche " +
                                "à l'intensité choisie.",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
