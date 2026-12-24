package dev.endlesssea.app.ui.settings

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.navigation.NavTabActions
import dev.endlesssea.app.navigation.allTabScreens
import dev.endlesssea.app.ui.components.EsBackground
import dev.endlesssea.app.ui.components.EsBackgroundLogic
import dev.endlesssea.app.ui.components.EsBadgeKind
import dev.endlesssea.app.ui.components.EsCardParams
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsCardResolution
import dev.endlesssea.app.ui.components.EsHeaderMode
import dev.endlesssea.app.ui.components.MediaCard
import dev.endlesssea.app.ui.components.esCardSpecFor
import dev.endlesssea.app.ui.config.ResolvedUiConfig
import dev.endlesssea.app.ui.config.UiConfigEntryPoint
import dev.endlesssea.app.ui.config.UiConfigRepository
import dev.endlesssea.app.ui.details.DetailsHeroBackdrop
import dev.endlesssea.app.ui.details.DetailsVariant
import dev.endlesssea.app.ui.home.carouselRenderParams
import dev.endlesssea.app.ui.home.homeRenderParams
import dev.endlesssea.app.ui.search.SearchItemUi
import dev.endlesssea.app.ui.theme.PosterPalettePreview
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.MediaType
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * §restes-t2 — éditeurs de **paramètres fins** dans l'atelier.
 *
 * Chaque contrôle écrit immédiatement via [UiConfigRepository.setParam]
 * (document UI par profil, exportable) et l'aperçu est le composant réel
 * ([EsBackground], [MediaCard], [DetailsHeroBackdrop]) alimenté par les
 * params résolus : ce qu'on voit est ce que les surfaces rendent.
 * Aucun contrôle fantôme : chaque clé écrite est relue par un rendu
 * existant (fond, cartes, explore/recherche/bibliothèque, fiche, barre).
 */
@Composable
internal fun WorkshopParamsEditors(
    resolved: ResolvedUiConfig,
    repository: UiConfigRepository,
    bgImageUri: String?,
    bgDim: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            t("Paramètres fins"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        BackgroundParamsEditor(resolved, repository, bgImageUri, bgDim)
        CardParamsEditor(resolved, repository)
        DensitySortParamsEditor(resolved, repository)
        DetailsParamsEditor(resolved, repository, bgImageUri)
        // Tranche 14-M : éditeurs G/I/J, chaque clé a un consommateur
        // réel et l'aperçu au-dessus des contrôles réagit aux params.
        DetailsAxesParamsEditor(resolved, repository)
        CarouselParamsEditor(resolved, repository)
        HomeParamsEditor(resolved, repository)
        BeautyParamsEditor(resolved, repository)
        PosterColorParamsEditor()
        NavbarParamsEditor(resolved, repository)
    }
}

