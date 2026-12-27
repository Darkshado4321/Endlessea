package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.i18n.LanguageSettingsRow
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.navigation.allTabScreens
import dev.endlesssea.app.ui.theme.AppPalettes
import dev.endlesssea.app.ui.theme.PaletteStyle
import dev.endlesssea.app.ui.theme.ThemeConfig
import dev.endlesssea.app.ui.theme.ThemeContrastLevel
import dev.endlesssea.app.ui.theme.shiftHsl
import dev.endlesssea.app.ui.config.UiConfigEntryPoint
import dev.endlesssea.app.ui.config.UiConfigRepository
import dev.endlesssea.app.ui.config.UiConfigResolver
import dev.endlesssea.app.ui.config.UiPresets
import dev.endlesssea.app.ui.config.uiPresetChangeSummary
import dev.endlesssea.app.ui.styles.StyleFamilies
import dev.endlesssea.app.max13e.MaterialSnapshot
import dev.endlesssea.app.max13e.MaterialsStudioCard

@Composable
internal fun AppearanceSettingsContent(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    lookPart: String,
    onSelectPart: (String) -> Unit,
    onPickBgImage: () -> Unit,
    // « Interface & disposition » est devenue une porte a part entiere dans le
    // catalogue : quand on y entre, l'onglet est deja decide, afficher la
    // rangee de puces reviendrait a proposer de quitter l'ecran ou l'on vient
    // d'entrer. Les portes qui fixent leur partie passent donc showTabs=false.
    showTabs: Boolean = true,
) {
    val uiLanguage by viewModel.uiLanguage.collectAsStateWithLifecycle()
    val appLogo by viewModel.appLogo.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showTabs) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("look" to "Look & Thème", "language" to "Langue")
                    .forEach { (id, label) ->
                        FilterChip(
                            selected = lookPart == id,
                            onClick = { onSelectPart(id) },
                            modifier = Modifier.testTag("look_tab_$id"),
                            label = { Text(t(label), maxLines = 1, softWrap = false) },
                        )
                    }
            }
        }

        when (lookPart) {
            "language" -> {
                SettingsGlassCard {
                    LanguageSettingsRow(
                        selected = uiLanguage,
                        onSelect = viewModel::setUiLanguage,
                    )
                }
            }
            "layout" -> {
                var resetInterfaceConfirm by remember { mutableStateOf(false) }
                if (resetInterfaceConfirm) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { resetInterfaceConfirm = false },
                        title = { Text(t("Réinitialiser l’interface ?")) },
                        text = {
                            Text(t("Les thèmes, variantes, cartes et la navigation reviendront aux valeurs par défaut. Vos comptes et votre bibliothèque seront conservés."))
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                resetInterfaceConfirm = false
                                viewModel.resetInterfaceSettings()
                            }) { Text(t("Réinitialiser")) }
                        },
                        dismissButton = {
                            TextButton(onClick = { resetInterfaceConfirm = false }) {
                                Text(t("Annuler"))
                            }
                        },
                    )
                }
                OutlinedButton(
                    onClick = { resetInterfaceConfirm = true },
                    modifier = Modifier.fillMaxWidth().testTag("reset_interface_settings"),
                ) {
                    Text(t("Réinitialiser les paramètres d’interface"))
                }
                // Cette page contenait auparavant tous les ateliers, aperçus et
                // éditeurs dans un seul item Compose. Sur les appareils à mémoire
                // modeste, ouvrir « Interface » composait plusieurs centaines de
                // contrôles et d'aperçus à la fois : jank important, voire arrêt du
                // processus. La navigation progressive conserve chaque fonction,
                // mais ne compose que l'outil effectivement ouvert.
                var interfaceTool by remember { mutableStateOf("overview") }
                InterfaceToolPicker(
                    selected = interfaceTool,
                    onSelect = { interfaceTool = it },
                )
                when (interfaceTool) {
                    "presets" -> PresetGalleryCard(viewModel, state)
                    "workshop" -> InterfaceWorkshopCard(
                        bgImageUri = state.bgImageUri,
                        bgDim = state.bgDim,
                    )
                    "cards" -> {
                        UiSettingsSection(viewModel, state, "layout")
                        ExperienceSettings(viewModel, "layout")
                    }
                    "skins" -> SectionSkinsCard(viewModel)
                    "navigation" -> StartTabAndBarOrderCard(viewModel, state)
                    "transfer" -> {
                        UiProfileTransferCard()
                        AppearanceCodeCard(viewModel, state)
                    }
                    else -> InterfaceToolOverview(onSelect = { interfaceTool = it })
                }
            }
            else -> {
                // Même principe que la page Interface : ne plus empiler thème,
                // fonds animés, matériaux, polices, effets et logo dans une
                // page interminable. Chaque groupe reste accessible sans être
                // composé tant que l'utilisateur ne l'ouvre pas.
                var lookTool by remember { mutableStateOf("overview") }
                LookToolPicker(selected = lookTool, onSelect = { lookTool = it })
                when (lookTool) {
                    "theme" -> {
                        InterfaceStyleCard(viewModel)
                        ThemeAndPaletteCard(viewModel, state)
                    }
                    "background" -> {
                        PlusAppearanceCard(viewModel)
                        BackgroundAndLiquidCard(viewModel, state, onPickBgImage)
                        MaterialsStudioSection(viewModel, state)
                    }
                    "text" -> {
                        FontAndEffectsCard(viewModel, state)
                        UiSettingsSection(viewModel, state, "look")
                    }
                    "logo" -> LogoSettingsSection(
                        selected = appLogo,
                        onSelect = viewModel::setAppLogo,
                        tint = state.logoTint,
                        onSelectTint = viewModel::setLogoTint,
                        scale = viewModel.logoScale.collectAsStateWithLifecycle().value,
                        onSelectScale = viewModel::setLogoScale,
                    )
                    else -> LookToolOverview(onSelect = { lookTool = it })
                }
            }
        }
    }
}

private val LOOK_TOOLS = listOf(
    "overview" to "Vue d'ensemble",
    "theme" to "Thème et couleurs",
    "background" to "Fonds et matériaux",
    "text" to "Texte et lisibilité",
    "logo" to "Logo",
)

@Composable
private fun LookToolPicker(selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LOOK_TOOLS.forEach { (id, label) ->
            FilterChip(
                selected = selected == id,
                onClick = { onSelect(id) },
                label = { Text(t(label), maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("look_tool_$id"),
            )
        }
    }
}

@Composable
private fun LookToolOverview(onSelect: (String) -> Unit) {
    SettingsSectionTitle("Apparence")
    SettingsGlassCard(Modifier.testTag("look_tools_overview")) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                t("Modifiez un groupe à la fois. Les options avancées restent disponibles sans encombrer l'écran."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LOOK_TOOLS.drop(1).forEachIndexed { index, (id, label) ->
                if (index > 0) {
                    androidx.compose.material3.HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    )
                }
                SettingsActionRow(
                    title = t(label),
                    subtitle = t(
                        when (id) {
                            "theme" -> "Mode clair ou sombre, palette et couleur d'accent."
                            "background" -> "Fond, verre et effets visuels, avec leurs coûts indiqués."
                            "text" -> "Police, contraste, halo et dimensions de lecture."
                            else -> "Icône et identité visuelle de l'application."
                        },
                    ),
                    tag = "look_overview_$id",
                    onClick = { onSelect(id) },
                )
            }
        }
    }
}

