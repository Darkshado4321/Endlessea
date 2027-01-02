package dev.endlesssea.app.sys15

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.endlesssea.app.max13g.NotificationPrivacy
import dev.endlesssea.app.max13g.NotificationPrivacyPolicy
import dev.endlesssea.app.max13g.ProfilePrivacyStore
import java.util.Calendar

/**
 * §tranche15-E — centre de notifications générales.
 *
 * Avant : une seule sorte de notification (sorties d'épisodes), titre
 * toujours affiché même quand le profil demandait « générique », aucun
 * horaire calme, aucun regroupement, clic vers l'accueil au lieu de la
 * fiche, et les autres événements (sauvegarde en échec, extensions mises
 * à jour) ne prévenaient jamais. Ici : politique pure testable +
 * magasin additif + affichage réel, consommée par les alertes de
 * sortie, la sauvegarde périodique et les mises à jour d'extensions.
 * Aucun envoi réseau, aucune télémétrie : tout est local.
 */
object NotificationPolicy {

    enum class Kind(val channelId: String, val channelName: String) {
        EPISODE("endlesssea_airing", "Sorties d'épisodes"),
        EXTENSIONS("endlesssea_extensions", "Extensions"),
        BACKUP("endlesssea_backup", "Sauvegarde"),
        SERVER("endlesssea_server", "Serveur personnel"),
    }

    data class Settings(
        /** Minutes depuis minuit, -1 = pas d'horaire calme. */
        val quietFromMinute: Int = -1,
        val quietUntilMinute: Int = -1,
        /** Rappel avant la sortie (minutes), 0 = à l'heure seulement. */
        val leadMinutes: Int = 0,
        /** Regrouper les sorties du même moment sous un résumé. */
        val groupEpisodes: Boolean = true,
        val notifyExtensions: Boolean = true,
        val notifyBackupFailure: Boolean = true,
    ) {
        fun sanitize(): Settings = copy(
            quietFromMinute = quietFromMinute.takeIf { it in 0..1439 } ?: -1,
            quietUntilMinute = quietUntilMinute.takeIf { it in 0..1439 } ?: -1,
            leadMinutes = leadMinutes.coerceIn(0, 24 * 60),
        )

        val quietEnabled: Boolean
            get() = quietFromMinute in 0..1439 && quietUntilMinute in 0..1439 &&
                quietFromMinute != quietUntilMinute
    }

    /** Horaire calme, plage pouvant traverser minuit (22 h → 7 h). */
    fun isQuiet(settings: Settings, minuteOfDay: Int): Boolean {
        if (!settings.quietEnabled) return false
        val m = ((minuteOfDay % 1440) + 1440) % 1440
        return if (settings.quietFromMinute < settings.quietUntilMinute) {
            m >= settings.quietFromMinute && m < settings.quietUntilMinute
        } else {
            m >= settings.quietFromMinute || m < settings.quietUntilMinute
        }
    }

    fun minuteOfDay(nowMs: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    /** Instants d'alerte pour une sortie : rappel éventuel + heure dite. */
    fun alertInstantsSec(airingAtSec: Long, leadMinutes: Int, nowSec: Long): List<Long> {
        val lead = leadMinutes.coerceIn(0, 24 * 60) * 60L
        return listOfNotNull(
            (airingAtSec - lead).takeIf { lead > 0 && it > nowSec },
            airingAtSec.takeIf { it > nowSec },
        ).distinct()
    }

    /** Titre sûr selon la vie privée du profil (jamais de titre en générique). */
    fun safeTitle(level: NotificationPrivacy, realTitle: String): String =
        NotificationPrivacyPolicy.titleFor(level, realTitle, "EndlessSea")

    fun shouldPost(level: NotificationPrivacy): Boolean =
        NotificationPrivacyPolicy.shouldPost(level)

    /** Résumé de groupe : compte seul, aucun titre (sûr en générique). */
    fun groupSummary(count: Int): String = when {
        count <= 1 -> "Un nouvel épisode est sorti."
        else -> "$count nouveaux épisodes sont sortis."
    }
}

/** Magasin additif des réglages de notification (aucune clé historique touchée). */
object NotificationSettingsStore {
    private const val FILE = "sys15_notifications"

