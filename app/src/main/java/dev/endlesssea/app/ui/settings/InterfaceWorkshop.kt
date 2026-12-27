package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.CardStyleSpec
import dev.endlesssea.app.ui.config.UiConfigEntryPoint
import dev.endlesssea.app.ui.config.UiAxisBadge
import dev.endlesssea.app.ui.config.UiConfigRepository
import dev.endlesssea.app.ui.config.uiAxisChange
import dev.endlesssea.app.ui.styles.StyleFamilies

/**
 * §es-023 — atelier d'interface étendu.
 *
 * Les éditeurs sont **générés depuis le registre** ([StyleFamilies.all]) :
 * une famille ou une variante ajoutée au registre (accueil, explorer,
 * recherche, téléchargements…) apparaît ici sans code nouveau, avec son
 * libellé et sa description. Aucun identifiant de variante n'est codé en
 * dur dans les éditeurs ; les mini-rendus d'aperçu sont pilotés par la
 * logique pure des écrans réels (tranche 14-M, voir
 * InterfaceWorkshopPreviews14) et retombent sur un rendu de surface
 * pour une famille inconnue.
 *
 * Aperçus : composants réels quand ils sont accessibles depuis les
 * réglages ([NavBarPreview], [CardStylePreview], vraie barre de progression du lecteur),
 * mini-rendus fidèles sinon, avec des données factices locales étiquetées
 * « aperçu » — aucun contenu par défaut hors de cet écran. Hauteurs et
 * largeurs bornées, aucun flou plein écran permanent.
 *
 * Application : toucher une variante la montre en aperçu candidat ;
 * « Appliquer cet axe » écrit via [UiConfigRepository.setChoice] (miroir
 * legacy inclus, donc effet immédiat et rétrocompatibilité). Aucun
 * contrôle fantôme : chaque bouton écrit par ce chemin unique.
 */
@Composable
internal fun rememberUiConfigRepository(): UiConfigRepository {
    val context = LocalContext.current
    return remember(context) {
        dagger.hilt.android.EntryPointAccessors.fromApplication(
            context.applicationContext,
            UiConfigEntryPoint::class.java,
        ).uiConfigRepository()
    }
}

