package dev.endlesssea.app.max13f

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.navigation.LocalEsFormFactor
import dev.endlesssea.app.ui.focus.rememberEsKeyboardActive
import dev.endlesssea.app.ui.motion.LocalAppMotion

/**
 * Chantier F — branchements Compose du budget matériaux et des
 * garde-fous TV/accessibilité, appliqués aux composants partagés
 * (titres de section, chargement, verrou) en tranche 15 F. Les
 * modificateurs doublons (overscan déjà fait par le facteur de forme,
 * cible 48 dp déjà dans les boutons partagés, état déjà dans la
 * sémantique des cartes) ont été retirés plutôt que livrés en
 * squelettes. Le budget matériaux plafonne, il n'augmente jamais un
 * réglage utilisateur.
 */

data class DeviceSignals(
    val isTelevision: Boolean,
    val lowRamDevice: Boolean,
    val memoryClassMb: Int,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
)

@Composable
fun rememberDeviceSignals(): DeviceSignals {
    val context = LocalContext.current
    val formFactor = LocalEsFormFactor.current
    val configuration = LocalConfiguration.current
    return remember(context, formFactor.isTelevision, configuration.screenWidthDp) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val metrics = context.resources.displayMetrics
        DeviceSignals(
            isTelevision = formFactor.isTelevision,
            lowRamDevice = am?.isLowRamDevice == true,
            memoryClassMb = am?.memoryClass ?: 0,
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels,
        )
    }
}

/** Budget matériaux courant (TV/faible RAM/économie d'énergie/mouvement réduit). */
@Composable
fun rememberMaterialBudget(): MaterialBudgetLogic.Budget {
    val signals = rememberDeviceSignals()
    val motion = LocalAppMotion.current
    return remember(signals, motion) {
        MaterialBudgetLogic.resolve(
            isTelevision = signals.isTelevision,
            lowRamDevice = signals.lowRamDevice,
            powerSave = motion.powerSave,
            reducedMotion = !motion.enabled,
            sdkInt = Build.VERSION.SDK_INT,
            memoryClassMb = signals.memoryClassMb,
            screenWidthPx = signals.screenWidthPx,
            screenHeightPx = signals.screenHeightPx,
        )
    }
}

/** Titre de section annoncé comme en-tête par TalkBack (navigation par titres). */
fun Modifier.esHeading(): Modifier = semantics { heading() }

/** Statut annoncé poliment quand il change (chargement, erreur, progression). */
fun Modifier.esLiveStatus(assertive: Boolean = false): Modifier = semantics {
    liveRegion = if (assertive) LiveRegionMode.Assertive else LiveRegionMode.Polite
}

/**
 * Focus initial TV/clavier : demande le focus une fois quand l'écran
 * apparaît en entrée directionnelle (jamais au tactile, jamais volé
 * ensuite). Corrige le « premier appui D-pad dans le vide ».
 */
@Composable
fun Modifier.esInitialFocus(enabled: Boolean = true): Modifier {
    val keyboardActive = rememberEsKeyboardActive()
    val requester = remember { FocusRequester() }
    LaunchedEffect(enabled, keyboardActive) {
        if (enabled && keyboardActive) {
            runCatching { requester.requestFocus() }
        }
    }
    return if (enabled) focusRequester(requester) else this
}
