package dev.endlesssea.app.i18n

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.ui.components.GlassCard

data class FirstRunAnswers(
    val language: String,
    val themeMode: Int,
    val audio: String,
    val wifiOnly: Boolean,
    val recordHistory: Boolean,
    val batteryOptimization: Boolean,
    val code: String,
)

/**
 * Questions asked once, just after install. The extension repository is already provided.
 * A code is optional and is never executed.
 */
@Composable
fun FirstRunScreen(
    language: String,
    storageChosen: Boolean,
    onLanguage: (String) -> Unit,
    onPickFolder: () -> Unit,
    onEnter: (FirstRunAnswers) -> Unit,
) {
    var theme by rememberSaveable { mutableStateOf(AppPrefs.THEME_DARK) }
    var audio by rememberSaveable { mutableStateOf("auto") }
    var wifiOnly by rememberSaveable { mutableStateOf(true) }
    var history by rememberSaveable { mutableStateOf(true) }
    var battery by rememberSaveable { mutableStateOf(true) }
    var code by rememberSaveable { mutableStateOf("") }
    val shortCode = code.isNotBlank() && code.trim().length < 4

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = t("Endless Sea"),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("Bienvenue"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        t("Configure ton lecteur, ta langue et ton stockage avant de démarrer."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("Choisis ta langue"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.options.forEach { (langCode, label) ->
                        FilterChip(
                            selected = language == langCode,
                            onClick = { onLanguage(langCode) },
                            modifier = Modifier.testTag("first_run_lang_$langCode"),
                            label = { Text(label) },
                        )
                    }
                }
                Text(t("Langue audio"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("auto" to "Auto", "vf" to "VF", "vostfr" to "VOSTFR", "vo" to "VO", "all" to "Toutes").forEach { (value, label) ->
                        FilterChip(selected = audio == value, onClick = { audio = value }, label = { Text(t(label)) })
                    }
                }
                Text(t("Thème"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        AppPrefs.THEME_SYSTEM to "Système",
                        AppPrefs.THEME_LIGHT to "Clair",
                        AppPrefs.THEME_DARK to "Sombre",
                        AppPrefs.THEME_AMOLED to "Noir",
                    ).forEach { (value, label) ->
                        FilterChip(selected = theme == value, onClick = { theme = value }, label = { Text(t(label)) })
                    }
                }
            }
        }

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(t("Où enregistrer les vidéos ?"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    t("Choisis un dossier, ou laisse EndlessSea utiliser Movies/EndlessSea. Tu pourras changer ça plus tard."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!storageChosen) {
                    OutlinedButton(
                        onClick = onPickFolder,
                        modifier = Modifier.fillMaxWidth().testTag("first_run_pick_folder"),
                    ) {
                        Text(t("Choisir un dossier"))
                    }
                } else {
                    Text(t("Dossier choisi"), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
                ToggleRow("Historique de lecture", history) { history = it }
                ToggleRow("Télécharger seulement en Wi-Fi", wifiOnly) { wifiOnly = it }
                ToggleRow("Économiser la batterie", battery) { battery = it }
            }
        }

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(t("Poser un code"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    t("Facultatif. Quatre caractères ou plus. Le code n'est pas un programme : rien n'est exécuté."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.take(64) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("first_run_code_input"),
                    label = { Text(t("Code de l'application")) },
                )
                if (shortCode) {
                    Text(t("Quatre caractères minimum"), color = MaterialTheme.colorScheme.error)
                }
            }
        }

        Button(
            onClick = {
                onEnter(
                    FirstRunAnswers(
                        language = language,
                        themeMode = theme,
                        audio = audio,
                        wifiOnly = wifiOnly,
                        recordHistory = history,
                        batteryOptimization = battery,
                        code = code.trim(),
                    ),
                )
            },
            enabled = !shortCode,
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("first_run_enter_button"),
        ) { Text(t("Entrer")) }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(t(label), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