@Composable
internal fun InterfaceWorkshopCard(
    bgImageUri: String? = null,
    bgDim: Int = 35,
) {
    val repository = rememberUiConfigRepository()
    val resolved by repository.resolved.collectAsStateWithLifecycle()
    val families = StyleFamilies.all

    var selectedFamilyId by remember { mutableStateOf(families.firstOrNull()?.familyId) }
    // Candidat en aperçu, pas encore appliqué : (famille, variante).
    var candidate by remember { mutableStateOf<Pair<String, String>?>(null) }
    var frame by remember { mutableStateOf(WORKSHOP_PREVIEW_FRAMES.first()) }

    val family = families.firstOrNull { it.familyId == selectedFamilyId } ?: families.firstOrNull()
    val orderedFamilies = families.sortedByDescending { it.familyId == family?.familyId }
    var visibleFamilies by remember(family?.familyId, orderedFamilies.size) {
        mutableStateOf(minOf(8, orderedFamilies.size))
    }
    val currentVariant = family?.let { resolved[it.familyId] }
    val previewVariant = candidate
        ?.takeIf { it.first == family?.familyId }
        ?.second ?: currentVariant

    SettingsSectionTitle("Atelier d'interface")
    SettingsGlassCard(Modifier.testTag("workshop_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t(
                    "Chaque famille de styles se règle ici, axe par axe. " +
                        "Touchez une variante pour la voir en aperçu, puis appliquez-la : " +
                        "le reste de votre interface est conservé.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (resolved.isCustomized) {
                Text(
                    t("Personnalisé") + " — " + t("écart au preset de base sur") + " " +
                        resolved.deviations.joinToString(", ") {
                            t(workshopFamilyLabel(it.familyId))
                        },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("workshop_customized"),
                )
            }

            // Cadre d'aperçu téléphone / tablette / TV (largeur bornée).
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WORKSHOP_PREVIEW_FRAMES.forEach { f ->
                    FilterChip(
                        selected = frame.id == f.id,
                        onClick = { frame = f },
                        modifier = Modifier.testTag("workshop_frame_${f.id}"),
                        label = { Text(t(f.label), maxLines = 1, softWrap = false) },
                    )
                }
            }

            // Sélecteur de famille : l'aperçu et la bande de variantes
            // ci-dessous portent sur la famille choisie (15 familles).
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                orderedFamilies.take(visibleFamilies).forEach { fam ->
                    FilterChip(
                        selected = fam.familyId == family?.familyId,
                        onClick = { selectedFamilyId = fam.familyId },
                        modifier = Modifier.testTag("workshop_select_family_${fam.familyId}"),
                        label = {
                            Text(
                                t(workshopFamilyLabel(fam.familyId)),
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                    )
                }
                if (visibleFamilies < orderedFamilies.size) {
                    TextButton(
                        onClick = {
                            visibleFamilies = (visibleFamilies + 8)
                                .coerceAtMost(orderedFamilies.size)
                        },
                        modifier = Modifier.testTag("workshop_families_show_more"),
                    ) {
                        Text(t("Afficher la suite") +
                            " (${orderedFamilies.size - visibleFamilies})")
                    }
                }
            }

            if (family != null && previewVariant != null && currentVariant != null) {
                val change = uiAxisChange(family, currentVariant, previewVariant)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val widthDp = workshopPreviewWidthDp(frame, maxWidth.value.toInt())
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .width(widthDp.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(16.dp),
                                )
                                .background(MaterialTheme.colorScheme.background)
                                .padding(8.dp),
                        ) {
                            if (change.changesCurrent) {
                                // Avant / après côte à côte : l'axe modifié
                                // se voit, pas seulement se lit.
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column(
                                        Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            t("Avant") + " · " +
                                                t(family.definition(currentVariant).label),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        WorkshopAxisBadge(
                                            uiAxisChange(family, currentVariant, currentVariant),
                                        )
                                        WorkshopFamilyPreview(
                                            family.familyId, currentVariant,
                                            resolved.params[family.familyId].orEmpty(),
                                            resolved.choices["carousel"],
                                        )
                                    }
                                    Column(
                                        Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            t("Après") + " · " +
                                                t(family.definition(previewVariant).label),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        WorkshopAxisBadge(change)
                                        WorkshopFamilyPreview(
                                            family.familyId, previewVariant,
                                            resolved.params[family.familyId].orEmpty(),
                                            resolved.choices["carousel"],
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    WorkshopAxisBadge(change)
                                    WorkshopFamilyPreview(
                                            family.familyId, previewVariant,
                                            resolved.params[family.familyId].orEmpty(),
                                            resolved.choices["carousel"],
                                        )
                                }
                            }
                        }
                    }
                }
                Text(
                    t("Aperçu") + " — " + t(workshopFamilyLabel(family.familyId)) + " : " +
                        t(family.definition(previewVariant).label) +
                        if (change.changesCurrent) {
                            " (" + t("pas encore appliqué") + ")"
                        } else {
                            ""
                        },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (change.changesCurrent) {
                    Button(
                        onClick = {
                            repository.setChoice(family.familyId, previewVariant)
                            candidate = null
                        },
                        modifier = Modifier.testTag("workshop_apply_axis"),
                    ) {
                        Text(t("Appliquer cet axe"))
                    }
                }

                // Bande d'aperçus : chaque variante de la famille choisie
                // a son mini-rendu, avec badge actuel / défaut / modifié.
                // Seule la famille choisie est composée (perf bornée).
                Text(
                    t("Toutes les variantes") + " — " +
                        t(workshopFamilyLabel(family.familyId)),
                    style = MaterialTheme.typography.titleSmall,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(family.styles, key = { it.id }) { style ->
                        val variantChange = uiAxisChange(family, currentVariant, style.id)
                        val isShown = previewVariant == style.id
                        Column(
                            Modifier
                                .width(176.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    if (isShown) 2.dp else 1.dp,
                                    if (isShown) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    RoundedCornerShape(14.dp),
                                )
                                .background(MaterialTheme.colorScheme.background)
                                .clickable {
                                    candidate = if (style.id == currentVariant) {
                                        null
                                    } else {
                                        family.familyId to style.id
                                    }
                                }
                                .padding(8.dp)
                                .testTag(
                                    "workshop_variant_preview_${family.familyId}_${style.id}",
                                ),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            WorkshopFamilyPreview(
                                family.familyId, style.id,
                                resolved.params[family.familyId].orEmpty(),
                                resolved.choices["carousel"],
                            )
                            Text(
                                t(style.label),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            WorkshopAxisBadge(variantChange)
                        }
                    }
                }
            }

            // ES-206 : echelle d'interface 85-115 % (références,
            // verifie dans leur code, rapport 08). Defaut 100 = inchange.
            val uiScale = dev.endlesssea.app.ui.config.UiScale.fromConfig(resolved)
            Text(
                t("Échelle de l'interface") + " : $uiScale %",
                style = MaterialTheme.typography.titleSmall,
            )
            Slider(
                value = uiScale.toFloat(),
                onValueChange = { v ->
                    repository.setParam(
                        dev.endlesssea.app.ui.config.UiScale.FAMILY,
                        dev.endlesssea.app.ui.config.UiScale.KEY,
                        dev.endlesssea.app.ui.config.UiScale
                            .normalizePercent(v.toInt()).toString(),
                    )
                },
                valueRange = dev.endlesssea.app.ui.config.UiScale.MIN_PERCENT.toFloat()..
                    dev.endlesssea.app.ui.config.UiScale.MAX_PERCENT.toFloat(),
                steps = 5,
                modifier = Modifier.testTag("workshop_ui_scale"),
            )

            WorkshopContrastWarning()

            // §restes-t2 : éditeurs de paramètres fins (aperçus réels).
            WorkshopParamsEditors(
                resolved = resolved,
                repository = repository,
                bgImageUri = bgImageUri,
                bgDim = bgDim,
            )

            // Le sélecteur de famille et la bande d'aperçus ci-dessus donnent
            // déjà accès à toutes les variantes. L'ancienne seconde liste
            // recomposait encore les 15 familles et tous leurs contrôles, même
            // hors écran. Elle était redondante et très coûteuse sur Android 12.
            // Une seule famille est désormais composée à la fois, sans retirer
            // aucune option ni modifier le format de persistance.
        }
    }
}


