package dev.endlesssea.app.max13g

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.R

/**
 * §max13g — panneau vie privée d'un profil, branché sur
 * [ProfilePrivacyStore]: chaque interrupteur écrit réellement le magasin
 * que les décisions pures ([IncognitoPolicy], [ChildPolicy],
 * [NotificationPrivacyPolicy], [LockPolicy]) lisent. Aucun contrôle
 * fantôme : ce qui n'est pas encore appliqué par un écran hors périmètre
 * (historique, trackers, notifications) est dit dans le texte d'aide et au
 * rapport d'intégration, pas maquillé en fonction active.
 */
@Composable
fun PrivacyPanel(profileId: String, isChildProfile: Boolean) {
    val context = LocalContext.current
    val store = remember { ProfilePrivacyStore(context) }
    var privacy by remember(profileId) { mutableStateOf(store.privacy(profileId)) }

    fun update(next: ProfilePrivacy) {
        privacy = next
        store.setPrivacy(profileId, next)
    }

    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.max13g_privacy_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(R.string.max13g_privacy_honest),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        ToggleRow(
            label = stringResource(R.string.max13g_incognito),
            help = stringResource(R.string.max13g_incognito_help),
            checked = privacy.incognito.global,
            tag = "max13g_incognito",
        ) { on ->
            update(privacy.copy(incognito = privacy.incognito.copy(global = on)))
        }
        ToggleRow(
            label = stringResource(R.string.max13g_incognito_adult),
            help = stringResource(R.string.max13g_incognito_adult_help),
            checked = privacy.incognito.forAdultContent != TriState.OFF,
            tag = "max13g_incognito_adult",
        ) { on ->
            update(
                privacy.copy(
                    incognito = privacy.incognito.copy(
                        forAdultContent = if (on) TriState.AUTO else TriState.OFF,
                    ),
                ),
            )
        }
        ToggleRow(
            label = stringResource(R.string.max13g_hide_recents),
            help = stringResource(R.string.max13g_hide_recents_help),
            checked = privacy.hideInRecents,
            tag = "max13g_hide_recents",
        ) { on -> update(privacy.copy(hideInRecents = on)) }
        ToggleRow(
            label = stringResource(R.string.max13g_biometric_toggle),
            help = stringResource(R.string.max13g_biometric_help),
            checked = privacy.biometricUnlock,
            tag = "max13g_biometric",
        ) { on -> update(privacy.copy(biometricUnlock = on)) }

        Text(
            stringResource(R.string.max13g_lock_delay),
            fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LockDelay.entries.forEach { delay ->
                FilterChip(
                    selected = privacy.lockDelay == delay,
                    onClick = { update(privacy.copy(lockDelay = delay)) },
                    label = {
                        Text(
                            stringResource(
                                when (delay) {
                                    LockDelay.IMMEDIATE -> R.string.max13g_lock_immediate
                                    LockDelay.ONE_MINUTE -> R.string.max13g_lock_1min
                                    LockDelay.FIVE_MINUTES -> R.string.max13g_lock_5min
                                    LockDelay.FIFTEEN_MINUTES -> R.string.max13g_lock_15min
                                    LockDelay.PROCESS_ONLY -> R.string.max13g_lock_process
                                },
                            ),
                        )
                    },
                    modifier = Modifier.testTag("max13g_lock_${delay.name}"),
                )
            }
        }

        Text(
            stringResource(R.string.max13g_notif_privacy),
            fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NotificationPrivacy.entries.forEach { level ->
                FilterChip(
                    selected = privacy.notificationPrivacy == level,
                    onClick = { update(privacy.copy(notificationPrivacy = level)) },
                    label = {
                        Text(
                            stringResource(
                                when (level) {
                                    NotificationPrivacy.FULL -> R.string.max13g_notif_full
                                    NotificationPrivacy.GENERIC ->
                                        R.string.max13g_notif_generic
                                    NotificationPrivacy.SILENT ->
                                        R.string.max13g_notif_silent
                                },
                            ),
                        )
                    },
                    modifier = Modifier.testTag("max13g_notif_${level.name}"),
                )
            }
        }
        // Aperçu réel du niveau choisi (exigence Lea : voir ce qui change).
        Text(
            stringResource(R.string.max13g_notif_preview) + " " +
                NotificationPrivacyPolicy.titleFor(
                    privacy.notificationPrivacy,
                    realTitle = "« Exemple : épisode 12 »",
                    genericFr = stringResource(R.string.max13g_notif_generic_text),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (isChildProfile) {
            val limits = privacy.childLimits ?: ChildLimits()
            Text(
                stringResource(R.string.max13g_child_limits),
                fontWeight = FontWeight.SemiBold,
            )
            // §tranche15-E : pas de limite d'âge affichée — les sources
            // ne fournissent aucune classification d'âge, un réglage
            // serait un fantôme. La valeur stockée est conservée.
            Text(
                stringResource(R.string.max13g_child_age_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ToggleRow(
                label = stringResource(R.string.max13g_child_exit_code),
                help = stringResource(R.string.max13g_child_exit_code_help),
                checked = limits.exitRequiresAdultCode,
                tag = "max13g_child_exit",
            ) { on ->
                update(
                    privacy.copy(
                        childLimits = limits.copy(exitRequiresAdultCode = on),
                    ),
                )
            }
            ToggleRow(
                label = stringResource(R.string.max13g_child_autoplay),
                help = stringResource(R.string.max13g_child_autoplay_help),
                checked = limits.autoplayNext,
                tag = "max13g_child_autoplay",
            ) { on ->
                update(privacy.copy(childLimits = limits.copy(autoplayNext = on)))
            }
        }

        BackupPassphraseTools()
    }
}

@Composable
private fun ToggleRow(
    label: String,
    help: String,
    checked: Boolean,
    tag: String,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                help,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = Modifier.testTag(tag),
        )
    }
}

/**
 * Outils phrase de passe de sauvegarde : force estimée localement et code
 * de secours affichable une fois. Rien n'est stocké ni envoyé.
 */
@Composable
private fun BackupPassphraseTools() {
    var passphrase by remember { mutableStateOf("") }
    var recovery by remember { mutableStateOf<String?>(null) }
    val assessment = remember(passphrase) { PassphraseStrength.assess(passphrase) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.max13g_backup_passphrase),
            fontWeight = FontWeight.SemiBold,
        )
        OutlinedTextField(
            value = passphrase,
            onValueChange = { passphrase = it.take(256) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            label = { Text(stringResource(R.string.max13g_backup_passphrase)) },
            modifier = Modifier.fillMaxWidth().testTag("max13g_passphrase"),
        )
        if (passphrase.isNotEmpty()) {
            Text(
                assessment.adviceFr,
                style = MaterialTheme.typography.bodySmall,
                color = if (assessment.level == PassphraseStrength.Level.TOO_WEAK) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        Button(
            onClick = { recovery = RecoveryCode.generate() },
            modifier = Modifier.testTag("max13g_recovery_generate"),
        ) { Text(stringResource(R.string.max13g_recovery_generate)) }
        recovery?.let { code ->
            Text(
                stringResource(R.string.max13g_recovery_once),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Text(code, fontWeight = FontWeight.Bold)
        }
    }
}
