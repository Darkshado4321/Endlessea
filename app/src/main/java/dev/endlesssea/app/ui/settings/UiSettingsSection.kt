package dev.endlesssea.app.ui.settings

import dev.endlesssea.app.ui.styles.StyleFamilies
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.components.MediaCard
import dev.endlesssea.app.ui.components.glass
import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * Page « Interface » (UI Settings).
 *
 * Trois blocs : COMMUN (animations, barre translucide, en-tête, immersif),
 * MISE EN PAGE & STYLES (cartes, historique, carrousel, barre de navigation —
 * chacun dans une boîte avec aperçu en direct), EXTRAS (multiplicateurs halo,
 * rayon, flou, arrondi des cartes, marge de la barre).
 *
 * Tous les réglages sont persistés par AppPrefs et republiés dans UiTuning,
 * donc l'aperçu de la boîte reflète immédiatement le choix courant.
 */
// FlowRow exige explicitement cet OptIn : sans lui la compilation echoue.
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun UiSettingsSection(viewModel: SettingsViewModel, state: SettingsUiState, part: String = "layout") {
    val enableAnimation by viewModel.enableAnimation.collectAsState()
    val translucentNav by viewModel.translucentNav.collectAsState()
    val cardStyle = state.cardStyle
    val cardSpecJson = state.cardSpecJson
    val historyStyle by viewModel.historyCardStyle.collectAsState()
    val carouselStyle by viewModel.carouselStyle.collectAsState()
    val navStyle by viewModel.navBarStyle.collectAsState()
    val glow by viewModel.glowMultiplier.collectAsState()
    val radius by viewModel.radiusMultiplier.collectAsState()
    val blur by viewModel.blurMultiplier.collectAsState()
    val roundness by viewModel.cardRoundness.collectAsState()
    val cardAnimation by viewModel.cardAnimation.collectAsState()
    val showRowSourceIcons by viewModel.showRowSourceIcons.collectAsState()
    val autoTranslate by viewModel.autoTranslate.collectAsState()

    var dialog by remember { mutableStateOf<String?>(null) }

    val cardScale by viewModel.cardScale.collectAsState()
    val cardGap by viewModel.cardGap.collectAsState()
    val wifiPrefetch by viewModel.wifiPrefetch.collectAsState()
    val pipEnabled by viewModel.pipEnabled.collectAsState()
    var jimaku by remember { mutableStateOf(viewModel.jimakuKey.value) }

    if (part == "playback") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(dev.endlesssea.app.i18n.t("Précharger le prochain épisode en Wi-Fi"))
                    Text(dev.endlesssea.app.i18n.t("Uniquement sur Wi-Fi, jamais pendant une lecture privée."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(wifiPrefetch, viewModel::setWifiPrefetch)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(dev.endlesssea.app.i18n.t("Image dans l'image (PiP) auto"), maxLines = 1, softWrap = false)
                    Text(dev.endlesssea.app.i18n.t("Poursuit la lecture en fenêtre flottante en quittant l'application."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(pipEnabled, viewModel::setPipEnabled)
            }
        }
        return
    }
    if (part == "langues") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            androidx.compose.material3.OutlinedTextField(
                value = jimaku,
                onValueChange = { jimaku = it; viewModel.setJimakuKey(it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(dev.endlesssea.app.i18n.t("Clé Jimaku, facultative")) },
                singleLine = true,
            )
            Text(dev.endlesssea.app.i18n.t("Sans clé, Jimaku n'est pas appelé."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    if (part == "look") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Section("Lumière")
            GroupCard {
                SliderRow("", "Multiplicateur de halo", "Intensité de la lueur des éléments", glow, viewModel::setGlowMultiplier)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                SliderRow("", "Multiplicateur de rayon", "Arrondi des éléments d'interface", radius, viewModel::setRadiusMultiplier)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                SliderRow("", "Multiplicateur de flou", "Diffusion des halos lumineux", blur, viewModel::setBlurMultiplier)
            }
        }
        return
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Section("Fiches, logo et lecture")
        Text(dev.endlesssea.app.i18n.t("Taille des fiches"), style = MaterialTheme.typography.bodyLarge)
        Slider(cardScale, { viewModel.setCardScale(it) }, valueRange = 0.75f..1.6f)
        Text("Écart entre les fiches : ${cardGap} dp", style = MaterialTheme.typography.bodyMedium)
        Slider(cardGap.toFloat(), { viewModel.setCardGap(it.toInt()) }, valueRange = 4f..28f)

        // §personnalisation : reglage fin de la carte, par-dessus le
        // prereglage du style choisi. Tant qu'on n'y touche pas, l'affichage
        // est exactement celui d'avant.
        val spec = dev.endlesssea.app.ui.components.CardStyleSpec.fromJson(cardSpecJson)
            .let { if (it.preset == cardStyle) it else dev.endlesssea.app.ui.components.CardStyleSpec.forPreset(cardStyle) }
        fun push(next: dev.endlesssea.app.ui.components.CardStyleSpec) {
            viewModel.setCardSpecJson(next.sanitized().toJson())
        }
        Spacer(Modifier.height(8.dp))
        Text(
            dev.endlesssea.app.i18n.t("Réglage fin de la carte"),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            dev.endlesssea.app.i18n.t("S'applique au style choisi. « Rétablir » revient au préréglage."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("${dev.endlesssea.app.i18n.t("Largeur")} : ${spec.width.toInt()} dp", style = MaterialTheme.typography.bodyMedium)
        Slider(
            spec.width,
            { push(spec.copy(width = it)) },
            valueRange = dev.endlesssea.app.ui.components.CardStyleSpec.MIN_WIDTH..
                (if (cardStyle == "list") dev.endlesssea.app.ui.components.CardStyleSpec.MAX_WIDTH else 260f),
        )
        Text("${dev.endlesssea.app.i18n.t("Hauteur de l'affiche")} : ${spec.posterHeight.toInt()} dp", style = MaterialTheme.typography.bodyMedium)
        Slider(spec.posterHeight, { push(spec.copy(posterHeight = it)) }, valueRange = 60f..320f)
        Text("${dev.endlesssea.app.i18n.t("Hauteur du bandeau")} : ${spec.captionHeight.toInt()} dp", style = MaterialTheme.typography.bodyMedium)
        Slider(spec.captionHeight, { push(spec.copy(captionHeight = it)) }, valueRange = 0f..120f)
        Text("${dev.endlesssea.app.i18n.t("Lignes du titre")} : ${spec.titleLines}", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 2, 3).forEach { n ->
                androidx.compose.material3.FilterChip(
                    selected = spec.titleLines == n,
                    onClick = { push(spec.copy(titleLines = n)) },
                    label = { Text("$n", maxLines = 1, softWrap = false) },
                )
            }
        }
        // §personnalisation : cinq champs de CardStyleSpec etaient lus par
        // MediaCard mais n'avaient aucun controle ici. L'utilisateur ne
        // pouvait ni masquer la note, ni la deplacer, ni couper les
        // pastilles, ni choisir la forme de la barre de progression.
        Spacer(Modifier.height(8.dp))
        Text(
            "${dev.endlesssea.app.i18n.t("Note")} : ${cornerLabel(spec.scoreCorner)}",
            style = MaterialTheme.typography.bodyMedium,
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            dev.endlesssea.app.ui.components.CardStyleSpec.Corner.entries.forEach { coin ->
                androidx.compose.material3.FilterChip(
                    selected = spec.scoreCorner == coin,
                    onClick = { push(spec.copy(scoreCorner = coin, showScore = coin != dev.endlesssea.app.ui.components.CardStyleSpec.Corner.NONE)) },
                    modifier = Modifier.testTag("card_score_corner_${coin.name}"),
                    label = { Text(dev.endlesssea.app.i18n.t(cornerLabel(coin)), maxLines = 1, softWrap = false) },
                )
            }
        }
        Text(
            "${dev.endlesssea.app.i18n.t("Progression de lecture")} : ${progressLabel(spec.progress)}",
            style = MaterialTheme.typography.bodyMedium,
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            dev.endlesssea.app.ui.components.CardStyleSpec.Progress.entries.forEach { forme ->
                androidx.compose.material3.FilterChip(
                    selected = spec.progress == forme,
                    onClick = { push(spec.copy(progress = forme)) },
                    modifier = Modifier.testTag("card_progress_${forme.name}"),
                    label = { Text(dev.endlesssea.app.i18n.t(progressLabel(forme)), maxLines = 1, softWrap = false) },
                )
            }
        }
        SwitchRow(
            "", "Sous-titre sur la carte",
            "Année et type sous le titre",
            spec.showSubtitle, { push(spec.copy(showSubtitle = it)) },
        )
        SwitchRow(
            "", "Pastilles de langue et hors-ligne",
            "Décocher donne une affiche nue",
            spec.showBadge, { push(spec.copy(showBadge = it)) },
        )
        SwitchRow(
            "", "Densité réduite",
            "Marges et textes resserrés",
            spec.compact, { push(spec.copy(compact = it)) },
        )
        Spacer(Modifier.height(8.dp))
        CardStylePreview(spec, Modifier.fillMaxWidth())
        TextButton(onClick = { viewModel.setCardSpecJson("") }) {
            Text(dev.endlesssea.app.i18n.t("Rétablir le préréglage"))
        }

        // ------------------------------------------------------------- COMMUN
        Section("Commun")
        GroupCard {
            SwitchRow(
                "", "Animations",
                "Carrousels animés et transitions fluides",
                enableAnimation, viewModel::setEnableAnimation,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            SwitchRow(
                "", "Barre translucide",
                "La barre de navigation laisse voir le contenu",
                translucentNav, viewModel::setTranslucentNav,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            SwitchRow(
                "", "Animation des cartes",
                "Léger effet d'enfoncement à l'appui",
                cardAnimation, viewModel::setCardAnimation,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            SwitchRow(
                "", "Logos des extensions sur l'accueil",
                "Affiche la vignette de la source devant le titre de chaque rangée. Masqué par défaut.",
                showRowSourceIcons, viewModel::setShowRowSourceIcons,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            SwitchRow(
                "", "Traduire les descriptions",
                "Traduit les synopsis des extensions vers la langue de l'application. Un appui sur « Original » rend le texte d'origine.",
                autoTranslate, viewModel::setAutoTranslate,
            )
        }

        // ------------------------------------------- MISE EN PAGE & STYLES
        Section("Mise en page & styles")
        GroupCard {
            NavRow("", "Style des cartes", CARD_STYLE_LABELS[StyleFamilies.CARDS.normalize(cardStyle)].orEmpty()) { dialog = "card" }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            val posterShape by viewModel.posterShape.collectAsState()
            val seasonPosterShape by viewModel.seasonPosterShape.collectAsState()
            val localPosterShape by viewModel.localPosterShape.collectAsState()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PosterShapeRow("Catalogue", posterShape) { viewModel.setPosterShape(it) }
                PosterShapeRow("Saisons", seasonPosterShape) { viewModel.setSeasonPosterShape(it) }
                PosterShapeRow("Local", localPosterShape) { viewModel.setLocalPosterShape(it) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            NavRow("", "Cartes d'historique", HISTORY_LABELS[historyStyle] ?: "Affiche immersive") { dialog = "history" }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            NavRow("", "Carrousel d'accueil", CAROUSEL_LABELS[StyleFamilies.CAROUSEL.normalize(carouselStyle)].orEmpty()) { dialog = "carousel" }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            // §accueil : rattrapage des sections masquees depuis l'accueil.
            // Sans cet ecran, masquer une section serait irreversible.
            val hiddenSections by viewModel.hiddenHomeSections.collectAsState()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(dev.endlesssea.app.i18n.t("Sections de l'accueil"), style = MaterialTheme.typography.bodyLarge)
                if (hiddenSections.isEmpty()) {
                    Text(
                        dev.endlesssea.app.i18n.t("Aucune section masquée."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    hiddenSections.forEach { pref ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Text(
                                pref.customTitle.ifBlank { pref.key },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            androidx.compose.material3.TextButton(onClick = { viewModel.showHomeSection(pref.key) }) {
                                Text(dev.endlesssea.app.i18n.t("Réafficher"), maxLines = 1)
                            }
                        }
                    }
                    androidx.compose.material3.TextButton(onClick = { viewModel.resetHomeSections() }) {
                        Text(dev.endlesssea.app.i18n.t("Rétablir l'accueil d'origine"), maxLines = 1)
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            val forYouPlace by viewModel.forYouPlace.collectAsState()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(dev.endlesssea.app.i18n.t("Pour vous"), style = MaterialTheme.typography.bodyLarge)
                Text(
                    dev.endlesssea.app.i18n.t("Afficher cette rangée dans la bibliothèque."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("library" to "Bibliothèque", "off" to "Masquer").forEach { (id, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = forYouPlace == id,
                            onClick = { viewModel.setForYouPlace(id) },
                            label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) },
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            NavRow(
                "", "Style de la barre",
                when (navStyle) {
                    "dynamic" -> "Pilule dynamique"
                    "reference" -> "Pilule flottante"
                    else -> "Classique"
                },
            ) { dialog = "navStyle" }
        }

        // ------------------------------------------------------------ EXTRAS
        Section("Extras")
        GroupCard {
            SliderRow("", "Arrondi des cartes", "Coins de toutes les cartes média", roundness, viewModel::setCardRoundness)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            // §bordures : « trop de bordures, et des bordures à l'intérieur »
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                val borders by viewModel.borderStrength.collectAsState()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(dev.endlesssea.app.i18n.t("Liserés des cartes"), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            dev.endlesssea.app.i18n.t("0 % = aucune bordure (verre franc, plus de cadre dans le cadre)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("$borders %", style = MaterialTheme.typography.labelLarge)
                }
                Slider(
                    value = borders.toFloat(),
                    onValueChange = { viewModel.setBorderStrength(it.toInt()) },
                    valueRange = 0f..100f,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    // ------------------------------------------------------------- boîtes
    when (dialog) {
        "card" -> ChoiceDialog(
            title = "Style des cartes",
            preview = { CardPreview() },
            options = CARD_STYLE_OPTIONS,
            selected = cardStyle,
            onSelect = viewModel::setCardStyle,
            onClose = { dialog = null },
        )
        "history" -> ChoiceDialog(
            title = "Cartes d'historique",
            preview = { HistoryPreview(historyStyle) },
            options = HISTORY_OPTIONS,
            selected = historyStyle,
            onSelect = viewModel::setHistoryCardStyle,
            onClose = { dialog = null },
        )
        "carousel" -> ChoiceDialog(
            title = "Carrousel d'accueil",
            preview = { CarouselPreview(carouselStyle) },
            options = CAROUSEL_OPTIONS,
            selected = carouselStyle,
            onSelect = viewModel::setCarouselStyle,
            onClose = { dialog = null },
        )
        "navStyle" -> ChoiceDialog(
            title = "Style de la barre",
            preview = { NavPreview(navStyle) },
            options = NAVBAR_OPTIONS,
            selected = navStyle,
            onSelect = viewModel::setNavBarStyle,
            onClose = { dialog = null },
        )
    }
}

// §personnalisation : ces listes etaient recopiees ici ET dans AppPrefs.
// Elles derivent maintenant du registre, source unique. Ajouter un style ne
// demande plus de modifier cet ecran.
private val CARD_STYLE_OPTIONS = with(StyleFamilies) { StyleFamilies.CARDS.asChoiceOptions() }
private val CARD_STYLE_LABELS = CARD_STYLE_OPTIONS.associate { it.first to it.second }

private val HISTORY_OPTIONS = with(StyleFamilies) { StyleFamilies.HISTORY.asChoiceOptions() }
private val HISTORY_LABELS = HISTORY_OPTIONS.associate { it.first to it.second }

private val CAROUSEL_OPTIONS = with(StyleFamilies) { StyleFamilies.CAROUSEL.asChoiceOptions() }
private val CAROUSEL_LABELS = CAROUSEL_OPTIONS.associate { it.first to it.second }

private val NAVBAR_OPTIONS = with(StyleFamilies) { StyleFamilies.NAVBAR.asChoiceOptions() }

// --------------------------------------------------------------- briques

@Composable
private fun Section(title: String) {
    Text(
        dev.endlesssea.app.i18n.t(title).uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp),
    )
}

@Composable
private fun GroupCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().glass(cornerRadius = 22.dp),
        color = Color.Transparent,
    ) {
        Column { content() }
    }
}

@Composable
private fun Tile(emoji: String) {
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Text(emoji) }
}

@Composable
private fun SwitchRow(
    emoji: String,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tile(emoji)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(dev.endlesssea.app.i18n.t(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                dev.endlesssea.app.i18n.t(subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun NavRow(emoji: String, title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tile(emoji)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(dev.endlesssea.app.i18n.t(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                dev.endlesssea.app.i18n.t(value),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Badge(value: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SliderRow(
    emoji: String,
    title: String,
    subtitle: String,
    value: Float,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tile(emoji)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(dev.endlesssea.app.i18n.t(title), style = MaterialTheme.typography.bodyLarge)
                Text(
                    dev.endlesssea.app.i18n.t(subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Badge("%.1f".format(value))
        }
        Slider(value = value, onValueChange = onChange, valueRange = 0f..5f, steps = 49)
    }
}

/** Boîte « choix + aperçu en direct ». */
@Composable
private fun ChoiceDialog(
    title: String,
    preview: (@Composable () -> Unit)?,
    options: List<Triple<String, String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(dev.endlesssea.app.i18n.t(title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (preview != null) {
                    Text(
                        dev.endlesssea.app.i18n.t("APERÇU EN DIRECT"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Box(
                        Modifier.fillMaxWidth().glass(cornerRadius = 18.dp).padding(12.dp),
                        contentAlignment = Alignment.Center,
                    ) { preview() }
                    Spacer(Modifier.height(8.dp))
                }
                options.forEach { (key, label, desc) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(key) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(dev.endlesssea.app.i18n.t(label), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                dev.endlesssea.app.i18n.t(desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        RadioButton(selected = selected == key, onClick = { onSelect(key) })
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onClose) { Text(dev.endlesssea.app.i18n.t("Terminé")) } },
        dismissButton = { TextButton(onClick = onClose) { Text(dev.endlesssea.app.i18n.t("Fermer")) } },
    )
}

// -------------------------------------------------------------- aperçus

@Composable
private fun CardPreview() {
    MediaCard(
        item = SearchItemUi(
            id = "preview",
            title = "Demon Slayer",
            posterUrl = null,
            subtitle = "2026",
            rating = 8.7,
            audioLangs = listOf("vostfr"),
        ),
        onClick = {},
    )
}

@Composable
private fun HistoryPreview(style: String) {
    // §styles-historique : l'apercu montrait la meme ligne pour les trois
    // styles, avec une simple teinte de fond differente. Il annoncait donc
    // une mise en page qui n'etait pas celle appliquee. Chaque apercu
    // reproduit maintenant la carte reelle.
    val accent = MaterialTheme.colorScheme.primary
    if (style == "bootiful") {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.10f))
                .padding(10.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.35f)),
            ) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.45f)
                        .height(3.dp)
                        .background(accent),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                dev.endlesssea.app.i18n.t("Sabito et Makomo"),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                dev.endlesssea.app.i18n.t("Épisode 3"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val frosted = style == "frosted"
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (frosted) {
                    Color.White.copy(alpha = 0.10f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                },
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 46.dp, height = 66.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.35f)),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(dev.endlesssea.app.i18n.t("Sabito et Makomo"), style = MaterialTheme.typography.bodyMedium)
            Text(
                dev.endlesssea.app.i18n.t("Épisode 3"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(Modifier.fillMaxWidth(0.45f).height(4.dp).background(accent))
            }
        }
    }
}

@Composable
private fun CarouselPreview(style: String) {
    val accent = MaterialTheme.colorScheme.primary
    if (style == "portrait") {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(3) {
                Box(
                    Modifier
                        .size(width = 54.dp, height = 78.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = if (it == 1) 0.45f else 0.2f)),
                )
            }
        }
    } else {
        Box(
            Modifier
                .fillMaxWidth()
                .height(78.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.3f)),
            contentAlignment = Alignment.BottomStart,
        ) {
            Text(dev.endlesssea.app.i18n.t("Titre à la une"), Modifier.padding(10.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun NavPreview(style: String) {
    // L'ancien apercu affichait une seule pastille : « classique » et
    // « pilule flottante » y etaient identiques, seul « dynamique » se
    // distinguait par un mot. On choisissait donc a l'aveugle entre deux
    // options sur trois. NavBarPreview montre les quatre onglets, ce qui est
    // le seul moyen de voir ce que chaque style fait de l'onglet actif.
    NavBarPreview(
        style = style,
        // Dans un dialogue on compare des STYLES, pas des dimensions : les
        // reglages de taille et de position restent neutres.
        labelMode = "selected",
        scale = 1f,
        lift = 0,
        wide = false,
        floating = true,
        hidden = false,
    )
}

@Composable
private fun PosterShapeRow(title: String, selected: String, onSelect: (String) -> Unit) {
    Column {
        Text(dev.endlesssea.app.i18n.t(title), style = MaterialTheme.typography.bodyLarge, maxLines = 1, softWrap = false)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("portrait" to "Portrait", "square" to "Carré", "circle" to "Cercle", "wide" to "Large").forEach { (key, label) ->
                androidx.compose.material3.FilterChip(
                    selected = selected == key,
                    onClick = { onSelect(key) },
                    label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) },
                )
            }
        }
    }
}
