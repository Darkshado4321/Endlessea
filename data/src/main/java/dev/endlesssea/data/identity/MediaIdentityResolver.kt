package dev.endlesssea.data.identity

import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min

/**
 * Représente une fiche média exposée par une extension donnée.
 */
data class SourceMediaRef(
    val extensionId: String,
    val sourceMediaId: String,
    val title: String,
    val type: String = "UNKNOWN",
    val year: Int? = null,
    val externalId: String? = null, // ex. "anilist:12345" ou "tmdb:678"
)

/**
 * Fiche canonique unifiée regroupant plusieurs sources équivalentes sans doublons.
 */
data class CanonicalMediaGroup(
    val canonicalKey: String,
    val primaryTitle: String,
    val type: String,
    val year: Int?,
    val sources: List<SourceMediaRef>,
)

/**
 * Reconnaît et rapproche automatiquement les contenus identiques provenant de plusieurs
 * extensions afin d'afficher une seule fiche avec toutes les sources disponibles.
 */
class MediaIdentityResolver(
    private val titleSimilarityThreshold: Double = 0.84,
) {
    fun normalizeTitle(raw: String): String {
        val noAccents = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noAccents
            .replace(Regex("\\b(saison|season|partie|part|vostfr|vf|sub|dub|hd|4k|1080p|720p)\\b"), " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun areSameMedia(a: SourceMediaRef, b: SourceMediaRef): Boolean {
        if (!a.externalId.isNullOrBlank() && a.externalId == b.externalId) return true
        if (a.year != null && b.year != null && kotlin.math.abs(a.year - b.year) > 1) return false

        val na = normalizeTitle(a.title)
        val nb = normalizeTitle(b.title)
        if (na.isBlank() || nb.isBlank()) return false
        if (na == nb) return true

        return similarity(na, nb) >= titleSimilarityThreshold
    }

    fun deduplicate(items: List<SourceMediaRef>): List<CanonicalMediaGroup> {
        val groups = mutableListOf<MutableList<SourceMediaRef>>()
        for (item in items) {
            val match = groups.firstOrNull { g -> areSameMedia(g.first(), item) }
            if (match != null) {
                if (match.none { it.extensionId == item.extensionId && it.sourceMediaId == item.sourceMediaId }) {
                    match.add(item)
                }
            } else {
                groups.add(mutableListOf(item))
            }
        }
        return groups.map { members ->
            val lead = members.first()
            val key = lead.externalId?.takeIf { it.isNotBlank() }
                ?: "norm:${normalizeTitle(lead.title)}:${lead.year ?: 0}"
            CanonicalMediaGroup(
                canonicalKey = key,
                primaryTitle = lead.title,
                type = lead.type,
                year = members.firstNotNullOfOrNull { it.year },
                sources = members.toList(),
            )
        }
    }

    fun similarity(a: String, b: String): Double {
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshtein(a, b)
        return 1.0 - (dist.toDouble() / maxLen.toDouble())
    }

    private fun levenshtein(a: String, b: String): Int {
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[b.length]
    }
}
