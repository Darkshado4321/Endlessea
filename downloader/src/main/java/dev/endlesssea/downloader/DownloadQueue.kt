package dev.endlesssea.downloader

import dev.endlesssea.core.model.DownloadStatus

/**
 * §es-112 (tranche 4) + §tranche15 — file de téléchargement **déclarative**.
 *
 * L'état est **dérivé** de la file Room (source de vérité) :
 * [deriveQueue] classe chaque tâche, [nextToStart] désigne — dans
 * l'ordre de priorité persisté, vieilli contre la famine — celles qui
 * peuvent démarrer compte tenu des plafonds global, par hôte et par
 * source, et [reorderPriorities] produit les priorités denses à
 * persister après un glisser-déposer. Après mort du processus, la même
 * dérivation sur les mêmes lignes Room redonne exactement la même file.
 *
 * Tranche 15 : la file sait aussi dire quelles tâches en cours sont
 * bloquées (aucun octet depuis 2 min), reconnaître un doublon de mise
 * en file, et donner à un lot (saison entière) un ordre d'arrivée
 * strictement croissant — avant, des épisodes créés dans la même
 * milliseconde se départageaient à l'id aléatoire, pas à l'ordre de la
 * saison.
 */

/** Vue minimale d'une ligne Room, suffisante pour dériver la file. */
data class QueueTask(
    val id: String,
    val status: String,
    val priority: Int,
    val createdAt: Long,
    val host: String = "",
    val error: String? = null,
    val scheduledAtEpochMs: Long? = null,
    val hasEpisode: Boolean = false,
    /** Serveur/source déclarée, pour le plafond par source. */
    val source: String = "",
)

/** État de file dérivé, prêt à afficher tel quel. */
data class DownloadQueueState(
    /** En cours d'exécution (job vivant), dans l'ordre de la file. */
    val running: List<QueueTask> = emptyList(),
    /** En attente d'un créneau, dans l'ordre de démarrage. */
    val waiting: List<QueueTask> = emptyList(),
    /** En pause (utilisateur ou contrainte), raisons dans [QueueTask.error]. */
    val paused: List<QueueTask> = emptyList(),
    /** Programmées pour plus tard (heures creuses). */
    val scheduled: List<QueueTask> = emptyList(),
    val failed: List<QueueTask> = emptyList(),
    val completed: List<QueueTask> = emptyList(),
    /** En cours mais sans octet depuis le seuil de blocage. */
    val stalled: List<QueueTask> = emptyList(),
) {
    /** Position 1-based dans la file d'attente, ou null si non en attente. */
    fun waitingPosition(taskId: String): Int? =
        waiting.indexOfFirst { it.id == taskId }.takeIf { it >= 0 }?.plus(1)

    val isIdle: Boolean get() = running.isEmpty() && waiting.isEmpty()
}

/** Ordre canonique de la file : priorité décroissante, puis ancienneté. */
val QUEUE_ORDER: Comparator<QueueTask> =
    compareByDescending<QueueTask> { it.priority }.thenBy { it.createdAt }.thenBy { it.id }

/**
 * §inédit — vieillissement anti-famine : une tâche qui attend gagne
 * +1 de priorité effective par demi-heure, plafonné à +9. Le plafond
 * est inférieur à l'espacement d'un réordonnancement manuel (10) :
 * l'attente départage les tâches ordinaires et empêche une source
 * lente de repousser indéfiniment les anciennes, sans jamais passer
 * devant un choix explicite de l'utilisateur.
 */
fun agedPriority(task: QueueTask, nowEpochMs: Long): Int {
    if (nowEpochMs <= task.createdAt) return task.priority
    val waitedHalfHours = (nowEpochMs - task.createdAt) / 1_800_000L
    return task.priority + waitedHalfHours.coerceIn(0L, 9L).toInt()
}

fun queueOrderAt(nowEpochMs: Long): Comparator<QueueTask> =
    compareByDescending<QueueTask> { agedPriority(it, nowEpochMs) }
        .thenBy { it.createdAt }.thenBy { it.id }

