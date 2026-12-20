package dev.endlesssea.app.captcha

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.endlesssea.extensions.api.captcha.CaptchaContract
import dev.endlesssea.extensions.api.error.SourceException
import org.json.JSONObject

/**
 * §captcha — prévient d'un défi **sans** voler le premier plan.
 *
 * Réglages repris de Kotatsu, chacun pour une raison précise :
 *  - `IMPORTANCE_LOW` : pas de son, pas de vibration. Un défi anti-bot
 *    n'est pas un événement qui mérite de faire sonner le téléphone.
 *  - `setOnlyAlertOnce` : une source qui échoue en boucle ne doit pas
 *    produire une notification par tentative.
 *  - visibilité réduite sur l'écran verrouillé, et masquée pour les
 *    sources adultes.
 *  - toucher la notification ouvre la page de vérification — c'est le
 *    chemin de retour, l'utilisateur garde la main.
 */
object CaptchaNotifier {

    const val CHANNEL = "captcha"
    private const val NOTIFICATION_ID = 0x0CAF

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Vérifications anti-robot", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                description = "Signale qu'une source demande une vérification"
            },
        )
    }

    fun notify(context: Context, challenge: SourceException.CaptchaRequired, sourceIsNsfw: Boolean = false) {
        ensureChannel(context)
        val host = runCatching { java.net.URI(challenge.pageUrl).host }.getOrNull()

        val intent = Intent().apply {
            setClassName("dev.endlesssea.app", "dev.endlesssea.extensions.loader.captcha.CaptchaActivity")
            putExtra(CaptchaContract.EXTRA_PAGE_URL, challenge.pageUrl)
            putExtra(CaptchaContract.EXTRA_HEADERS_JSON, JSONObject(challenge.headers).toString())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pending = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Vérification demandée")
            .setContentText(CaptchaPolicy.notificationText(host, sourceIsNsfw))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setVisibility(CaptchaPolicy.lockScreenVisibility(sourceIsNsfw))
            .setContentIntent(pending)
            .build()

        runCatching {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            }
        }
    }
}