@Composable
private fun ParamsTitle(text: String) {
    Text(
        t(text),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun ParamsNote(text: String) {
    Text(
        t(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ChipsRow(
    options: List<Pair<String, String>>,
    selected: String,
    testTagPrefix: String,
    onSelect: (String) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                modifier = Modifier.testTag("${testTagPrefix}_$value"),
                label = { Text(t(label), maxLines = 1, softWrap = false) },
            )
        }
    }
}

private val DENSITY_OPTIONS = listOf(
    "compact" to "Compacte",
    "comfortable" to "Confortable",
    "spacious" to "Aérée",
)

private fun densityOf(raw: String?): String = when (raw?.trim()?.lowercase()) {
    "compact", "dense" -> "compact"
    "spacious", "large" -> "spacious"
    else -> "comfortable"
}

// ------------------------------------------------------------------ fond

@Composable
private fun BackgroundParamsEditor(
    resolved: ResolvedUiConfig,
    repository: UiConfigRepository,
    bgImageUri: String?,
    bgDim: Int,
) {
    val params = resolved.params["background"].orEmpty()
    val saturation = EsBackgroundLogic.saturationPercent(params)
    val (biasX, biasY) = EsBackgroundLogic.positionBias(params)
    var section by remember { mutableStateOf("home") }
    val sectionVariant = params[EsBackgroundLogic.sectionParamKey(section)]
        ?.trim()?.lowercase()?.takeIf { it in EsBackgroundLogic.SECTION_VARIANTS }
        ?: "inherit"

    ParamsTitle("Fond : saturation et recadrage")
    ParamsNote(
        "S'appliquent à votre image de fond (et à la bannière suivie). " +
            "Aperçu réel ci-dessous.",
    )
    Box(
        Modifier.fillMaxWidth().height(150.dp)
            .clip(RoundedCornerShape(14.dp))
            .testTag("workshop_bg_preview"),
    ) {
        EsBackground(
            variant = if (!bgImageUri.isNullOrBlank()) {
                "image"
            } else {
                resolved.choices["background"] ?: "plain"
            },
            imageUri = bgImageUri,
            bannerUri = bgImageUri,
            dimPercent = bgDim,
            blurDp = 0,
            params = params,
            solidPlain = true,
            modifier = Modifier.fillMaxSize(),
        )
        Text(
            t("Titre fictif d'aperçu"),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        )
    }
    Text(
        t("Saturation") + " : $saturation %",
        style = MaterialTheme.typography.bodyMedium,
    )
    Slider(
        value = saturation.toFloat(),
        onValueChange = { v ->
            repository.setParam(
                "background", "saturation",
                (v.toInt().coerceIn(0, 200) / 100f).toString(),
            )
        },
        valueRange = 0f..200f,
        steps = 39,
        modifier = Modifier.testTag("workshop_bg_saturation"),
    )
    Text(
        t("Recadrage horizontal") + " : " +
            when {
                biasX < -0.05f -> t("gauche")
                biasX > 0.05f -> t("droite")
                else -> t("centre")
            },
        style = MaterialTheme.typography.bodyMedium,
    )
    Slider(
        value = biasX,
        onValueChange = { v ->
            repository.setParam(
                "background", "position",
                EsBackgroundLogic.encodePosition(v, biasY),
            )
        },
        valueRange = -1f..1f,
        steps = 20,
        modifier = Modifier.testTag("workshop_bg_position_x"),
    )
    Text(
        t("Recadrage vertical") + " : " +
            when {
                biasY < -0.05f -> t("haut")
                biasY > 0.05f -> t("bas")
                else -> t("centre")
            },
        style = MaterialTheme.typography.bodyMedium,
    )
    Slider(
        value = biasY,
        onValueChange = { v ->
            repository.setParam(
                "background", "position",
                EsBackgroundLogic.encodePosition(biasX, v),
            )
        },
        valueRange = -1f..1f,
        steps = 20,
        modifier = Modifier.testTag("workshop_bg_position_y"),
    )
    TextButton(
        onClick = {
            repository.setParam("background", "saturation", "1.0")
            repository.setParam("background", "position", "0.00,0.00")
        },
        modifier = Modifier.testTag("workshop_bg_reset"),
    ) { Text(t("Réinitialiser saturation et recadrage")) }

    WorkshopRealBackgroundContrast(bgImageUri, bgDim)

    ParamsTitle("Fond par section")
    ParamsNote(
        "Un fond généré propre à une section, par-dessus le fond global. " +
            "« Hériter » = fond global inchangé.",
    )
    ChipsRow(
        options = allTabScreens.map { it.route to it.label },
        selected = section,
        testTagPrefix = "workshop_bg_section",
        onSelect = { section = it },
    )
    ChipsRow(
        options = listOf(
            "inherit" to "Hériter",
            "plain" to "Uni",
            "liquid" to "Liquide",
            "mesh" to "Maillé",
            "cover_halo" to "Halo",
            "profile_gradient" to "Profil",
            "amoled" to "AMOLED",
            "aurora" to "Aurore",
        ),
        selected = sectionVariant,
        testTagPrefix = "workshop_bg_section_variant",
        onSelect = { variant ->
            repository.setParam(
                "background",
                EsBackgroundLogic.sectionParamKey(section),
                variant,
            )
        },
    )
    if (sectionVariant != "inherit") {
        Box(
            Modifier.fillMaxWidth().height(110.dp)
                .clip(RoundedCornerShape(14.dp))
                .testTag("workshop_bg_section_preview"),
        ) {
            EsBackground(
                variant = sectionVariant,
                imageUri = null,
                bannerUri = bgImageUri,
                dimPercent = bgDim,
                blurDp = 0,
                params = params,
                solidPlain = true,
                modifier = Modifier.fillMaxSize(),
            )
            Text(
                t("Aperçu") + " — " +
                    t(allTabScreens.firstOrNull { it.route == section }?.label ?: section),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
            )
        }
    }
}

/**
 * Contraste calculé sur le **fond réel**: miniature bornée (≤ 64 px de
 * côté) décodée hors thread principal, couleur moyenne, assombrissement
 * appliqué, ratio WCAG contre le texte du thème. Image absente ou
 * illisible = aucune ligne (pas de chiffre inventé).
 */
@Composable
private fun WorkshopRealBackgroundContrast(bgImageUri: String?, bgDim: Int) {
    val context = LocalContext.current
    val average by produceState<Int?>(null, bgImageUri) {
        value = if (bgImageUri.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { sampleAverageArgb(context, bgImageUri) }
                    .getOrNull()
            }
        }
    }
    val avg = average ?: return
    val effective = WorkshopContrast.dimmedArgb(avg, bgDim)
    val ratio = WorkshopContrast.ratio(
        MaterialTheme.colorScheme.onSurface.toArgb(), effective,
    )
    val low = ratio < WorkshopContrast.AA_NORMAL_TEXT
    Text(
        t("Contraste sur votre fond réel") + " : " +
            WorkshopContrast.formatRatio(ratio) +
            " (" + t("repère AA texte : 4,5:1") + ")" +
            if (low) {
                " — " + t("faible : augmentez l'assombrissement du fond.")
            } else {
                ""
            },
        style = MaterialTheme.typography.bodySmall,
        color = if (low) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.testTag("workshop_bg_real_contrast"),
    )
}

/** Couleur moyenne d'une miniature bornée ; null si illisible. */
private fun sampleAverageArgb(
    context: android.content.Context,
    uri: String,
): Int? {
    fun open(): InputStream? {
        return when {
            uri.startsWith("file://") -> {
                val path = Uri.parse(uri).path ?: return null
                FileInputStream(File(path))
            }
            uri.startsWith("/") -> FileInputStream(File(uri))
            else -> context.contentResolver.openInputStream(Uri.parse(uri))
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 64 || bounds.outHeight / sample > 64) {
        sample *= 2
        if (sample >= 128) break
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = open()?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: return null
    return try {
        val w = bitmap.width.coerceAtMost(128)
        val h = bitmap.height.coerceAtMost(128)
        if (w <= 0 || h <= 0) {
            null
        } else {
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            WorkshopContrast.averageArgb(pixels)
        }
    } finally {
        bitmap.recycle()
    }
}

// ----------------------------------------------------------------- cartes

@Composable
private fun CardParamsEditor(
    resolved: ResolvedUiConfig,
    repository: UiConfigRepository,
) {
    val params = resolved.params["card"].orEmpty()
    val style = resolved.choices["card"] ?: "portrait"
    val spec = remember(style) { esCardSpecFor(style) }
    val cardParams = remember(params, style, spec) {
        EsCardParams.fromParams(params, style, spec)
    }
    val aspect = cardParams.aspectOverride ?: spec.posterAspect

    ParamsTitle("Cartes : proportion, badges, anti-spoiler")
    ParamsNote(
        "Aperçu = vraie carte, données factices étiquetées. " +
            "Un badge ne s'affiche que si le titre porte l'information.",
    )
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(170.dp).testTag("workshop_card_params_preview")) {
            MediaCard(
                item = SearchItemUi(
                    id = "workshop-preview",
                    title = t("Titre fictif d'aperçu"),
                    subtitle = "2026 · Animation",
                    rating = 8.4,
                    audioLangs = listOf("VOSTFR"),
                    sourcePkg = "preview",
                    sourceName = "Source fictive",
                    year = 2026,
                    statusLabel = t("En cours"),
                    remainingCount = 3,
                    unseenCount = 2,
                    spoiler = true,
                ),
                onClick = {},
                resolution = EsCardResolution(
                    style = style,
                    spec = spec,
                    params = cardParams,
                    rawParams = params,
                    offlineIds = setOf("workshop-preview"),
                ),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                t("Proportion de l'affiche") + " : " +
                    "%.2f".format(java.util.Locale.ROOT, aspect),
                style = MaterialTheme.typography.bodyMedium,
            )
            Slider(
                value = aspect.coerceIn(EsCardParams.MIN_ASPECT, EsCardParams.MAX_ASPECT),
                onValueChange = { v ->
                    repository.setParam(
                        "card", "aspect",
                        "%.3f".format(
                            java.util.Locale.ROOT,
                            v.coerceIn(EsCardParams.MIN_ASPECT, EsCardParams.MAX_ASPECT),
                        ),
                    )
                },
                valueRange = EsCardParams.MIN_ASPECT..EsCardParams.MAX_ASPECT,
                steps = 38,
                modifier = Modifier.testTag("workshop_card_aspect"),
            )
            TextButton(
                onClick = {
                    repository.setParam(
                        "card", "aspect",
                        "%.3f".format(java.util.Locale.ROOT, spec.posterAspect),
                    )
                },
                modifier = Modifier.testTag("workshop_card_aspect_reset"),
            ) { Text(t("Proportion du style")) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("Anti-spoiler (voiler les titres marqués spoiler)"),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                    checked = cardParams.antiSpoiler,
                    onCheckedChange = { v ->
                        repository.setParam("card", "anti_spoiler", v.toString())
                    },
                    modifier = Modifier.testTag("workshop_card_anti_spoiler"),
                )
            }
        }
    }
    val badgeLabels = mapOf(
        EsBadgeKind.SCORE to "Note",
        EsBadgeKind.STATUS to "Statut",
        EsBadgeKind.REMAINING to "Restants",
        EsBadgeKind.SOURCE to "Source",
        EsBadgeKind.LANGUAGE to "Langue",
        EsBadgeKind.OFFLINE to "Hors ligne",
        EsBadgeKind.UNSEEN to "Non vus",
        EsBadgeKind.AVAILABILITY to "Disponibilité",
    )
    EsBadgeKind.entries.forEach { kind ->
        val corner = cardParams.cornerOf(kind).name.lowercase()
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                t(badgeLabels[kind] ?: kind.paramName),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(
                onClick = {
                    repository.setParam(
                        "card",
                        "badge_${kind.paramName}_corner",
                        WorkshopParamsLogic.nextCorner(corner),
                    )
                },
                modifier = Modifier.testTag("workshop_badge_corner_${kind.paramName}"),
            ) {
                Text(t(WorkshopParamsLogic.cornerLabel(corner)), maxLines = 1)
            }
            Switch(
                checked = kind in cardParams.shownBadges,
                onCheckedChange = { enabled ->
                    repository.setParam(
                        "card", "badges",
                        WorkshopParamsLogic.toggledBadgesCsv(
                            shownParamNames = cardParams.shownBadges
                                .map { it.paramName },
                            allParamNames = EsBadgeKind.entries
                                .map { it.paramName },
                            toggled = kind.paramName,
                            enabled = enabled,
                        ),
                    )
                },
                modifier = Modifier.testTag("workshop_badge_show_${kind.paramName}"),
            )
        }
    }
}

