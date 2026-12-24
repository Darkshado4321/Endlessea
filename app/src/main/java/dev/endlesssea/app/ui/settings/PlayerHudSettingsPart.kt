package dev.endlesssea.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.player.PlayerHudPreset
import dev.endlesssea.app.ui.player.PlayerUiPrefs
import dev.endlesssea.app.ui.player.themes.ThemeProvider
import dev.endlesssea.player.GestureZones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * §tranche 3 (P4) — réglages lecteur : thèmes multipliés, positions
 * seekbar/outils (§es-004), presets complets exportables (§es-093),
 * seuil « vu » (§es-109), zones gestuelles (§es-096), still-watching
 * (§es-210).
 *
 * mpv.conf/input.conf (§es-103) : l'éditeur a été retiré à
 * l'intégration tranches 5-6. Le parseur en liste blanche
 * (`MpvUserConfig`) et le branchement du pont libmpv
 * (`userOptions`) existent, mais `initializeIfNeeded` n'a aucun
 * appelant : le moteur mpv n'est jamais initialisé, la lecture passe
 * par Media3, et exposer l'éditeur promettait un effet absent.
 * Initialiser libmpv à côté d'ExoPlayer juste pour poser des options
 * marquerait le moteur « actif » sans lecture mpv : écarté. Les
 * valeurs déjà saisies (`player_conf_extra`/`input_conf_extra`)
 * sont conservées telles quelles et redeviendront éditables quand
 * le chemin de lecture mpv sera réellement branché.
 *
 * Les nouveautés passent par [PlayerUiPrefs] (périmètre disjoint,
 * mêmes clés historiques quand elles existent).
 */
