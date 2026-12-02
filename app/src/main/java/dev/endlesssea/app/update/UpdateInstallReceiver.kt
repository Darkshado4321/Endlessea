package dev.endlesssea.app.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller

/**
 * Reçoit le résultat de la session d'installation. Le système demande une
 * confirmation utilisateur via [PackageInstaller.STATUS_PENDING_USER_ACTION].
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (android.os.Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm == null) {
                    UpdateDownloadState.state.value = UpdateDl.Failed(
                        "Android n'a pas renvoyé l'écran de confirmation. Touche Installer pour réessayer.",
                        "missing EXTRA_INTENT",
                        savedFile(),
                    )
                    return
                }
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirm) }
                    .onFailure { error ->
                        UpdateDownloadState.state.value = UpdateDl.Failed(
                            "L'écran de confirmation n'a pas pu s'ouvrir.",
                            error.message ?: error.javaClass.simpleName,
                            savedFile(),
                        )
                    }
            }
            PackageInstaller.STATUS_SUCCESS -> UpdateDownloadState.reset()
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                UpdateDownloadState.state.value = UpdateDl.Failed(
                    "Installation refusée. Le fichier téléchargé est conservé : tu peux réessayer sans le re-télécharger.",
                    "status=$status $message".trim(),
                    savedFile(),
                )
            }
        }
    }

    companion object {
        const val ACTION = "dev.endlesssea.app.UPDATE_INSTALL"

        private fun savedFile() = (UpdateDownloadState.state.value as? UpdateDl.Ready)?.file
    }
}
