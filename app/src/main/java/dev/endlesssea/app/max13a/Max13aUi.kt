package dev.endlesssea.app.max13a

import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.motion.LocalAppMotion

/**
 * §max13-A — cartes matériau + aperçus. Le matériau est dessiné en
 * dégradés mis en cache par composition (aucun flou d'arrière-plan
 * permanent : Compose ne sait pas flouter ce qui est derrière sans
 * couche coûteuse ; le voile + reflet + halo donnent l'effet, le repli
 * contraste/perf vient de [MaterialLogic.resolve]).
 */
@Composable
fun rememberResolvedMaterial(
    variant: MaterialLogic.Variant,
    intensity: Int,
    backdropLuminance: Float = 0.5f,
): MaterialLogic.Resolved {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val motion = LocalAppMotion.current
    val powerSave = remember(context) {
        runCatching {
            (context.getSystemService(PowerManager::class.java))
                ?.isPowerSaveMode == true
        }.getOrDefault(false)
    }
    return remember(variant, intensity, dark, backdropLuminance, powerSave, motion.enabled) {
        MaterialLogic.resolve(
            variant = variant,
            intensityPercent = intensity,
            dark = dark,
            backdropLuminance = backdropLuminance,
            sdkInt = Build.VERSION.SDK_INT,
            reducedMotion = !motion.enabled,
            powerSave = powerSave,
        )
    }
}

/** Fond matériau réel : voile + halo coloré + reflet spéculaire + bordure. */
@Composable
fun Modifier.max13aMaterial(
    resolved: MaterialLogic.Resolved,
    cornerRadius: Dp = 20.dp,
): Modifier {
    // Phase toujours lue (slot stable) ; figée si mouvement réduit/éco.
    val phase = dev.endlesssea.app.ui.motion.rememberMotionPhase(
        26_000, 0f, enabled = resolved.animate,
    ).value
    if (resolved.variant == MaterialLogic.Variant.INHERIT || resolved.intensity <= 0f) {
        return this
    }
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.45f
    val shape = RoundedCornerShape(cornerRadius)
    val surface = when (resolved.variant) {
        MaterialLogic.Variant.AMOLED -> Color.Black
        MaterialLogic.Variant.CONTRAST -> scheme.surface
        else -> scheme.surfaceContainer
    }
    val haloColors = when (resolved.variant) {
        MaterialLogic.Variant.AURORA -> listOf(scheme.primary, scheme.tertiary, scheme.secondary)
        MaterialLogic.Variant.MESH -> listOf(scheme.secondary, scheme.primary, scheme.tertiary)
        MaterialLogic.Variant.NEON -> listOf(scheme.primary, scheme.primary, scheme.tertiary)
        else -> listOf(scheme.primary, scheme.secondary, scheme.tertiary)
    }
    var m = this.clip(shape)
        .background(surface.copy(alpha = resolved.scrimAlpha))
    if (resolved.haloAlpha > 0f) {
        m = m.background(
            Brush.radialGradient(
                listOf(
                    haloColors[0].copy(alpha = resolved.haloAlpha),
                    Color.Transparent,
                ),
                center = Offset(120f + phase * 180f, 60f + phase * 60f),
                radius = 620f,
            ),
        ).background(
            Brush.radialGradient(
                listOf(
                    haloColors[1].copy(alpha = resolved.haloAlpha * 0.75f),
                    Color.Transparent,
                ),
                center = Offset(760f - phase * 160f, 420f - phase * 50f),
                radius = 560f,
            ),
        )
    }
    if (resolved.specularAlpha > 0f) {
        m = m.background(
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = resolved.specularAlpha),
                    Color.Transparent,
                    Color.White.copy(alpha = resolved.specularAlpha * 0.35f),
                ),
                start = Offset(0f, 0f),
                end = Offset(520f, 520f),
            ),
        )
    }
    if (resolved.borderAlpha > 0f) {
        val edge = when (resolved.variant) {
            MaterialLogic.Variant.NEON -> scheme.primary
            else -> if (dark) Color.White else scheme.outline
        }
        m = m.border(1.dp, edge.copy(alpha = resolved.borderAlpha), shape)
    }
    return m
}

/**
 * Carte portant le matériau choisi ; en mode « thème actuel » c'est la
 * GlassCard existante, inchangée (aucun changement par défaut).
 */
@Composable
fun Max13aCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    backdropLuminance: Float = 0.5f,
    content: @Composable () -> Unit,
) {
    val (variant, intensity, _) = rememberMax13aMaterial()
    val resolved = rememberResolvedMaterial(variant, intensity, backdropLuminance)
    if (resolved.variant == MaterialLogic.Variant.INHERIT || resolved.intensity <= 0f) {
        GlassCard(
            modifier = modifier,
            cornerRadius = cornerRadius,
            contentPadding = contentPadding,
        ) { content() }
    } else {
        Box(
            modifier
                .max13aMaterial(resolved, cornerRadius)
                .padding(contentPadding),
        ) { content() }
    }
}

/**
 * Aperçu + choix du matériau : chaque variante est montrée en vraie
 * mini-carte (même dessin que l'application), intensité par curseur
 * avec effet immédiat sur l'aperçu, repli annoncé s'il s'applique.
 */
