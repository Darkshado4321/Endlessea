package dev.endlesssea.app.ui.plus

import android.content.Context
import android.content.SharedPreferences

/**
 * Tranche 14-O — préférences des nouvelles surfaces.
 *
 * Fichier dédié : aucune clé existante n'est touchée, les réglages et
 * données actuels sont préservés. Tout est opt-in quand ça change
 * l'écran (fond rotatif, écransaver) et local (aucun envoi réseau).
 */
object PlusPrefs {
    private const val FILE = "plus14"
    private const val MAX_EPISODE_STATUSES = 2_000
    private const val MAX_SUBTITLE_PROFILES = 400

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ------------------------------------------------------ statut épisode

    fun episodeStatus(context: Context, mediaId: String?, episodeId: String): EpisodePersonalStatus =
        EpisodePersonalStatus.of(
            prefs(context).getString("ep_status:" + episodeStatusKey(mediaId, episodeId), null),
        )

    fun setEpisodeStatus(
        context: Context,
        mediaId: String?,
        episodeId: String,
        status: EpisodePersonalStatus,
    ) {
        val store = prefs(context)
        val key = "ep_status:" + episodeStatusKey(mediaId, episodeId)
        val editor = store.edit()
        if (status == EpisodePersonalStatus.NONE) {
            editor.remove(key)
        } else {
            editor.putString(key, status.id)
            // Borne dure : au-delà, les plus anciennes clés partent
            // (ordre d'insertion non garanti par SharedPreferences,
            // on borne donc le nombre, pas l'âge exact — dit ici).
            val keys = store.all.keys.filter { it.startsWith("ep_status:") }
            if (keys.size >= MAX_EPISODE_STATUSES) {
                keys.take(keys.size - MAX_EPISODE_STATUSES + 1).forEach { editor.remove(it) }
            }
        }
        editor.apply()
    }

    // ------------------------------------------------------------ rangées

    fun rowOptions(context: Context, rowKey: String): RowDisplayOptions =
        RowDisplayOptions.decode(prefs(context).getString("row_opt:$rowKey", null))

    fun setRowOptions(context: Context, rowKey: String, options: RowDisplayOptions) {
        prefs(context).edit().putString("row_opt:$rowKey", options.sanitized().encode()).apply()
    }

    fun allRowOptions(context: Context): Map<String, RowDisplayOptions> =
        prefs(context).all.entries
            .filter { it.key.startsWith("row_opt:") }
            .mapNotNull { (key, value) ->
                (value as? String)?.let { key.removePrefix("row_opt:") to RowDisplayOptions.decode(it) }
            }
            .toMap()

    // --------------------------------------------------- sliders découverte

    fun discoverySliders(context: Context): List<DiscoverySlider> =
        DiscoverySlider.decode(prefs(context).getString("discovery_sliders", null))

    fun setDiscoverySliders(context: Context, sliders: List<DiscoverySlider>) {
        prefs(context).edit()
            .putString("discovery_sliders", DiscoverySlider.encode(sliders))
            .apply()
    }

    // ---------------------------------------------------------- fiche rapide

    /** Fiche rapide au focus/survol (TV surtout). Activée par défaut : elle ne remplace jamais la fiche complète. */
    fun quickDetailsEnabled(context: Context): Boolean =
        prefs(context).getBoolean("quick_details", true)

    fun setQuickDetailsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("quick_details", enabled).apply()
    }

    // --------------------------------------------------------- fond rotatif

    /** Opt-in strict : affiches favorites locales en fond d'accueil. */
    fun rotatingBackgroundEnabled(context: Context): Boolean =
        prefs(context).getBoolean("rotating_bg", false)

    fun setRotatingBackgroundEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("rotating_bg", enabled).apply()
    }

    fun rotatingBackgroundIntervalMs(context: Context): Long =
        prefs(context).getLong("rotating_bg_interval_ms", 30_000L).coerceIn(10_000L, 600_000L)

    fun setRotatingBackgroundIntervalMs(context: Context, intervalMs: Long) {
        prefs(context).edit()
            .putLong("rotating_bg_interval_ms", intervalMs.coerceIn(10_000L, 600_000L))
            .apply()
    }

    // ------------------------------------------------------------ écransaver

    /** Opt-in strict, TV uniquement (vérifié par [screensaverDue]). */
    fun screensaverEnabled(context: Context): Boolean =
        prefs(context).getBoolean("screensaver", false)

    fun setScreensaverEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("screensaver", enabled).apply()
    }

    fun screensaverIdleMs(context: Context): Long =
        prefs(context).getLong("screensaver_idle_ms", 180_000L).coerceIn(60_000L, 1_800_000L)

    fun setScreensaverIdleMs(context: Context, idleMs: Long) {
        prefs(context).edit()
            .putLong("screensaver_idle_ms", idleMs.coerceIn(60_000L, 1_800_000L))
            .apply()
    }

    // ----------------------------------------------------------- thème fin

    fun themeEditor(context: Context): ThemeEditorSpec =
        ThemeEditorSpec.decode(prefs(context).getString("theme_editor", null))

    fun setThemeEditor(context: Context, spec: ThemeEditorSpec) {
        prefs(context).edit().putString("theme_editor", spec.sanitized().encode()).apply()
    }

    // -------------------------------------------------- profils sous-titres

    fun subtitleProfile(context: Context, mediaId: String): SubtitleSeriesProfile =
        SubtitleSeriesProfile.decode(
            prefs(context).getString("sub_profile:" + mediaId.trim(), null),
        )

    fun setSubtitleProfile(context: Context, mediaId: String, profile: SubtitleSeriesProfile) {
        val store = prefs(context)
        val key = "sub_profile:" + mediaId.trim()
        val editor = store.edit()
        if (profile.sanitized().isDefault) {
            editor.remove(key)
        } else {
            editor.putString(key, profile.sanitized().encode())
            val keys = store.all.keys.filter { it.startsWith("sub_profile:") }
            if (keys.size >= MAX_SUBTITLE_PROFILES) {
                keys.take(keys.size - MAX_SUBTITLE_PROFILES + 1).forEach { editor.remove(it) }
            }
        }
        editor.apply()
    }
}
