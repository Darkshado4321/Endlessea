package dev.endlesssea.app.max13e

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t

/**
 * Bilan des extensions en mots simples (chantier 13-E), en tête de
 * l'écran Extensions. Chaque bouton mène à la liste concernée : rien
 * d'affiché qui ne soit actionnable ou expliqué.
 */
@Composable
fun ExtensionsBilanCard(
    bilan: ExtensionsBilan,
    onShowUpdates: () -> Unit,
    onShowErrors: () -> Unit,
    onCopyList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (bilan.installed == 0 && bilan.repos == 0) return
    Surface(
        modifier = modifier.fillMaxWidth().testTag("ext_bilan_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                t("Bilan") + " — " + t(bilan.summary()),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            bilan.problems().take(3).forEach { problem ->
                Text(
                    t(problem),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (bilan.updates > 0) {
                    AssistChip(
                        onClick = onShowUpdates,
                        modifier = Modifier.testTag("ext_bilan_updates"),
                        label = { Text(t("Voir les mises à jour"), maxLines = 1, softWrap = false) },
                    )
                }
                if (bilan.errors > 0) {
                    AssistChip(
                        onClick = onShowErrors,
                        modifier = Modifier.testTag("ext_bilan_errors"),
                        label = { Text(t("Voir les erreurs"), maxLines = 1, softWrap = false) },
                    )
                }
                if (bilan.installed > 0) {
                    AssistChip(
                        onClick = onCopyList,
                        modifier = Modifier.testTag("ext_bilan_copy_list"),
                        label = { Text(t("Copier ma liste"), maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
    }
}
