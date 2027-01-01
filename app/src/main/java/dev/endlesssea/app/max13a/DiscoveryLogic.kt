package dev.endlesssea.app.max13a

import java.text.Normalizer
import kotlin.math.abs

/**
 * §max13-A — découverte accueil : logiques pures, originales.
 *
 * Constats (voir rapport 13-parts/A) : le même titre pouvait apparaître
 * dans la bannière, « Pour vous » et trois rangées de sources ; aucun
 * « surprends-moi » ; « Reprendre » ne pouvait que supprimer (jamais
 * reporter) ; les suggestions n'expliquaient pas leur présence hors
 * boussole opt-in. Rien ici ne copie une app de référence : ce sont des
 * règles génériques (déduplication, tirage pondéré explicable, report
 * temporaire) réimplémentées.
 */
object DiscoveryLogic {

    // §optimisation-vitesse : Regex pré-compilés une fois. [titleKey] est
    // appelé pour chaque titre en découverte (déduplication, tirage).
    private val reCombiningMarks = Regex("""\p{Mn}+""")
    private val reNonAlphaNum = Regex("""[^a-z0-9]+""")

    /** Clé d'identité tolérante : titre normalisé + année (si connue). */
    fun titleKey(title: String, year: Int?): String {
        val norm = Normalizer.normalize(title.trim().lowercase(), Normalizer.Form.NFD)
            .replace(reCombiningMarks, "")
            .replace(reNonAlphaNum, " ")
            .trim()
        return if (year != null && year in 1900..2100) "$norm|$year" else norm
    }

    data class RowItem(val id: String, val title: String, val year: Int? = null)

    /**
     * Déduplication inter-rangées : la première occurrence gagne (ordre
     * éditorial de l'utilisateur respecté), les suivantes disparaissent.
     * Une rangée qui tomberait sous [minPerRow] garde ses doublons plutôt
     * que de devenir un titre orphelin ; une rangée vide est retirée.
     * [exemptIds] (épinglés, reprise) ne sont jamais retirés ni comptés.
     */
    fun <T> dedupRows(
        rows: List<List<T>>,
        keyOf: (T) -> RowItem,
        exemptIds: Set<String> = emptySet(),
        minPerRow: Int = 3,
    ): List<List<T>> {
        val seenIds = HashSet<String>()
        val seenTitles = HashSet<String>()
        return rows.mapNotNull { row ->
            val kept = ArrayList<T>(row.size)
            val deferred = ArrayList<T>()
            for (item in row) {
                val k = keyOf(item)
                if (k.id in exemptIds) { kept += item; continue }
                val tk = titleKey(k.title, k.year)
                val dup = (k.id.isNotBlank() && k.id in seenIds) ||
                    (tk.isNotBlank() && tk in seenTitles)
                if (dup) deferred += item else {
                    kept += item
                    if (k.id.isNotBlank()) seenIds += k.id
                    if (tk.isNotBlank()) seenTitles += tk
                }
            }
            val out = if (kept.size < minPerRow && deferred.isNotEmpty()) {
                kept + deferred.take(minPerRow - kept.size)
            } else kept
            out.takeIf { it.isNotEmpty() }
        }
    }

    // ---- « Pas pour moi » + report de reprise (snooze) ----

    /** Sérialisation bornée d'un ensemble d'ids masqués (préférence locale). */
    fun encodeIdSet(ids: Collection<String>, max: Int = 500): String =
        ids.asSequence().map { it.trim() }.filter { it.isNotEmpty() && '\n' !in it }
            .distinct().take(max).joinToString("\n")

    fun decodeIdSet(raw: String?): Set<String> =
        raw.orEmpty().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
            .take(500).toSet()

    /** Report : id -> échéance epoch ms. Entrées expirées purgées à la lecture. */
    fun encodeSnoozes(map: Map<String, Long>, max: Int = 200): String =
        map.entries.asSequence()
            .filter { it.key.isNotBlank() && '\t' !in it.key && '\n' !in it.key }
            .sortedBy { it.value }.take(max)
            .joinToString("\n") { "${it.key}\t${it.value}" }

