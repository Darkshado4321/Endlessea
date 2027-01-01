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
    private const val GROUP = "endlesssea_episodes"
    private const val MAX = 16
    /** Alarmes : rappel + heure dite par créneau. */
    private const val MAX_ALARMS = MAX * 2
    private const val ACTION_SNOOZE = "dev.endlesssea.app.AIRING_SNOOZE"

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
        // Tranche 15 F : niveau de confidentialité des notifications du
        // profil actif (silencieux = rien, générique = aucun titre).
        val profileId = context.getSharedPreferences(dev.endlesssea.app.PrefsFiles.FILE, Context.MODE_PRIVATE)
            .getString("active_profile_id", "default") ?: "default"
        val privacyLevel = dev.endlesssea.app.max13g.PrivacyGate
            .notificationPrivacy(context, profileId)
        if (!dev.endlesssea.app.max13g.NotificationPrivacyPolicy.shouldPost(privacyLevel)) return
        val safeTitle = dev.endlesssea.app.max13g.NotificationPrivacyPolicy
            .titleFor(privacyLevel, title, "Nouvel épisode")
        val mediaId = intent.getStringExtra("mediaId").orEmpty()
        val leadMinutes = intent.getIntExtra("leadMinutes", 0)
        val text = when {
            privacyLevel != dev.endlesssea.app.max13g.NotificationPrivacy.FULL ->
                "Un nouvel épisode de votre liste est sorti."
            leadMinutes > 0 && episode > 0 ->
                "L'épisode $episode sort dans $leadMinutes min."
            leadMinutes > 0 -> "Un nouvel épisode sort dans $leadMinutes min."
            episode > 0 -> "L'épisode $episode est sorti."
            else -> "Un nouvel épisode est sorti."
        }
        // §tranche15-E : clic vers la fiche (avant : accueil), horaire
        // calme silencieux, regroupement, report d'une heure.
        val settings = dev.endlesssea.app.sys15.NotificationSettingsStore.read(context)
        val quiet = dev.endlesssea.app.sys15.NotificationPolicy.isQuiet(
            settings,
            dev.endlesssea.app.sys15.NotificationPolicy
                .minuteOfDay(System.currentTimeMillis()),
        )
        val openIntent = if (mediaId.isNotBlank() && !mediaId.startsWith("alert:")) {
            Intent(
                Intent.ACTION_VIEW,
                android.net.Uri.parse(
                    "endlesssea://media/" + android.net.Uri.encode(mediaId),
                ),
            ).setPackage(context.packageName)
        } else {
            Intent(context, dev.endlesssea.app.MainActivity::class.java)
        }
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val open = PendingIntent.getActivity(
            context, mediaId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snoozeIntent = Intent(context, AiringReceiver::class.java)
            .setAction(ACTION_SNOOZE)
            .putExtra("title", title)
            .putExtra("episode", episode)
            .putExtra("mediaId", mediaId)
        val snooze = PendingIntent.getBroadcast(
            context, 7_900 + (title.hashCode() and 0x3f), snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(safeTitle)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setSilent(quiet)
            .addAction(android.R.drawable.ic_lock_idle_alarm, "Dans 1 h", snooze)
        if (settings.groupEpisodes) builder.setGroup(GROUP)
        val notification = builder.build()
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.notify((title.hashCode() xor episode).and(0x7fffffff), notification)
            if (settings.groupEpisodes) {
                manager.notify(
                    GROUP.hashCode().and(0x7fffffff),
                    NotificationCompat.Builder(context, CHANNEL)
                        .setSmallIcon(android.R.drawable.ic_media_play)
                        .setContentTitle("EndlessSea")
                        .setContentText(
                            dev.endlesssea.app.sys15.NotificationPolicy.groupSummary(2),
                        )
                        .setGroup(GROUP)
                        .setGroupSummary(true)
                        .setAutoCancel(true)
                        .setSilent(quiet)
                        .build(),
                )
            }
        }
    }

    /** Report d'une heure depuis l'action de la notification. */
    fun snooze(context: Context, intent: Intent) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val slot = AiringSlot(
            mediaId = intent.getStringExtra("mediaId").orEmpty(),
            title = intent.getStringExtra("title").orEmpty(),
            posterUrl = null,
            episode = intent.getIntExtra("episode", 0),
            airingAtEpochSec = System.currentTimeMillis() / 1000 + 3600,
            fromLibrary = true,
        )
        if (slot.title.isBlank()) return
        val exact = if (Build.VERSION.SDK_INT >= 31) alarm.canScheduleExactAlarms() else true
        val pi = pending(context, MAX_ALARMS, slot, leadMinutes = 0)
        runCatching {
            if (exact) {
                alarm.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, slot.airingAtEpochSec * 1000, pi,
                )
            } else {
                alarm.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, slot.airingAtEpochSec * 1000, pi,
                )
            }
        }
        context.getSystemService(NotificationManager::class.java)
            ?.cancel((slot.title.hashCode() xor slot.episode).and(0x7fffffff))
    }

    private fun arm(context: Context, slots: List<AiringSlot>) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        for (index in 0..MAX_ALARMS) alarm.cancel(pending(context, index, null, 0))
        val exact = if (Build.VERSION.SDK_INT >= 31) alarm.canScheduleExactAlarms() else true
        val settings = dev.endlesssea.app.sys15.NotificationSettingsStore.read(context)
        val nowSec = System.currentTimeMillis() / 1000
        slots.forEachIndexed { index, slot ->
            val instants = dev.endlesssea.app.sys15.NotificationPolicy
                .alertInstantsSec(slot.airingAtEpochSec, settings.leadMinutes, nowSec)
            instants.forEachIndexed { sub, atSec ->
                val lead = if (atSec < slot.airingAtEpochSec) settings.leadMinutes else 0
                val pi = pending(context, index * 2 + sub, slot, lead)
                runCatching {
                    if (exact) {
                        alarm.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, atSec * 1000, pi,
                        )
                    } else {
                        alarm.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, atSec * 1000, pi,
                        )
                    }
                }
            }
        }
    }

    private fun pending(
        context: Context,
        index: Int,
        slot: AiringSlot?,
        leadMinutes: Int,
    ): PendingIntent {
        val intent = Intent(context, AiringReceiver::class.java).setAction(ACTION)
        if (slot != null) {
            intent.putExtra("title", slot.title)
            intent.putExtra("episode", slot.episode)
            intent.putExtra("mediaId", slot.mediaId)
            intent.putExtra("leadMinutes", leadMinutes)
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
                    .put("at", slot.airingAtEpochSec)
                    .put("mediaId", slot.mediaId),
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
            AiringSlot(mediaId = item.optString("mediaId").ifBlank { "alert:$index" }, title = title, posterUrl = null, episode = item.optInt("episode"), airingAtEpochSec = at, fromLibrary = true)
        }
    }.getOrDefault(emptyList())
}

class AiringReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when {
            intent?.action == Intent.ACTION_BOOT_COMPLETED ->
                AiringAlerts.reschedule(context)
            intent?.action == "dev.endlesssea.app.AIRING_SNOOZE" ->
                AiringAlerts.snooze(context, intent)
            intent != null -> AiringAlerts.show(context, intent)
        }
    }
}