// ------------------------------------------------------- densités et tris

@Composable
private fun DensitySortParamsEditor(
    resolved: ResolvedUiConfig,
    repository: UiConfigRepository,
) {
    ParamsTitle("Densités, tris et vues")
    Text(t("Explorer"), style = MaterialTheme.typography.bodyMedium)
    ChipsRow(
        DENSITY_OPTIONS,
        densityOf(resolved.params["explore"]?.get("density")),
        "workshop_explore_density",
    ) { repository.setParam("explore", "density", it) }
    Text(t("Recherche"), style = MaterialTheme.typography.bodyMedium)
    ChipsRow(
        DENSITY_OPTIONS,
        densityOf(resolved.params["search"]?.get("density")),
        "workshop_search_density",
    ) { repository.setParam("search", "density", it) }
    Text(t("Bibliothèque"), style = MaterialTheme.typography.bodyMedium)
    ChipsRow(
        DENSITY_OPTIONS,
        densityOf(resolved.params["library"]?.get("density")),
        "workshop_library_density",
    ) { repository.setParam("library", "density", it) }
    Text(t("Tri de la bibliothèque"), style = MaterialTheme.typography.bodyMedium)
    ChipsRow(
        listOf(
            "title" to "Titre",
            "rating" to "Note",
            "year" to "Année",
            "added" to "Ajout",
            "progress" to "Progression",
        ),
        resolved.params["library"]?.get("sort")?.trim()?.lowercase()
            ?.takeIf { it in setOf("title", "rating", "year", "added", "progress") }
            ?: "title",
        "workshop_library_sort",
    ) { repository.setParam("library", "sort", it) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            t("Sens inverse du tri"),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
        Switch(
            checked = resolved.params["library"]?.get("sort_desc")
                ?.toBooleanStrictOrNull() ?: false,
            onCheckedChange = { v ->
                repository.setParam("library", "sort_desc", v.toString())
            },
            modifier = Modifier.testTag("workshop_library_sort_desc"),
        )
    }
    val viewByCategory = resolved.params["library"]?.get("view_by_category")
    listOf("FAV" to "Vue des favoris", "LOCAL" to "Vue du stockage local")
        .forEach { (key, label) ->
            Text(t(label), style = MaterialTheme.typography.bodyMedium)
            ChipsRow(
                listOf(
                    "global" to "Globale",
                    "shelf" to "Étagère",
                    "dense_grid" to "Grille dense",
                    "list" to "Liste",
                    "folders" to "Dossiers",
                ),
                WorkshopParamsLogic.viewForCategory(viewByCategory, key),
                "workshop_library_view_${key.lowercase()}",
            ) { variant ->
                repository.setParam(
                    "library", "view_by_category",
                    WorkshopParamsLogic.viewByCategoryWith(
                        viewByCategory, key, variant,
                    ),
                )
            }
        }
    // §chantier-C : conditions réelles dites honnêtement — densité
    // bibliothèque effective en grille dense seulement, tri/vue
    // d'atelier = défauts, le choix fait dans la bibliothèque prime.
    ParamsNote(
        "Bibliothèque : la densité ne change que la vue « Grille dense ». " +
            "Le tri et les vues ci-dessus sont les défauts : un tri ou une vue " +
            "choisi dans la bibliothèque (par catégorie et par profil) prime.",
    )
    ParamsNote(
        "Les blocs de l'accueil se règlent sur l'accueil même " +
            "(Organiser les sections : glisser-déposer et flèches).",
    )
}

