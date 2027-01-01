package dev.endlesssea.app.tracking

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * §p6-suivi (ES-131/132, ES-232) — synchronisation bidirectionnelle des
 * trackers existants, conflits présentés, file de mutations hors ligne.
 *
 * Principe : **jamais d'écrasement silencieux**. Pour décider, on compare
 * trois états : local, distant, et le dernier état synchronisé connu
 * (base, mémorisée à chaque push/pull réussi). Si les deux côtés ont
 * divergé de la base de façons différentes, c'est un conflit : il est
 * enregistré et présenté à l'utilisateur (écran Comptes & suivi), la
 * progression locale reste en attente et rien n'est poussé ni adopté.
 * Sans base connue (lien antérieur à cette tranche) et mutation locale en
 * attente, tout écart distant est aussi un conflit — on ne devine pas.
 * Sans mutation locale en attente, le distant fait foi (pull) et devient
 * la base.
 *
 * La file de mutations conserve chaque intention locale (coalescée par
 * fiche : seule la dernière compte, les précédentes sont comptées), avec
 * tentatives et prochain essai en recul exponentiel borné. Elle survit au
 * redémarrage (magasin dédié) et se rejoue à l'ouverture de l'écran, sur
 * demande, et au retour du réseau (voir TrackersViewModel).
 */
object TrackerSyncLogic {

    data class State(val progress: Int, val status: String) {
        fun normalized(): State = copy(
            progress = progress.coerceAtLeast(0),
            status = status.trim().uppercase().ifBlank { "PLANNING" },
        )
    }

    sealed interface Decision {
        /** Local et distant concordent : base à jour, rien à faire. */
        data object InSync : Decision

        /** Seul le local a divergé : pousser. */
        data object Push : Decision

        /** Seul le distant a divergé : adopter. */
        data object Pull : Decision

        /** Les deux ont divergé différemment : présenter, ne rien écraser. */
        data object Conflict : Decision
    }

    fun decide(
        local: State,
        remote: State?,
        baseline: State?,
        localPending: Boolean,
    ): Decision {
        val l = local.normalized()
        val r = remote?.normalized()
        if (r == null) {
            // Pas d'entrée distante : pousser crée/écrit l'entrée.
            return if (localPending) Decision.Push else Decision.InSync
        }
        if (l == r) return Decision.InSync
        val base = baseline?.normalized()
        if (base == null) {
            return if (localPending) Decision.Conflict else Decision.Pull
        }
        val localDiverged = l != base
        val remoteDiverged = r != base
        return when {
            localDiverged && remoteDiverged -> Decision.Conflict
            localDiverged -> Decision.Push
            remoteDiverged -> Decision.Pull
            else -> Decision.InSync // l != r mais aucun ne diverge : impossible, base = l = r
        }
    }

    /** Recul exponentiel borné entre tentatives (30 s → 30 min max). */
    fun retryDelayMs(attempts: Int): Long {
        val shift = attempts.coerceIn(0, 6)
        return (30_000L shl shift).coerceAtMost(30L * 60_000L)
    }
}

/** Une mutation locale en attente de synchronisation. */
data class TrackerMutation(
    val mediaId: String,
    val service: String,
    val remoteId: String,
    val title: String,
    val progress: Int,
    val status: String,
    val queuedAtMs: Long,
    val attempts: Int = 0,
    val nextRetryAtMs: Long = 0L,
    /** Mutations antérieures absorbées par coalescence pour cette fiche. */
    val coalesced: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("mediaId", mediaId)
        .put("service", service)
        .put("remoteId", remoteId)
        .put("title", title)
        .put("progress", progress)
        .put("status", status)
        .put("queuedAtMs", queuedAtMs)
        .put("attempts", attempts)
        .put("nextRetryAtMs", nextRetryAtMs)
        .put("coalesced", coalesced)

    companion object {
        fun fromJson(o: JSONObject): TrackerMutation? {
            val mediaId = o.optString("mediaId").takeIf { it.isNotBlank() } ?: return null
            val service = o.optString("service").takeIf { it.isNotBlank() } ?: return null
            val remoteId = o.optString("remoteId").takeIf { it.isNotBlank() } ?: return null
            return TrackerMutation(
                mediaId = mediaId,
                service = service,
                remoteId = remoteId,
                title = o.optString("title", ""),
                progress = o.optInt("progress", 0).coerceAtLeast(0),
                status = o.optString("status", "PLANNING"),
                queuedAtMs = o.optLong("queuedAtMs", 0L),
                attempts = o.optInt("attempts", 0).coerceAtLeast(0),
                nextRetryAtMs = o.optLong("nextRetryAtMs", 0L),
                coalesced = o.optInt("coalesced", 0).coerceAtLeast(0),
            )
        }
    }
}

