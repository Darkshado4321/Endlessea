package dev.endlesssea.downloader

/** How many tasks and segment connections a download may open right now. */
data class DownloadParallelism(val tasks: Int, val parts: Int)

/** Plafond haut du nombre de téléchargements simultanés proposé à l'utilisateur. */
const val MAX_PARALLEL_TASKS = 64

/** Plafond du nombre de parts (connexions) par fichier. */
const val MAX_PARTS_PER_TASK = 32

/**
 * Plafond du nombre total de connexions ouvertes en même temps.
 *
 * `tasks x parts` est le vrai coût : 64 tâches de 32 segments feraient 2048
 * connexions, ce qu'aucun appareil mobile ne supporte. On garde les tâches
 * demandées et on réduit les segments par fichier, car ouvrir beaucoup de
 * fichiers à la fois est ce que l'utilisateur perçoit, tandis que le
 * découpage en segments n'est qu'une optimisation de débit par fichier.
 */
const val MAX_TOTAL_CONNECTIONS = 128

/**
 * Caps parallelism for data-saver mode and low available memory.
 * Never raises the user's chosen limits. Direct-file segments are the expensive part;
 * HLS/DASH already fetch one segment at a time.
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
): DownloadParallelism {
    val tasks = requestedTasks.coerceIn(1, MAX_PARALLEL_TASKS)
    val parts = requestedParts.coerceIn(1, MAX_PARTS_PER_TASK)
    if (dataSaver || availableMemoryBytes in 1 until 192L * 1024 * 1024) {
        return DownloadParallelism(1, 1)
    }
    if (availableMemoryBytes in 1 until 384L * 1024 * 1024) {
        return DownloadParallelism(1, parts.coerceAtMost(4))
    }
    if (availableMemoryBytes in 1 until 768L * 1024 * 1024) {
        return DownloadParallelism(tasks.coerceAtMost(4), parts.coerceAtMost(12))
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
    return DownloadParallelism(maxTasksForMemory, cappedParts)
}