// ------------------------------------------------------------------ fiche

@Composable
private fun DetailsParamsEditor(
    resolved: ResolvedUiConfig,
    repository: UiConfigRepository,
    bgImageUri: String?,
) {
    val params = resolved.params["details"].orEmpty()
    val blur = DetailsVariant.backdropBlurDp(params["backdrop_blur"])
    val alpha = DetailsVariant.backdropAlpha(params["backdrop_alpha"])

    ParamsTitle("Fiche : fond, densité, blocs")
    Box(
        Modifier.fillMaxWidth().height(150.dp)
            .clip(RoundedCornerShape(14.dp))
            .testTag("workshop_details_preview"),
    ) {
        DetailsHeroBackdrop(
            details = MediaDetails(
                id = "workshop-preview",
                url = "",
                title = t("Titre fictif d'aperçu"),
                posterUrl = bgImageUri,
                bannerUrl = bgImageUri,
                type = MediaType.ANIME,
            ),
            posterGlow = MaterialTheme.colorScheme.primary,
            skin = "ambiance",
            blurDp = blur,
            backdropAlpha = alpha,
        )
        Text(
            t("Titre fictif d'aperçu"),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        )
    }
    Text(
        t("Flou du fond de fiche") + " : ${blur.toInt()} dp",
        style = MaterialTheme.typography.bodyMedium,
    )
    Slider(
        value = blur,
        onValueChange = { v ->
            repository.setParam(
                "details", "backdrop_blur",
                v.coerceIn(0f, 64f).toInt().toString(),
            )
        },
        valueRange = 0f..64f,
        steps = 31,
        modifier = Modifier.testTag("workshop_details_blur"),
    )
    Text(
        t("Luminosité du fond de fiche") + " : ${(alpha * 100).toInt()} %",
        style = MaterialTheme.typography.bodyMedium,
    )
    Slider(
        value = alpha,
        onValueChange = { v ->
            repository.setParam(
                "details", "backdrop_alpha",
                "%.2f".format(
                    java.util.Locale.ROOT, v.coerceIn(0.15f, 0.9f),
                ),
            )
        },
        valueRange = 0.15f..0.9f,
        steps = 14,
        modifier = Modifier.testTag("workshop_details_alpha"),
    )
    Text(t("Densité des épisodes"), style = MaterialTheme.typography.bodyMedium)
    ChipsRow(
        DENSITY_OPTIONS,
        densityOf(params["episode_density"]),
        "workshop_details_episode_density",
    ) { repository.setParam("details", "episode_density", it) }

    // Blocs ordonnables/masquables : ordre combiné conservé, déplacement
    // au sein de chaque groupe (informations / extras).
    val hidden = DetailsVariant.parseCsv(params["block_hidden"])
    val requested = DetailsVariant.parseCsv(params["block_order"])
        .filter { it in DetailsVariant.BLOCKS }.distinct()
    val combinedOrder = requested + DetailsVariant.BLOCKS.filter { it !in requested }
    val blockLabels = mapOf(
        "progress" to "Progression",
        "rating" to "Note",
        "synopsis" to "Synopsis",
        "genres" to "Genres",
        "info" to "Informations",
        "origin" to "Origine",
        "trailer" to "Bande-annonce",
        "extras" to "Extras",
        "characters" to "Personnages",
        "device" to "Sur l'appareil",
        "similar" to "Similaires et relations",
    )
    fun moveBlock(block: String, group: List<String>, delta: Int) {
        val groupInOrder = combinedOrder.filter { it in group }
        val index = groupInOrder.indexOf(block)
        val target = groupInOrder.getOrNull(index + delta) ?: return
        val next = combinedOrder.toMutableList()
        val from = next.indexOf(block)
        val to = next.indexOf(target)
        next[from] = target
        next[to] = block
        repository.setParam("details", "block_order", next.joinToString(","))
    }
    listOf(
        "Blocs d'informations" to DetailsVariant.INFO_BLOCKS,
        "Blocs extras" to DetailsVariant.EXTRA_BLOCKS,
    ).forEach { (groupLabel, group) ->
        Text(t(groupLabel), style = MaterialTheme.typography.bodyMedium)
        combinedOrder.filter { it in group }.forEachIndexed { index, block ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    t(blockLabels[block] ?: block),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(
                    enabled = index > 0,
                    onClick = { moveBlock(block, group, -1) },
                    modifier = Modifier.testTag("workshop_details_block_up_$block"),
                ) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = t("Monter"))
                }
                IconButton(
                    enabled = index < group.lastIndex,
                    onClick = { moveBlock(block, group, 1) },
                    modifier = Modifier.testTag("workshop_details_block_down_$block"),
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = t("Descendre"))
                }
                Switch(
                    checked = block !in hidden,
                    onCheckedChange = { visible ->
                        repository.setParam(
                            "details", "block_hidden",
                            WorkshopParamsLogic.toggledHiddenCsv(
                                hidden, block, hide = !visible,
                            ),
                        )
                    },
                    modifier = Modifier.testTag("workshop_details_block_show_$block"),
                )
            }
        }
    }
    Spacer(Modifier.height(2.dp))
}

// -------------------------------------------------------------- navigation

