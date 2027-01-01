package dev.endlesssea.app.ui.details

import org.json.JSONObject

/**
 * §restes-t2 (ES-055) — similaires, relations de franchise et ordre de
 * visionnage de la fiche, **sans nouvel appel réseau**:
 *
 *  - relations/recommandations : parsées de la réponse AniList que
 *    [DetailInsights] récupère déjà pour les personnages (même requête,
 *    champs bornés ajoutés) ; les nœuds manga sont écartés (sans manga),
 *    aucun appariement silencieux : le clic lance une recherche du titre
 *    dans les sources de l'utilisateur, il n'ouvre pas une fiche devinée ;
 *  - similaires locaux : titres déjà en cache/bibliothèque partageant
 *    des genres avec la fiche, classés localement ;
 *  - ordre de visionnage : précédent → titre courant → suite → histoires
 *    liées, uniquement depuis les relations présentes, source citée.
 *
 * Logique pure (org.json seulement) pour les tests JVM.
 */

/** Un titre lié/recommandé, prêt à afficher. */
data class DetailsRelatedTitle(
    val title: String,
    /** Libellé de relation (« Suite », « Recommandé »…). */
    val relation: String,
    /** Type de relation brut AniList (`SEQUEL`…), ou `RECOMMENDATION`. */
    val relationType: String,
    val posterUrl: String? = null,
    val year: Int? = null,
    /** Note sur 10 si fournie. */
    val rating: Double? = null,
    val anilistId: Int? = null,
    /** Vrai si le titre est déjà présent localement (id de fiche connu). */
    val localMediaId: String? = null,
    /** Fiche fournie par l'extension/site courant, ouvrable directement. */
    val sourceMediaId: String? = null,
)

/** Candidat local pour les similaires par genres. */
data class LocalSimilarCandidate(
    val mediaId: String,
    val title: String,
    val posterUrl: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
)

object DetailsSimilar {

    const val MAX_RELATED: Int = 12
    const val MAX_LOCAL: Int = 12

    /** Formats AniList écartés : jamais de manga dans EndlessSea. */
    private val EXCLUDED_FORMATS = setOf("MANGA", "NOVEL", "ONE_SHOT")

    private fun relationLabel(raw: String): String = when (raw) {
        "PREQUEL" -> "Précédent"
        "SEQUEL" -> "Suite"
        "SIDE_STORY" -> "Histoire liée"
        "PARENT" -> "Œuvre mère"
        "ALTERNATIVE" -> "Version alternative"
        "SPIN_OFF" -> "Spin-off"
        "SUMMARY" -> "Résumé"
        "CHARACTER" -> "Même personnage"
        "RECOMMENDATION" -> "Recommandé"
        "RELATED" -> "Sur ce site"
        "OTHER" -> "Lié"
        else -> raw.lowercase().replace('_', ' ')
            .replaceFirstChar { it.titlecase() }
    }

    private fun titleOf(node: JSONObject): String {
        val title = node.optJSONObject("title") ?: return ""
        return title.optString("romaji").ifBlank { title.optString("english") }
            .ifBlank { title.optString("native") }.trim()
    }

    private fun isExcluded(node: JSONObject): Boolean {
        val type = node.optString("type").trim().uppercase()
        if (type.isNotEmpty() && type != "ANIME") return true
        val format = node.optString("format").trim().uppercase()
        return format in EXCLUDED_FORMATS
    }

    private fun relatedOf(node: JSONObject, relationType: String): DetailsRelatedTitle? {
        if (isExcluded(node)) return null
        val title = titleOf(node).takeIf { it.isNotBlank() } ?: return null
        val cover = node.optJSONObject("coverImage")
            ?.optString("large")?.takeIf { it.startsWith("https://") }
        val score = node.optInt("averageScore", 0).takeIf { it in 1..100 }
        return DetailsRelatedTitle(
            title = title.take(160),
            relation = relationLabel(relationType),
            relationType = relationType,
            posterUrl = cover,
            year = node.optInt("seasonYear", 0).takeIf { it in 1900..2100 },
            rating = score?.let { it / 10.0 },
            anilistId = node.optInt("id", 0).takeIf { it > 0 },
        )
    }

    /**
     * Relations + recommandations d'une réponse AniList `Media` (celle de
     * [DetailInsights]). Dédupliquées par titre normalisé, relations
     * d'abord (ordre de franchise), recommandations ensuite, bornées.
     * Corps illisible = liste vide, jamais d'exception.
     */
    fun parseAniListRelated(body: String): List<DetailsRelatedTitle> = runCatching {
        val media = JSONObject(body).optJSONObject("data")?.optJSONObject("Media")
            ?: return emptyList()
        val out = mutableListOf<DetailsRelatedTitle>()
        val seen = mutableSetOf<String>()
        fun add(item: DetailsRelatedTitle?) {
            if (item == null) return
            val key = item.title.lowercase()
            if (seen.add(key)) out += item
        }
        val relationEdges = media.optJSONObject("relations")?.optJSONArray("edges")
        val relations = (0 until (relationEdges?.length() ?: 0)).mapNotNull { i ->
            val edge = relationEdges?.optJSONObject(i) ?: return@mapNotNull null
            val node = edge.optJSONObject("node") ?: return@mapNotNull null
            relatedOf(node, edge.optString("relationType").ifBlank { "OTHER" })
        }
        // Ordre de franchise d'abord : précédent, suite, lié, reste.
        relations.sortedBy { watchOrderRank(it.relationType) }.forEach(::add)
        val recoNodes = media.optJSONObject("recommendations")?.optJSONArray("nodes")
        (0 until (recoNodes?.length() ?: 0)).forEach { i ->
            val node = recoNodes?.optJSONObject(i)
                ?.optJSONObject("mediaRecommendation") ?: return@forEach
            add(relatedOf(node, "RECOMMENDATION"))
        }
        out.take(MAX_RELATED)
    }.getOrDefault(emptyList())

