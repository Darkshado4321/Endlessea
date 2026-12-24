package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * En-tête de famille de réglages (chantier I).
 *
 * L'ancien fichier portait aussi une seconde famille de lignes
 * (BasePrefRow/PrefSwitchRow/PrefNavRow) qu'aucun écran n'utilisait plus :
 * deux géométries de lignes concurrentes, c'est exactement ce qui rendait
 * les réglages illisibles. Elles sont supprimées ; les lignes vivantes sont
 * celles de SettingsComponents (SettingsActionRow/SettingsSwitchRow),
 * avec un seul arrêt D-pad/TalkBack par ligne.
 */
@Composable
internal fun PrefGroupHeader(title: String) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 4.dp)
            .semantics { heading() },
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.titleSmall,
        )
    }
}
