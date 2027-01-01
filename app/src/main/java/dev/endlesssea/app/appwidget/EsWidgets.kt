package dev.endlesssea.app.appwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import dev.endlesssea.app.R

/**
 * §p6-widgets (ES-046) + §tranche15-E — widgets écran d'accueil en
 * RemoteViews framework (aucune bibliothèque ajoutée) : Reprendre,
 * Nouveaux épisodes, Téléchargements, Raccourcis.
 *
 * Ils affichent l'instantané publié par l'application
 * ([WidgetSnapshot]) : profil actif suivi, aucun titre si le profil
 * est protégé par PIN ou enfant. Chaque ligne est cliquable vers sa
 * fiche (avant : tout le widget ouvrait le premier titre), le nombre
 * de lignes suit la hauteur réelle, le thème et la fraîcheur se
 * règlent dans les Paramètres ([WidgetPrefs]).
 */
abstract class EsWidgetProvider : AppWidgetProvider() {

    protected abstract val titleRes: Int
    protected abstract fun lines(snapshot: WidgetSnapshot.Snapshot?): List<Pair<String, String?>>

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val snapshot = WidgetSnapshot.read(context)
        appWidgetIds.forEach { widgetId ->
            val options = appWidgetManager.getAppWidgetOptions(widgetId)
            val heightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
            appWidgetManager.updateAppWidget(
                widgetId,
                buildViews(context, snapshot, heightDp),
            )
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    private fun buildViews(
        context: Context,
        snapshot: WidgetSnapshot.Snapshot?,
        heightDp: Int,
    ): RemoteViews {
        val prefs = WidgetPrefs.read(context)
        val views = RemoteViews(context.packageName, R.layout.widget_es_list)
        applyWidgetTheme(views, prefs)
        views.setTextViewText(R.id.widget_title, context.getString(titleRes))
        val profileLabel = when {
            snapshot == null -> "Ouvrez EndlessSea pour alimenter le widget"
            snapshot.protectedProfile -> "Profil protégé : ouvrez l'application"
            snapshot.profileName.isNotBlank() -> snapshot.profileName
            else -> ""
        }
        views.setTextViewText(R.id.widget_profile, profileLabel)
        val maxRows = WidgetPrefs.rowsForHeight(heightDp, prefs.maxRows)
        val rows = lines(snapshot).take(maxRows)
        WIDGET_ROW_IDS.forEachIndexed { index, rowId ->
            val row = rows.getOrNull(index)
            views.setTextViewText(rowId, row?.first ?: "")
            views.setViewVisibility(rowId, if (row == null) View.GONE else View.VISIBLE)
            if (row != null) {
                // Chaque ligne ouvre SA fiche.
                views.setOnClickPendingIntent(
                    rowId,
                    openIntent(context, row.second, requestCode = rowId),
                )
            }
        }
        if (rows.isEmpty() && snapshot != null && !snapshot.protectedProfile) {
            views.setTextViewText(R.id.widget_row_1, "Rien pour le moment")
            views.setViewVisibility(R.id.widget_row_1, View.VISIBLE)
        }
        val stale = if (prefs.showUpdatedAt && snapshot != null) {
            WidgetPrefs.staleLabel(snapshot.updatedAtMs, System.currentTimeMillis())
        } else {
            ""
        }
        views.setTextViewText(R.id.widget_updated, stale)
        views.setViewVisibility(
            R.id.widget_updated,
            if (stale.isBlank()) View.GONE else View.VISIBLE,
        )
        views.setOnClickPendingIntent(
            R.id.widget_title,
            openIntent(context, null, requestCode = 0x711E),
        )
        return views
    }
}

class ResumeWidgetProvider : EsWidgetProvider() {
    override val titleRes: Int = R.string.widget_resume_title

    override fun lines(
        snapshot: WidgetSnapshot.Snapshot?,
    ): List<Pair<String, String?>> =
        snapshot?.visibleResume().orEmpty().map { item ->
            val detail = listOf(item.detail, "${item.progressPercent} %")
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            ("▸ ${item.title}" + if (detail.isNotBlank()) " — $detail" else "") to item.mediaId
        }
}

class NewEpisodesWidgetProvider : EsWidgetProvider() {
    override val titleRes: Int = R.string.widget_new_episodes_title

