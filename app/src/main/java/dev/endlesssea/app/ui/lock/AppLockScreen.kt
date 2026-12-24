package dev.endlesssea.app.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.endlesssea.app.R
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.max13g.BiometricGate
import dev.endlesssea.app.max13g.PinGuard
import dev.endlesssea.app.max13f.esInitialFocus
import dev.endlesssea.app.max13f.esLiveStatus
import dev.endlesssea.app.max13g.ProfilePrivacyStore
import dev.endlesssea.app.ui.components.GlassCard
import kotlinx.coroutines.delay

/**
 * Optional local gate. The code is checked, never executed.
 *
 * §max13g : tentatives limitées par [PinGuard] (délai exponentiel persisté,
 * survit au redémarrage — tuer l'app ne réinitialise pas le compteur),
 * code jamais conservé dans l'état sauvegardé (il ne doit pas survivre à
 * une restauration d'état), effacé après chaque essai, et déverrouillage
 * biométrique système opt-in quand l'appelant fournit [onBiometricUnlock]
 * (la biométrie ouvre la porte, elle ne déchiffre rien).
 */
@Composable
fun AppLockScreen(
    onUnlock: (String) -> Boolean,
    onBiometricUnlock: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val store = remember { ProfilePrivacyStore(context) }
    var guard by remember { mutableStateOf(store.pinGuard("app")) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val lockedMs = PinGuard.remainingLockMs(guard, nowMs)
    LaunchedEffect(lockedMs > 0) {
        while (PinGuard.remainingLockMs(guard, System.currentTimeMillis()) > 0) {
            delay(500)
            nowMs = System.currentTimeMillis()
        }
        nowMs = System.currentTimeMillis()
    }
    Box(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
            cornerRadius = 26.dp,
            contentPadding = PaddingValues(24.dp),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Text(
                    t("Code de l'application"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    t("Ce code ne lance aucun programme. Il ouvre seulement l'application."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.take(64); wrong = false },
                    enabled = lockedMs == 0L,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("app_lock_code_input")
                        .esInitialFocus(),
                    label = { Text(t("Code")) },
                )
                if (lockedMs > 0) {
                    Text(
                        stringResource(
                            R.string.max13g_lock_wait,
                            (lockedMs / 1000).toInt() + 1,
                        ),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.esLiveStatus(assertive = true),
                    )
                } else if (wrong) {
                    Text(
                        t("Code incorrect"),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Button(
                    onClick = {
                        if (onUnlock(code)) {
                            guard = PinGuard.onSuccess()
                            store.setPinGuard("app", guard)
                            wrong = false
                        } else {
                            guard = PinGuard.onFailure(guard, System.currentTimeMillis())
                            store.setPinGuard("app", guard)
                            nowMs = System.currentTimeMillis()
                            wrong = true
                        }
                        code = ""
                    },
                    modifier = Modifier.fillMaxWidth().testTag("app_lock_unlock_button"),
                    enabled = code.isNotBlank() && lockedMs == 0L,
                ) { Text(t("Déverrouiller")) }
                if (onBiometricUnlock != null && BiometricGate.isAvailable(context)) {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            val activity = context as? android.app.Activity
                            if (activity != null) {
                                BiometricGate.authenticate(
                                    activity,
                                    title = t("Code de l'application"),
                                    subtitle = t("Déverrouiller"),
                                ) { ok -> if (ok) onBiometricUnlock() }
                            }
                        },
                        modifier = Modifier.testTag("app_lock_biometric_button"),
                    ) { Text(stringResource(R.string.max13g_biometric_unlock)) }
                }
            }
        }
    }
}