@Composable
internal fun PlayerHudSettingsPart(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    remember { PlayerUiPrefs.init(context) }
    val extra = viewModel.extra

    val playerTheme by viewModel.playerTheme.collectAsStateWithLifecycle()
    val themeOverride by PlayerUiPrefs.themeOverride.collectAsStateWithLifecycle()
    val effectiveTheme = themeOverride ?: playerTheme
    val seekbarAtTop by PlayerUiPrefs.seekbarAtTop.collectAsStateWithLifecycle()
    val toolsAtTop by PlayerUiPrefs.toolsAtTop.collectAsStateWithLifecycle()
    val watchedThreshold by PlayerUiPrefs.watchedThresholdPercent.collectAsStateWithLifecycle()
    val gesturePreset by PlayerUiPrefs.gesturePreset.collectAsStateWithLifecycle()
    val stillWatching by PlayerUiPrefs.stillWatchingEpisodes.collectAsStateWithLifecycle()
    val hiddenButtons by extra.hiddenPlayerButtons.collectAsStateWithLifecycle()
    val hudOpacity by extra.hudOpacity.collectAsStateWithLifecycle()
    val hudCompact by extra.hudCompactMode.collectAsStateWithLifecycle()
    val progressThickness by viewModel.progressThickness.collectAsStateWithLifecycle()
    val progressRounded by viewModel.progressRounded.collectAsStateWithLifecycle()

    fun applyPreset(preset: PlayerHudPreset) {
        val p = preset.sanitized()
        if (p.themeId == "cinema" || p.themeId == "epure") {
            PlayerUiPrefs.setThemeOverride(null)
            viewModel.setPlayerTheme(p.themeId)
        } else {
            PlayerUiPrefs.setThemeOverride(p.themeId)
        }
        val current = extra.hiddenPlayerButtons.value
        current.filter { it !in p.hiddenButtons }
            .forEach { extra.togglePlayerButtonVisible(it) }
        p.hiddenButtons.filter { it !in current }
            .forEach { extra.togglePlayerButtonVisible(it) }
        PlayerUiPrefs.setToolOrderRaw(p.toolOrder.joinToString(","))
        PlayerUiPrefs.setSeekbarAtTop(p.seekbarAtTop)
        PlayerUiPrefs.setToolsAtTop(p.toolsAtTop)
        extra.setHudOpacity(p.hudOpacity)
        extra.setHudCompactMode(p.hudCompact)
        viewModel.setProgressThickness(p.progressThickness)
        viewModel.setProgressRounded(p.progressRounded)
    }

    fun currentPreset(name: String) = PlayerHudPreset(
        name = name,
        themeId = effectiveTheme,
        hiddenButtons = hiddenButtons,
        toolOrder = dev.endlesssea.app.ui.player.themes.PlayerToolOrder.parse(
            PlayerUiPrefs.toolOrderRaw.value,
        ),
        seekbarAtTop = seekbarAtTop,
        toolsAtTop = toolsAtTop,
        hudOpacity = hudOpacity,
        hudCompact = hudCompact,
        progressThickness = progressThickness,
        progressRounded = progressRounded,
    )

    var presetMessage by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = currentPreset("Preset lecteur").exportJson()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(json.toByteArray(Charsets.UTF_8))
                        } != null
                    }.getOrDefault(false)
                }
                presetMessage = if (ok) {
                    t("Preset exporté (.esui.json).")
                } else {
                    t("Export impossible.")
                }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use {
                            it.readBytes().take(300 * 1024).toByteArray()
                                .toString(Charsets.UTF_8)
                        }
                    }.getOrNull()
                }
                if (raw == null) {
                    presetMessage = t("Import impossible : fichier illisible.")
                } else {
                    val (preset, errors) = PlayerHudPreset.importJson(raw)
                    if (preset == null) {
                        presetMessage = errors.joinToString(" · ")
                    } else {
                        applyPreset(preset)
                        presetMessage = t("Preset importé et appliqué :") + " " + preset.name
                    }
                }
            }
        }
    }

    SettingsSectionTitle("Habillage des commandes")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeProvider.all.values.forEach { theme ->
                    FilterChip(
                        selected = effectiveTheme == theme.id,
                        onClick = {
                            if (theme.id == "cinema" || theme.id == "epure") {
                                PlayerUiPrefs.setThemeOverride(null)
                                viewModel.setPlayerTheme(theme.id)
                            } else {
                                PlayerUiPrefs.setThemeOverride(theme.id)
                            }
                        },
                        modifier = Modifier.testTag("player_theme_${theme.id}"),
                        label = { Text(t(theme.label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            ThemeProvider.all[effectiveTheme]?.description?.takeIf { it.isNotBlank() }?.let {
                Text(
                    t(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                t(
                    "Tous les habillages honorent la même personnalisation : " +
                        "boutons masqués, ordre des outils, barre de progression, opacité.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    SettingsSectionTitle("Positions du lecteur")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Barre de progression"), style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !seekbarAtTop,
                    onClick = { PlayerUiPrefs.setSeekbarAtTop(false) },
                    modifier = Modifier.testTag("player_seekbar_bottom"),
                    label = { Text(t("En bas")) },
                )
                FilterChip(
                    selected = seekbarAtTop,
                    onClick = { PlayerUiPrefs.setSeekbarAtTop(true) },
                    modifier = Modifier.testTag("player_seekbar_top"),
                    label = { Text(t("En haut")) },
                )
            }
            Text(t("Outils du lecteur"), style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !toolsAtTop,
                    onClick = { PlayerUiPrefs.setToolsAtTop(false) },
                    modifier = Modifier.testTag("player_tools_bottom"),
                    label = { Text(t("En bas")) },
                )
                FilterChip(
                    selected = toolsAtTop,
                    onClick = { PlayerUiPrefs.setToolsAtTop(true) },
                    modifier = Modifier.testTag("player_tools_top"),
                    label = { Text(t("En haut")) },
                )
            }
        }
    }

    SettingsSectionTitle("Presets lecteur complets")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t(
                    "Thème, boutons, ordre, positions, barre et opacité en un geste. " +
                        "Exportables en .esui.json (modèle d'interface existant).",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlayerHudPreset.BUILT_INS.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            applyPreset(preset)
                            presetMessage = t("Preset appliqué :") + " " + t(preset.name)
                        },
                        modifier = Modifier.testTag("player_preset_${preset.themeId}"),
                        label = { Text(t(preset.name), maxLines = 1, softWrap = false) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { exportLauncher.launch("preset-lecteur.esui.json") },
                    modifier = Modifier.testTag("player_preset_export"),
                ) { Text(t("Exporter le preset actuel")) }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.testTag("player_preset_import"),
                ) { Text(t("Importer")) }
            }
            presetMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    SettingsSectionTitle("Lecture et gestes")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t("Marquer comme vu à partir de") + " $watchedThreshold %",
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = watchedThreshold.toFloat(),
                onValueChange = { PlayerUiPrefs.setWatchedThresholdPercent(it.toInt()) },
                valueRange = 50f..100f,
                steps = 49,
                modifier = Modifier.testTag("player_watched_threshold"),
            )
            Text(
                t(
                    "Appliqué à l'historique, à Reprendre et aux services de suivi. " +
                        "À 100 %, seule la fin réelle compte.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(t("Zones gestuelles (double appui)"), style = MaterialTheme.typography.bodyLarge)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "tiers" to "Tiers égaux",
                    "centre_large" to "Centre large",
                    "centre_etroit" to "Centre étroit",
                    "bords_proteges" to "Bords protégés",
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = gesturePreset == id,
                        onClick = { PlayerUiPrefs.setGesturePreset(id) },
                        modifier = Modifier.testTag("player_gesture_$id"),
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                    )
                }
            }
            Text(
                t("« Vous regardez toujours ? » après"),
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 2, 3, 4, 6).forEach { n ->
                    FilterChip(
                        selected = stillWatching == n,
                        onClick = { PlayerUiPrefs.setStillWatchingEpisodes(n) },
                        modifier = Modifier.testTag("player_still_watching_$n"),
                        label = {
                            Text(
                                if (n == 0) t("Jamais") else "$n " + t("épisodes"),
                                maxLines = 1, softWrap = false,
                            )
                        },
                    )
                }
            }
            // Référence aux bornes pour éviter les valeurs magiques en UI.
            val zones = GestureZones.preset(gesturePreset).sanitized
            Text(
                t("Zone centrale") + " : ${(zones.centerWidthFraction * 100).toInt()} %",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

}
