package dev.endlesssea.downloader

/**
 * Combien de tâches, de segments par tâche et de tâches par source le moteur
 * peut ouvrir en ce moment.
 */
data class DownloadParallelism(
    val tasks: Int,
    val parts: Int,
    /** Tâches simultanées autorisées sur une **même** source. */
    val perSource: Int = tasks,
)

/** Plafond haut du nombre de téléchargements simultanés proposé à l'utilisateur. */
const val MAX_PARALLEL_TASKS = 64

/** Valeurs équilibrées pour accélérer un fichier sans saturer le téléphone. */
const val DEFAULT_PARALLEL_TASKS = 3
const val DEFAULT_PARTS_PER_TASK = 8

/**
 * Plafond du nombre de segments (connexions) par fichier.
 *
 * **C'est ici que vivent les « 64 » d'AniZen.** Vérification faite dans son
 * code (`Downloader.kt`) : `MAX_CONNS_PER_EPISODE = 64` désigne 64 connexions
 * **par épisode**, tandis que le nombre d'épisodes simultanés y est plafonné à
 * `MAX_GLOBAL_EPISODES = 10` (réglage par défaut : 5, segments par défaut : 8).
 */
const val MAX_PARTS_PER_TASK = 64

/** Segments par fichier sur un appareil déclaré « peu de mémoire » (AniZen : 8). */
const val LOW_RAM_PARTS_PER_TASK = 8

/**
 * Plafond du nombre total de connexions ouvertes en même temps.
 *
 * `tasks x parts` est le vrai coût : 64 tâches de 64 segments feraient 4096
 * connexions, ce qu'aucun appareil mobile ne supporte. On garde les tâches
 * demandées et on réduit les segments par fichier, car ouvrir beaucoup de
 * fichiers à la fois est ce que l'utilisateur perçoit, tandis que le
 * découpage en segments n'est qu'une optimisation de débit par fichier.
 *
 * AniZen retient 128 (`MAX_GLOBAL_CONNECTIONS`). Nous montons à 256 pour une
 * raison précise : avec 128, demander 64 tâches **et** 64 segments donnait
 * silencieusement 2 segments par fichier (128 / 64). L'utilisateur voyait
 * « 64 » coché et obtenait 2, sans explication. 256 est exactement ce que le
 * transport autorise déjà (`maxRequests = 256` dans `HttpClients`), donc le
 * plafond cesse d'être un goulot plus bas que la couche qu'il protège.
 *
 * La vraie protection des serveurs n'a jamais été ce nombre global mais la
 * limite **par hôte** (`maxRequestsPerHost = 64`, abaissée toute seule par le
 * contrôleur AIMD dès qu'un hôte proteste).
 */
const val MAX_TOTAL_CONNECTIONS = 256

/**
 * Tâches simultanées par défaut sur une **même** source.
 *
 * Aniyomi n'en autorise qu'**une** par source ; AniZen laisse le réglage
 * global s'appliquer par source mais le borne à 10. Nous prenons une valeur
 * intermédiaire : assez pour que le parallélisme se voie, assez basse pour ne
 * pas déclencher un 429. Le [HostConcurrencyController] abaisse encore cette
 * limite tout seul si l'hôte proteste.
 */
const val DEFAULT_TASKS_PER_SOURCE = 3

/**
 * Calcule le parallélisme applicable maintenant.
 *
 * Ne dépasse jamais les limites choisies par l'utilisateur ; les réduit en
 * mode économie de données, en mémoire basse, et pour respecter le plafond de
 * connexions totales.
 *
 * §telechargements : l'utilisateur peut demander jusqu'à [MAX_PARALLEL_TASKS]
 * téléchargements simultanés. Les garde-fous restent entiers — un appareil
 * court en mémoire retombe sur une seule tâche, quel que soit le réglage.
 */
fun effectiveDownloadParallelism(
    requestedTasks: Int,
    requestedParts: Int,
    dataSaver: Boolean,
    availableMemoryBytes: Long,
    requestedPerSource: Int = DEFAULT_TASKS_PER_SOURCE,
    lowRamDevice: Boolean = false,
): DownloadParallelism {
    val tasks = requestedTasks.coerceIn(1, MAX_PARALLEL_TASKS)
    val partsCap = if (lowRamDevice) LOW_RAM_PARTS_PER_TASK else MAX_PARTS_PER_TASK
    val parts = requestedParts.coerceIn(1, partsCap)
    if (dataSaver || availableMemoryBytes in 1 until 192L * 1024 * 1024) {
        return DownloadParallelism(1, 1, 1)
    }
    if (availableMemoryBytes in 1 until 384L * 1024 * 1024) {
        return DownloadParallelism(1, parts.coerceAtMost(4), 1)
    }
    if (availableMemoryBytes in 1 until 768L * 1024 * 1024) {
        val t = tasks.coerceAtMost(4)
        return DownloadParallelism(t, parts.coerceAtMost(12), requestedPerSource.coerceIn(1, t))
    }
    // §telechargements : au-delà de 768 Mo disponibles on respecte le choix de
    // l'utilisateur, en bornant seulement le produit tâches x segments.
    val maxTasksForMemory = when {
        availableMemoryBytes <= 0 -> tasks // mémoire inconnue : on fait confiance au réglage
        availableMemoryBytes < 1_536L * 1024 * 1024 -> tasks.coerceAtMost(8)
        availableMemoryBytes < 3_072L * 1024 * 1024 -> tasks.coerceAtMost(24)
        else -> tasks
    }
    val cappedParts = (MAX_TOTAL_CONNECTIONS / maxTasksForMemory).coerceIn(1, parts)
    return DownloadParallelism(
        tasks = maxTasksForMemory,
        parts = cappedParts,
        perSource = requestedPerSource.coerceIn(1, maxTasksForMemory),
    )
}

/**
 * Choisit les prochaines tâches à lancer en **diversifiant les sources**.
 *
 * Transposition de l'ordonnanceur d'AniZen (et, en plus souple, du
 * `groupBy { it.source }` d'Aniyomi) : on parcourt la file dans l'ordre, et on
 * saute un candidat dont la source a déjà atteint son quota. Résultat : les 64
 * créneaux se remplissent réellement quand la file couvre plusieurs sources,
 * et une source unique n'est jamais submergée.
 *
 * @param queued identifiants en attente, dans l'ordre de la file, avec la
 *   source de chacun.
 * @param activeSources nombre de tâches déjà en cours, par source.
 */
fun <T> selectNextDownloads(
    queued: List<Pair<T, String>>,
    activeSources: Map<String, Int>,
    activeTotal: Int,
    limits: DownloadParallelism,
): List<T> {
    if (activeTotal >= limits.tasks) return emptyList()
    val perSource = activeSources.toMutableMap()
    var total = activeTotal
    val picked = ArrayList<T>()
    for ((item, source) in queued) {
        if (total >= limits.tasks) break
        val running = perSource[source] ?: 0
        if (running >= limits.perSource) continue
        perSource[source] = running + 1
        total++
        picked += item
    }
    return picked
}