/** Logique pure de la file : coalescence, échéances, ordre de rejeu. */
object TrackerMutationQueueLogic {

    /** Ajoute ou remplace la mutation de la fiche (la dernière intention gagne). */
    fun enqueue(
        queue: List<TrackerMutation>,
        mutation: TrackerMutation,
    ): List<TrackerMutation> {
        val existing = queue.firstOrNull { it.mediaId == mutation.mediaId }
        val merged = if (existing == null) {
            mutation
        } else {
            mutation.copy(
                queuedAtMs = existing.queuedAtMs,
                attempts = 0,
                nextRetryAtMs = 0L,
                coalesced = existing.coalesced + 1,
            )
        }
        return queue.filterNot { it.mediaId == mutation.mediaId } + merged
    }

    fun remove(queue: List<TrackerMutation>, mediaId: String): List<TrackerMutation> =
        queue.filterNot { it.mediaId == mediaId }

    /** Échec : tentative comptée, prochain essai repoussé (borné). */
    fun recordFailure(
        queue: List<TrackerMutation>,
        mediaId: String,
        nowMs: Long,
    ): List<TrackerMutation> = queue.map { mutation ->
        if (mutation.mediaId != mediaId) {
            mutation
        } else {
            val attempts = mutation.attempts + 1
            mutation.copy(
                attempts = attempts,
                nextRetryAtMs = nowMs + TrackerSyncLogic.retryDelayMs(attempts),
            )
        }
    }

    /** Mutations dues, plus anciennes d'abord. */
    fun due(queue: List<TrackerMutation>, nowMs: Long): List<TrackerMutation> =
        queue.filter { it.nextRetryAtMs <= nowMs }.sortedBy { it.queuedAtMs }
}

/** Conflit présenté à l'utilisateur : local contre distant, rien écrasé. */
data class TrackerConflict(
    val mediaId: String,
    val service: String,
    val remoteId: String,
    val title: String,
    val localProgress: Int,
    val localStatus: String,
    val remoteProgress: Int,
    val remoteStatus: String,
    val detectedAtMs: Long,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("mediaId", mediaId)
        .put("service", service)
        .put("remoteId", remoteId)
        .put("title", title)
        .put("localProgress", localProgress)
        .put("localStatus", localStatus)
        .put("remoteProgress", remoteProgress)
        .put("remoteStatus", remoteStatus)
        .put("detectedAtMs", detectedAtMs)

    companion object {
        fun fromJson(o: JSONObject): TrackerConflict? {
            val mediaId = o.optString("mediaId").takeIf { it.isNotBlank() } ?: return null
            return TrackerConflict(
                mediaId = mediaId,
                service = o.optString("service", ""),
                remoteId = o.optString("remoteId", ""),
                title = o.optString("title", ""),
                localProgress = o.optInt("localProgress", 0),
                localStatus = o.optString("localStatus", ""),
                remoteProgress = o.optInt("remoteProgress", 0),
                remoteStatus = o.optString("remoteStatus", ""),
                detectedAtMs = o.optLong("detectedAtMs", 0L),
            )
        }
    }
}