@Composable
private fun NavbarParamsEditor(
    resolved: ResolvedUiConfig,
    repository: UiConfigRepository,
) {
    val params = resolved.params["navbar"].orEmpty()
    var tab by remember { mutableStateOf("home") }
    ParamsTitle("Navigation : action au re-tap")
    ParamsNote(
        "Toucher l'onglet déjà actif déclenche cette action au lieu du " +
            "retour à la racine. Le changement d'onglet est inchangé.",
    )
    ChipsRow(
        options = allTabScreens.map { it.route to it.label },
        selected = tab,
        testTagPrefix = "workshop_retap_tab",
        onSelect = { tab = it },
    )
    ChipsRow(
        options = NavTabActions.ACTIONS,
        selected = NavTabActions.actionFor(params, tab),
        testTagPrefix = "workshop_retap_action",
        onSelect = { action ->
            repository.setParam(
                "navbar", NavTabActions.paramKey(tab), action,
            )
        },
    )
}

// ------------------------------------------------- tranche 14-M : G/I/J
//
// Éditeurs des params réellement consommés par les rendus tranche 14 :
// axes de fiche, carrousel, accueil/rangées, beauté/en-tête des écrans,
// couleur d'affiche (réglage global). Valeur affichée = valeur effective
// (dérivée de la variante quand le param est absent) ; « Réinitialiser »
// écrit une valeur vide, que les logiques pures traitent comme absente
// (retour au dérivé de la variante, aucun réglage perdu ailleurs).

@Composable
private fun ParamSwitch(
    label: String,
    checked: Boolean,
    testTag: String,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            t(label),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun ParamIntSlider(
    label: String,
    value: Int,
    range: IntRange,
    testTag: String,
    valueLabel: String,
    onChange: (Int) -> Unit,
) {
    Text(
        t(label) + " : " + valueLabel,
        style = MaterialTheme.typography.bodyMedium,
    )
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(it.toInt().coerceIn(range)) },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = (range.last - range.first - 1).coerceAtLeast(0),
        modifier = Modifier.testTag(testTag),
    )
}

@Composable
private fun ParamFloatSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    testTag: String,
    onChange: (Float) -> Unit,
) {
    Text(
        t(label) + " : " + "%.2f".format(java.util.Locale.ROOT, value),
        style = MaterialTheme.typography.bodyMedium,
    )
    Slider(
        value = value,
        onValueChange = { onChange(it.coerceIn(range)) },
        valueRange = range,
        steps = steps,
        modifier = Modifier.testTag(testTag),
    )
}

@Composable
private fun AxisChips(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    testTagPrefix: String,
    onSelect: (String) -> Unit,
) {
    Text(t(label), style = MaterialTheme.typography.bodyMedium)
    ChipsRow(options, selected, testTagPrefix, onSelect)
}

private fun boolParamValue(value: Boolean): String = if (value) "on" else "off"

@Composable
private fun DetailsAxesParamsEditor(
    resolved: ResolvedUiConfig,
    repository: UiConfigRepository,
) {
    val variant = resolved.choices["details"] ?: "ambiance"
    val params = resolved.params["details"].orEmpty()
    val axes = DetailsVariant.axes(variant, params)
    fun set(key: String, value: String) = repository.setParam("details", key, value)

    ParamsTitle("Fiche : axes mélangeables")
    ParamsNote(
        "Chaque axe surcharge la variante de fiche courante ; " +
            "l'aperçu suit les mêmes axes effectifs que la fiche réelle.",
    )
    WorkshopDetailsPreview14(variant, params)
    AxisChips(
        "En-tête",
        listOf(
            "legacy" to "Classique", "centered" to "Centré",
            "framed" to "Encadré", "classic" to "Sobre",
            "text" to "Texte seul", "rich" to "Riche",
            "cinematic" to "Cinématique", "editorial" to "Éditorial",
            "compact" to "Compact", "glass" to "Verre",
            "tv" to "Grand écran", "gallery" to "Galerie",
        ),
        axes.headerStyle, "workshop_details_axis_header",
    ) { set("header_style", it) }
    AxisChips(
        "Fond",
        listOf(
            "blurred" to "Flouté", "sharp" to "Net",
            "sharp_tall" to "Net haut", "halo" to "Halo",
            "tonal" to "Tonal", "none" to "Aucun",
        ),
        axes.backdropStyle, "workshop_details_axis_backdrop",
    ) { set("backdrop_style", it) }
    AxisChips(
        "Actions",
        listOf(
            "dock" to "Barre", "stacked" to "Empilées",
            "icons" to "Icônes", "minimal" to "Minimales",
            "tv" to "Grand écran", "glass" to "Verre",
        ),
        axes.actionStyle, "workshop_details_axis_action",
    ) { set("action_style", it) }
    AxisChips(
        "Informations",
        listOf(
            "glass" to "Verre", "flat" to "Plat",
            "list" to "Liste", "editorial" to "Éditorial",
        ),
        axes.infoStyle, "workshop_details_axis_info",
    ) { set("info_style", it) }
    AxisChips(
        "Similaires",
        listOf(
            "poster_row" to "Affiches", "card_row" to "Cartes",
            "list" to "Liste", "grid" to "Grille",
            "ranked" to "Classement",
        ),
        axes.similarStyle, "workshop_details_axis_similar",
    ) { set("similar_style", it) }
    AxisChips(
        "Distribution",
        listOf(
            "row" to "Rangée", "grid" to "Grille", "list" to "Liste",
        ),
        axes.castStyle, "workshop_details_axis_cast",
    ) { set("cast_style", it) }
    AxisChips(
        "Onglets",
        listOf(
            "floating" to "Flottants", "top" to "En haut",
            "overview_episodes" to "Aperçu/Épisodes",
            "none" to "Aucun", "episodes_first" to "Épisodes d'abord",
        ),
        axes.tabStyle, "workshop_details_axis_tab",
    ) { set("tab_style", it) }
    AxisChips(
        "Disposition",
        listOf(
            "auto" to "Automatique", "two_pane" to "Deux panneaux",
            "single" to "Colonne", "side_panel" to "Panneau latéral",
        ),
        axes.layoutStyle, "workshop_details_axis_layout",
    ) { set("layout_style", it) }
    AxisChips(
        "Alignement de l'en-tête",
        listOf(
            "start" to "Début", "center" to "Centre", "end" to "Fin",
        ),
        axes.headerAlign, "workshop_details_axis_align",
    ) { set("header_align", it) }
    AxisChips(
        "Méta de l'en-tête",
        listOf(
            "chips" to "Pastilles", "line" to "Ligne",
            "rich" to "Riche", "none" to "Aucune",
        ),
        axes.headerMeta, "workshop_details_axis_meta",
    ) { set("header_meta", it) }
    ParamFloatSlider(
        "Taille de l'affiche", axes.posterScale, 0.7f..1.5f, 15,
        "workshop_details_axis_poster_scale",
    ) { set("poster_scale", "%.2f".format(java.util.Locale.ROOT, it)) }
    ParamFloatSlider(
        "Hauteur de la bannière nette", axes.backdropScale, 0.7f..1.4f, 13,
        "workshop_details_axis_backdrop_scale",
    ) { set("backdrop_scale", "%.2f".format(java.util.Locale.ROOT, it)) }
    AxisChips(
        "Anti-spoiler des épisodes non vus",
        listOf(
            "off" to "Désactivé", "titles" to "Titres masqués",
            "images" to "Vignettes masquées", "full" to "Tout masquer",
        ),
        axes.antiSpoilerEpisodes, "workshop_details_axis_spoiler",
    ) { set("anti_spoiler_episodes", it) }
    TextButton(
        onClick = {
            listOf(
                "header_style", "backdrop_style", "action_style",
                "info_style", "similar_style", "cast_style", "tab_style",
                "layout_style", "header_align", "header_meta",
                "poster_scale", "backdrop_scale", "anti_spoiler_episodes",
            ).forEach { set(it, "") }
        },
        modifier = Modifier.testTag("workshop_details_axes_reset"),
    ) { Text(t("Réinitialiser les axes (retour à la variante)")) }
}