private val INTERFACE_TOOLS = listOf(
    "overview" to "Vue d'ensemble",
    "presets" to "Styles complets",
    "workshop" to "Atelier détaillé",
    "cards" to "Cartes et animations",
    "skins" to "Habillage des écrans",
    "navigation" to "Navigation",
    "transfer" to "Importer et partager",
)

@Composable
private fun InterfaceToolPicker(selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        INTERFACE_TOOLS.forEach { (id, label) ->
            FilterChip(
                selected = selected == id,
                onClick = { onSelect(id) },
                label = { Text(t(label), maxLines = 1, softWrap = false) },
                modifier = Modifier.testTag("interface_tool_$id"),
            )
        }
    }
}

@Composable
private fun InterfaceToolOverview(onSelect: (String) -> Unit) {
    val repository = rememberUiConfigRepository()
    SettingsSectionTitle("Personnaliser l'interface")
    SettingsGlassCard(Modifier.testTag("interface_tools_overview")) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                t("Choisissez ce que vous voulez modifier. Un seul atelier est chargé à la fois pour garder l'application fluide."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
                onClick = { repository.applyPreset("builtin:lisible-calme") },
                modifier = Modifier.fillMaxWidth().testTag("interface_apply_calm"),
            ) {
                Text(t("Appliquer une interface calme et lisible"))
            }
            Text(
                t("Réduit les effets, les grands carrousels et les blocs secondaires sans retirer aucune fonctionnalité."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            INTERFACE_TOOLS.drop(1).forEachIndexed { index, (id, label) ->
                if (index > 0) {
                    androidx.compose.material3.HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    )
                }
                SettingsActionRow(
                    title = t(label),
                    subtitle = t(
                        when (id) {
                            "presets" -> "Choisir une base visuelle complète sans perdre vos réglages personnels."
                            "workshop" -> "Mélanger les styles axe par axe avec un aperçu avant application."
                            "cards" -> "Régler cartes, carrousels, historique, tailles et mouvements."
                            "skins" -> "Changer l'apparence de l'accueil, des fiches et des autres écrans."
                            "navigation" -> "Choisir la barre, les onglets, leur ordre et l'écran de départ."
                            else -> "Sauvegarder, importer ou partager votre configuration visuelle."
                        },
                    ),
                    tag = "interface_overview_$id",
                    onClick = { onSelect(id) },
                )
            }
        }
    }
}