/**
 * Dérive l'état de la file depuis les lignes Room et l'ensemble des
 * tâches dont un job vit réellement. Une tâche `DOWNLOADING` sans job
 * (mort du processus) retombe en attente : c'est la cohérence après
 * redémarrage, sans écriture préalable en base.
 *
 * @param lastProgressMs dernier octet reçu par tâche (moteur), pour
 *   signaler les blocages ; vide = aucun signalement.
 */
fun deriveQueue(
    tasks: List<QueueTask>,
    runningIds: Set<String>,
    nowEpochMs: Long = System.currentTimeMillis(),
    lastProgressMs: Map<String, Long> = emptyMap(),
): DownloadQueueState {
    val ordered = tasks.sortedWith(queueOrderAt(nowEpochMs))
    val running = ArrayList<QueueTask>()
    val waiting = ArrayList<QueueTask>()
    val paused = ArrayList<QueueTask>()
    val scheduled = ArrayList<QueueTask>()
    val failed = ArrayList<QueueTask>()
    val completed = ArrayList<QueueTask>()
    for (task in ordered) {
        when (task.status) {
            DownloadStatus.COMPLETED.name -> completed += task
            DownloadStatus.FAILED.name -> failed += task
            DownloadStatus.PAUSED.name ->
                if (task.scheduledAtEpochMs != null) scheduled += task else paused += task
            DownloadStatus.QUEUED.name,
            DownloadStatus.PROBING.name,
            DownloadStatus.DOWNLOADING.name,
            DownloadStatus.VERIFYING.name,
            DownloadStatus.MERGING.name,
            -> if (task.id in runningIds) running += task else waiting += task
            else -> waiting += task
        }
    }
    val stalled = running.filter { task ->
        StallAndRetryPolicy.isStalled(
            status = task.status,
            lastProgressMs = lastProgressMs[task.id] ?: 0L,
            nowMs = nowEpochMs,
        )
    }
    return DownloadQueueState(running, waiting, paused, scheduled, failed, completed, stalled)
}

/**
 * Désigne les tâches en attente qui peuvent démarrer maintenant, dans
 * l'ordre de la file vieillie, sans dépasser [maxTasks] au total, ni
 * [perHostCap] tâches simultanées par hôte, ni [perSourceCap] par
 * source déclarée. Une tâche bloquée par son hôte ou sa source ne
 * bloque pas les suivantes : les créneaux se remplissent avec
 * d'autres hôtes/sources (diversification, pas tête de file bloquante).
 */
fun nextToStart(
    waiting: List<QueueTask>,
    running: List<QueueTask>,
    maxTasks: Int,
    perHostCap: (host: String) -> Int,
): List<QueueTask> = nextToStart(
    waiting = waiting,
    running = running,
    maxTasks = maxTasks,
    perHostCap = perHostCap,
    perSourceCap = Int.MAX_VALUE,
    nowEpochMs = System.currentTimeMillis(),
)

fun nextToStart(
    waiting: List<QueueTask>,
    running: List<QueueTask>,
    maxTasks: Int,
    perHostCap: (host: String) -> Int,
    perSourceCap: Int = Int.MAX_VALUE,
    nowEpochMs: Long = System.currentTimeMillis(),
): List<QueueTask> {
    if (maxTasks <= 0) return emptyList()
    var total = running.size
    if (total >= maxTasks) return emptyList()
    val perHost = HashMap<String, Int>()
    val perSource = HashMap<String, Int>()
    for (task in running) {
        if (task.host.isNotEmpty()) perHost[task.host] = (perHost[task.host] ?: 0) + 1
        if (task.source.isNotEmpty()) {
            val key = task.source.lowercase()
            perSource[key] = (perSource[key] ?: 0) + 1
        }
    }
    val sourceCap = perSourceCap.coerceAtLeast(1)
    val picked = ArrayList<QueueTask>()
    for (task in waiting.sortedWith(queueOrderAt(nowEpochMs))) {
        if (total >= maxTasks) break
        if (task.host.isNotEmpty()) {
            val used = perHost[task.host] ?: 0
            if (used >= perHostCap(task.host).coerceAtLeast(1)) continue
        }
        val sourceKey = task.source.lowercase()
        if (sourceKey.isNotEmpty() && (perSource[sourceKey] ?: 0) >= sourceCap) continue
        if (task.host.isNotEmpty()) perHost[task.host] = (perHost[task.host] ?: 0) + 1
        if (sourceKey.isNotEmpty()) perSource[sourceKey] = (perSource[sourceKey] ?: 0) + 1
        total++
        picked += task
    }
    return picked
}