@Composable
fun MaterialPickerSection(modifier: Modifier = Modifier) {
    val (variant, intensity, setMaterial) = rememberMax13aMaterial()
    val resolved = rememberResolvedMaterial(variant, intensity)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            t("Matériau des cartes (accueil, fiche, historique)"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            t("Liquid Glass, verre dépoli, néon, aurora, mesh, AMOLED ou contraste net. L'intensité agit vraiment ; en fond très lumineux ou économie d'énergie, l'effet est réduit pour garder le texte lisible."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MaterialLogic.Variant.entries.forEach { candidate ->
                val preview = rememberResolvedMaterial(candidate, intensity)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(104.dp),
                ) {
                    Box(
                        Modifier
                            .size(width = 104.dp, height = 64.dp)
                            .then(
                                if (candidate == MaterialLogic.Variant.INHERIT) {
                                    Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(14.dp),
                                        )
                                } else {
                                    Modifier.max13aMaterial(preview, 14.dp)
                                },
                            )
                            .clickable { setMaterial(candidate, intensity) }
                            .semantics {
                                role = Role.RadioButton
                                contentDescription = candidate.labelFr
                            }
                            .testTag("max13a_material_${candidate.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            t("Aa"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    FilterChip(
                        selected = variant == candidate,
                        onClick = { setMaterial(candidate, intensity) },
                        label = { Text(t(candidate.labelFr), maxLines = 1) },
                    )
                }
            }
        }
        if (variant != MaterialLogic.Variant.INHERIT) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("Intensité") + " : $intensity %",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            Slider(
                value = intensity.toFloat(),
                onValueChange = { setMaterial(variant, it.toInt()) },
                valueRange = 0f..100f,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("max13a_material_intensity"),
            )
            resolved.fallbackReasonFr?.let { reason ->
                Text(
                    t(reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Interrupteur opt-in étiqueté, cible 48 dp. */
@Composable
fun Max13aToggle(
    labelFr: String,
    detailFr: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(t(labelFr), style = MaterialTheme.typography.bodyLarge)
            Text(
                t(detailFr),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

/** Carte « Surprends-moi » : titre tiré, motif, actions réelles. */
@Composable
fun SurpriseCard(
    title: String?,
    reasonFr: String?,
    mood: DiscoveryLogic.Mood,
    onMood: (DiscoveryLogic.Mood) -> Unit,
    onOpen: () -> Unit,
    onAnother: () -> Unit,
    onNotForMe: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Max13aCard(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                t("Surprends-moi"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DiscoveryLogic.Mood.entries.forEach { m ->
                    FilterChip(
                        selected = mood == m,
                        onClick = { onMood(m) },
                        label = { Text(t(m.labelFr), maxLines = 1) },
                        modifier = Modifier.testTag("max13a_mood_${m.name.lowercase()}"),
                    )
                }
            }
            if (title == null) {
                Text(
                    t("Rien à proposer pour le moment dans vos sources."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                reasonFr?.let {
                    Text(
                        t(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onOpen, modifier = Modifier.testTag("max13a_surprise_open")) {
                        Text(t("Ouvrir"))
                    }
                    TextButton(onClick = onAnother, modifier = Modifier.testTag("max13a_surprise_another")) {
                        Text(t("Un autre"))
                    }
                    TextButton(onClick = onNotForMe, modifier = Modifier.testTag("max13a_surprise_hide")) {
                        Text(t("Pas pour moi"))
                    }
                }
            }
        }
    }
}

/** Bilan de progression de fiche (opt-in). */
@Composable
fun DetailsProgressCard(
    summary: DetailsProgressLogic.Summary,
    nextEpisodeLabel: String?,
    modifier: Modifier = Modifier,
) {
    Max13aCard(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    t("Votre progression"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "${summary.watched}/${summary.total} · ${summary.percent} %",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LinearProgressIndicator(
                progress = { summary.percent / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
            Text(
                t(summary.milestoneFr) + " · " +
                    t(DetailsProgressLogic.remainingLabelFr(summary.remainingMinutes)) +
                    (summary.sessions?.takeIf { it > 0 }?.let {
                        " · " + t("environ") + " $it " + t("séance(s) d'1 h")
                    } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            nextEpisodeLabel?.let {
                Text(
                    t("Prochain épisode non vu") + " : $it",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** Statistiques d'historique locales (opt-in). */
@Composable
fun HistoryStatsCard(stats: HistoryLogic.Stats, modifier: Modifier = Modifier) {
    Max13aCard(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                t("Votre historique en chiffres"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            val hours = stats.watchedMinutes / 60
            val mins = stats.watchedMinutes % 60
            Text(
                "${stats.entries} " + t("entrée(s)") + " · ${stats.series} " +
                    t("titre(s)") + " · ${stats.completed} " + t("terminé(s)") +
                    " (${stats.completionPercent} %) · ${stats.unfinished} " +
                    t("en cours"),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                t("Temps regardé (positions enregistrées)") + " : " +
                    if (hours > 0) "$hours h ${"%02d".format(mins)}" else "$mins min",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "${stats.activeDays} " + t("jour(s) actif(s)") +
                    (stats.topTitle?.let {
                        " · " + t("le plus présent") + " : $it (${stats.topTitleCount})"
                    } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
        }
    }
}