    override fun lines(
        snapshot: WidgetSnapshot.Snapshot?,
    ): List<Pair<String, String?>> =
        snapshot?.visibleNewEpisodes().orEmpty().map { item ->
            "▸ ${item.title} — ${item.unseenCount} non vu(s)" to item.mediaId
        }
}

/**
 * §widget-téléchargements (ES-046/219) : compteurs + premières tâches du
 * profil actif, PIN respecté (voir [WidgetSnapshot.DownloadsSnapshot]).
 * Clic = deep link `endlesssea://downloads` (ES-044).
 */
class DownloadsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val snapshot = WidgetSnapshot.readDownloads(context)
        val prefs = WidgetPrefs.read(context)
        appWidgetIds.forEach { widgetId ->
            val options = appWidgetManager.getAppWidgetOptions(widgetId)
            val heightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
            val views = RemoteViews(context.packageName, R.layout.widget_es_list)
            applyWidgetTheme(views, prefs)
            views.setTextViewText(
                R.id.widget_title,
                context.getString(R.string.widget_downloads_title),
            )
            views.setTextViewText(
                R.id.widget_profile,
                when {
                    snapshot == null -> "Ouvrez EndlessSea pour alimenter le widget"
                    snapshot.protectedProfile -> "Profil protégé : ouvrez l'application"
                    snapshot.profileName.isNotBlank() -> snapshot.profileName
                    else -> ""
                },
            )
            val rows = downloadWidgetLines(snapshot)
                .take(WidgetPrefs.rowsForHeight(heightDp, prefs.maxRows))
            WIDGET_ROW_IDS.forEachIndexed { index, rowId ->
                val row = rows.getOrNull(index)
                views.setTextViewText(rowId, row ?: "")
                views.setViewVisibility(rowId, if (row == null) View.GONE else View.VISIBLE)
            }
            val stale = if (prefs.showUpdatedAt && snapshot != null) {
                WidgetPrefs.staleLabel(snapshot.updatedAtMs, System.currentTimeMillis())
            } else {
                ""
            }
            views.setTextViewText(R.id.widget_updated, stale)
            views.setViewVisibility(
                R.id.widget_updated,
                if (stale.isBlank()) View.GONE else View.VISIBLE,
            )
            views.setOnClickPendingIntent(
                R.id.widget_root,
                deepLinkIntent(context, "endlesssea://downloads", 0xD10AD),
            )
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }
}

/**
 * §tranche15-E — widget Raccourcis : Recherche, Bibliothèque,
 * Calendrier, Téléchargements. Aucune donnée, aucun titre : sûr même
 * avec un profil protégé. Idée des widgets de recherche/calendrier des
 * applications de suivi de référence, reconstruite en RemoteViews.
 */
class ShortcutsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val prefs = WidgetPrefs.read(context)
        appWidgetIds.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_es_list)
            applyWidgetTheme(views, prefs)
            views.setTextViewText(
                R.id.widget_title,
                context.getString(R.string.widget_shortcuts_title),
            )
            views.setTextViewText(R.id.widget_profile, "")
            val shortcuts = listOf(
                "⌕  Recherche" to "endlesssea://search",
                "▤  Bibliothèque" to "endlesssea://library",
                "▦  Calendrier" to "endlesssea://agenda",
                "↓  Téléchargements" to "endlesssea://downloads",
            )
            WIDGET_ROW_IDS.forEachIndexed { index, rowId ->
                val shortcut = shortcuts.getOrNull(index)
                views.setTextViewText(rowId, shortcut?.first ?: "")
                views.setViewVisibility(
                    rowId,
                    if (shortcut == null) View.GONE else View.VISIBLE,
                )
                if (shortcut != null) {
                    views.setOnClickPendingIntent(
                        rowId,
                        deepLinkIntent(context, shortcut.second, rowId),
                    )
                }
            }
            views.setViewVisibility(R.id.widget_updated, View.GONE)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}

private val WIDGET_ROW_IDS = listOf(
    R.id.widget_row_1,
    R.id.widget_row_2,
    R.id.widget_row_3,
    R.id.widget_row_4,
    R.id.widget_row_5,
    R.id.widget_row_6,
)

private fun applyWidgetTheme(views: RemoteViews, prefs: WidgetPrefs.Settings) {
    val (background, titleColor, secondaryColor) = WidgetPrefs.colors(prefs.theme)
    views.setInt(R.id.widget_root, "setBackgroundColor", background)
    views.setTextColor(R.id.widget_title, titleColor)
    views.setTextColor(R.id.widget_profile, secondaryColor)
    views.setTextColor(R.id.widget_updated, secondaryColor)
    WIDGET_ROW_IDS.forEach { views.setTextColor(it, titleColor) }
}

private fun openIntent(context: Context, mediaId: String?, requestCode: Int): PendingIntent {
    val intent = if (!mediaId.isNullOrBlank()) {
        Intent(
            Intent.ACTION_VIEW,
            Uri.parse("endlesssea://media/" + Uri.encode(mediaId)),
        ).setPackage(context.packageName)
    } else {
        context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName)
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

private fun deepLinkIntent(context: Context, uri: String, requestCode: Int): PendingIntent {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
        .setPackage(context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Lignes du widget Téléchargements (pur, testable). */
fun downloadWidgetLines(
    snapshot: WidgetSnapshot.DownloadsSnapshot?,
): List<String> {
    if (snapshot == null || snapshot.protectedProfile) return emptyList()
    val counters = listOfNotNull(
        snapshot.activeCount.takeIf { it > 0 }?.let { "$it en cours" },
        snapshot.queuedCount.takeIf { it > 0 }?.let { "$it en file" },
        snapshot.pausedCount.takeIf { it > 0 }?.let { "$it en pause" },
        snapshot.completedCount.takeIf { it > 0 }?.let { "$it terminé(s)" },
    ).joinToString(" · ")
    val items = snapshot.visibleItems().map { item ->
        val detail = when (item.status) {
            "DOWNLOADING", "PROBING" -> "${item.progressPercent} %"
            "QUEUED" -> "en file"
            "PAUSED" -> "en pause"
            "FAILED" -> "échec"
            else -> item.status.lowercase()
        }
        "▸ ${item.title} — $detail"
    }
    return listOfNotNull(counters.takeIf { it.isNotBlank() }) + items
}