/**
 * Priorités denses à persister après déplacement de [movedId] à
 * [targetIndex] dans [orderedIds] (ordre d'affichage actuel).
 * Espacement de 10 pour laisser de la place aux insertions futures.
 * Id inconnu = aucune écriture (on ne corrompt pas l'ordre).
 */
fun reorderPriorities(
    orderedIds: List<String>,
    movedId: String,
    targetIndex: Int,
): Map<String, Int> {
    val from = orderedIds.indexOf(movedId)
    if (from < 0) return emptyMap()
    val reordered = orderedIds.toMutableList()
    reordered.removeAt(from)
    reordered.add(targetIndex.coerceIn(0, reordered.size), movedId)
    return reordered.mapIndexed { index, id -> id to (reordered.size - index) * 10 }.toMap()
}

/**
 * Une tâche interrompue par la mort du processus peut-elle repartir
 * toute seule ? Jamais une pause utilisateur/heures-creuses/batterie,
 * jamais un échec définitif, sauf lien expiré régénérable via la
 * source d'origine. Les pauses de contrainte (Wi-Fi, stockage, quota,
 * charge) repartent : leur contrainte sera revérifiée à l'admission.
 */
fun recoverableAfterProcessDeath(
    task: QueueTask,
    nowEpochMs: Long,
    hasLinkRefresher: Boolean,
): Boolean {
    val scheduledAt = task.scheduledAtEpochMs
    if (scheduledAt != null && scheduledAt > nowEpochMs) return false
    if (task.status == DownloadStatus.PAUSED.name) {
        return task.error != "user" && task.error != "off_peak_wait" &&
            task.error != "low_battery"
    }
    if (task.status != DownloadStatus.FAILED.name) return false
    val verdict = StallAndRetryPolicy.classify(task.error)
    if (verdict == RetryVerdict.REFRESH_LINK && hasLinkRefresher && task.hasEpisode) {
        return true
    }
    return verdict == RetryVerdict.RETRY
}

/**
 * La table de segments persistée correspond-elle encore au fichier
 * sondé ? Après régénération d'un lien expiré, la source peut servir
 * un autre encodage : reprendre les anciens segments produirait un
 * fichier corrompu que seule la vérification finale détecterait.
 * Taille inconnue (<= 0) = on fait confiance à la table.
 */
fun segmentTableMatchesProbe(segmentTableEndExclusive: Long, probedTotalBytes: Long): Boolean =
    probedTotalBytes <= 0L || segmentTableEndExclusive <= 0L ||
        segmentTableEndExclusive == probedTotalBytes

/**
 * Clé de déduplication d'une mise en file : même profil, même épisode,
 * même nom de fichier final (donc même qualité/langue telles qu'elles
 * apparaissent dans le nom). Deux mises en file identiques — double
 * tap, lot relancé, passe automatique — donnent la même tâche au lieu
 * de deux téléchargements qui écrivent le même `.part`. Sans épisode,
 * on déduplique sur l'URL + nom. Null = pas de déduplication possible
 * (ni épisode ni URL exploitable).
 */
fun downloadDedupeKey(
    profileId: String,
    episodeId: String?,
    fileName: String,
    url: String,
): String? {
    val name = fileName.removeSuffix(".part").trim().lowercase()
    if (name.isEmpty()) return null
    val episode = episodeId?.trim().orEmpty()
    if (episode.isNotEmpty()) return "$profileId|ep:$episode|$name"
    val cleanUrl = url.trim()
    if (cleanUrl.isEmpty()) return null
    return "$profileId|url:$cleanUrl|$name"
}

/**
 * Horodatage d'arrivée strictement croissant pour un lot : chaque
 * nouvelle tâche est datée après la plus récente déjà en file, donc
 * l'ordre de la saison est l'ordre de démarrage même si tout le lot
 * est créé dans la même milliseconde.
 */
fun monotonicCreatedAt(nowEpochMs: Long, maxExistingCreatedAt: Long): Long =
    maxOf(nowEpochMs, maxExistingCreatedAt + 1L)