@Composable
private fun CarouselParamsEditor(
    resolved: ResolvedUiConfig,
    repository: UiConfigRepository,
) {
    val variant = resolved.choices["carousel"] ?: "classic"
    val params = resolved.params["carousel"].orEmpty()
    val render = carouselRenderParams(variant, params)
    fun set(key: String, value: String) = repository.setParam("carousel", key, value)

    ParamsTitle("Carrousel d'accueil : paramètres")
    ParamsNote(
        "S'appliquent à la variante de carrousel courante ; " +
            "l'aperçu suit les mêmes paramètres effectifs que l'accueil.",
    )
    WorkshopCarouselPreview14(variant, params)
    if (render.variant == "none") {
        ParamsNote(
            "Variante « aucun » : ces réglages sont conservés et " +
                "s'appliqueront dès qu'un carrousel est choisi.",
        )
    }
    ParamSwitch(
        "Défilement automatique", render.autoScroll,
        "workshop_carousel_auto_scroll",
    ) { set("auto_scroll", boolParamValue(it)) }
    ParamIntSlider(
        "Délai de défilement", (render.autoDelayMs / 1000L).toInt(),
        3..15, "workshop_carousel_auto_delay",
        "${render.autoDelayMs / 1000L} s",
    ) { set("auto_delay_s", it.toString()) }
    ParamSwitch(
        "Bouton pause/reprise", render.showPauseButton,
        "workshop_carousel_pause",
    ) { set("pause_button", boolParamValue(it)) }
    ParamSwitch(
        "Actions (lire, ma liste…)", render.showActions,
        "workshop_carousel_show_actions",
    ) { on ->
        set("show_actions", boolParamValue(on))
        if (on && render.actionsStyle == "none") set("actions_style", "buttons")
    }
    AxisChips(
        "Style des actions",
        listOf(
            "buttons" to "Boutons", "icons" to "Icônes",
            "none" to "Aucune",
        ),
        render.actionsStyle, "workshop_carousel_actions_style",
    ) { set("actions_style", it) }
    ParamSwitch(
        "Indicateurs de page", render.showIndicators,
        "workshop_carousel_show_indicators",
    ) { on ->
        set("show_indicators", boolParamValue(on))
        if (on && render.indicatorStyle == "none") {
            set("indicator_style", "segments")
        }
    }
    AxisChips(
        "Style des indicateurs",
        listOf(
            "segments" to "Segments", "dots" to "Points",
            "bar" to "Barre", "none" to "Aucun",
        ),
        render.indicatorStyle, "workshop_carousel_indicator_style",
    ) { set("indicator_style", it) }
    ParamSwitch(
        "Badges sur les visuels", render.showBadges,
        "workshop_carousel_show_badges",
    ) { on ->
        set("show_badges", boolParamValue(on))
        if (on && render.badgeStyle == "none") set("badge_style", "rating")
    }
    AxisChips(
        "Contenu des badges",
        listOf(
            "rating" to "Note", "language" to "Langue",
            "genre" to "Genre", "none" to "Aucun",
        ),
        render.badgeStyle, "workshop_carousel_badge_style",
    ) { set("badge_style", it) }
    ParamSwitch(
        "Méta (année, durée…)", render.showMeta,
        "workshop_carousel_show_meta",
    ) { set("show_meta", boolParamValue(it)) }
    ParamSwitch(
        "Synopsis", render.showSynopsis,
        "workshop_carousel_show_synopsis",
    ) { set("show_synopsis", boolParamValue(it)) }
    ParamIntSlider(
        "Lignes de titre", render.titleLines, 1..3,
        "workshop_carousel_title_lines", render.titleLines.toString(),
    ) { set("title_lines", it.toString()) }
    ParamIntSlider(
        "Nombre maximal de titres", render.maxItems.coerceIn(1, 24),
        1..24, "workshop_carousel_max_items",
        render.maxItems.coerceIn(1, 24).toString(),
    ) { set("max_items", it.toString()) }
    val heroHeight = params["hero_height"]?.toIntOrNull()?.coerceIn(120, 640)
        ?: render.heroHeightDp.takeIf { it > 0 } ?: 240
    ParamIntSlider(
        "Hauteur du visuel principal", heroHeight, 120..640,
        "workshop_carousel_hero_height", "$heroHeight dp",
    ) { set("hero_height", it.toString()) }
    AxisChips(
        "Titres mis en avant",
        listOf(
            "featured" to "À la une", "collections" to "Collections",
            "saved_search" to "Recherches sauvegardées",
            "recent" to "Récents", "favorites" to "Favoris",
        ),
        params["hero_source"]?.trim()?.lowercase()
            ?.takeIf {
                it in setOf("collections", "saved_search", "recent", "favorites")
            } ?: "featured",
        "workshop_carousel_hero_source",
    ) { set("hero_source", it) }
    AxisChips(
        "Tri des titres mis en avant",
        listOf(
            "arrival" to "Ordre d'arrivée", "rating" to "Note",
            "recent" to "Année récente", "title" to "Titre",
        ),
        params["hero_sort"]?.trim()?.lowercase()
            ?.takeIf { it in setOf("rating", "recent", "title") } ?: "arrival",
        "workshop_carousel_hero_sort",
    ) { set("hero_sort", it) }
    TextButton(
        onClick = {
            listOf(
                "auto_scroll", "auto_delay_s", "auto_delay_ms",
                "pause_button", "show_actions", "actions_style",
                "show_indicators", "indicator_style", "show_badges",
                "badge_style", "show_meta", "show_synopsis",
                "title_lines", "max_items", "hero_height",
                "hero_source", "hero_sort",
            ).forEach { set(it, "") }
        },
        modifier = Modifier.testTag("workshop_carousel_reset"),
    ) { Text(t("Réinitialiser le carrousel (retour à la variante)")) }
}