    /** Rang dans l'ordre de visionnage ; plus petit = à voir plus tôt. */
    fun watchOrderRank(relationType: String): Int = when (relationType) {
        "PREQUEL", "PARENT" -> 0
        "SEQUEL" -> 2
        "SIDE_STORY", "SPIN_OFF" -> 3
        "ALTERNATIVE", "SUMMARY" -> 4
        "RECOMMENDATION" -> 6
        else -> 5
    }

    /**
     * Ordre de visionnage affichable : précédent(s), titre courant,
     * suite(s), histoires liées — seulement si au moins un maillon de
     * franchise existe ; sinon liste vide (pas d'ordre inventé).
     * Chaque entrée est (libellé d'étape, titre).
     */
    fun watchOrder(
        currentTitle: String,
        related: List<DetailsRelatedTitle>,
    ): List<Pair<String, String>> {
        val franchise = related.filter { watchOrderRank(it.relationType) <= 3 }
        if (franchise.isEmpty() || currentTitle.isBlank()) return emptyList()
        val steps = mutableListOf<Pair<String, String>>()
        franchise.filter { watchOrderRank(it.relationType) == 0 }
            .forEach { steps += it.relation to it.title }
        steps += "Vous êtes ici" to currentTitle
        franchise.filter { watchOrderRank(it.relationType) == 2 }
            .forEach { steps += it.relation to it.title }
        franchise.filter { watchOrderRank(it.relationType) == 3 }
            .forEach { steps += it.relation to it.title }
        return steps
    }

    /**
     * Similaires locaux par genres partagés : exclut la fiche elle-même
     * et les titres sans genre commun, classe par genres partagés puis
     * note puis titre (déterministe), borné. Aucune donnée inventée.
     */
    fun localSimilar(
        currentMediaId: String,
        currentGenres: List<String>,
        candidates: List<LocalSimilarCandidate>,
    ): List<DetailsRelatedTitle> {
        val wanted = currentGenres.map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }.toSet()
        if (wanted.isEmpty()) return emptyList()
        return candidates
            .filter { it.mediaId != currentMediaId && it.title.isNotBlank() }
            .map { candidate ->
                val shared = candidate.genres.count {
                    it.trim().lowercase() in wanted
                }
                candidate to shared
            }
            .filter { it.second > 0 }
            .sortedWith(
                compareByDescending<Pair<LocalSimilarCandidate, Int>> { it.second }
                    .thenByDescending { it.first.rating ?: -1.0 }
                    .thenBy { it.first.title.lowercase() },
            )
            .distinctBy { it.first.mediaId }
            .take(MAX_LOCAL)
            .map { (candidate, shared) ->
                DetailsRelatedTitle(
                    title = candidate.title,
                    relation = if (shared == 1) {
                        "1 genre commun"
                    } else {
                        "$shared genres communs"
                    },
                    relationType = "LOCAL",
                    posterUrl = candidate.posterUrl,
                    year = candidate.year,
                    rating = candidate.rating,
                    localMediaId = candidate.mediaId,
                )
            }
    }

    /** Convertit les relations du site en fiches prioritaires. */
    fun sourceRelated(
        refs: List<dev.endlesssea.extensions.api.model.RelatedMediaRef>,
        extensionId: String,
    ): List<DetailsRelatedTitle> = refs.mapNotNull { ref ->
        ref.title.trim().takeIf { it.isNotBlank() }?.let { title ->
            DetailsRelatedTitle(
                title = title,
                relation = relationLabel(ref.relationType),
                relationType = "SOURCE_${ref.relationType}",
                posterUrl = ref.posterUrl,
                year = ref.year,
                sourceMediaId = ref.url?.takeIf { it.isNotBlank() }
                    ?.let { "$extensionId:$it" },
            )
        }
    }.distinctBy { it.title.lowercase() }.take(MAX_RELATED)

    /**
     * Fusion affichage : relations/recommandations d'abord, similaires
     * locaux ensuite sans doublon de titre, bornée.
     */
    fun merge(
        related: List<DetailsRelatedTitle>,
        local: List<DetailsRelatedTitle>,
    ): List<DetailsRelatedTitle> = merge(emptyList(), related, local)

    /** Site d'abord, AniList en complément, puis similaires locaux. */
    fun merge(
        source: List<DetailsRelatedTitle>,
        related: List<DetailsRelatedTitle>,
        local: List<DetailsRelatedTitle>,
    ): List<DetailsRelatedTitle> {
        val seen = mutableSetOf<String>()
        return (source + related + local).filter { seen.add(it.title.trim().lowercase()) }
            .take(MAX_RELATED)
    }
}
