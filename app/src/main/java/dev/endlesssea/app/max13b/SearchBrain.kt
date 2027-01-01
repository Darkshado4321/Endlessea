package dev.endlesssea.app.max13b

import java.text.Normalizer
import kotlin.math.min

/**
 * §max13b — compréhension de requête, secours zéro-résultat et frecency.
 *
 * Idées transposées (code officiel lu, rien copié) : suggestions et
 * historique des références, filtres structurés de référence,
 * « vouliez-vous dire » public des références
 * (interface seulement). Tout est local, déterministe, sans réseau :
 * la compréhension ne s'applique jamais toute seule, elle propose une
 * requête nettoyée + des filtres que l'utilisateur accepte d'un tap.
 */
object SearchBrain {

    /** Repli accents/casse, partagé par tout le package. */
    fun fold(raw: String): String {
        val n = Normalizer.normalize(raw.lowercase().trim(), Normalizer.Form.NFD)
        return n.replace(reCombiningMarks), "")
            .replace(reNonAlphaNum), " ")
            .trim().replace(reSpaces), " ")
    }

    data class UnderstoodQuery(
        val original: String,
        /** Requête débarrassée des jetons reconnus (jamais vide si proposé). */
        val cleaned: String,
        val year: Int? = null,
        /** Clés de langue du FilterSet existant : vf / vostfr / vo. */
        val langs: Set<String> = emptySet(),
        /** Clés de type existantes : ANIME / MOVIE / SERIES. */
        val types: Set<String> = emptySet(),
        /** Mots exclus via `-mot` (proposés à la liste noire locale). */
        val excludedWords: List<String> = emptyList(),
        val quotedPhrase: String? = null,
    ) {
        /** Vrai seulement si l'interprétation change quelque chose d'utile. */
        val worthProposing: Boolean
            get() = cleaned.isNotBlank() &&
                (year != null || langs.isNotEmpty() || types.isNotEmpty() ||
                    excludedWords.isNotEmpty()) &&
                fold(cleaned) != fold(original)
        val summaryFr: String get() = buildList {
            year?.let { add("année $it") }
            langs.forEach { add(it.uppercase()) }
            types.forEach { add(it.lowercase()) }
            excludedWords.forEach { add("sans « $it »") }
        }.joinToString(" · ")
    }

    private val LANG_TOKENS = mapOf(
        "vf" to "vf", "vff" to "vf", "francais" to "vf", "doublage" to "vf",
        "dub" to "vf", "vostfr" to "vostfr", "vost" to "vostfr",
        "sub" to "vostfr", "sous titres" to "vostfr", "vo" to "vo",
    )
    private val TYPE_TOKENS = mapOf(
        "film" to "MOVIE", "movie" to "MOVIE", "serie" to "SERIES",
        "series" to "SERIES", "anime" to "ANIME", "animes" to "ANIME",
    )
    // Mots qui font partie de titres réels : jamais retirés seuls en fin
    // de requête courte (« Your Name film » garde son sens, « Film » seul non).
    private val YEAR = Regex("^(19[3-9]\\d|20[0-3]\\d)$")

    // §optimisation-vitesse : Regex pré-compilés une fois. [fold] est appelé
    // à chaque frappe (understand, rescue, worthProposing) — avant, ces
    // motifs étaient reconstruits à chaque appel.
    private val reCombiningMarks = Regex("""\p{Mn}+""")
    private val reNonAlphaNum = Regex("""[^a-z0-9]+""")
    private val reSpaces = Regex(""" +""")
    private val reWhitespace = Regex("""\s+""")
    private val reQuotedCapture = Regex("""\"([^"]+)\"""")
    private val reQuoted = Regex("""\"[^"]*\"""")

    fun understand(raw: String): UnderstoodQuery {
        val original = raw.trim()
        if (original.isEmpty()) return UnderstoodQuery(original, "")
        val quoted = reQuotedCapture.find(original)?.groupValues?.get(1)?.trim()
        val withoutQuotes = original.replace(reQuoted, " ")
        val tokens = withoutQuotes.split(reWhitespace)).filter { it.isNotBlank() }
        var year: Int? = null
        val langs = linkedSetOf<String>()
        val types = linkedSetOf<String>()
        val excluded = mutableListOf<String>()
        val kept = mutableListOf<String>()
        for (token in tokens) {
            val f = fold(token)
            when {
                token.startsWith("-") && f.length >= 3 -> excluded += f
                YEAR.matches(f) && year == null && tokens.size >= 2 ->
                    year = f.toInt()
                f in LANG_TOKENS && tokens.size >= 2 -> langs += LANG_TOKENS.getValue(f)
                f in TYPE_TOKENS && tokens.size >= 3 -> types += TYPE_TOKENS.getValue(f)
                else -> kept += token
            }
        }
        // Sécurité : si tout serait retiré, on ne propose rien.
        val cleaned = when {
            kept.isNotEmpty() -> kept.joinToString(" ")
            quoted != null -> quoted
            else -> original
        }
        return UnderstoodQuery(
            original = original, cleaned = cleaned, year = year,
            langs = langs, types = types, excludedWords = excluded.distinct(),
            quotedPhrase = quoted,
        )
    }

    // --- Secours zéro-résultat -------------------------------------------

    enum class RescueKind { DID_YOU_MEAN, DROP_YEAR, DROP_LAST_WORD, BROADEN }

    data class Rescue(val kind: RescueKind, val query: String, val labelFr: String)

    /**
     * Quand une recherche ne rend rien : corrections proches issues de
     * candidats 100 % locaux (historique, tendances déjà chargées, titres
     * de bibliothèque) + relaxations de la requête. Aucun appel réseau,
     * aucune correction appliquée sans tap.
     */
    fun rescue(query: String, candidates: List<String>, limit: Int = 5): List<Rescue> {
        val q = fold(query)
        if (q.isBlank() || limit <= 0) return emptyList()
        val out = mutableListOf<Rescue>()
        val scored = candidates.asSequence()
            .map { it.trim() }.filter { it.isNotBlank() && fold(it) != q }
            .distinctBy { fold(it) }
            .map { it to similarity(q, fold(it)) }
            .filter { it.second >= 0.55 }
            .sortedByDescending { it.second }
            .take(3)
        scored.forEach { (title, _) ->
            out += Rescue(RescueKind.DID_YOU_MEAN, title, "Vouliez-vous dire « $title » ?")
        }
        val understood = understand(query)
        if (understood.year != null && understood.cleaned.isNotBlank()) {
            out += Rescue(
                RescueKind.DROP_YEAR, understood.cleaned,
                "Chercher sans l'année ${understood.year}",
            )
        }
        val words = query.trim().split(reWhitespace)).filter { it.isNotBlank() }
        if (words.size >= 3) {
            val shorter = words.dropLast(1).joinToString(" ")
            out += Rescue(RescueKind.DROP_LAST_WORD, shorter, "Chercher « $shorter »")
        }
        if (words.size >= 2 && understood.cleaned.isNotBlank() &&
            fold(understood.cleaned) != q && out.none { fold(it.query) == fold(understood.cleaned) }
        ) {
            out += Rescue(
                RescueKind.BROADEN, understood.cleaned,
                "Chercher seulement « ${understood.cleaned} »",
            )
        }
        return out.distinctBy { fold(it.query) }.take(limit)
    }

    /** Similarité jetons + Levenshtein borné, 0..1. */
    fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val ta = a.split(' ').toSet(); val tb = b.split(' ').toSet()
        val jaccard = ta.intersect(tb).size.toDouble() /
            ta.union(tb).size.coerceAtLeast(1)
        val dist = levenshtein(a, b, max = 4)
        val edit = if (dist > 4) 0.0 else 1.0 - dist.toDouble() / maxOf(a.length, b.length)
        val prefix = if (b.startsWith(a) || a.startsWith(b)) 0.8 else 0.0
        return maxOf(jaccard, edit, prefix).coerceIn(0.0, 1.0)
    }

    fun levenshtein(a: String, b: String, max: Int = Int.MAX_VALUE): Int {
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                cur[j] = min(
                    min(prev[j] + 1, cur[j - 1] + 1),
                    prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1,
                )
                rowMin = min(rowMin, cur[j])
            }
            if (rowMin > max) return max + 1
            prev = cur
        }
        return prev[b.length]
    }

    // --- Frecency de l'historique ----------------------------------------

    data class HistoryEntry(
        val query: String,
        val count: Int = 1,
        val lastAtMs: Long = 0L,
        val pinned: Boolean = false,
    )

    /**
     * Classement fréquence×récence (idée publique références,
     * interface seulement) : épinglées d'abord, puis score décroissant
     * avec demi-vie de 14 jours. Pur : l'appelant fournit les entrées.
     */
    fun rankHistory(entries: List<HistoryEntry>, nowMs: Long, limit: Int = 12): List<HistoryEntry> {
        val halfLife = 14.0 * 24 * 3600 * 1000
        fun score(e: HistoryEntry): Double {
            val age = (nowMs - e.lastAtMs).coerceAtLeast(0L).toDouble()
            return e.count.coerceAtLeast(1) * Math.pow(0.5, age / halfLife)
        }
        return entries.filter { it.query.isNotBlank() }
            .distinctBy { fold(it.query) }
            .sortedWith(
                compareByDescending<HistoryEntry> { it.pinned }
                    .thenByDescending { score(it) }
                    .thenByDescending { it.lastAtMs },
            ).take(limit.coerceAtLeast(0))
    }

    /** Fusionne une nouvelle recherche dans l'historique (borné, sans doublon). */
    fun recordHistory(
        entries: List<HistoryEntry>, query: String, nowMs: Long, max: Int = 50,
    ): List<HistoryEntry> {
        val q = query.trim()
        if (q.isBlank()) return entries
        val existing = entries.firstOrNull { fold(it.query) == fold(q) }
        val merged = entries.filterNot { fold(it.query) == fold(q) } + HistoryEntry(
            query = q,
            count = (existing?.count ?: 0) + 1,
            lastAtMs = nowMs,
            pinned = existing?.pinned ?: false,
        )
        // Les épinglées survivent toujours au plafond.
        val pinned = merged.filter { it.pinned }
        val rest = rankHistory(merged.filterNot { it.pinned }, nowMs, max)
        return (pinned + rest).take(max.coerceAtLeast(pinned.size))
    }
}
