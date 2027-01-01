package dev.endlesssea.app.appwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * §p6-widgets (ES-046/219) — instantané local pour les widgets écran
 * d'accueil « Reprendre » et « Nouveaux épisodes ».
 *
 * Le widget ne lit pas la base : l'application publie un instantané borné
 * (profil actif, titres) quand la bibliothèque se recharge ou que le
 * profil change. **PIN respecté**: si le profil actif a un code, ou si
 * c'est un profil enfant, l'instantané ne contient aucun titre — le widget
 * affiche « Profil protégé » et ouvre l'application, qui demandera le code.
 * Mise à jour bornée : à la publication et toutes les 30 minutes au plus
 * (période déclarée), aucun travail réseau.
 */
object WidgetSnapshot {

    data class ResumeItem(
        val mediaId: String,
        val title: String,
        val detail: String,
        val progressPercent: Int,
    )

    data class NewEpisodeItem(
        val mediaId: String,
        val title: String,
        val unseenCount: Int,
    )

    data class Snapshot(
        val profileId: String,
        val profileName: String,
        val protectedProfile: Boolean,
        val resume: List<ResumeItem>,
        val newEpisodes: List<NewEpisodeItem>,
        val updatedAtMs: Long,
    ) {
        /** Titres visibles : aucun si le profil est protégé. */
        fun visibleResume(): List<ResumeItem> =
            if (protectedProfile) emptyList() else resume

        fun visibleNewEpisodes(): List<NewEpisodeItem> =
            if (protectedProfile) emptyList() else newEpisodes
    }

    private const val FILE = "es_widgets_p6"
    private const val KEY = "snapshot"
    private const val KEY_DOWNLOADS = "downloads_snapshot"
    const val MAX_ITEMS = 6