    fun read(context: Context): NotificationPolicy.Settings {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return NotificationPolicy.Settings(
            quietFromMinute = p.getInt("quiet_from", -1),
            quietUntilMinute = p.getInt("quiet_until", -1),
            leadMinutes = p.getInt("lead_minutes", 0),
            groupEpisodes = p.getBoolean("group_episodes", true),
            notifyExtensions = p.getBoolean("notify_extensions", true),
            notifyBackupFailure = p.getBoolean("notify_backup_failure", true),
        ).sanitize()
    }

    fun write(context: Context, settings: NotificationPolicy.Settings) {
        val s = settings.sanitize()
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt("quiet_from", s.quietFromMinute)
            .putInt("quiet_until", s.quietUntilMinute)
            .putInt("lead_minutes", s.leadMinutes)
            .putBoolean("group_episodes", s.groupEpisodes)
            .putBoolean("notify_extensions", s.notifyExtensions)
            .putBoolean("notify_backup_failure", s.notifyBackupFailure)
            .apply()
    }
}

/** Affichage réel, partagé par les événements généraux (hors lecteur). */
object NotificationCenter {

    /** Profil actif lu dans le magasin historique (clé inchangée). */
    fun activeProfileId(context: Context): String =
        context.getSharedPreferences(dev.endlesssea.app.PrefsFiles.FILE, Context.MODE_PRIVATE)
            .getString("active_profile_id", "default") ?: "default"

    fun privacyLevel(context: Context, profileId: String): NotificationPrivacy =
        runCatching { ProfilePrivacyStore(context).privacy(profileId).notificationPrivacy }
            .getOrDefault(NotificationPrivacy.FULL)

    /**
     * Poste une notification générale. Retourne faux (rien affiché) si la
     * permission manque, si le profil demande le silence, ou si le type
     * est désactivé — jamais d'échec silencieux déguisé en succès.
     * En horaire calme : affichée sans son ni vibration.
     */
    fun post(
        context: Context,
        kind: NotificationPolicy.Kind,
        notificationId: Int,
        title: String,
        text: String,
        deepLink: String? = null,
        profileId: String? = null,
        groupKey: String? = null,
        groupSummaryText: String? = null,
    ): Boolean {
        val settings = NotificationSettingsStore.read(context)
        when (kind) {
            NotificationPolicy.Kind.EXTENSIONS ->
                if (!settings.notifyExtensions) return false
            NotificationPolicy.Kind.BACKUP ->
                if (!settings.notifyBackupFailure) return false
            else -> Unit
        }
        val level = privacyLevel(context, profileId ?: activeProfileId(context))
        if (!NotificationPolicy.shouldPost(level)) return false
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        ensureChannel(context, kind)
        val quiet = NotificationPolicy.isQuiet(
            settings, NotificationPolicy.minuteOfDay(System.currentTimeMillis()),
        )
        val intent = if (!deepLink.isNullOrBlank()) {
            Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).setPackage(context.packageName)
        } else {
            context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, kind.channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(NotificationPolicy.safeTitle(level, title))
            .setContentText(
                if (level == NotificationPrivacy.FULL) text
                else NotificationPolicy.groupSummary(1),
            )
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setSilent(quiet)
        if (groupKey != null && settings.groupEpisodes) builder.setGroup(groupKey)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return runCatching {
            manager.notify(notificationId, builder.build())
            if (groupKey != null && settings.groupEpisodes && groupSummaryText != null) {
                val summary = NotificationCompat.Builder(context, kind.channelId)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("EndlessSea")
                    .setContentText(groupSummaryText)
                    .setGroup(groupKey)
                    .setGroupSummary(true)
                    .setAutoCancel(true)
                    .setSilent(quiet)
                    .build()
                manager.notify(groupKey.hashCode().and(0x7fffffff), summary)
            }
            true
        }.getOrDefault(false)
    }

    fun ensureChannel(context: Context, kind: NotificationPolicy.Kind) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(kind.channelId) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                kind.channelId, kind.channelName,
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = when (kind) {
                    NotificationPolicy.Kind.EPISODE ->
                        "Préviens quand un épisode de ta liste sort."
                    NotificationPolicy.Kind.EXTENSIONS ->
                        "Extensions mises à jour ou en échec."
                    NotificationPolicy.Kind.BACKUP ->
                        "Sauvegarde automatique en échec."
                    NotificationPolicy.Kind.SERVER ->
                        "Serveur personnel : lecture et synchronisation."
                }
            },
        )
    }
}