/**
 * Magasin dédié `es_tracker_sync_p6`: base synchronisée par fiche, file de
 * mutations, conflits en attente de décision, pause du scrobbling.
 * Aucun jeton ni secret ici ; non exporté dans la sauvegarde (état
 * d'appareil : les liens et leur `pendingSync` le sont déjà).
 */
class TrackerSyncStore(context: Context) {

    // Repli mémoire si les SharedPreferences sont indisponibles (tests à
    // contexte mocké) : la logique reste fonctionnelle, sans persistance.
    private val prefs = runCatching {
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }.getOrNull()
    private val memory = mutableMapOf<String, String>()

    private fun getString(key: String): String? =
        prefs?.getString(key, null) ?: memory[key]

    private fun putString(key: String, value: String) {
        if (prefs != null) prefs.edit().putString(key, value).apply()
        else memory[key] = value
    }

    private fun removeKey(key: String) {
        if (prefs != null) prefs.edit().remove(key).apply() else memory.remove(key)
    }

    // ------------------------------------------------------------- pause

    /** Pause scrobbling (ES-134) : les mutations sont mises en file, rien n'est poussé. */
    var scrobblingPaused: Boolean
        get() = prefs?.getBoolean("paused", false) ?: (memory["paused"] == "true")
        set(value) {
            if (prefs != null) prefs.edit().putBoolean("paused", value).apply()
            else memory["paused"] = value.toString()
        }

    // -------------------------------------------------------------- base

    fun baseline(mediaId: String): TrackerSyncLogic.State? {
        val raw = getString("base:$mediaId") ?: return null
        return runCatching {
            val o = JSONObject(raw)
            TrackerSyncLogic.State(o.optInt("progress", 0), o.optString("status", "PLANNING"))
        }.getOrNull()
    }

    fun setBaseline(mediaId: String, state: TrackerSyncLogic.State) {
        val normalized = state.normalized()
        putString(
            "base:$mediaId",
            JSONObject()
                .put("progress", normalized.progress)
                .put("status", normalized.status)
                .toString(),
        )
    }

    fun clearBaseline(mediaId: String) {
        removeKey("base:$mediaId")
    }

    // --------------------------------------------------------------- file

    fun queue(): List<TrackerMutation> = decodeList("queue") {
        TrackerMutation.fromJson(it)
    }

    private fun saveQueue(queue: List<TrackerMutation>) {
        val array = JSONArray()
        queue.forEach { array.put(it.toJson()) }
        putString("queue", array.toString())
    }

    fun enqueue(mutation: TrackerMutation) {
        saveQueue(TrackerMutationQueueLogic.enqueue(queue(), mutation))
    }

    fun dequeue(mediaId: String) {
        saveQueue(TrackerMutationQueueLogic.remove(queue(), mediaId))
    }

    fun recordFailure(mediaId: String, nowMs: Long = System.currentTimeMillis()) {
        saveQueue(TrackerMutationQueueLogic.recordFailure(queue(), mediaId, nowMs))
    }

    // ----------------------------------------------------------- conflits

    fun conflicts(): List<TrackerConflict> = decodeList("conflicts") {
        TrackerConflict.fromJson(it)
    }

    fun recordConflict(conflict: TrackerConflict) {
        val next = conflicts().filterNot { it.mediaId == conflict.mediaId } + conflict
        val array = JSONArray()
        next.forEach { array.put(it.toJson()) }
        putString("conflicts", array.toString())
    }

    fun clearConflict(mediaId: String) {
        val next = conflicts().filterNot { it.mediaId == mediaId }
        val array = JSONArray()
        next.forEach { array.put(it.toJson()) }
        putString("conflicts", array.toString())
    }

    private fun <T> decodeList(key: String, parse: (JSONObject) -> T?): List<T> {
        val raw = getString(key) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                array.optJSONObject(i)?.let(parse)
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val FILE = "es_tracker_sync_p6"
    }
}
