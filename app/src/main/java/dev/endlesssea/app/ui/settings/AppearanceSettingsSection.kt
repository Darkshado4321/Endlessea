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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
    val uiLanguage by viewModel.uiLanguage.collectAsState()
    val appLogo by viewModel.appLogo.collectAsState()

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
                SectionSkinsCard(viewModel)
                UiSettingsSection(viewModel, state, "layout")
                ExperienceSettings(viewModel, "layout")
                StartTabAndBarOrderCard(viewModel, state)
            }
            else -> {
                InterfaceStyleCard(viewModel)
                UiPresetCard(viewModel)
                ThemeAndPaletteCard(viewModel, state)
                BackgroundAndLiquidCard(viewModel, state, onPickBgImage)
                FontAndEffectsCard(viewModel, state)
                UiSettingsSection(viewModel, state, "look")
                LogoSettingsSection(
                    selected = appLogo,
                    onSelect = viewModel::setAppLogo,
                    tint = state.logoTint,
                    onSelectTint = viewModel::setLogoTint,
                )
            }
        }
    }
}

@Composable
private fun InterfaceStyleCard(viewModel: SettingsViewModel) {
    val interfaceStyle by viewModel.interfaceStyle.collectAsState()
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
private fun UiPresetCard(viewModel: SettingsViewModel) {
    val presets = dev.endlesssea.app.ui.config.UiPresets.all
    val activeId by viewModel.currentPresetId.collectAsState()
    val defaultId by viewModel.defaultPresetId.collectAsState()
    SettingsSectionTitle("Galerie d'interfaces")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Bannières hero, cartes, carousels et barre — composés d'un coup."), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (activeId == null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                ) {
                    Text(t("Interface personnalisée — aucun preset ne correspond exactement."),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp))
                }
            }
            presets.forEach { preset ->
                val isActive = activeId == preset.id
                val isDefault = defaultId == preset.id
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.applyUiPreset(preset.id) }
                        .testTag("preset_card_${preset.id}")
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.size(42.dp),
                    ) {
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(22.dp),
                                tint = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(t(preset.name), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            if (isDefault) {
                                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary) {
                                    Text(t("Par défaut"), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            if (isActive) {
                                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(t("Actif"), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                        Text(t(preset.description), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (preset.id != defaultId) {
                            TextButton(onClick = { viewModel.setDefaultPresetId(preset.id) }) { Text(t("Défaut")) }
                        }
                        TextButton(onClick = { viewModel.applyUiPreset(preset.id) }) { Text(t("Appliquer")) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeAndPaletteCard(viewModel: SettingsViewModel, state: SettingsUiState) {
    val themeConfig by viewModel.themeConfig.collectAsState()
    val customThemes by viewModel.customThemes.collectAsState()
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
                    Button(
                        onClick = {},
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(t("Actif"))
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
                subtitle = if (dynamicSupported) {
                    "Extrait automatiquement la palette système du fond d'écran (Android 12+)."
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
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppPalettes.all.forEach { pal ->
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
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppPrefs.ACCENTS.forEach { (name, argb) ->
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

    // §personnalisation : import d'un thème décrit en JSON (modèle Dartotsu).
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
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    customThemes.forEach { preset ->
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
    val bgBlur by viewModel.bgBlur.collectAsState()
    val liquid by viewModel.liquidGlass.collectAsState()
    val glassEnabled by viewModel.glassEnabled.collectAsState()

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
            Text(
                if (state.bgImageUri != null) "Personnalisée — dessinée derrière toute l'application"
                else "Aucune — fond uni du thème",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    TextButton(onClick = { viewModel.setBgImage(null) }) { Text(t("Retirer")) }
                }
            }
            // §verre-dynamique : n'a de sens que sans image choisie, puisque
            // l'image choisie reste prioritaire. On n'affiche donc l'option
            // que dans ce cas, plutot qu'un interrupteur sans effet visible.
            if (state.bgImageUri == null) {
                val followBanner by viewModel.glassBgFollowBanner.collectAsState()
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
    val posterColor by viewModel.usePosterColor.collectAsState()
    val followCover by viewModel.followCoverTheme.collectAsState()
    val bloom by viewModel.bloom.collectAsState()
    val immersive by viewModel.immersiveMode.collectAsState()
    val grain by viewModel.grain.collectAsState()

    SettingsSectionTitle("Typographie & ambiance")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Police de l'application"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Polices embarquées adaptées à l'écran (aucun téléchargement réseau requis)."),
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
    val startTab by viewModel.startTab.collectAsState()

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
                t("Par défaut : Accueil, Explorer, Bibliothèque + Recherche isolée à droite. Ajoutez Téléchargements, Favoris, Suggestions, Calendrier ou Statistiques selon vos envies."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                            checked = screen.route in state.barTabs,
                            onCheckedChange = { viewModel.setBarTab(screen.route, it) },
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
    val chosen by viewModel.sectionSkins.collectAsState()
    SettingsGlassCard {
        SettingsSectionTitle("Présentation par section")
        dev.endlesssea.app.ui.skins.SectionSkins.sections.forEachIndexed { idx, section ->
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
                        t(skin.description) + "  —  " + t("inspiré de") + " " + skin.inspiration,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