@Composable
private fun HomeParamsEditor(
    resolved: ResolvedUiConfig,
    repository: UiConfigRepository,
) {
    val variant = resolved.choices["home"] ?: "standard"
    val params = resolved.params["home"].orEmpty()
    val render = homeRenderParams(variant, params)
    fun set(key: String, value: String) = repository.setParam("home", key, value)

    ParamsTitle("Accueil : rangées et espacements")
    ParamsNote(
        "S'appliquent à la variante d'accueil courante ; l'aperçu " +
            "suit les mêmes paramètres effectifs que l'accueil réel.",
    )
    WorkshopHomePreview14(variant, params, resolved.choices["carousel"])
    AxisChips(
        "Style des rangées",
        listOf(
            "poster_row" to "Affiches", "landscape_row" to "Paysage",
            "ranked_row" to "Classement", "grid_row" to "Grille",
            "dense_list" to "Liste dense", "editorial_row" to "Éditorial",
            "shelf_row" to "Étagère", "wall_row" to "Mur",
            "text_list" to "Texte", "collection_cards" to "Collections",
        ),
        render.rowStyle, "workshop_home_row_style",
    ) { set("row_style", it) }
    ParamIntSlider(
        "Espacement des sections", render.sectionSpacingDp, 4..28,
        "workshop_home_section_spacing", "${render.sectionSpacingDp} dp",
    ) { set("section_spacing", it.toString()) }
    ParamFloatSlider(
        "Échelle du visuel principal",
        render.heroScale.coerceIn(0.4f, 1.6f), 0.4f..1.6f, 23,
        "workshop_home_hero_scale",
    ) { set("hero_scale", "%.2f".format(java.util.Locale.ROOT, it)) }
    val rowMaxItems = params["row_max_items"]?.toIntOrNull()
        ?.coerceIn(0, 40) ?: 0
    ParamIntSlider(
        "Titres par rangée au maximum", rowMaxItems, 0..40,
        "workshop_home_row_max_items",
        if (rowMaxItems == 0) t("sans limite") else rowMaxItems.toString(),
    ) { set("row_max_items", it.toString()) }
    ParamSwitch(
        "Compteur de titres des rangées",
        params["show_row_count"]?.trim()?.lowercase() !in
            setOf("off", "false", "0", "non"),
        "workshop_home_show_row_count",
    ) { set("show_row_count", boolParamValue(it)) }
    TextButton(
        onClick = {
            listOf(
                "row_style", "section_spacing", "hero_scale",
                "row_max_items", "show_row_count",
            ).forEach { set(it, "") }
        },
        modifier = Modifier.testTag("workshop_home_reset"),
    ) { Text(t("Réinitialiser l'accueil (retour à la variante)")) }
}

/**
 * Variantes beauté réellement distinctes par écran (vérifiées dans les
 * rendus) : pas de valeur fantôme — par exemple pas de « calme » pour
 * Explorer/Extensions, où le rendu serait identique au défaut.
 */
private val BEAUTY_OPTIONS: Map<String, List<Pair<String, String>>> = mapOf(
    "search" to listOf(
        "calme" to "Calme", "dense" to "Dense",
        "vitrine" to "Vitrine", "grille" to "Grille",
        "liste" to "Liste", "source" to "Par source",
    ),
    "explore" to listOf(
        "contenu" to "Contenu", "sources" to "Sources",
        "genres" to "Genres", "dense" to "Dense",
        "liste" to "Liste", "rangees" to "Rangées",
        "vitrine" to "Vitrine",
    ),
    "library" to listOf(
        "etagere" to "Étagère", "dense" to "Dense",
        "liste" to "Liste", "dossiers" to "Dossiers",
        "statuts" to "Statuts", "calme" to "Calme",
        "vitrine" to "Vitrine",
    ),
    "history" to listOf(
        "reprendre" to "Reprendre", "journal" to "Journal",
        "dense" to "Dense", "calme" to "Calme",
    ),
    "extensions" to listOf(
        "magasin" to "Magasin", "dense" to "Dense",
        "grille" to "Grille",
    ),
)

