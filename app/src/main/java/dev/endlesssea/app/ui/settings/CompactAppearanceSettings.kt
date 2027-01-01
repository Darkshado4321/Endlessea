package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.EntryPointAccessors
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.i18n.LanguageSettingsRow
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.config.UiConfigEntryPoint
import dev.endlesssea.app.ui.config.UiPresets

/** The public appearance settings: short, literal and without simulated previews. */
@Composable
internal fun CompactAppearanceSettings(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    part: String,
    onPickBgImage: () -> Unit,
) {
    var advanced by remember(part) { mutableStateOf(false) }
    if (advanced && part != "language") {
        TextButton(
            onClick = { advanced = false },
            modifier = Modifier.padding(horizontal = 8.dp).testTag("appearance_back_to_simple"),
        ) { Text(t("Retour aux réglages simples")) }
        AppearanceSettingsContent(
            viewModel = viewModel,
            state = state,
            lookPart = part,
            onSelectPart = {},
            onPickBgImage = onPickBgImage,
            showTabs = false,
        )
        return
    }

    when (part) {
        "language" -> SettingsGlassCard {
            val language by viewModel.uiLanguage.collectAsStateWithLifecycle()
            LanguageSettingsRow(selected = language, onSelect = viewModel::setUiLanguage)
        }
        "layout" -> CompactInterfacePresets(viewModel, onAdvanced = { advanced = true })
        else -> CompactThemeSettings(viewModel, onAdvanced = { advanced = true })
    }
}

@Composable
private fun CompactThemeSettings(viewModel: SettingsViewModel, onAdvanced: () -> Unit) {
    val config by viewModel.themeConfig.collectAsStateWithLifecycle()
    val language by viewModel.uiLanguage.collectAsStateWithLifecycle()
    SettingsSectionTitle("Apparence")
    SettingsGlassCard {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(t("Mode d'affichage"), style = MaterialTheme.typography.titleMedium)
            listOf(
                listOf(AppPrefs.THEME_SYSTEM to "Système", AppPrefs.THEME_LIGHT to "Clair"),
                listOf(AppPrefs.THEME_DARK to "Sombre", AppPrefs.THEME_AMOLED to "AMOLED noir pur"),
            ).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { (mode, label) ->
                        if (config.themeMode == mode) {
                            FilledTonalButton(
                                onClick = { viewModel.setThemeMode(mode) },
                                modifier = Modifier.weight(1f).testTag("theme_mode_$mode"),
                            ) { Text(t(label), maxLines = 1) }
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.setThemeMode(mode) },
                                modifier = Modifier.weight(1f).testTag("theme_mode_$mode"),
                            ) { Text(t(label), maxLines = 1) }
                        }
                    }
                }
            }
            Text(
                t("AMOLED utilise du noir intégral sur le fond et les surfaces. Les presets d'interface se trouvent dans Interface."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Couleurs dynamiques",
            subtitle = "Utiliser les couleurs du système sur Android 12 et plus (désactivé en AMOLED)",
            checked = config.dynamicColor,
            enabled = android.os.Build.VERSION.SDK_INT >= 31 && config.themeMode != AppPrefs.THEME_AMOLED,
            onCheckedChange = viewModel::setDynamicColor,
        )
        SettingsDivider()
        LanguageSettingsRow(selected = language, onSelect = viewModel::setUiLanguage)
        SettingsDivider()
        SettingsActionRow(
            title = "Personnaliser en détail",
            subtitle = "Couleurs, fonds, matériaux, texte, effets et logo",
            tag = "appearance_open_advanced",
            onClick = onAdvanced,
        )
    }
}

@Composable
private fun CompactInterfacePresets(
    viewModel: SettingsViewModel,
    onAdvanced: () -> Unit,
) {
    val context = LocalContext.current
    val repository = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            UiConfigEntryPoint::class.java,
        ).uiConfigRepository()
    }
    val document by repository.document.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }
    val visiblePresets = remember {
        val wanted = listOf(
            UiPresets.DEFAULT_ID,
            "builtin:atelier-anizen",
            "builtin:cinema-zangetsu",
            "builtin:dense-cloudstream",
            "builtin:bibliotheque-aniyomi",
            "builtin:fiche-kotatsu",
        )
        wanted.mapNotNull(UiPresets::byId)
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(t("Restaurer l'interface par défaut ?")) },
            text = { Text(t("Le thème et la disposition d'origine seront restaurés. Bibliothèque, comptes et lecture seront conservés.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    viewModel.resetInterfaceSettings()
                }) { Text(t("Restaurer")) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(t("Annuler")) } },
        )
    }

    SettingsSectionTitle("Interface")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(
                onClick = { confirmReset = true },
                modifier = Modifier.fillMaxWidth().testTag("restore_default_interface"),
            ) { Text(t("Restaurer l'interface par défaut")) }
            Text(
                t("Choisissez une disposition complète. Aucun aperçu simulé : le changement s'applique directement à l'interface réelle."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            visiblePresets.forEach { preset ->
                val selected = document.basePresetId == preset.id
                if (selected) {
                    FilledTonalButton(
                        onClick = { repository.applyPreset(preset.id) },
                        modifier = Modifier.fillMaxWidth().testTag("compact_preset_${preset.id.substringAfter(':')}")
                    ) { Text(t(preset.name)) }
                } else {
                    OutlinedButton(
                        onClick = { repository.applyPreset(preset.id) },
                        modifier = Modifier.fillMaxWidth().testTag("compact_preset_${preset.id.substringAfter(':')}")
                    ) { Text(t(preset.name)) }
                }
            }
        }
        SettingsDivider()
        SettingsActionRow(
            title = "Personnaliser en détail",
            subtitle = "Cartes, navigation, accueil, fiche, lecteur et import/export",
            tag = "interface_open_advanced",
            onClick = onAdvanced,
        )
    }
}