@Composable
private fun InterfaceStyleCard(viewModel: SettingsViewModel) {
    val interfaceStyle by viewModel.interfaceStyle.collectAsStateWithLifecycle()
    SettingsSectionTitle("Style d'interface")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Préréglage d'interface global"), style = MaterialTheme.typography.titleSmall)
            Text(
                t(
                    when (interfaceStyle) {
                        "epure_m3" -> "Épuré M3 : cartes Material Design 3 nettes sans effet verre ni halos."
                        "minimal" -> "Minimal : surfaces plates, bordures légères et densité calme."
                        else -> "Endless Sea : verre dépoli adaptatif, dégradés doux et barre flottante."
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "endless_sea" to "Endless Sea",
                    "epure_m3" to "Épuré M3",
                    "minimal" to "Minimal",
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = interfaceStyle == id,
                        onClick = { viewModel.setInterfaceStyle(id) },
                        modifier = Modifier.testTag("interface_style_$id"),
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeAndPaletteCard(viewModel: SettingsViewModel, state: SettingsUiState) {
    val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()
    val customThemes by viewModel.customThemes.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isDarkNow = themeConfig.themeMode == AppPrefs.THEME_DARK ||
        themeConfig.themeMode == AppPrefs.THEME_AMOLED ||
        (themeConfig.themeMode == AppPrefs.THEME_SYSTEM && systemDark)
    val brightness = themeConfig.uiBrightness
    val outline = themeConfig.textOutline
    val dynamicSupported = android.os.Build.VERSION.SDK_INT >= 31
    var customThemeNameInput by remember { mutableStateOf("") }

    var customPickerOpen by remember { mutableStateOf(themeConfig.isCustomAccent) }
    var hexInput by remember(themeConfig.customAccentArgb, themeConfig.accentKey) {
        mutableStateOf(ThemeConfig.formatHexColor(themeConfig.effectiveAccentArgb()))
    }
    var hueDeg by remember { mutableFloatStateOf(200f) }
    var satPct by remember { mutableFloatStateOf(0.85f) }
    LaunchedEffect(themeConfig.customAccentArgb, themeConfig.accentKey) {
        val (h, s) = extractHueSat(Color(themeConfig.effectiveAccentArgb()))
        hueDeg = h
        satPct = s
    }

    SettingsSectionTitle("Thème, palettes & accents")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("theme_live_preview_card"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Palette,
                            contentDescription = t("Aperçu du thème"),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            t("Aperçu Material 3"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "${themeConfig.paletteStyle.label} · ${themeConfig.contrastLevel.label} · ${ThemeConfig.formatHexColor(themeConfig.effectiveAccentArgb())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // §tranche15-E : état, pas un bouton mort.
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            t("Actif"),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(t("Mode d'affichage"), style = MaterialTheme.typography.titleSmall)
                FilledTonalButton(
                    onClick = { viewModel.toggleDarkLightMode(systemDark) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("theme_quick_dark_light_toggle"),
                ) {
                    Icon(
                        imageVector = if (isDarkNow) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = t("Basculer clair/sombre"),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        t(if (isDarkNow) "Passer au clair" else "Passer au sombre"),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    AppPrefs.THEME_SYSTEM to "Système",
                    AppPrefs.THEME_LIGHT to "Clair",
                    AppPrefs.THEME_DARK to "Sombre",
                    AppPrefs.THEME_AMOLED to "AMOLED",
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = themeConfig.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        modifier = Modifier.testTag("theme_mode_$mode"),
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            if (themeConfig.themeMode == AppPrefs.THEME_AMOLED) {
                Text(
                    t("Noir pur — parfait pour les écrans OLED/AMOLED"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsDivider()
            SettingsSwitchRow(
                title = "Material You (couleurs dynamiques)",
                // §chantier-C : le thème AMOLED (noir pur) garde sa
                // palette ; la condition était tue dans le libellé.
                subtitle = if (dynamicSupported) {
                    "Extrait automatiquement la palette système du fond d'écran (Android 12+). Sans effet en thème AMOLED, qui garde son noir pur."
                } else {
                    "Nécessite Android 12 ou supérieur ; couleur d'accent appliquée à la place."
                },
                checked = themeConfig.dynamicColor,
                tag = "theme_dynamic_color_switch",
                enabled = dynamicSupported,
                onCheckedChange = viewModel::setDynamicColor,
            )

            SettingsDivider()
            Text(t("Style de palette Material 3"), style = MaterialTheme.typography.titleSmall)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PaletteStyle.entries.forEach { style ->
                    FilterChip(
                        selected = themeConfig.paletteStyle == style,
                        onClick = { viewModel.setPaletteStyle(style) },
                        modifier = Modifier.testTag("palette_style_${style.id}"),
                        label = { Text(t(style.label), maxLines = 1, softWrap = false) },
                    )
                }
            }

            Text(t("Niveau de contraste"), style = MaterialTheme.typography.titleSmall)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeContrastLevel.entries.forEach { level ->
                    FilterChip(
                        selected = themeConfig.contrastLevel == level,
                        onClick = { viewModel.setContrastLevel(level) },
                        modifier = Modifier.testTag("contrast_level_${level.id}"),
                        label = { Text(t(level.label), maxLines = 1, softWrap = false) },
                    )
                }
            }

            SettingsDivider()
            Text(t("Ambiance complète"), style = MaterialTheme.typography.titleSmall)
            val orderedPalettes = AppPalettes.all.sortedByDescending {
                it.id == themeConfig.paletteId
            }
            var visiblePalettes by remember(themeConfig.paletteId, orderedPalettes.size) {
                mutableStateOf(minOf(8, orderedPalettes.size))
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                orderedPalettes.take(visiblePalettes).forEach { pal ->
                    val selected = themeConfig.paletteId == pal.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("palette_${pal.id}")
                            .clickable { viewModel.setPalette(pal.id) },
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape,
                                )
                                .padding(3.dp)
                                .background(Color(pal.swatch), CircleShape),
                        )
                        Text(
                            pal.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                if (visiblePalettes < orderedPalettes.size) {
                    TextButton(
                        onClick = {
                            visiblePalettes = (visiblePalettes + 8)
                                .coerceAtMost(orderedPalettes.size)
                        },
                        modifier = Modifier.testTag("palettes_show_more"),
                    ) {
                        Text(t("Afficher la suite") +
                            " (${orderedPalettes.size - visiblePalettes})")
                    }
                }
            }

            SettingsDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(t("Couleur d'accent"), style = MaterialTheme.typography.titleSmall)
                // §deux-couleurs : sans ce retour, l'utilisateur qui avait
                // choisi un accent ne pouvait plus retrouver celui que son
                // ambiance prevoyait. Il restait avec deux couleurs.
                FilterChip(
                    selected = themeConfig.accentFollowsPalette,
                    onClick = {
                        customPickerOpen = false
                        viewModel.setAccent(ThemeConfig.ACCENT_FOLLOW_PALETTE)
                    },
                    modifier = Modifier.testTag("accent_follow_palette"),
                    label = { Text(t("Suivre l'ambiance"), maxLines = 1, softWrap = false) },
                )
                FilterChip(
                    selected = customPickerOpen || themeConfig.isCustomAccent,
                    onClick = { customPickerOpen = !customPickerOpen },
                    modifier = Modifier.testTag("toggle_custom_accent_picker"),
                    label = { Text(t("Personnalisée"), maxLines = 1, softWrap = false) },
                )
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(AppPrefs.ACCENTS.toList(), key = { it.first }) { (name, argb) ->
                    val selected = !themeConfig.isCustomAccent &&
                        !themeConfig.accentFollowsPalette && themeConfig.accentKey == name
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("accent_swatch_$name")
                            .clickable {
                                customPickerOpen = false
                                viewModel.setAccent(name)
                            },
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape,
                                )
                                .padding(3.dp)
                                .background(Color(argb), CircleShape),
                        )
                        Text(
                            name.replaceFirstChar { it.uppercase() }.replace('_', ' '),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                            maxLines = 1,
                        )
                    }
                }
            }

            if (customPickerOpen || themeConfig.isCustomAccent) {
                val sliderPreviewColor = shiftHsl(Color(0xFF4FC3F7), hueDelta = hueDeg - 199f, satScale = (satPct / 0.85f).coerceIn(0.1f, 1.5f), lightDelta = 0f)
                val parsedHex = ThemeConfig.parseHexColorOrNull(hexInput)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        t("Teinte & saturation personnalisées"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .padding(3.dp)
                                .background(Color(parsedHex ?: sliderPreviewColor.toArgb().toLong()), CircleShape),
                        )
                        OutlinedTextField(
                            value = hexInput,
                            onValueChange = { hexInput = it },
                            singleLine = true,
                            label = { Text(t("Hex (#RRGGBB)")) },
                            isError = parsedHex == null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_accent_hex_input"),
                        )
                        Button(
                            onClick = {
                                val target = parsedHex ?: (sliderPreviewColor.toArgb().toLong() and 0x00FFFFFFL or 0xFF000000L)
                                viewModel.setCustomAccentArgb(target)
                            },
                            enabled = parsedHex != null,
                            modifier = Modifier.testTag("apply_custom_accent_button"),
                        ) {
                            Text(t("Appliquer"))
                        }
                    }
                    Text("Teinte : ${hueDeg.toInt()}°", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = hueDeg,
                        onValueChange = { nextHue ->
                            hueDeg = nextHue
                            val preview = hslColor(nextHue, satPct, 0.62f)
                            val argb = (preview.toArgb().toLong() and 0x00FFFFFFL) or 0xFF000000L
                            hexInput = ThemeConfig.formatHexColor(argb)
                            viewModel.setCustomAccentArgb(argb)
                        },
                        valueRange = 0f..360f,
                        modifier = Modifier.testTag("custom_accent_hue_slider"),
                    )
                    Text("Saturation : ${(satPct * 100).toInt()} %", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = satPct,
                        onValueChange = { nextSat ->
                            satPct = nextSat
                            val preview = hslColor(hueDeg, nextSat, 0.62f)
                            val argb = (preview.toArgb().toLong() and 0x00FFFFFFL) or 0xFF000000L
                            hexInput = ThemeConfig.formatHexColor(argb)
                            viewModel.setCustomAccentArgb(argb)
                        },
                        valueRange = 0.2f..1f,
                        modifier = Modifier.testTag("custom_accent_sat_slider"),
                    )
                }
            }

            SettingsDivider()
            Text(t("Luminosité de l'interface"), style = MaterialTheme.typography.bodyLarge)
            Text(
                if (brightness == 0) t("Sombre d'origine") else "Surfaces éclaircies de $brightness %",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = brightness.toFloat(),
                onValueChange = { viewModel.setUiBrightness(it.toInt()) },
                valueRange = 0f..40f,
            )
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Contour des textes",
            subtitle = "Ombre portée pour lire les titres sur les affiches",
            checked = outline,
            onCheckedChange = viewModel::setTextOutline,
        )
    }

    // §personnalisation : import d'un thème décrit en JSON (modèle la référence).
    SettingsExpandableCard(
        title = "Thème importé",
        subtitle = if (themeConfig.customThemeJson.isBlank()) {
            "Appliquer un fichier de couleurs JSON"
        } else {
            "Un thème importé est actif"
        },
        tag = "appearance_imported_theme_card",
        initiallyExpanded = false,
    ) {
        var themeText by remember { mutableStateOf("") }
        val pickTheme = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                val read = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes().decodeToString()
                    }
                }.getOrNull()
                if (read.isNullOrBlank()) {
                    viewModel.toastState("Fichier illisible")
                } else {
                    themeText = read
                    viewModel.importThemeJson(read)
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Un fichier JSON décrivant des couleurs, par exemple " +
                    "{ \"primary\": \"#4F8DF7\" }. Les couleurs absentes gardent " +
                    "celles de l'ambiance choisie, et le contrôle de contraste " +
                    "reste appliqué.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickTheme.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                    Text("Choisir un fichier")
                }
                OutlinedButton(onClick = { themeText = viewModel.exportCurrentThemeJson() }) {
                    Text("Exporter l'actuel")
                }
            }
            OutlinedTextField(
                value = themeText,
                onValueChange = { themeText = it },
                label = { Text("Thème JSON") },
                modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 120.dp),
                minLines = 4,
                maxLines = 10,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { viewModel.importThemeJson(themeText) },
                    enabled = themeText.isNotBlank(),
                ) { Text("Appliquer") }
                if (themeConfig.customThemeJson.isNotBlank()) {
                    TextButton(onClick = {
                        themeText = ""
                        viewModel.clearImportedTheme()
                    }) { Text("Retirer") }
                }
            }
        }
    }

    SettingsExpandableCard(
        title = "Mes thèmes personnalisés",
        subtitle = if (customThemes.isEmpty()) "Enregistrer votre configuration actuelle" else "${customThemes.size} thème(s) enregistré(s)",
        tag = "appearance_custom_themes_card",
        initiallyExpanded = customThemes.isNotEmpty(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = customThemeNameInput,
                    onValueChange = { customThemeNameInput = it },
                    placeholder = { Text(t("Nom du thème (ex. Abysse nuit)")) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_theme_name_input"),
                )
                FilledTonalButton(
                    onClick = {
                        viewModel.saveCustomTheme(customThemeNameInput)
                        customThemeNameInput = ""
                    },
                    enabled = customThemeNameInput.isNotBlank(),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("save_custom_theme_button"),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = t("Enregistrer ce thème"), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(t("Sauver"), maxLines = 1, softWrap = false)
                }
            }
            if (customThemes.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(customThemes, key = { it.id }) { preset ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("custom_theme_card_${preset.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .background(Color(preset.effectiveAccentArgb()), CircleShape),
                                )
                                TextButton(
                                    onClick = { viewModel.applyCustomTheme(preset.id, preset.name) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("apply_custom_theme_${preset.id}"),
                                ) {
                                    Text(preset.name, maxLines = 1, softWrap = false)
                                }
                                IconButton(
                                    onClick = { viewModel.deleteCustomTheme(preset.id) },
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("delete_custom_theme_${preset.id}"),
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = t("Supprimer") + " ${preset.name}",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun extractHueSat(color: Color): Pair<Float, Float> {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    val d = max - min
    val l = (max + min) / 2f
    val s = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
    var h = when {
        d == 0f -> 200f
        max == color.red -> 60f * (((color.green - color.blue) / d) % 6f)
        max == color.green -> 60f * (((color.blue - color.red) / d) + 2f)
        else -> 60f * (((color.red - color.green) / d) + 4f)
    }
    if (h < 0f) h += 360f
    return h.coerceIn(0f, 360f) to s.coerceIn(0.2f, 1f)
}

private fun hslColor(hue: Float, sat: Float, light: Float): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = sat.coerceIn(0f, 1f)
    val l = light.coerceIn(0.15f, 0.85f)
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color((r1 + m).coerceIn(0f, 1f), (g1 + m).coerceIn(0f, 1f), (b1 + m).coerceIn(0f, 1f), 1f)
}

@Composable
private fun BackgroundAndLiquidCard(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    onPickBgImage: () -> Unit,
) {
    val bgBlur by viewModel.bgBlur.collectAsStateWithLifecycle()
    val liquid by viewModel.liquidGlass.collectAsStateWithLifecycle()
    val glassEnabled by viewModel.glassEnabled.collectAsStateWithLifecycle()
    val accentGlassLink by viewModel.accentGlassLink.collectAsStateWithLifecycle()

    SettingsSectionTitle("Verre liquide & arrière-plan")
    SettingsGlassCard {
        SettingsSwitchRow(
            title = "Verre",
            subtitle = "Surfaces translucides dépolies avec reflets adaptatifs",
            checked = glassEnabled,
            onCheckedChange = viewModel::setGlassEnabled,
        )
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Effet verre liquide"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Reflet « goutte » sur les cartes en verre, partout (accueil, fiches, paramètres)."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = liquid / 100f,
                onValueChange = { viewModel.setLiquidGlass((it * 100).toInt()) },
            )
            Text(
                when {
                    liquid == 0 -> t("Désactivé")
                    liquid < 40 -> "Discret ($liquid %)"
                    liquid < 75 -> "Marqué ($liquid %)"
                    else -> "Très liquide ($liquid %)"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            SettingsDivider()
            // §chantier-C : teinte du verre enfin réglable et appliquée
            // (variante nommée, ou accent lié en « auto »).
            Text(t("Teinte du verre"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Colore les surfaces en verre. « Auto » suit votre couleur d'accent si le lien ci-dessous est actif."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val orderedGlassVariants = dev.endlesssea.app.di.AppPrefs
                .GLASS_VARIANT_LABELS.entries.sortedByDescending {
                    it.key == state.glassVariant
                }
            var visibleGlassVariants by remember(
                state.glassVariant, orderedGlassVariants.size,
            ) {
                mutableStateOf(minOf(10, orderedGlassVariants.size))
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.glassVariant == "auto",
                    onClick = { viewModel.setGlassVariant("auto") },
                    modifier = Modifier.testTag("glass_variant_auto"),
                    label = { Text(t("Auto"), maxLines = 1, softWrap = false) },
                )
                orderedGlassVariants.take(visibleGlassVariants).forEach { (id, label) ->
                    FilterChip(
                        selected = state.glassVariant == id,
                        onClick = { viewModel.setGlassVariant(id) },
                        modifier = Modifier.testTag("glass_variant_$id"),
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
                if (visibleGlassVariants < orderedGlassVariants.size) {
                    TextButton(
                        onClick = {
                            visibleGlassVariants = (visibleGlassVariants + 10)
                                .coerceAtMost(orderedGlassVariants.size)
                        },
                        modifier = Modifier.testTag("glass_variants_show_more"),
                    ) {
                        Text(t("Afficher la suite") +
                            " (${orderedGlassVariants.size - visibleGlassVariants})")
                    }
                }
            }
            SettingsSwitchRow(
                title = "Lier la teinte à l'accent (mode Auto)",
                subtitle = "Désactivé, le mode Auto laisse le verre neutre",
                checked = accentGlassLink,
                tag = "glass_accent_link_switch",
                onCheckedChange = viewModel::setAccentGlassLink,
            )

            SettingsDivider()
            Text(t("Image d'arrière-plan"), style = MaterialTheme.typography.bodyLarge)
            Text(
                "Flou : ${bgBlur} dp" + if (bgBlur == 0) " (net)" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = bgBlur.toFloat(),
                onValueChange = { viewModel.setBgBlur(it.toInt()) },
                valueRange = 0f..25f,
            )
            // §es-040 : copie locale bornée (EXIF retiré) plutôt qu'URI SAF
            // fragile. Une ancienne URI continue de fonctionner jusqu'au
            // prochain choix ; une copie locale disparue est signalée.
            val bgLocalExists = CustomBackgroundStore.localCopyExists(state.bgImageUri)
            Text(
                when {
                    state.bgImageUri == null ->
                        "Aucune — fond uni du thème"
                    bgLocalExists == true ->
                        "Personnalisée — copie locale dans l'application " +
                            "(bornée à 1920 px, métadonnées retirées), " +
                            "dessinée derrière toute l'application"
                    bgLocalExists == false ->
                        "Image de fond perdue : la copie locale est introuvable. " +
                            "Choisissez une image à nouveau, ou retirez le fond."
                    else ->
                        "Personnalisée — image liée (ancien choix). " +
                            "Choisissez-la à nouveau pour en garder une copie locale."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (bgLocalExists == false) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.testTag("bg_image_status"),
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onPickBgImage,
                    modifier = Modifier.testTag("pick_bg_image_button"),
                ) { Text(t("Choisir…")) }
                if (state.bgImageUri != null) {
                    TextButton(
                        onClick = {
                            // Retirer supprime aussi la copie locale.
                            CustomBackgroundStore.deleteLocalCopy(state.bgImageUri)
                            viewModel.setBgImage(null)
                        },
                        modifier = Modifier.testTag("remove_bg_image_button"),
                    ) { Text(t("Retirer")) }
                }
            }
            // §verre-dynamique : n'a de sens que sans image choisie, puisque
            // l'image choisie reste prioritaire. On n'affiche donc l'option
            // que dans ce cas, plutot qu'un interrupteur sans effet visible.
            if (state.bgImageUri == null) {
                val followBanner by viewModel.glassBgFollowBanner.collectAsStateWithLifecycle()
                SettingsSwitchRow(
                    title = t("Fond suivant le titre consulté"),
                    subtitle = t(
                        "À défaut d'image choisie, l'arrière-plan reprend la " +
                            "bannière du dernier titre ouvert.",
                    ),
                    checked = followBanner,
                    tag = "glass_bg_follow_banner_switch",
                    onCheckedChange = viewModel::setGlassBgFollowBanner,
                )
            }
            if (state.bgImageUri != null) {
                Text("Assombrissement : ${state.bgDim} %", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = state.bgDim.toFloat(),
                    onValueChange = { viewModel.setBgDim(it.toInt()) },
                    valueRange = 0f..90f,
                )
            }
        }
    }
}

@Composable
private fun FontAndEffectsCard(viewModel: SettingsViewModel, state: SettingsUiState) {
    val posterColor by viewModel.usePosterColor.collectAsStateWithLifecycle()
    val followCover by viewModel.followCoverTheme.collectAsStateWithLifecycle()
    val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()
    val bloom by viewModel.bloom.collectAsStateWithLifecycle()
    val immersive by viewModel.immersiveMode.collectAsStateWithLifecycle()
    val grain by viewModel.grain.collectAsStateWithLifecycle()

    SettingsSectionTitle("Typographie & ambiance")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Police de l'application"), style = MaterialTheme.typography.bodyLarge)
            Text(
                // §chantier-C : fournies par le service Google Fonts
                // du système (téléchargement possible), pas embarquées.
                t("Fournies par le service Google Fonts du système (téléchargement possible la première fois) ; sans lui, police système."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "system" to "Système",
                    "outfit" to "Outfit (moderne)",
                    "rubik" to "Rubik (rond)",
                    "lora" to "Lora (élégante)",
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = state.fontId == key,
                        onClick = { viewModel.setFontId(key) },
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Couleur de l'affiche",
            subtitle = "La fiche s'illumine de la dominante colorée de l'affiche",
            checked = posterColor,
            onCheckedChange = viewModel::setUsePosterColor,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Thème suivant l'affiche",
            subtitle = "Toute l'interface reprend la couleur de l'affiche consultée, et revient à la vôtre en quittant la fiche",
            checked = followCover,
            onCheckedChange = viewModel::setFollowCoverTheme,
        )
        // Tranche 14-M : intensité globale de la couleur d'affiche
        // (0 = aucune teinte), avec aperçu calculé par le vrai code
        // de palette sur des graines fictives étiquetées.
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                t("Intensité de la couleur d'affiche") + " : " +
                    "${(themeConfig.posterColorIntensity * 100).toInt()} %",
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = themeConfig.posterColorIntensity,
                onValueChange = viewModel::setPosterColorIntensity,
                valueRange = 0f..1f,
                steps = 19,
                modifier = Modifier.testTag("poster_color_intensity"),
            )
            val systemDark = isSystemInDarkTheme()
            dev.endlesssea.app.ui.theme.PosterPalettePreview(
                intensity = themeConfig.posterColorIntensity,
                enabled = followCover,
                dark = when (themeConfig.themeMode) {
                    AppPrefs.THEME_LIGHT -> false
                    AppPrefs.THEME_DARK, AppPrefs.THEME_AMOLED -> true
                    else -> systemDark
                },
                amoled = themeConfig.themeMode == AppPrefs.THEME_AMOLED,
            )
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Bloom",
            subtitle = "Halos de lumière accentués sur le fond liquide",
            checked = bloom,
            onCheckedChange = viewModel::setBloom,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Mode immersif",
            subtitle = "Masque les barres système (statut + navigation) dans tout l'app",
            checked = immersive,
            onCheckedChange = viewModel::setImmersiveMode,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Texture « grain de film »",
            subtitle = "Léger bruit discret sur toute l'interface",
            checked = grain,
            onCheckedChange = viewModel::setGrain,
        )
    }
}

@Composable
private fun StartTabAndBarOrderCard(viewModel: SettingsViewModel, state: SettingsUiState) {
    val startTab by viewModel.startTab.collectAsStateWithLifecycle()

    SettingsSectionTitle("Démarrage & ordre de la barre")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Ouvrir l'application sur"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("La prochaine ouverture commence ici."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                allTabScreens.forEach { screen ->
                    FilterChip(
                        selected = startTab == screen.route,
                        onClick = { viewModel.setStartTab(screen.route) },
                        label = { Text(t(screen.label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            SettingsDivider()
            Text(t("Barre de navigation flottante"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Par défaut : Accueil, Explorer, Bibliothèque + Recherche isolée à droite. Ajoutez Favoris, Suggestions, Calendrier ou Statistiques selon vos envies."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // §restes-t2 : plafond explicite + onglet de secours +
            // suggestion adaptative (ES-217, jamais automatique).
            val enabledInOrder = state.tabOrder.filter { it in state.barTabs }
            val suggestion = dev.endlesssea.app.navigation.NavAdaptiveSuggestion
                .suggest(enabledInOrder, startTab)
            Text(
                t("Plafond") + " : ${dev.endlesssea.app.navigation.MAX_NAV_TABS} " +
                    t("onglets affichés") + " · " +
                    "${enabledInOrder.size} " + t("activé(s)") + " · " +
                    t("Accueil reste toujours affiché (onglet de secours)."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("nav_tabs_cap"),
            )
            if (suggestion != null) {
                Text(
                    t("Suggestion") + " : " + t(suggestion.message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("nav_tabs_suggestion"),
                )
                TextButton(
                    onClick = {
                        when (suggestion.kind) {
                            dev.endlesssea.app.navigation.NavAdaptiveSuggestion
                                .Kind.TRIM_TO_CAP -> enabledInOrder
                                .drop(dev.endlesssea.app.navigation.MAX_NAV_TABS)
                                .forEach { viewModel.setBarTab(it, false) }
                            else -> suggestion.route?.let {
                                viewModel.setBarTab(it, true)
                            }
                        }
                    },
                    modifier = Modifier.testTag("nav_tabs_suggestion_apply"),
                ) { Text(t("Appliquer la suggestion")) }
            }
            state.tabOrder.mapNotNull { route -> allTabScreens.find { it.route == route } }
                .forEach { screen ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(screen.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.size(10.dp))
                        Text(t(screen.label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = { viewModel.moveTab(screen.route, -1) }) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = t("Monter"))
                        }
                        IconButton(onClick = { viewModel.moveTab(screen.route, 1) }) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = t("Descendre"))
                        }
                        Switch(
                            checked = screen.route in state.barTabs ||
                                screen.route ==
                                dev.endlesssea.app.navigation.RESCUE_NAV_TAB,
                            enabled = screen.route !=
                                dev.endlesssea.app.navigation.RESCUE_NAV_TAB &&
                                (screen.route in state.barTabs ||
                                    enabledInOrder.size <
                                    dev.endlesssea.app.navigation.MAX_NAV_TABS),
                            onCheckedChange = { viewModel.setBarTab(screen.route, it) },
                            modifier = Modifier.testTag("nav_tab_switch_${screen.route}"),
                        )
                    }
                }
            Text("Marge de la barre : ${state.barMargin} dp", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = state.barMargin.toFloat(),
                onValueChange = { viewModel.setBarMargin(it.toInt()) },
                valueRange = 0f..64f,
            )
        }
    }
}

/**
 * §presentations-modulaires : choix de la presentation, section par section.
 *
 * On n'affiche que les sections qui ont reellement plusieurs presentations
 * implementees ; une section a choix unique n'a pas a encombrer l'ecran avec
 * un reglage sans effet.
 */
@Composable
private fun SectionSkinsCard(viewModel: SettingsViewModel) {
    val chosen by viewModel.sectionSkins.collectAsStateWithLifecycle()
    val skinSections = dev.endlesssea.app.ui.skins.SectionSkins.sections
    var visibleSkinSections by remember(skinSections.size) {
        mutableStateOf(minOf(6, skinSections.size))
    }
    SettingsGlassCard {
        SettingsSectionTitle("Présentation par section")
        skinSections.take(visibleSkinSections).forEachIndexed { idx, section ->
            if (idx > 0) SettingsDivider()
            val current = section.normalize(chosen[section.id])
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                    t(section.title),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    t(section.description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    section.skins.forEach { skin ->
                        FilterChip(
                            selected = current == skin.id,
                            onClick = { viewModel.setSectionSkin(section.id, skin.id) },
                            modifier = Modifier.testTag("section_skin_${section.id}_${skin.id}"),
                            label = { Text(t(skin.title), maxLines = 1, softWrap = false) },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                section.skins.firstOrNull { it.id == current }?.let { skin ->
                    Text(
                        t(skin.description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (visibleSkinSections < skinSections.size) {
            SettingsDivider()
            SettingsActionRow(
                title = t("Afficher la suite") +
                    " (${skinSections.size - visibleSkinSections})",
                subtitle = t("Charger les présentations suivantes"),
                tag = "section_skins_show_more",
                onClick = {
                    visibleSkinSections = (visibleSkinSections + 6)
                        .coerceAtMost(skinSections.size)
                },
            )
        }
    }
}

/**
 * §es-022/023 (minimal) — galerie de presets d'interface.
 *
 * Chaque preset est un bundle de choix melangeable axe par axe
 * ([UiPresets]) : « Tout appliquer » pose tous ses axes, chaque puce
 * d'axe n'en pose qu'un, et l'ecart au preset de base reste visible
 * (« personnalise ») sans perdre le reste. L'application passe par
 * [UiConfigRepository], qui persiste le document et ecrit le miroir
 * legacy : l'interface change immediatement par les reglages existants,
 * et un rollback retrouve le meme etat.
 *
 * §chantier H : résumé des axes changés avant application, aperçu
 * mini-rendu de chaque axe spécifié (badge modifié/actuel/défaut),
 * avant/après de l'axe touché, application en entier ou axe par axe
 * seulement après aperçu.
 */
@Composable
private fun PresetGalleryCard(viewModel: SettingsViewModel, state: SettingsUiState) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = remember(context) {
        dagger.hilt.android.EntryPointAccessors.fromApplication(
            context.applicationContext,
            UiConfigEntryPoint::class.java,
        ).uiConfigRepository()
    }
    val document by repository.document.collectAsStateWithLifecycle()
    val resolved by repository.resolved.collectAsStateWithLifecycle()

    // Les anciens ecrans de reglage restent la source visible : tout
    // changement legacy reflete dans le document (ecart a jour).
    val interfaceStyle by viewModel.interfaceStyle.collectAsStateWithLifecycle()
    val navBarStyle by viewModel.navBarStyle.collectAsStateWithLifecycle()
    val carouselStyle by viewModel.carouselStyle.collectAsStateWithLifecycle()
    val historyCardStyle by viewModel.historyCardStyle.collectAsStateWithLifecycle()
    val playerTheme by viewModel.playerTheme.collectAsStateWithLifecycle()
    val sectionSkins by viewModel.sectionSkins.collectAsStateWithLifecycle()
    LaunchedEffect(
        interfaceStyle, navBarStyle, carouselStyle, historyCardStyle,
        playerTheme, sectionSkins, state.cardStyle,
    ) {
        repository.refreshFromLegacy()
    }

    var selectedId by remember { mutableStateOf<String?>(null) }
    // §chantier H : axe du preset en aperçu avant/après, pas encore appliqué.
    var selectedAxisId by remember { mutableStateOf<String?>(null) }
    val preset = UiPresets.byId(selectedId)
        ?: UiPresets.byId(document.basePresetId)
        ?: UiPresets.byId(UiPresets.DEFAULT_ID)
        ?: UiPresets.all.first()
    val deviations = UiConfigResolver.deviationsFrom(resolved, preset)
    val orderedPresets = UiPresets.all.sortedByDescending { it.id == preset.id }
    var visibleUiPresets by remember(preset.id, orderedPresets.size) {
        mutableStateOf(minOf(10, orderedPresets.size))
    }
    // Axes lus dynamiquement : ordre du registre, familles du preset
    // inconnues du registre reléguées en fin (libellé = identifiant).
    val axisOrder = StyleFamilies.all.map { it.familyId }
        .filter { it in preset.choices } +
        preset.choices.keys.filter { StyleFamilies.byId(it) == null }.sorted()
    val orderedAxisIds = axisOrder.sortedByDescending { it == selectedAxisId }
    var visiblePresetAxes by remember(preset.id, selectedAxisId, orderedAxisIds.size) {
        mutableStateOf(minOf(8, orderedAxisIds.size))
    }

    SettingsSectionTitle("Galerie de presets d'interface")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t(
                    "Un preset mélange surface, barre, carrousel, cartes, fiche, " +
                        "bibliothèque et lecteur. Appliquez-le en entier ou axe par axe : " +
                        "le fond, la police et vos outils du lecteur sont conservés.",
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
                    modifier = Modifier.testTag("preset_gallery_customized"),
                )
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                orderedPresets.take(visibleUiPresets).forEach { candidate ->
                    FilterChip(
                        selected = candidate.id == preset.id,
                        onClick = { selectedId = candidate.id },
                        modifier = Modifier.testTag(
                            "preset_gallery_" + candidate.id.substringAfter(':'),
                        ),
                        label = { Text(t(candidate.name), maxLines = 1, softWrap = false) },
                    )
                }
                if (visibleUiPresets < orderedPresets.size) {
                    TextButton(
                        onClick = {
                            visibleUiPresets = (visibleUiPresets + 10)
                                .coerceAtMost(orderedPresets.size)
                        },
                        modifier = Modifier.testTag("preset_gallery_show_more"),
                    ) {
                        Text(t("Afficher la suite") +
                            " (${orderedPresets.size - visibleUiPresets})")
                    }
                }
            }
            Text(
                t(preset.name),
                style = MaterialTheme.typography.titleSmall,
            )
            if (preset.description.isNotBlank()) {
                Text(
                    t(preset.description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                t("Axes déjà conformes") + " : " +
                    "${preset.choices.size - deviations.size}/${preset.choices.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // §chantier H — résumé des axes changés AVANT application :
            // ce qui va changer (actuel → preset), ce qui est déjà
            // conforme, ce que le preset conserve.
            val summary = uiPresetChangeSummary(resolved.choices, preset)
            var visiblePresetChanges by remember(preset.id, summary.changed.size) {
                mutableStateOf(minOf(8, summary.changed.size))
            }
            Column(
                Modifier.testTag("preset_gallery_change_summary"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (summary.hasChanges) {
                    Text(
                        t("Axes qui vont changer") + " (${summary.changed.size}) :",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    summary.changed.take(visiblePresetChanges).forEach { change ->
                        val fam = StyleFamilies.byId(change.familyId)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                t(workshopFamilyLabel(change.familyId)) + " : " +
                                    t(fam?.definition(change.currentVariant)?.label ?: change.currentVariant) +
                                    " → " +
                                    t(fam?.definition(change.candidateVariant)?.label ?: change.candidateVariant),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            WorkshopAxisBadge(change)
                        }
                    }
                    if (visiblePresetChanges < summary.changed.size) {
                        TextButton(
                            onClick = {
                                visiblePresetChanges = (visiblePresetChanges + 8)
                                    .coerceAtMost(summary.changed.size)
                            },
                            modifier = Modifier.fillMaxWidth()
                                .testTag("preset_changes_show_more"),
                        ) {
                            Text(t("Afficher la suite") +
                                " (${summary.changed.size - visiblePresetChanges})")
                        }
                    }
                } else {
                    Text(
                        t("Déjà conforme : appliquer ce preset ne changerait aucun axe."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (summary.alreadyConforming.isNotEmpty()) {
                    Text(
                        t("Déjà conformes") + " : " +
                            summary.alreadyConforming.joinToString(", ") {
                                t(workshopFamilyLabel(it.familyId))
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (summary.keptFamilyIds.isNotEmpty()) {
                    Text(
                        t("Conservés (non touchés par le preset)") + " : " +
                            summary.keptFamilyIds.joinToString(", ") {
                                t(workshopFamilyLabel(it))
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Aperçu par axe : mini-rendu de la variante du preset pour
            // chaque axe spécifié, badge modifié / actuel / défaut.
            // Toucher un axe montre son avant/après ci-dessous.
            Text(
                t("Aperçu des axes du preset"),
                style = MaterialTheme.typography.titleSmall,
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(axisOrder, key = { it }) { familyId ->
                    val variant = preset.choices.getValue(familyId)
                    val fam = StyleFamilies.byId(familyId)
                    val change = summary.changed.firstOrNull { it.familyId == familyId }
                        ?: summary.alreadyConforming.firstOrNull { it.familyId == familyId }
                    Column(
                        Modifier
                            .width(176.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                if (selectedAxisId == familyId) 2.dp else 1.dp,
                                if (selectedAxisId == familyId) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                RoundedCornerShape(14.dp),
                            )
                            .background(MaterialTheme.colorScheme.background)
                            .clickable { selectedAxisId = familyId }
                            .padding(8.dp)
                            .testTag("preset_gallery_axis_preview_$familyId"),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        WorkshopFamilyPreview(
                            familyId, variant,
                            resolved.params[familyId].orEmpty() +
                                preset.params[familyId].orEmpty(),
                            preset.choices["carousel"] ?: resolved.choices["carousel"],
                        )
                        Text(
                            t(workshopFamilyLabel(familyId)) + " : " +
                                t(fam?.definition(variant)?.label ?: variant),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (change != null) WorkshopAxisBadge(change)
                    }
                }
            }

            // Avant / après de l'axe touché, application axe par axe.
            val axisFamily = selectedAxisId?.let { StyleFamilies.byId(it) }
            val axisVariant = selectedAxisId?.let { preset.choices[it] }
            if (axisFamily != null && axisVariant != null) {
                val currentAxisVariant = resolved[axisFamily.familyId]
                if (currentAxisVariant != null) {
                    val axisChange = dev.endlesssea.app.ui.config.uiAxisChange(
                        axisFamily,
                        currentAxisVariant,
                        axisVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                t("Avant") + " · " +
                                    t(axisFamily.definition(currentAxisVariant).label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            WorkshopFamilyPreview(
                                axisFamily.familyId, currentAxisVariant,
                                resolved.params[axisFamily.familyId].orEmpty(),
                                resolved.choices["carousel"],
                            )
                        }
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                t("Après") + " · " +
                                    t(axisFamily.definition(axisVariant).label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            WorkshopAxisBadge(axisChange)
                            WorkshopFamilyPreview(
                                axisFamily.familyId, axisVariant,
                                resolved.params[axisFamily.familyId].orEmpty() +
                                    preset.params[axisFamily.familyId].orEmpty(),
                                preset.choices["carousel"]
                                    ?: resolved.choices["carousel"],
                            )
                        }
                    }
                    if (axisChange.changesCurrent) {
                        Button(
                            onClick = {
                                repository.applyAxis(preset.id, axisFamily.familyId)
                            },
                            modifier = Modifier.testTag(
                                "preset_gallery_apply_axis_${axisFamily.familyId}",
                            ),
                        ) {
                            Text(
                                t("Appliquer cet axe") + " — " +
                                    t(workshopFamilyLabel(axisFamily.familyId)),
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { repository.applyPreset(preset.id) },
                enabled = summary.hasChanges,
                modifier = Modifier.testTag("preset_gallery_apply_all"),
            ) {
                Text(
                    if (summary.hasChanges) {
                        t("Tout appliquer") + " (${summary.changed.size} " +
                            t("axes modifiés") + ")"
                    } else {
                        t("Tout appliquer")
                    },
                )
            }
            Text(
                t("Ou axe par axe : touchez un aperçu ci-dessus."),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                orderedAxisIds.take(visiblePresetAxes).forEach { familyId ->
                    val variant = preset.choices[familyId] ?: return@forEach
                    val variantLabel = StyleFamilies.byId(familyId)
                        ?.definition(variant)?.label ?: variant
                    val axisIsModified = summary.changed.any { it.familyId == familyId }
                    FilterChip(
                        selected = selectedAxisId == familyId ||
                            resolved[familyId] == variant,
                        onClick = { selectedAxisId = familyId },
                        modifier = Modifier.testTag("preset_gallery_axis_$familyId"),
                        label = {
                            Text(
                                t(workshopFamilyLabel(familyId)) + " : " +
                                    t(variantLabel) +
                                    if (axisIsModified) {
                                        " · " + t("modifié")
                                    } else {
                                        " · " + t("actuel")
                                    },
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                    )
                }
                if (visiblePresetAxes < orderedAxisIds.size) {
                    TextButton(
                        onClick = {
                            visiblePresetAxes = (visiblePresetAxes + 8)
                                .coerceAtMost(orderedAxisIds.size)
                        },
                        modifier = Modifier.testTag("preset_gallery_axes_show_more"),
                    ) {
                        Text(t("Afficher la suite") +
                            " (${orderedAxisIds.size - visiblePresetAxes})")
                    }
                }
            }
        }
    }
}


/**
 * §13-E : studio des matériaux (verre liquide, dépoli, néon, aurora,
 * AMOLED, lisible, éco). Appliquer écrit les réglages réels existants
 * (aucune clé nouvelle) plus, quand le matériau le déclare, le fond et
 * la surface de l'atelier via le dépôt de configuration d'interface.
 */
@Composable
private fun MaterialsStudioSection(viewModel: SettingsViewModel, state: SettingsUiState) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = remember(context) {
        dagger.hilt.android.EntryPointAccessors.fromApplication(
            context.applicationContext,
            UiConfigEntryPoint::class.java,
        ).uiConfigRepository()
    }
    val glassEnabled by viewModel.glassEnabled.collectAsStateWithLifecycle()
    val liquid by viewModel.liquidGlass.collectAsStateWithLifecycle()
    val bgBlur by viewModel.bgBlur.collectAsStateWithLifecycle()
    val blurMultiplier by viewModel.blurMultiplier.collectAsStateWithLifecycle()
    val glowMultiplier by viewModel.glowMultiplier.collectAsStateWithLifecycle()
    val bloom by viewModel.bloom.collectAsStateWithLifecycle()
    val grain by viewModel.grain.collectAsStateWithLifecycle()
    val borderStrength by viewModel.borderStrength.collectAsStateWithLifecycle()
    val translucentNav by viewModel.translucentNav.collectAsStateWithLifecycle()
    val animations by viewModel.enableAnimation.collectAsStateWithLifecycle()

    val current = MaterialSnapshot(
        glassEnabled = glassEnabled,
        liquid = liquid,
        glassOverlay = state.glassOverlay,
        glassScrim = state.glassScrim,
        bgBlur = bgBlur,
        blurMultiplier = blurMultiplier,
        glowMultiplier = glowMultiplier,
        bloom = bloom,
        grain = grain,
        borderStrength = borderStrength,
        translucentNav = translucentNav,
        animations = animations,
    )

    fun write(snapshot: MaterialSnapshot) {
        val v = snapshot.coerced()
        viewModel.setGlassEnabled(v.glassEnabled)
        viewModel.setLiquidGlass(v.liquid)
        viewModel.setGlassOverlay(v.glassOverlay)
        viewModel.setGlassScrim(v.glassScrim)
        viewModel.setBgBlur(v.bgBlur)
        viewModel.setBlurMultiplier(v.blurMultiplier)
        viewModel.setGlowMultiplier(v.glowMultiplier)
        viewModel.setBloom(v.bloom)
        viewModel.setGrain(v.grain)
        viewModel.setBorderStrength(v.borderStrength)
        viewModel.setTranslucentNav(v.translucentNav)
        viewModel.setEnableAnimation(v.animations)
    }

    SettingsSectionTitle("Matériaux")
    MaterialsStudioCard(
        current = current,
        onApply = { snapshot, backgroundStyle, surfaceStyle ->
            write(snapshot)
            backgroundStyle?.let { repository.setChoice("background", it) }
            surfaceStyle?.let { repository.setChoice("surface", it) }
            viewModel.toastState("Matériau appliqué. Vous pouvez encore régler chaque effet séparément.")
        },
        onLiveChange = { snapshot ->
            // Curseurs fins : effet immédiat, un seul réglage à la fois.
            if (snapshot.glassOverlay != current.glassOverlay) {
                viewModel.setGlassOverlay(snapshot.glassOverlay)
            }
            if (snapshot.glassScrim != current.glassScrim) {
                viewModel.setGlassScrim(snapshot.glassScrim)
            }
        },
        modifier = Modifier.padding(horizontal = 12.dp),
    )
}

/**
 * §tranche14-O : éditeur de couleur fin + opt-ins d'écran
 * (fond rotatif, écransaver TV, fiche rapide). Chaque interrupteur
 * agit réellement sur l'écran concerné.
 */
@Composable
private fun PlusAppearanceCard(viewModel: SettingsViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var rotating by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(
            dev.endlesssea.app.ui.plus.PlusPrefs.rotatingBackgroundEnabled(context),
        )
    }
    var screensaver by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(
            dev.endlesssea.app.ui.plus.PlusPrefs.screensaverEnabled(context),
        )
    }
    var quickDetails by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(
            dev.endlesssea.app.ui.plus.PlusPrefs.quickDetailsEnabled(context),
        )
    }
    SettingsSectionTitle("Couleur fine & écrans")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            dev.endlesssea.app.ui.plus.ThemeEditorCard(
                onApplyAccent = { argb -> viewModel.setCustomAccentArgb(argb) },
            )
            SettingsSwitchRow(
                title = "Fond rotatif depuis mes favoris",
                subtitle = "Affiches favorites locales en fond d'accueil, en rotation. Désactivé par défaut.",
                checked = rotating,
                onCheckedChange = {
                    rotating = it
                    dev.endlesssea.app.ui.plus.PlusPrefs
                        .setRotatingBackgroundEnabled(context, it)
                },
            )
            SettingsSwitchRow(
                title = "Écransaver bibliothèque (TV)",
                subtitle = "Après 3 minutes sans toucher à l'accueil TV, vos favoris en plein écran. Désactivé par défaut.",
                checked = screensaver,
                onCheckedChange = {
                    screensaver = it
                    dev.endlesssea.app.ui.plus.PlusPrefs
                        .setScreensaverEnabled(context, it)
                },
            )
            SettingsSwitchRow(
                title = "Fiche rapide au focus / appui long",
                subtitle = "Aperçu compact d'un titre avant la fiche complète, sur les rangées d'accueil.",
                checked = quickDetails,
                onCheckedChange = {
                    quickDetails = it
                    dev.endlesssea.app.ui.plus.PlusPrefs
                        .setQuickDetailsEnabled(context, it)
                },
            )
        }
    }
}
