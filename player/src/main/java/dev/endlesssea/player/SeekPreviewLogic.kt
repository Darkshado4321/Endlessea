package dev.endlesssea.player

/**
 * Aperçu de seek honnête : chapitre courant, marques de chapitre et
 * heure formatée, branchés dans la barre de progression du lecteur
 * (SkinSeekBar). Tranche 15-D : la géométrie de tuiles trickplay,
 * sans aucune source de vignettes dans l'application, a été retirée
 * plutôt que gardée en squelette — aucune fausse vignette promise.
 */
object SeekPreviewLogic {

    data class ChapterMark(val startMs: Long, val name: String)

    /** Chapitre courant à une position (dernier commencé), ou null. */
    fun chapterAt(chapters: List<ChapterMark>, positionMs: Long): ChapterMark? =
        chapters.filter { it.startMs <= positionMs }.maxByOrNull { it.startMs }

    /** Fractions des débuts de chapitre pour les marques de la seekbar. */
    fun chapterFractions(chapters: List<ChapterMark>, durationMs: Long): List<Float> {
        if (durationMs <= 0L) return emptyList()
        return chapters
            .map { (it.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) }
            .filter { it > 0f && it < 1f }
            .distinct()
            .sorted()
    }

    /** Format d'heure d'aperçu : « 1:02:03 » ou « 12:34 ». */
    fun formatPreviewTime(positionMs: Long): String {
        val totalSeconds = (positionMs.coerceAtLeast(0L) / 1_000L)
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }
}
