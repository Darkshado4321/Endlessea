package dev.endlesssea.app.airing

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.endlesssea.app.tracking.AiringSlot
import org.json.JSONArray
import org.json.JSONObject

/**
 * Alerte locale quand un épisode de la liste sort.
 * Android 8 (API 26) a les canaux de notification et setExactAndAllowWhileIdle.
 * SCHEDULE_EXACT_ALARM n'existe qu'à partir d'Android 12 ; en dessous l'alarme exacte est autorisée.
 */
object AiringAlerts {
    private const val PREFS = "airing_alerts"
    private const val KEY = "slots"
    private const val CHANNEL = "endlesssea_airing"
    private const val ACTION = "dev.endlesssea.app.AIRING"
    private const val MAX = 16

    fun schedule(context: Context, slots: List<AiringSlot>) {
        val now = System.currentTimeMillis() / 1000
        val upcoming = slots
            .filter { it.airingAtEpochSec in (now + 20)..(now + 8 * 24 * 3600) && it.title.isNotBlank() }
            .distinctBy { it.title.lowercase() to it.episode }
            .sortedBy { it.airingAtEpochSec }
            .take(MAX)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, encode(upcoming))
            .apply()
        arm(context, upcoming)
    }

    fun cancel(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        arm(context, emptyList())
    }

    fun reschedule(context: Context) {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        arm(context, decode(raw))
    }

    fun show(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title")?.takeIf { it.isNotBlank() } ?: return
        val episode = intent.getIntExtra("episode", 0)
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val text = if (episode > 0) "L'épisode $episode est sorti." else "Un nouvel épisode est sorti."
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, dev.endlesssea.app.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java)
                .notify((title.hashCode() xor episode).and(0x7fffffff), notification)
        }
    }

    private fun arm(context: Context, slots: List<AiringSlot>) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        for (index in 0 until MAX) alarm.cancel(pending(context, index, null))
        val exact = if (Build.VERSION.SDK_INT >= 31) alarm.canScheduleExactAlarms() else true
        slots.forEachIndexed { index, slot ->
            val whenMs = slot.airingAtEpochSec * 1000
            val pi = pending(context, index, slot)
            runCatching {
                if (exact) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pi)
                else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pi)
            }
        }
    }

    private fun pending(context: Context, index: Int, slot: AiringSlot?): PendingIntent {
        val intent = Intent(context, AiringReceiver::class.java).setAction(ACTION)
        if (slot != null) {
            intent.putExtra("title", slot.title)
            intent.putExtra("episode", slot.episode)
        }
        return PendingIntent.getBroadcast(
            context, 7_100 + index, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Sorties d'épisodes", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Préviens quand un épisode de ta liste sort."
            },
        )
    }

    private fun encode(slots: List<AiringSlot>): String {
        val array = JSONArray()
        slots.forEach { slot ->
            array.put(
                JSONObject()
                    .put("title", slot.title)
                    .put("episode", slot.episode)
                    .put("at", slot.airingAtEpochSec),
            )
        }
        return array.toString()
    }

    private fun decode(raw: String): List<AiringSlot> = runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title")
            val at = item.optLong("at")
            if (title.isBlank() || at <= 0L) return@mapNotNull null
            AiringSlot(mediaId = "alert:$index", title = title, posterUrl = null, episode = item.optInt("episode"), airingAtEpochSec = at, fromLibrary = true)
        }
    }.getOrDefault(emptyList())
}

class AiringReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) AiringAlerts.reschedule(context)
        else if (intent != null) AiringAlerts.show(context, intent)
    }
}
