package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.i18n.LanguageSettingsRow
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.navigation.allTabScreens
import dev.endlesssea.app.ui.theme.AppPalettes

@Composable
internal fun AppearanceSettingsContent(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    lookPart: String,
    onSelectPart: (String) -> Unit,
    onPickBgImage: () -> Unit,
) {
    val uiLanguage by viewModel.uiLanguage.collectAsState()
    val appLogo by viewModel.appLogo.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("look" to "Look & Thème", "layout" to "Disposition", "language" to "Langue")
                .forEach { (id, label) ->
                    FilterChip(
                        selected = lookPart == id,
                        onClick = { onSelectPart(id) },
                        modifier = Modifier.testTag("look_tab_$id"),
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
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
                UiSettingsSection(viewModel, state, "layout")
                ExperienceSettings(viewModel, "layout")
                StartTabAndBarOrderCard(viewModel, state)
            }
            else -> {
                ThemeAndPaletteCard(viewModel, state)
                BackgroundAndLiquidCard(viewModel, state, onPickBgImage)
                FontAndEffectsCard(viewModel, state)
                UiSettingsSection(viewModel, state, "look")
                LogoSettingsSection(appLogo, viewModel::setAppLogo)
            }
        }
    }
}

@Composable
private fun ThemeAndPaletteCard(viewModel: SettingsViewModel, state: SettingsUiState) {
    val brightness by viewModel.uiBrightness.collectAsState()
    val outline by viewModel.textOutline.collectAsState()

    SettingsSectionTitle("Thème, palettes & accents")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Mode d'affichage"), style = MaterialTheme.typography.titleSmall)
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
                        selected = state.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            if (state.themeMode == AppPrefs.THEME_AMOLED) {
                Text(
                    t("Noir pur — parfait pour les écrans OLED/AMOLED"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsDivider()
            Text(t("Ambiance complète"), style = MaterialTheme.typography.titleSmall)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppPalettes.all.forEach { pal ->
                    val selected = state.palette == pal.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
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
            Text(t("Couleur d'accent"), style = MaterialTheme.typography.titleSmall)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppPrefs.ACCENTS.forEach { (name, argb) ->
                    val selected = state.accent == name
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { viewModel.setAccent(name) },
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
    val bloom by viewModel.bloom.collectAsState()
    val immersive by viewModel.immersiveMode.collectAsState()
    val grain by viewModel.grain.collectAsState()

    SettingsSectionTitle("Typographie & ambiance")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Police de l'application"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Polices téléchargées à la volée (Google Fonts) — nécessite Internet au 1er affichage."),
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
                t("Choisissez les onglets affichés"),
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
