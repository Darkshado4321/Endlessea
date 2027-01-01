package dev.endlesssea.core.identity

import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min

/**
 * §es-075/231 (tranche 3) — identité canonique **locale** d'un titre.
 *
 * But : reconnaître « le même titre » entre deux fournisseurs déjà présents
 * (recherche multi-sources, alternatives, migration) sans doublon silencieux
 * et sans jamais trancher une ambiguïté en cachette. Aucun appel réseau,
 * aucun identifiant inventé : seuls les ids externes déjà connus
 * (`externalIds` des fiches : `imdb`, `tmdb`, `anilist`, `mal`, variantes
 * `_id`) et le titre normalisé sont utilisés.
 *
 * Seuils inspirés du matcher local de la référence (token/fuzzy 0.90 fort,
 * 0.80 moyen) — idées seulement, code original :
 * - id externe commun validé ⇒ identité certaine ;
 * - similarité ≥ [STRONG_THRESHOLD] avec année/type compatibles ⇒ forte ;
 * - similarité ≥ [AMBIGUOUS_THRESHOLD], ou deux candidats forts trop
 *   proches, ou année/type contradictoires ⇒ **ambigu**: l'appelant doit
 *   demander à l'utilisateur, jamais choisir seul ;
 * - en dessous ⇒ pas le même titre.
 *
 * Logique pure, testée sans Android.
 */
object CanonicalIdentity {

    const val STRONG_THRESHOLD: Double = 0.90
    const val AMBIGUOUS_THRESHOLD: Double = 0.80

    /** Écart minimal entre le meilleur candidat fort et le suivant pour trancher seul. */
    const val DECISIVE_GAP: Double = 0.05

    /** Fournisseurs d'identité reconnus, dans l'ordre de préférence de la clé. */
    enum class Provider(val key: String) {
        IMDB("imdb"),
        TMDB("tmdb"),
        ANILIST("anilist"),
        MAL("mal"),
    }

    /**
     * Empreinte d'un titre tel qu'une source le présente.
     * [type] est un libellé libre (« ANIME », « MOVIE », « SERIES »…) comparé
     * sans casse ; `null` = inconnu, ne contredit rien.
     */
    data class Fingerprint(
        val title: String,
        val altTitles: List<String> = emptyList(),
        val year: Int? = null,
        val type: String? = null,
        val externalIds: Map<String, String> = emptyMap(),
    )

    /** Verdict d'appariement entre deux empreintes. */
    sealed interface Verdict {
        /** Id externe commun : même titre, certain. */
        data class ExactExternal(val provider: Provider, val id: String) : Verdict

        /** Titre (quasi) identique, année/type compatibles. */
        data class StrongTitle(val score: Double) : Verdict

        /** Plausible mais pas tranchable seul : demander à l'utilisateur. */
        data class Ambiguous(val score: Double, val reason: Reason) : Verdict

        /** Pas le même titre. */
        data object None : Verdict

        enum class Reason { CLOSE_SCORE, YEAR_MISMATCH, TYPE_MISMATCH, RIVAL_CANDIDATES }
    }

    /** Résultat de la résolution d'un titre parmi plusieurs candidats. */
    sealed interface Resolution<out T> {
        data class Unique<T>(val candidate: T, val verdict: Verdict) : Resolution<T>
        data class Ambiguous<T>(val candidates: List<Pair<T, Verdict>>) : Resolution<T>
        data object None : Resolution<Nothing>
    }

