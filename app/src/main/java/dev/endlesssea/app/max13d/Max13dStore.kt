package dev.endlesssea.app.max13d

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * §max13d — réglages propres au chantier D, fichier de préférences dédié
 * (aucune clé existante touchée, données préservées). Tout est opt-in :
 * le maître est désactivé par défaut ; quota/garder-N/péremption à 0 =
 * désactivés. Aucun réseau, aucune télémétrie, aucun contenu par défaut.
 */
data class Max13dSettings(
    val enabled: Boolean = false,
    val quotaGb: Int = 0,
    val keepPerSeries: Int = 0,
    val staleDays: Int = 0,
    val pinnedIds: Set<String> = emptySet(),
    val journal: List<JournalEntry> = emptyList(),
)

class Max13dStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<Max13dSettings> = _settings

    private fun load(): Max13dSettings = Max13dSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        quotaGb = prefs.getInt(KEY_QUOTA_GB, 0).coerceIn(0, 500),
        keepPerSeries = prefs.getInt(KEY_KEEP, 0).coerceIn(0, 50),
        staleDays = prefs.getInt(KEY_STALE_DAYS, 0).coerceIn(0, 3650),
        pinnedIds = prefs.getStringSet(KEY_PINNED, emptySet()).orEmpty().toSet(),
        journal = DownloadJournalCodec.decode(prefs.getString(KEY_JOURNAL, null)),
    )

    private fun publish(next: Max13dSettings) {
        _settings.value = next
    }

    fun setEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        publish(_settings.value.copy(enabled = value))
    }

    fun setQuotaGb(value: Int) {
        val clean = value.coerceIn(0, 500)
        prefs.edit().putInt(KEY_QUOTA_GB, clean).apply()
        publish(_settings.value.copy(quotaGb = clean))
    }

    fun setKeepPerSeries(value: Int) {
        val clean = value.coerceIn(0, 50)
        prefs.edit().putInt(KEY_KEEP, clean).apply()
        publish(_settings.value.copy(keepPerSeries = clean))
    }

    fun setStaleDays(value: Int) {
        val clean = value.coerceIn(0, 3650)
        prefs.edit().putInt(KEY_STALE_DAYS, clean).apply()
        publish(_settings.value.copy(staleDays = clean))
    }

    fun setPinned(id: String, pinned: Boolean) {
        if (id.isBlank()) return
        val next = if (pinned) _settings.value.pinnedIds + id
        else _settings.value.pinnedIds - id
        prefs.edit().putStringSet(KEY_PINNED, next).apply()
        publish(_settings.value.copy(pinnedIds = next))
    }

    /** Journal : seulement quand le maître opt-in est actif. */
    fun record(action: String, title: String, atMs: Long = System.currentTimeMillis()) {
        if (!_settings.value.enabled) return
        val next = DownloadJournalCodec.append(
            _settings.value.journal,
            JournalEntry(atMs, action, title),
        )
        prefs.edit().putString(KEY_JOURNAL, DownloadJournalCodec.encode(next)).apply()
        publish(_settings.value.copy(journal = next))
    }

    fun clearJournal() {
        prefs.edit().remove(KEY_JOURNAL).apply()
        publish(_settings.value.copy(journal = emptyList()))
    }

    companion object {
        const val PREF_FILE = "max13d_downloads"

        /** Épinglés relus à chaque passe (pas d'instance périmée). */
        fun readPinnedIds(context: Context): Set<String> = runCatching {
            context.applicationContext
                .getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
                .getStringSet(KEY_PINNED, emptySet()).orEmpty().toSet()
        }.getOrDefault(emptySet())

        /** Quota actif en octets, 0 si maître éteint ou quota nul. */
        fun readQuotaBytes(context: Context): Long = runCatching {
            val prefs = context.applicationContext
                .getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_ENABLED, false)) 0L
            else prefs.getInt(KEY_QUOTA_GB, 0).coerceIn(0, 500)
                .toLong() * 1024L * 1024L * 1024L
        }.getOrDefault(0L)
        private const val KEY_ENABLED = "enabled"
        private const val KEY_QUOTA_GB = "quota_gb"
        private const val KEY_KEEP = "keep_per_series"
        private const val KEY_STALE_DAYS = "stale_days"
        private const val KEY_PINNED = "pinned_ids"
        private const val KEY_JOURNAL = "journal"
    }
}