@Composable
private fun BeautyParamsEditor(
    resolved: ResolvedUiConfig,
    repository: UiConfigRepository,
) {
    var family by remember { mutableStateOf("search") }
    val params = resolved.params[family].orEmpty()
    val variant = resolved.choices[family].orEmpty()
    val beauty = EsBeautyLogic.beautyVariant(family, variant, params)
    val headerDefault = if (beauty == "dense") {
        EsHeaderMode.FIXED_COMPACT
    } else {
        EsHeaderMode.COLLAPSING
    }
    val headerSelected = when (EsBeautyLogic.headerMode(params, headerDefault)) {
        EsHeaderMode.FIXED_COMPACT -> "fixe"
        EsHeaderMode.COLLAPSING -> "retractable"
        EsHeaderMode.FLOATING_GLASS -> "flottant"
    }
    fun set(key: String, value: String) = repository.setParam(family, key, value)

    ParamsTitle("Écrans : présentation et en-tête")
    ParamsNote(
        "Chaque écran garde sa présentation et son en-tête ; " +
            "l'aperçu utilise le vrai en-tête d'écran.",
    )
    ChipsRow(
        listOf(
            "search" to "Recherche", "explore" to "Explorer",
            "library" to "Bibliothèque", "history" to "Historique",
            "extensions" to "Extensions", "settings" to "Paramètres",
        ),
        family, "workshop_beauty_family",
    ) { family = it }
    WorkshopScreenPreview14(family, variant, params)
    val beautyOptions = BEAUTY_OPTIONS[family]
    if (beautyOptions != null) {
        AxisChips(
            "Présentation", beautyOptions, beauty,
            "workshop_beauty_variant",
        ) { set("beauty", it) }
    } else {
        ParamsNote(
            "Paramètres : seul l'en-tête est réglable ici, " +
                "le contenu garde sa présentation actuelle.",
        )
    }
    AxisChips(
        "En-tête",
        listOf(
            "fixe" to "Fixe compact", "retractable" to "Rétractable",
            "flottant" to "Flottant verre",
        ),
        headerSelected, "workshop_beauty_header",
    ) { set("header_mode", it) }
    when (family) {
        "search" -> {
            AxisChips(
                "Page de recherche vide",
                listOf(
                    "affiches" to "Affiches", "chips" to "Pastilles",
                    "rien" to "Rien",
                ),
                params["empty_page"]?.trim()?.lowercase()
                    ?.takeIf { it in setOf("chips", "rien") } ?: "affiches",
                "workshop_search_empty_page",
            ) { set("empty_page", it) }
            AxisChips(
                "Recherches récentes",
                listOf(
                    "" to "Au focus du champ", "always" to "Toujours",
                    "never" to "Jamais",
                ),
                params["recents"]?.trim()?.lowercase()
                    ?.takeIf { it in setOf("always", "never") } ?: "",
                "workshop_search_recents",
            ) { set("recents", it) }
            AxisChips(
                "En-têtes de groupe par source",
                listOf(
                    "" to "Texte", "carte" to "Carte tonale",
                    "aucun" to "Aucun",
                ),
                params["group_header"]?.trim()?.lowercase()
                    ?.takeIf { it in setOf("carte", "aucun") } ?: "",
                "workshop_search_group_header",
            ) { set("group_header", it) }
        }
        "explore" -> ParamSwitch(
            "Santé des sources testées",
            EsBeautyLogic.boolParam(params, "show_health", beauty == "sources"),
            "workshop_explore_show_health",
        ) { set("show_health", boolParamValue(it)) }
        "library" -> ParamSwitch(
            "Badge d'origine (local, téléchargé…)",
            EsBeautyLogic.boolParam(params, "show_origin_badge", true),
            "workshop_library_origin_badge",
        ) { set("show_origin_badge", boolParamValue(it)) }
        "extensions" -> {
            ParamSwitch(
                "Bilan en mots simples",
                EsBeautyLogic.boolParam(params, "show_bilan", false),
                "workshop_extensions_show_bilan",
            ) { set("show_bilan", boolParamValue(it)) }
            ParamSwitch(
                "Détails de méta (priorité…)",
                EsBeautyLogic.boolParam(params, "show_meta_detail", false),
                "workshop_extensions_meta_detail",
            ) { set("show_meta_detail", boolParamValue(it)) }
            if (beauty == "dense") {
                ParamsNote(
                    "En présentation dense, le bilan et la priorité " +
                        "restent visibles même si ces réglages sont éteints.",
                )
            }
        }
    }
    TextButton(
        onClick = {
            listOf(
                "beauty", "header_mode", "empty_page", "recents",
                "group_header", "show_health", "show_origin_badge",
                "show_bilan", "show_meta_detail",
            ).forEach { set(it, "") }
        },
        modifier = Modifier.testTag("workshop_beauty_reset"),
    ) { Text(t("Réinitialiser cet écran (retour au défaut)")) }
}

@Composable
private fun PosterColorParamsEditor() {
    val context = LocalContext.current
    val entryPoint = remember(context) {
        dagger.hilt.android.EntryPointAccessors.fromApplication(
            context.applicationContext,
            UiConfigEntryPoint::class.java,
        )
    }
    val themeManager = remember(entryPoint) { entryPoint.themeManager() }
    val appPrefs = remember(entryPoint) { entryPoint.appPrefs() }
    val themeConfig by themeManager.themeConfig.collectAsStateWithLifecycle()
    val followCover by appPrefs.followCoverTheme.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeConfig.themeMode) {
        AppPrefs.THEME_LIGHT -> false
        AppPrefs.THEME_DARK, AppPrefs.THEME_AMOLED -> true
        else -> systemDark
    }

    ParamsTitle("Couleur d'affiche : fiche et lecteur")
    ParamsNote(
        "Réglage global réel (le même que dans Apparence) : " +
            "la fiche et le lecteur suivent les couleurs de l'affiche.",
    )
    PosterPalettePreview(
        intensity = themeConfig.posterColorIntensity,
        enabled = followCover,
        dark = dark,
        amoled = themeConfig.themeMode == AppPrefs.THEME_AMOLED,
    )
    ParamSwitch(
        "Thème suivant l'affiche", followCover,
        "workshop_poster_color_enabled",
    ) { appPrefs.setFollowCoverTheme(it) }
    ParamFloatSlider(
        "Intensité de la couleur d'affiche",
        themeConfig.posterColorIntensity.coerceIn(0f, 1f),
        0f..1f, 19, "workshop_poster_color_intensity",
    ) { themeManager.setPosterColorIntensity(it) }
}
