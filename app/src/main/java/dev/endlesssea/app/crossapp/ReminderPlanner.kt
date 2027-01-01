package dev.endlesssea.app.crossapp

/**
 * §chantier K — rappels façon gestionnaire de tâches.
 * Vérifié dans la référence (`notifications/NotificationManager.kt`:
 * snooze avec options, `Preferences` heures calmes début/fin,
 * rappels répétés) — transposé aux sorties d'épisodes et aux
 * « à regarder plus tard » : rappeler sans harceler, reporter d'un
 * geste, silence la nuit, s'arrêter dès que c'est vu.
 *
 * Aucune notification par défaut : tout rappel naît d'un choix
 * explicite. Logique pure, non branchée ; l'appelant programme
 * l'alarme système et affiche.
 */

data class QuietHours(
    val enabled: Boolean = false,
    /** Minutes depuis minuit, heure locale. Peut traverser minuit. */
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 8 * 60,
) {
    init {
        require(startMinute in 0 until 24 * 60 && endMinute in 0 until 24 * 60)
    }

    fun contains(minuteOfDay: Int): Boolean {
        if (!enabled || startMinute == endMinute) return false
        return if (startMinute < endMinute) {
            minuteOfDay in startMinute until endMinute
        } else {
            minuteOfDay >= startMinute || minuteOfDay < endMinute
        }
    }

    /** Minutes à attendre depuis [minuteOfDay] pour sortir du silence. */
    fun minutesUntilEnd(minuteOfDay: Int): Int {
        if (!contains(minuteOfDay)) return 0
        return if (minuteOfDay < endMinute) endMinute - minuteOfDay
        else (24 * 60 - minuteOfDay) + endMinute
    }
}

enum class ReminderKind(val labelFr: String) {
    NEW_EPISODE("Nouvel épisode"),
    WATCH_LATER("À regarder plus tard"),
    DOWNLOAD_DONE("Téléchargement terminé"),
    CUSTOM("Rappel"),
}

data class WatchReminder(
    val id: String,
    val kind: ReminderKind,
    val titleId: String,
    val label: String,
    val fireAtMs: Long,
    /** Répéter tant que non vu, au plus [maxRepeats] fois. */
    val repeatUntilWatched: Boolean = false,
    val repeatEveryMs: Long = 24 * 3_600_000L,
    val repeatsDone: Int = 0,
    val maxRepeats: Int = 3,
    val done: Boolean = false,
)

object ReminderPlanner {
    /**
     * Prochaine échéance effective : repoussée hors des heures calmes.
     * [minuteOfDayAt] convertit un instant en minute locale (fuseau de
     * l'appelant) pour rester pur et testable.
     */
    fun effectiveFireAtMs(
        reminder: WatchReminder,
        quiet: QuietHours,
        minuteOfDayAt: (Long) -> Int,
    ): Long {
        if (reminder.done) return Long.MAX_VALUE
        val minute = minuteOfDayAt(reminder.fireAtMs)
        val waitMinutes = quiet.minutesUntilEnd(minute)
        return reminder.fireAtMs + waitMinutes * 60_000L
    }

    fun isDue(
        reminder: WatchReminder,
        nowMs: Long,
        quiet: QuietHours,
        minuteOfDayAt: (Long) -> Int,
    ): Boolean = !reminder.done && nowMs >= effectiveFireAtMs(reminder, quiet, minuteOfDayAt)

    /** Options de report présentées dans la notification. */
    fun snoozeOptionsFr(): List<Pair<String, Long>> = listOf(
        "Dans 1 heure" to 3_600_000L,
        "Ce soir" to 6 * 3_600_000L,
        "Demain" to 24 * 3_600_000L,
        "La semaine prochaine" to 7 * 24 * 3_600_000L,
    )

    fun snooze(reminder: WatchReminder, nowMs: Long, delayMs: Long): WatchReminder =
        reminder.copy(fireAtMs = nowMs + delayMs.coerceAtLeast(60_000L), done = false)

    /**
     * Après affichage : soit terminé, soit reprogrammé si « répéter
     * tant que non vu » et plafond non atteint. Vu = terminé, toujours.
     */
    fun afterShown(reminder: WatchReminder, nowMs: Long, watched: Boolean): WatchReminder {
        if (watched || !reminder.repeatUntilWatched ||
            reminder.repeatsDone >= reminder.maxRepeats
        ) {
            return reminder.copy(done = true)
        }
        return reminder.copy(
            fireAtMs = nowMs + reminder.repeatEveryMs,
            repeatsDone = reminder.repeatsDone + 1,
        )
    }

    /** Rappels à programmer maintenant, triés par échéance. */
    fun dueReminders(
        reminders: List<WatchReminder>,
        nowMs: Long,
        quiet: QuietHours,
        minuteOfDayAt: (Long) -> Int,
    ): List<WatchReminder> = reminders
        .filter { isDue(it, nowMs, quiet, minuteOfDayAt) }
        .sortedBy { effectiveFireAtMs(it, quiet, minuteOfDayAt) }

    /** Regroupe les rappels simultanés en une seule notification lisible. */
    fun groupLabelFr(due: List<WatchReminder>): String = when {
        due.isEmpty() -> ""
        due.size == 1 -> due.first().label
        else -> "${due.size} rappels : " + due.take(3).joinToString(", ") { it.label } +
            if (due.size > 3) "…" else ""
    }
}