/**
 * Badge d'état d'un axe (chantier H) : « actuel », « actuel · défaut »,
 * « retour au défaut » ou « modifié » (candidat différent de l'actuel
 * **et** du défaut). Réutilisé par l'atelier et la galerie de presets.
 */
@Composable
internal fun WorkshopAxisBadge(
    change: dev.endlesssea.app.ui.config.UiAxisChange,
    modifier: Modifier = Modifier,
) {
    val (label, container, content) = when (change.badge) {
        UiAxisBadge.CURRENT_DEFAULT -> Triple(
            t("actuel · défaut"),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        UiAxisBadge.CURRENT -> Triple(
            t("actuel · modifié vs défaut"),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        UiAxisBadge.CHANGED_TO_DEFAULT -> Triple(
            t("retour au défaut"),
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        UiAxisBadge.MODIFIED -> Triple(
            t("modifié"),
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .testTag("workshop_axis_badge_${change.familyId}_${change.candidateVariant}"),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Avertissement de contraste basique, calculé depuis le thème courant. */
@Composable
private fun WorkshopContrastWarning() {
    val scheme = MaterialTheme.colorScheme
    val textRatio = WorkshopContrast.ratio(
        scheme.onSurface.toArgb(),
        scheme.surface.toArgb(),
    )
    val accentRatio = WorkshopContrast.ratio(
        scheme.primary.toArgb(),
        scheme.surface.toArgb(),
    )
    val low = textRatio < WorkshopContrast.AA_NORMAL_TEXT ||
        accentRatio < WorkshopContrast.AA_NORMAL_TEXT
    if (low) {
        Text(
            t("Contraste faible") + " — " +
                t("texte") + " " + WorkshopContrast.formatRatio(textRatio) + ", " +
                t("accent") + " " + WorkshopContrast.formatRatio(accentRatio) +
                " (" + t("repère AA texte : 4,5:1") + "). " +
                t("Pensez à ajuster palette ou accent."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("workshop_contrast_warning"),
        )
    }
}

/**
 * Mini-rendu d'une famille dans une variante (chantier H : les 15
 * familles du registre, chaque variante visiblement distincte).
 * Données factices locales, étiquetées aperçu par l'appelant. Hauteur
 * bornée, aucun flou, aucun réseau. Réutilisé par la galerie de presets.
 */
@Composable
internal fun WorkshopFamilyPreview(
    familyId: String,
    variantId: String,
    params: Map<String, String> = emptyMap(),
    carouselVariant: String? = null,
) {
    when (familyId) {
        "navbar" -> WorkshopNavbarPreview(variantId)
        // Historique : vraie carte partagée (progression, épisode,
        // restant, actions), pas une carte média générique.
        "history" -> if (params.containsKey("beauty") ||
            params.containsKey("header_mode")
        ) {
            WorkshopScreenPreview14(familyId, variantId, params)
        } else {
            dev.endlesssea.app.ui.components.HistoryCardPreview(
                variantId = variantId,
                cardWidthDp = null,
            )
        }
        "card" -> Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardStylePreview(spec = CardStyleSpec.forPreset(variantId))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("Titre fictif d'aperçu"), style = MaterialTheme.typography.titleSmall)
                Text(
                    t("Carte réelle, données factices."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        "player" -> WorkshopPlayerPreview14(variantId)
        "background" -> WorkshopBackgroundPreview(variantId)
        // Tranche 14-M : aperçus fidèles pilotés par la logique pure
        // des écrans réels (axes fiche, params carrousel/accueil,
        // beauté/en-tête), params courants inclus.
        "carousel" -> WorkshopCarouselPreview14(variantId, params)
        "home" -> WorkshopHomePreview14(variantId, params, carouselVariant)
        "details" -> WorkshopDetailsPreview14(variantId, params)
        "library", "explore", "search" ->
            WorkshopScreenPreview14(familyId, variantId, params)
        "downloads" -> WorkshopDownloadsPreview(variantId)
        "typography" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Familles génériques locales : la vraie police (Google Fonts
            // du thème) n'est pas téléchargée pour un aperçu, mais la
            // silhouette serif / géométrique / arrondie se voit.
            val family = when (variantId) {
                "lora" -> FontFamily.Serif
                "outfit", "rubik" -> FontFamily.SansSerif
                else -> FontFamily.Default
            }
            Text(
                t("Titre fictif d'aperçu"),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = family,
                    fontWeight = if (variantId == "outfit") {
                        FontWeight.Light
                    } else {
                        FontWeight.Bold
                    },
                    letterSpacing = if (variantId == "rubik") {
                        androidx.compose.ui.unit.TextUnit.Unspecified
                    } else {
                        MaterialTheme.typography.titleMedium.letterSpacing
                    },
                ),
            )
            Text(
                t("Le renard brun rapide saute par-dessus le chien paresseux."),
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = family),
            )
            Text(
                t("Police :") + " " + variantId +
                    if (variantId == "lora") {
                        " · " + t("serif éditoriale")
                    } else if (variantId == "system") {
                        " · " + t("celle de l'appareil")
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        "motion" -> Column(
            Modifier.padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Images fixes : l'aperçu n'anime rien (perf, accessibilité),
            // il montre la différence fondu/glissement vs coupure nette.
            if (variantId.contains("disab") || variantId.contains("reduc") ||
                variantId.contains("none")
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorkshopFakePoster(Modifier.weight(1f).height(56.dp), "A", 0)
                    Text("→", style = MaterialTheme.typography.titleMedium)
                    WorkshopFakePoster(Modifier.weight(1f).height(56.dp), "B", 1)
                }
                Text(
                    t("Animations réduites : coupure nette, aucune transition."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.35f, 0.65f, 1f).forEachIndexed { i, alpha ->
                        Box(Modifier.weight(1f)) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        MaterialTheme.colorScheme.primary
                                            .copy(alpha = alpha * 0.8f),
                                    )
                                    .padding(6.dp),
                                contentAlignment = Alignment.BottomStart,
                            ) {
                                Text(
                                    "${i + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
                Text(
                    t("Animations activées : fondu et glissement entre écrans."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        else -> WorkshopSurfacePreview(variantId)
    }
}

@Composable
private fun WorkshopNavbarPreview(variantId: String) {
    when {
        variantId.contains("top_bar") || variantId.contains("topbar") ->
            WorkshopBarRow(Modifier.fillMaxWidth())
        variantId.contains("rail") -> Row(
            Modifier.fillMaxWidth().height(120.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                Modifier
                    .width(52.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                listOf("⌂", "⌕", "☰", "⚙").forEachIndexed { i, glyph ->
                    Text(
                        glyph,
                        color = if (i == 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
            WorkshopFakePosterRow(Modifier.weight(1f))
        }
        variantId.contains("drawer") -> Row(
            Modifier.fillMaxWidth().height(120.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                Modifier
                    .width(110.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("Accueil", "Recherche", "Biblio", "Réglages").forEachIndexed { i, label ->
                    Text(
                        t(label),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (i == 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                }
            }
            WorkshopFakePosterRow(Modifier.weight(1f))
        }
        variantId.contains("orb") -> Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                NavBarPreview(
                    style = variantId,
                    labelMode = "selected",
                    scale = 1f,
                    lift = 8,
                    wide = false,
                    floating = true,
                    hidden = false,
                )
            }
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text("⌕", color = MaterialTheme.colorScheme.onPrimary)
            }
        }
        else -> NavBarPreview(
            style = variantId,
            labelMode = "selected",
            scale = 1f,
            lift = 8,
            wide = variantId.contains("docked"),
            floating = !variantId.contains("docked"),
            hidden = false,
        )
    }
}

@Composable
private fun WorkshopBarRow(modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("⌂" to "Accueil", "⌕" to "Recherche", "☰" to "Biblio", "⚙" to "Réglages")
            .forEachIndexed { i, (glyph, label) ->
                Text(
                    "$glyph ${t(label)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (i == 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
    }
}

@Composable
private fun WorkshopFakePoster(
    modifier: Modifier = Modifier,
    label: String,
    seed: Int,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(scheme.primary, scheme.secondary, scheme.tertiary, scheme.primaryContainer)
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors[seed.mod(colors.size)].copy(alpha = 0.85f),
                        colors[(seed + 1).mod(colors.size)].copy(alpha = 0.55f),
                    ),
                ),
            )
            .padding(6.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WorkshopFakePosterRow(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(3) { i ->
            WorkshopFakePoster(
                Modifier.weight(1f).height(96.dp),
                t("Titre fictif") + " ${i + 1}",
                i,
            )
        }
    }
}

@Composable
private fun WorkshopSurfacePreview(variantId: String) {
    val scheme = MaterialTheme.colorScheme
    val dense = variantId == "compact"
    val amoled = variantId == "amoled"
    val glass = variantId == "glass" || variantId == "endless_sea"
    val expressive = variantId == "m3_expressive"
    val minimal = variantId == "minimal"
    val radius = when {
        expressive -> 28.dp
        minimal -> 2.dp
        variantId == "epure_m3" -> 12.dp
        else -> 18.dp
    }
    val outer = when {
        amoled -> Color.Black
        variantId == "endless_sea" -> scheme.primaryContainer.copy(alpha = 0.55f)
        glass -> scheme.surface.copy(alpha = 0.58f)
        else -> scheme.surface
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(radius))
            .background(outer)
            .then(if (glass) Modifier.border(1.dp, scheme.primary.copy(alpha = 0.38f), RoundedCornerShape(radius)) else Modifier)
            .padding(if (dense) 8.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (dense) 5.dp else 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (expressive) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(10.dp, 20.dp, 10.dp, 20.dp)).background(scheme.tertiary))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                when {
                    amoled -> t("Bibliothèque AMOLED")
                    expressive -> t("Collection expressive")
                    minimal -> t("Collection minimale")
                    dense -> t("Collection compacte")
                    variantId == "epure_m3" -> t("Collection Material")
                    else -> t("Collection Endless Sea")
                },
                style = if (expressive) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                color = if (amoled) Color.White else scheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
        }
        repeat(2) { i ->
            if (minimal) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("0${i + 1}", color = scheme.primary, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.width(10.dp))
                    Text(t("Titre fictif") + " ${i + 1}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
            } else {
                val shape = if (expressive && i == 0) {
                    RoundedCornerShape(topStart = 26.dp, topEnd = 8.dp, bottomEnd = 26.dp, bottomStart = 8.dp)
                } else RoundedCornerShape(radius)
                Row(
                    Modifier.fillMaxWidth().clip(shape)
                        .background(
                            when {
                                amoled -> Color(0xFF101010)
                                glass -> scheme.primary.copy(alpha = 0.13f + i * 0.05f)
                                expressive -> if (i == 0) scheme.tertiaryContainer else scheme.secondaryContainer
                                else -> scheme.surfaceVariant
                            },
                        ).padding(horizontal = if (dense) 8.dp else 12.dp, vertical = if (dense) 6.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!dense) {
                        Box(Modifier.size(if (expressive) 32.dp else 24.dp).clip(if (expressive) shape else CircleShape)
                            .background(if (amoled) Color.DarkGray else scheme.primary.copy(alpha = 0.42f)))
                        Spacer(Modifier.width(9.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(t("Titre fictif") + " ${i + 1}", style = MaterialTheme.typography.bodySmall,
                            color = if (amoled) Color.White else scheme.onSurface)
                        if (!dense) Text(if (glass) t("Verre adaptatif") else t("Surface Material"),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (amoled) Color.LightGray else scheme.onSurfaceVariant)
                    }
                    if (expressive) Text("→", color = scheme.onTertiaryContainer)
                }
            }
        }
    }
}
@Composable
private fun WorkshopBackgroundPreview(variantId: String) {
    val scheme = MaterialTheme.colorScheme
    val brush = when {
        variantId.contains("amoled") || variantId.contains("none") ->
            Brush.verticalGradient(listOf(Color.Black, Color.Black))
        variantId.contains("plain") ->
            Brush.verticalGradient(listOf(scheme.surface, scheme.surface))
        variantId.contains("aurora") || variantId.contains("mesh") ||
            variantId.contains("liquid") ->
            Brush.linearGradient(
                listOf(
                    scheme.primary.copy(alpha = 0.75f),
                    scheme.tertiary.copy(alpha = 0.55f),
                    scheme.background,
                ),
            )
        else -> Brush.verticalGradient(
            listOf(scheme.primaryContainer, scheme.background),
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(brush)
            .padding(12.dp),
    ) {
        if (variantId.contains("halo")) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(90.dp)
                    .clip(CircleShape)
                    .background(scheme.primary.copy(alpha = 0.35f)),
            )
        }
        Column(
            Modifier.align(Alignment.BottomStart),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                t("Titre fictif d'aperçu"),
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface,
            )
            Text(
                when {
                    variantId.contains("image") -> t("Votre image copiée localement, assombrie.")
                    variantId.contains("banner") -> t("Bannière du dernier titre consulté.")
                    variantId.contains("profile") -> t("Dégradé tiré de votre profil.")
                    variantId.contains("amoled") -> t("Noir pur, économe en OLED.")
                    variantId.contains("plain") -> t("Fond uni du thème, sans image.")
                    else -> t("Fond généré par le thème, sans image.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WorkshopDownloadsPreview(variantId: String) {
    // §tranche15-B : aperçu fidèle au rendu réel de chaque variante —
    // en-tête de groupe AVANT ses lignes, dense vraiment compacte,
    // grille d'affiches en grille, file/hors-ligne en deux sections,
    // badges et boutons visibles. Données fictives dites comme telles.
    val scheme = MaterialTheme.colorScheme
    @Composable
    fun bar(fraction: Float, height: Int = 6) {
        Box(
            Modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(50))
                .background(scheme.surface),
        ) {
            Box(
                Modifier.fillMaxWidth(fraction).height(height.dp)
                    .clip(RoundedCornerShape(50)).background(scheme.primary),
            )
        }
    }
    @Composable
    fun card(episode: Int, fraction: Float, state: String, compact: Boolean = false) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(if (compact) 10.dp else 16.dp))
                .background(scheme.surfaceVariant)
                .padding(if (compact) 7.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    t("Épisode fictif") + " $episode",
                    style = if (compact) {
                        MaterialTheme.typography.bodySmall
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    t(state),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.primary,
                )
            }
            bar(fraction, if (compact) 3 else 6)
            if (!compact) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Détails", "Hors de l'app", "Pause").forEach { label ->
                        Box(
                            Modifier.clip(RoundedCornerShape(50))
                                .background(scheme.surface)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(t(label), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
    @Composable
    fun groupHeader(label: String) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(scheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "▾ " + t(label),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.primary,
            )
            Text("1,2 Go", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (variantId) {
            "dense_list" -> {
                card(1, 0.65f, "65 % · en cours (aperçu)", compact = true)
                card(2, 1f, "Prêt hors ligne (aperçu)", compact = true)
                card(3, 0.2f, "En pause (aperçu)", compact = true)
            }
            "grouped_title" -> {
                groupHeader("Titre fictif · 2 (aperçu)")
                card(1, 0.65f, "65 % · en cours (aperçu)")
                card(2, 1f, "Prêt hors ligne (aperçu)")
            }
            "grouped_season" -> {
                groupHeader("Titre fictif · Saison 2 · 2 (aperçu)")
                card(1, 0.65f, "65 % · en cours (aperçu)")
                card(2, 1f, "Prêt hors ligne (aperçu)")
            }
            "grouped_profile" -> {
                groupHeader("Profil fictif · 2 (aperçu)")
                card(1, 0.65f, "65 % · en cours (aperçu)")
                card(2, 1f, "Prêt hors ligne (aperçu)")
            }
            "poster_grid" -> {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.65f to "65 %", 1f to "Hors ligne", 0.2f to "En pause").forEachIndexed { i, (fraction, state) ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(scheme.surfaceVariant).padding(7.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                Modifier.fillMaxWidth().height(64.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(scheme.primaryContainer),
                            )
                            Text(
                                t("Épisode fictif") + " ${i + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            bar(fraction, 3)
                            Text(
                                t(state) + " (" + t("aperçu") + ")",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            "queue_offline" -> {
                Text(
                    t("File") + " (1) (" + t("aperçu") + ")",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                card(1, 0.65f, "65 % · en cours (aperçu)")
                Text(
                    t("Prêts hors ligne") + " (1) (" + t("aperçu") + ")",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.primary,
                )
                card(2, 1f, "Prêt hors ligne (aperçu)")
            }
            else -> {
                card(1, 0.65f, "65 % · en cours (aperçu)")
                card(2, 1f, "Prêt hors ligne (aperçu)")
            }
        }
    }
}