    /**
     * Ids externes nettoyés et validés, clé = [Provider.key].
     * Un id mal formé (IMDb sans `tt…`, numérique non positif…) est ignoré
     * plutôt que de créer une fausse identité.
     */
    fun normalizedExternalIds(raw: Map<String, String>): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        val lower = raw.entries.associate { (k, v) -> k.trim().lowercase() to v.trim() }
        val out = linkedMapOf<String, String>()
        for (provider in Provider.entries) {
            val value = lower[provider.key] ?: lower["${provider.key}_id"] ?: continue
            val clean = when (provider) {
                Provider.IMDB -> value.lowercase().takeIf { it.matches(Regex("tt\\d{5,}")) }
                Provider.TMDB, Provider.ANILIST, Provider.MAL ->
                    value.takeIf { it.isNotEmpty() && it.all(Char::isDigit) && it.toLongOrNull()?.let { n -> n > 0 } == true }
                        ?.trimStart('0')?.ifEmpty { null }
            }
            if (clean != null) out[provider.key] = clean
        }
        return out
    }

    /**
     * Clé canonique stable : premier id externe validé (`imdb:tt…`), sinon
     * titre normalisé + année + type (`title:one piece|1999|anime`).
     * Deux fiches de sources différentes du même titre partagent la clé
     * quand l'information existe ; sinon la clé reste locale et honnête.
     */
    fun canonicalKey(fingerprint: Fingerprint): String {
        val ids = normalizedExternalIds(fingerprint.externalIds)
        for (provider in Provider.entries) {
            ids[provider.key]?.let { return "${provider.key}:$it" }
        }
        val year = fingerprint.year?.takeIf { it > 0 }?.toString().orEmpty()
        val type = fingerprint.type?.trim()?.lowercase().orEmpty()
        return "title:${normalizeTitle(fingerprint.title)}|$year|$type"
    }

    /**
     * Normalisation de titre pour comparaison : minuscules, accents retirés,
     * ponctuation → espaces, article initial retiré, suffixes de saison/partie
     * (« saison 2 », « season 2 », « part 2 », « 2nd season ») retirés car les
     * sources ne les écrivent pas de façon cohérente. Le numéro de saison
     * n'est **pas** une identité de franchise différente ici ; l'année et le
     * type restent les garde-fous.
     */
    fun normalizeTitle(raw: String): String {
        val noAccents = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        var text = noAccents.lowercase()
            .replace("&", " and ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
        // Suffixes de saison/partie et étiquettes de diffusion, répétés
        // éventuellement (« saison 2 part 1 VOSTFR 1080p »). On ne retire
        // ces mots qu'en fin de titre : « HD » ou « Dub » au milieu d'un
        // titre légitime restent intacts.
        var changed = true
        while (changed) {
            changed = false
            for (pattern in SEASON_SUFFIXES + RELEASE_SUFFIXES) {
                val next = text.replace(pattern, "").trim()
                if (next != text && next.isNotEmpty()) {
                    text = next
                    changed = true
                }
            }
        }
        val tokens = text.split(' ').filter { it.isNotEmpty() }.toMutableList()
        if (tokens.size > 1 && tokens.first() in ARTICLES) tokens.removeAt(0)
        return tokens.joinToString(" ")
    }

    private val ARTICLES = setOf("the", "le", "la", "les", "l", "a", "an", "un", "une", "des")
    private val SEASON_SUFFIXES = listOf(
        Regex("""\b(saison|season|part|partie|cour)\s+\d{1,2}$"""),
        Regex("""\b\d{1,2}(st|nd|rd|th)\s+season$"""),
        Regex("""\bs\d{1,2}$"""),
    )
    private val RELEASE_SUFFIXES = listOf(
        Regex("""\b(vostfr|vosten|vf|vo|multi|sub|dub|french|english)$"""),
        Regex("""\b(4k|2160p|1080p|720p|480p|hd|fhd|uhd)$"""),
    )

    /**
     * Similarité 0..1 entre deux titres déjà normalisés ou non :
     * max(recouvrement de jetons, ratio de Levenshtein). Les titres courts
     * (≤ 3 caractères normalisés) exigent l'égalité exacte : un fuzzy sur
     * « Air »/« Akira » créerait de fausses identités.
     */
    fun titleSimilarity(a: String, b: String): Double {
        val na = normalizeTitle(a)
        val nb = normalizeTitle(b)
        if (na.isEmpty() || nb.isEmpty()) return 0.0
        if (na == nb) return 1.0
        if (min(na.length, nb.length) <= 3) return 0.0
        val tokensA = na.split(' ').toSet()
        val tokensB = nb.split(' ').toSet()
        val jaccard = tokensA.intersect(tokensB).size.toDouble() /
            tokensA.union(tokensB).size.coerceAtLeast(1)
        val levRatio = 1.0 - levenshtein(na, nb).toDouble() / max(na.length, nb.length)
        return max(jaccard, levRatio).coerceIn(0.0, 1.0)
    }

    /** Meilleure similarité en tenant compte des titres alternatifs des deux côtés. */
    fun bestTitleSimilarity(a: Fingerprint, b: Fingerprint): Double {
        val titlesA = listOf(a.title) + a.altTitles
        val titlesB = listOf(b.title) + b.altTitles
        var best = 0.0
        for (ta in titlesA) for (tb in titlesB) {
            val score = titleSimilarity(ta, tb)
            if (score > best) best = score
            if (best >= 1.0) return 1.0
        }
        return best
    }

    /** Verdict d'appariement entre deux empreintes. */
    fun match(a: Fingerprint, b: Fingerprint): Verdict {
        val idsA = normalizedExternalIds(a.externalIds)
        val idsB = normalizedExternalIds(b.externalIds)
        for (provider in Provider.entries) {
            val idA = idsA[provider.key]
            val idB = idsB[provider.key]
            if (idA != null && idA == idB) return Verdict.ExactExternal(provider, idA)
        }
        // Ids externes présents des deux côtés mais différents pour le même
        // fournisseur : ce sont deux titres distincts, même si le titre se
        // ressemble (remake, homonyme). On ne tranche pas en silence.
        val conflictingProvider = Provider.entries.any { provider ->
            val idA = idsA[provider.key]
            val idB = idsB[provider.key]
            idA != null && idB != null && idA != idB
        }
        val score = bestTitleSimilarity(a, b)
        if (score < AMBIGUOUS_THRESHOLD) return Verdict.None
        if (conflictingProvider) {
            return Verdict.Ambiguous(score, Verdict.Reason.RIVAL_CANDIDATES)
        }
        val yearA = a.year?.takeIf { it > 0 }
        val yearB = b.year?.takeIf { it > 0 }
        if (yearA != null && yearB != null && kotlin.math.abs(yearA - yearB) > 1) {
            return Verdict.Ambiguous(score, Verdict.Reason.YEAR_MISMATCH)
        }
        val typeA = a.type?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val typeB = b.type?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        if (typeA != null && typeB != null && !typesCompatible(typeA, typeB)) {
            return Verdict.Ambiguous(score, Verdict.Reason.TYPE_MISMATCH)
        }
        return if (score >= STRONG_THRESHOLD) {
            Verdict.StrongTitle(score)
        } else {
            Verdict.Ambiguous(score, Verdict.Reason.CLOSE_SCORE)
        }
    }

    /** ANIME/OVA/ONA/SPECIAL sont la même famille ; MOVIE vs SERIES non. */
    private fun typesCompatible(a: String, b: String): Boolean {
        if (a == b) return true
        val animeFamily = setOf("ANIME", "OVA", "ONA", "SPECIAL")
        if (a in animeFamily && b in animeFamily) return true
        if (a == "OTHER" || b == "OTHER") return true
        return false
    }

    /**
     * Résout [target] parmi [candidates]: unique seulement si un candidat
     * est certain/fort **et** nettement devant les autres. Deux candidats
     * forts proches (remakes, homonymes) ⇒ [Resolution.Ambiguous] avec la
     * liste triée, à présenter à l'utilisateur.
     */
    fun <T> resolve(
        target: Fingerprint,
        candidates: List<T>,
        fingerprintOf: (T) -> Fingerprint,
    ): Resolution<T> {
        val scored = candidates.map { it to match(target, fingerprintOf(it)) }
            .filter { it.second !is Verdict.None }
        if (scored.isEmpty()) return Resolution.None

        val exact = scored.filter { it.second is Verdict.ExactExternal }
        if (exact.size == 1) return Resolution.Unique(exact[0].first, exact[0].second)
        if (exact.size > 1) return Resolution.Ambiguous(exact)

        val strong = scored.filter { it.second is Verdict.StrongTitle }
            .sortedByDescending { (it.second as Verdict.StrongTitle).score }
        if (strong.isNotEmpty()) {
            val best = strong[0]
            val rival = strong.getOrNull(1)
            val bestScore = (best.second as Verdict.StrongTitle).score
            val rivalScore = (rival?.second as? Verdict.StrongTitle)?.score ?: 0.0
            return if (rival == null || bestScore - rivalScore >= DECISIVE_GAP) {
                Resolution.Unique(best.first, best.second)
            } else {
                Resolution.Ambiguous(
                    strong.map { (candidate, verdict) ->
                        candidate to Verdict.Ambiguous(
                            (verdict as Verdict.StrongTitle).score,
                            Verdict.Reason.RIVAL_CANDIDATES,
                        )
                    },
                )
            }
        }
        return Resolution.Ambiguous(
            scored.sortedByDescending { scoreOf(it.second) },
        )
    }

    fun scoreOf(verdict: Verdict): Double = when (verdict) {
        is Verdict.ExactExternal -> 1.0
        is Verdict.StrongTitle -> verdict.score
        is Verdict.Ambiguous -> verdict.score
        Verdict.None -> 0.0
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[b.length]
    }
}