    fun decodeSnoozes(raw: String?, nowMs: Long): Map<String, Long> =
        raw.orEmpty().lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 2) null
            else parts[1].toLongOrNull()?.takeIf { it > nowMs }
                ?.let { parts[0].trim().takeIf { id -> id.isNotEmpty() }?.to(it) }
        }.take(200).toMap()

    fun snoozeUntil(nowMs: Long, days: Int): Long =
        nowMs + days.coerceIn(1, 90) * 86_400_000L

    // ---- Surprends-moi : tirage pondéré, explicable, sans répétition ----

    enum class Mood(val labelFr: String) {
        ANY("Peu importe"),
        TOP_RATED("Bien notés"),
        RECENT("Récents"),
        CLASSIC("Classiques"),
        SHORT_LIST("Sélection courte"),
    }

    data class Candidate(
        val id: String,
        val title: String,
        val genres: List<String> = emptyList(),
        val rating: Double? = null,
        val year: Int? = null,
    )

    data class Pick(val candidate: Candidate, val reasonFr: String)

    /**
     * Tirage déterministe pour une graine donnée (bouton « un autre » =
     * graine+1) : pondéré par affinité de genre + note, exclut vus,
     * masqués et [avoidIds] (déjà proposés dans la session). Le motif est
     * toujours fourni : jamais de suggestion muette.
     */
    fun surprise(
        candidates: List<Candidate>,
        tasteProfile: Map<String, Double>,
        excludeIds: Set<String> = emptySet(),
        avoidIds: Set<String> = emptySet(),
        mood: Mood = Mood.ANY,
        seed: Long = 0L,
        currentYear: Int = 2026,
    ): Pick? {
        val pool = candidates.asSequence()
            .filter { it.id.isNotBlank() && it.id !in excludeIds && it.id !in avoidIds }
            .distinctBy { it.id }
            .filter { c ->
                when (mood) {
                    Mood.ANY, Mood.SHORT_LIST -> true
                    Mood.TOP_RATED -> (c.rating ?: 0.0) >= 7.0
                    Mood.RECENT -> (c.year ?: 0) >= currentYear - 3
                    Mood.CLASSIC -> c.year != null && c.year <= currentYear - 10
                }
            }
            .toList()
            .ifEmpty {
                candidates.filter {
                    it.id.isNotBlank() && it.id !in excludeIds && it.id !in avoidIds
                }.distinctBy { it.id }
            }
        if (pool.isEmpty()) return null
        val limited = if (mood == Mood.SHORT_LIST) {
            pool.sortedByDescending { it.rating ?: 0.0 }.take(12)
        } else pool
        fun weight(c: Candidate): Double {
            val affinity = c.genres.map { it.trim().lowercase() }.distinct()
                .sumOf { tasteProfile[it] ?: 0.0 }
            val rating = (c.rating ?: 5.0).coerceIn(0.0, 10.0)
            return 1.0 + affinity.coerceAtMost(6.0) + rating / 5.0
        }
        val total = limited.sumOf { weight(it) }
        // Hash stable de la graine -> position dans [0,total).
        var h = seed * -7046029254386353131L + 0x2545F4914F6CDD1DL
        h = h xor (h ushr 33); h *= -49064778989728563L; h = h xor (h ushr 29)
        var cursor = (abs(h % 1_000_000L) / 1_000_000.0) * total
        var chosen = limited.last()
        for (c in limited) {
            cursor -= weight(c)
            if (cursor <= 0.0) { chosen = c; break }
        }
        val shared = chosen.genres.map { it.trim() }
            .filter { (tasteProfile[it.lowercase()] ?: 0.0) > 0.0 }
            .distinct().take(2)
        val reason = when {
            shared.isNotEmpty() ->
                "Parce que vous regardez : " + shared.joinToString(", ")
            (chosen.rating ?: 0.0) >= 8.0 -> "Très bien noté par sa source"
            mood == Mood.RECENT && chosen.year != null -> "Sorti en ${chosen.year}"
            mood == Mood.CLASSIC && chosen.year != null -> "Un classique de ${chosen.year}"
            else -> "Choisi au hasard dans vos sources"
        }
        return Pick(chosen, reason)
    }

    /** Motif d'une suggestion « Pour vous » (genres partagés avec le profil). */
    fun suggestionReason(
        genres: List<String>,
        tasteProfile: Map<String, Double>,
        rating: Double?,
    ): String? {
        val shared = genres.map { it.trim() }
            .filter { it.isNotEmpty() && (tasteProfile[it.lowercase()] ?: 0.0) > 0.0 }
            .distinct().take(2)
        return when {
            shared.isNotEmpty() -> "Parce que vous regardez : " + shared.joinToString(", ")
            (rating ?: 0.0) >= 8.0 -> "Très bien noté par sa source"
            else -> null
        }
    }

    /**
     * Rotation équitable de la bannière : l'ordre tourne chaque jour
     * (graine = jour epoch) sans jamais répéter le même premier titre
     * deux jours de suite si au moins 2 candidats, et diversifie le genre
     * dominant des 3 premiers.
     */
    fun rotateHero(candidates: List<Candidate>, epochDay: Long): List<Candidate> {
        val distinct = candidates.distinctBy { it.id }.filter { it.id.isNotBlank() }
        if (distinct.size <= 1) return distinct
        val shift = ((epochDay % distinct.size) + distinct.size).toInt() % distinct.size
        val rotated = distinct.drop(shift) + distinct.take(shift)
        val head = ArrayList<Candidate>()
        val rest = ArrayList<Candidate>()
        val usedGenres = HashSet<String>()
        for (c in rotated) {
            val g = c.genres.firstOrNull()?.trim()?.lowercase()
            if (head.size < 3 && (g == null || g !in usedGenres)) {
                head += c; if (g != null) usedGenres += g
            } else rest += c
        }
        return head + rest
    }
}