    fun publish(context: Context, snapshot: Snapshot) {
        val safe = snapshot.copy(
            resume = snapshot.resume.take(MAX_ITEMS),
            newEpisodes = snapshot.newEpisodes.take(MAX_ITEMS),
        )
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, encode(safe))
            .apply()
        requestUpdate(context)
    }

    /** Efface les titres (changement vers un profil protégé, par exemple). */
    fun publishProtected(context: Context, profileId: String, profileName: String) {
        publish(
            context,
            Snapshot(
                profileId = profileId,
                profileName = profileName,
                protectedProfile = true,
                resume = emptyList(),
                newEpisodes = emptyList(),
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    fun read(context: Context): Snapshot? {
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return null
        return decode(raw)
    }

    fun requestUpdate(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        listOf(
            ResumeWidgetProvider::class.java,
            NewEpisodesWidgetProvider::class.java,
            DownloadsWidgetProvider::class.java,
            ShortcutsWidgetProvider::class.java,
        )
            .forEach { provider ->
                val ids = manager.getAppWidgetIds(ComponentName(context, provider))
                if (ids.isNotEmpty()) {
                    val intent = android.content.Intent(
                        context,
                        provider,
                    ).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    context.sendBroadcast(intent)
                }
            }
    }

    fun encode(snapshot: Snapshot): String = JSONObject().apply {
        put("profileId", snapshot.profileId)
        put("profileName", snapshot.profileName)
        put("protected", snapshot.protectedProfile)
        put("updatedAtMs", snapshot.updatedAtMs)
        put(
            "resume",
            JSONArray().apply {
                // Défense en profondeur : un profil protégé ne sérialise
                // aucun titre, même si l'appelant en a fourni.
                if (!snapshot.protectedProfile) {
                    snapshot.resume.take(MAX_ITEMS).forEach { item ->
                        put(
                            JSONObject()
                                .put("mediaId", item.mediaId)
                                .put("title", item.title)
                                .put("detail", item.detail)
                                .put("progress", item.progressPercent),
                        )
                    }
                }
            },
        )
        put(
            "newEpisodes",
            JSONArray().apply {
                if (!snapshot.protectedProfile) {
                    snapshot.newEpisodes.take(MAX_ITEMS).forEach { item ->
                        put(
                            JSONObject()
                                .put("mediaId", item.mediaId)
                                .put("title", item.title)
                                .put("unseen", item.unseenCount),
                        )
                    }
                }
            },
        )
    }.toString()

    fun decode(raw: String): Snapshot? = runCatching {
        val root = JSONObject(raw)
        val protectedProfile = root.optBoolean("protected", false)
        fun resumeItems(): List<ResumeItem> {
            if (protectedProfile) return emptyList()
            val array = root.optJSONArray("resume") ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val title = o.optString("title").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                ResumeItem(
                    mediaId = o.optString("mediaId"),
                    title = title,
                    detail = o.optString("detail"),
                    progressPercent = o.optInt("progress", 0).coerceIn(0, 100),
                )
            }
        }
        fun newItems(): List<NewEpisodeItem> {
            if (protectedProfile) return emptyList()
            val array = root.optJSONArray("newEpisodes") ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val title = o.optString("title").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                NewEpisodeItem(
                    mediaId = o.optString("mediaId"),
                    title = title,
                    unseenCount = o.optInt("unseen", 0).coerceAtLeast(0),
                )
            }
        }
        Snapshot(
            profileId = root.optString("profileId"),
            profileName = root.optString("profileName"),
            protectedProfile = protectedProfile,
            resume = resumeItems(),
            newEpisodes = newItems(),
            updatedAtMs = root.optLong("updatedAtMs", 0L),
        )
    }.getOrNull()

    // ------------------------------------------------ §widget-téléchargements (ES-046/219)

    data class DownloadItem(
        val mediaId: String,
        val title: String,
        val status: String,
        val progressPercent: Int,
    )

    /**
     * Instantané du widget Téléchargements : compteurs du profil actif et
     * premières tâches non terminées. Même règle PIN/enfant que les autres
     * widgets : profil protégé = aucun titre sérialisé, compteurs seuls
     * remis à zéro aussi (ils révéleraient l'activité du profil).
     */
    data class DownloadsSnapshot(
        val profileId: String,
        val profileName: String,
        val protectedProfile: Boolean,
        val activeCount: Int,
        val queuedCount: Int,
        val pausedCount: Int,
        val completedCount: Int,
        val items: List<DownloadItem>,
        val updatedAtMs: Long,
    ) {
        fun visibleItems(): List<DownloadItem> =
            if (protectedProfile) emptyList() else items
    }

    fun publishDownloads(context: Context, snapshot: DownloadsSnapshot) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DOWNLOADS, encodeDownloads(snapshot))
            .apply()
        requestUpdate(context)
    }

    fun readDownloads(context: Context): DownloadsSnapshot? {
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_DOWNLOADS, null) ?: return null
        return decodeDownloads(raw)
    }

    fun encodeDownloads(snapshot: DownloadsSnapshot): String = JSONObject().apply {
        put("profileId", snapshot.profileId)
        put("profileName", snapshot.profileName)
        put("protected", snapshot.protectedProfile)
        put("updatedAtMs", snapshot.updatedAtMs)
        // Défense en profondeur, comme l'instantané principal.
        put("active", if (snapshot.protectedProfile) 0 else snapshot.activeCount)
        put("queued", if (snapshot.protectedProfile) 0 else snapshot.queuedCount)
        put("paused", if (snapshot.protectedProfile) 0 else snapshot.pausedCount)
        put("completed", if (snapshot.protectedProfile) 0 else snapshot.completedCount)
        put(
            "items",
            JSONArray().apply {
                if (!snapshot.protectedProfile) {
                    snapshot.items.take(MAX_ITEMS).forEach { item ->
                        put(
                            JSONObject()
                                .put("mediaId", item.mediaId)
                                .put("title", item.title)
                                .put("status", item.status)
                                .put("progress", item.progressPercent.coerceIn(0, 100)),
                        )
                    }
                }
            },
        )
    }.toString()

    fun decodeDownloads(raw: String): DownloadsSnapshot? = runCatching {
        val root = JSONObject(raw)
        val protectedProfile = root.optBoolean("protected", false)
        val array = root.optJSONArray("items")
        val items = if (protectedProfile || array == null) {
            emptyList()
        } else {
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val title = o.optString("title").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                DownloadItem(
                    mediaId = o.optString("mediaId"),
                    title = title,
                    status = o.optString("status"),
                    progressPercent = o.optInt("progress", 0).coerceIn(0, 100),
                )
            }
        }
        DownloadsSnapshot(
            profileId = root.optString("profileId"),
            profileName = root.optString("profileName"),
            protectedProfile = protectedProfile,
            activeCount = if (protectedProfile) 0 else root.optInt("active", 0),
            queuedCount = if (protectedProfile) 0 else root.optInt("queued", 0),
            pausedCount = if (protectedProfile) 0 else root.optInt("paused", 0),
            completedCount = if (protectedProfile) 0 else root.optInt("completed", 0),
            items = items,
            updatedAtMs = root.optLong("updatedAtMs", 0L),
        )
    }.getOrNull()
}
