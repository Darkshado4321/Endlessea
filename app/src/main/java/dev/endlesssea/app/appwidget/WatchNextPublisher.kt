package dev.endlesssea.app.appwidget

import android.content.ContentValues
import android.content.Context
import android.media.tv.TvContract
import android.net.Uri
import android.os.Build

/**
 * §p6-widgets (ES-207) — chaîne Watch Next du lanceur Android TV, en
 * opt-in explicite seulement.
 *
 * Publication bornée (10 entrées « reprendre » du profil actif) via le
 * fournisseur TV du système, deep link existant `endlesssea://media/…`.
 * Profil protégé par PIN ou enfant : rien n'est publié et nos entrées
 * sont retirées. Tout échec (fournisseur absent sur mobile, permission
 * refusée par le lanceur) est silencieux et sans effet : Watch Next est
 * un confort TV, jamais un prérequis.
 *
 * Non vérifiable sur cette machine (pas d'appareil TV) : le comportement
 * exact du lanceur reste à valider sur matériel.
 */
object WatchNextPublisher {

    private const val FILE = "es_widgets_p6"
    private const val KEY_ENABLED = "watch_next_enabled"
    private const val MAX_ENTRIES = 10

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) clear(context)
    }

    /**
     * Publie les entrées « reprendre ». Rend le nombre publié, 0 si opt-in
     * absent, profil protégé, ou fournisseur indisponible.
     */
    fun publish(context: Context, snapshot: WidgetSnapshot.Snapshot): Int {
        if (!isEnabled(context)) return 0
        if (snapshot.protectedProfile) {
            clear(context)
            return 0
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return 0
        return runCatching {
            clear(context)
            var published = 0
            snapshot.visibleResume().take(MAX_ENTRIES).forEach { item ->
                if (item.mediaId.isBlank()) return@forEach
                val values = ContentValues().apply {
                    put(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
                    put(TvContract.WatchNextPrograms.COLUMN_TITLE, item.title)
                    put(TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE, item.detail)
                    put(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, item.progressPercent * 1000)
                    put(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS, 100_000)
                    put(
                        TvContract.WatchNextPrograms.COLUMN_INTENT_URI,
                        "endlesssea://media/" + Uri.encode(item.mediaId),
                    )
                    put(TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID, item.mediaId)
                }
                val uri = context.contentResolver.insert(
                    TvContract.WatchNextPrograms.CONTENT_URI,
                    values,
                )
                if (uri != null) published++
            }
            published
        }.getOrDefault(0)
    }

    /** Retire nos entrées Watch Next (opt-out, profil protégé). */
    fun clear(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            context.contentResolver.delete(
                TvContract.WatchNextPrograms.CONTENT_URI,
                null,
                null,
            )
        }
    }
}
