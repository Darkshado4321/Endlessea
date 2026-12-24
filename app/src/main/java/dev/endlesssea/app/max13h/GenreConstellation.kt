package dev.endlesssea.app.max13h

/**
 * §chantier H (inédit transverse) — Constellation de genres.
 *
 * Le bilan existant classe les genres un par un. La constellation regarde
 * les genres qui voyagent **ensemble** dans les titres réellement regardés
 * (paires co-occurrentes, données locales uniquement) : c'est souvent plus
 * parlant qu'un classement (« Action + Drame », pas seulement « Action »).
 * Aucun contenu n'est recommandé et rien ne quitte l'appareil.
 */
data class GenrePair(val first: String, val second: String, val titles: Int) {
    val labelFr: String get() = "$first + $second"
}

data class GenreConstellation(
    val pairs: List<GenrePair>,
    val titlesAnalysed: Int,
    val explanationFr: String,
)

object GenreConstellationEngine {

    /**
     * [genresByTitle]: genres de chaque titre regardé (une entrée par
     * titre, doublons internes ignorés, casse normalisée pour le comptage
     * mais première graphie conservée pour l'affichage).
     */
    fun analyse(genresByTitle: List<List<String>>, limit: Int = 5): GenreConstellation {
        val display = HashMap<String, String>()
        val counts = HashMap<Pair<String, String>, Int>()
        var analysed = 0
        for (genres in genresByTitle) {
            val keys = genres.map { it.trim() }.filter { it.isNotEmpty() }
                .onEach { display.putIfAbsent(it.lowercase(), it) }
                .map { it.lowercase() }
                .distinct()
                .sorted()
            if (keys.size < 2) continue
            analysed++
            for (i in keys.indices) {
                for (j in i + 1 until keys.size) {
                    val key = keys[i] to keys[j]
                    counts[key] = (counts[key] ?: 0) + 1
                }
            }
        }
        val pairs = counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<Pair<String, String>, Int>> { it.value }
                    .thenBy { it.key.first }
                    .thenBy { it.key.second },
            )
            .take(limit.coerceAtLeast(0))
            .map { (key, count) ->
                GenrePair(
                    first = display[key.first] ?: key.first,
                    second = display[key.second] ?: key.second,
                    titles = count,
                )
            }
        val explanation = when {
            pairs.isEmpty() ->
                "Pas assez de titres à genres multiples pour dessiner une constellation."
            pairs.first().titles >= 3 ->
                "Votre duo signature : ${pairs.first().labelFr} " +
                    "(${pairs.first().titles} titres regardés)."
            else ->
                "Associations encore fragiles (peu de titres) : " +
                    pairs.joinToString { it.labelFr } + "."
        }
        return GenreConstellation(pairs, analysed, explanation)
    }
}
