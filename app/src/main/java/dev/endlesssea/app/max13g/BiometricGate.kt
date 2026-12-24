package dev.endlesssea.app.max13g

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi

/**
 * §max13g — déverrouillage biométrique via l'API système (aucune dépendance
 * nouvelle : la référence utilise AndroidX Biometric, absent du catalogue
 * EndlessSea ; l'API framework couvre le même besoin dès l'API 30
 * (biométrie + code de l'appareil)).
 *
 * Opt-in strict : rien ne s'affiche sans appel explicite de l'écran de
 * verrouillage, et le code reste toujours disponible en secours. La
 * biométrie ouvre la porte, elle ne déchiffre rien (aucune clé liée) —
 * l'interface doit le dire.
 */
object BiometricGate {

    fun isAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val manager = context.getSystemService(BiometricManager::class.java)
            ?: return false
        return manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    /**
     * Affiche l'invite système. [onResult] reçoit vrai seulement sur succès
     * biométrique/code appareil ; annulation et erreurs donnent faux sans
     * pénalité PIN (l'utilisateur peut simplement taper son code).
     */
    fun authenticate(
        activity: Activity,
        title: String,
        subtitle: String,
        onResult: (Boolean) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onResult(false)
            return
        }
        authenticateApi29(activity, title, subtitle, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun authenticateApi29(
        activity: Activity,
        title: String,
        subtitle: String,
        onResult: (Boolean) -> Unit,
    ) {
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build()
        prompt.authenticate(
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult?,
                ) = onResult(true)

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) =
                    onResult(false)

                override fun onAuthenticationFailed() {
                    // Tentative refusée : l'invite système gère ses propres
                    // essais ; on ne compte pas d'échec PIN ici.
                }
            },
        )
    }
}
