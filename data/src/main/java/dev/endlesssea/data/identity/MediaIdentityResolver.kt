package dev.endlesssea.data.identity

import dev.endlesssea.core.identity.CanonicalIdentity

/**
 * Représente la projection d'une fiche canonique dans une extension donnée.
 * L'identité de projection reste le couple ([extensionId], [sourceMediaId]) ;
 * elle peut donc être remplacée sans modifier la clé canonique de l'œuvre.
 */
data class SourceMediaRef(
    val extensionId: String,
    val sourceMediaId: String,
    val title: String,
    val type: String = "UNKNOWN",
    val year: Int? = null,
    val externalId: String? = null, // ex. "anilist:12345" ou "tmdb:678"
)

/** Fiche canonique locale et ses projections de sources remplaçables. */
data class CanonicalMediaGroup(
    val canonicalKey: String,
    val primaryTitle: String,
    val type: String,
    val year: Int?,
    val sources: List<SourceMediaRef>,
)

/**
 * Adaptateur de regroupement du module data vers l'unique moteur d'identité
 * de l'application, [CanonicalIdentity].
 *
 * L'ancienne implémentation entretenait un second fuzzy matcher, avec des
 * règles différentes : elle pouvait fusionner MOVIE et SERIES, ignorer des
 * identifiants externes contradictoires et produire une clé dépendante du
 * premier résultat reçu. Le regroupement ci-dessous ne considère comme
 * identiques que les verdicts certains ou forts du moteur central. Les cas
 * ambigus restent séparés et doivent être présentés à l'utilisateur.
 */
class MediaIdentityResolver(
    @Suppress("UNUSED_PARAMETER") titleSimilarityThreshold: Double = CanonicalIdentity.STRONG_THRESHOLD,
) {
    fun normalizeTitle(raw: String): String = CanonicalIdentity.normalizeTitle(raw)

    fun areSameMedia(a: SourceMediaRef, b: SourceMediaRef): Boolean =
        when (CanonicalIdentity.match(a.fingerprint(), b.fingerprint())) {
            is CanonicalIdentity.Verdict.ExactExternal,
            is CanonicalIdentity.Verdict.StrongTitle -> true
            is CanonicalIdentity.Verdict.Ambiguous,
            CanonicalIdentity.Verdict.None -> false
        }

    /**
     * Regroupe par composantes connexes afin que le résultat ne dépende pas du
     * premier membre choisi comme représentant. L'ordre des groupes suit la
     * première apparition pour préserver l'ordre d'affichage ; projections et
     * choix de clé sont déterministes à l'intérieur d'un groupe.
     */
    fun deduplicate(items: List<SourceMediaRef>): List<CanonicalMediaGroup> {
        if (items.isEmpty()) return emptyList()
        val parents = IntArray(items.size) { it }

        fun root(index: Int): Int {
            var current = index
            while (parents[current] != current) {
                parents[current] = parents[parents[current]]
                current = parents[current]
            }
            return current
        }

        fun union(left: Int, right: Int) {
            val a = root(left)
            val b = root(right)
            if (a != b) parents[b] = a
        }

        for (left in items.indices) {
            for (right in left + 1 until items.size) {
                if (areSameMedia(items[left], items[right])) union(left, right)
            }
        }

        val components = linkedMapOf<Int, MutableList<IndexedValue<SourceMediaRef>>>()
        items.forEachIndexed { index, item ->
            components.getOrPut(root(index)) { mutableListOf() }.add(IndexedValue(index, item))
        }
        return components.values
            .sortedBy { members -> members.minOf { it.index } }
            .map { indexedMembers -> group(indexedMembers.map { it.value }) }
    }

    fun similarity(a: String, b: String): Double = CanonicalIdentity.titleSimilarity(a, b)

    private fun group(members: List<SourceMediaRef>): CanonicalMediaGroup {
        val sources = members
            .distinctBy { it.extensionId to it.sourceMediaId }
            .sortedWith(compareBy(SourceMediaRef::extensionId, SourceMediaRef::sourceMediaId))
        val lead = sources.minWithOrNull(
            compareBy<SourceMediaRef> { normalizeTitle(it.title).length }
                .thenBy { normalizeTitle(it.title) }
                .thenBy(SourceMediaRef::extensionId)
                .thenBy(SourceMediaRef::sourceMediaId),
        ) ?: members.first()
        val externalKeys = sources.mapNotNull { source ->
            CanonicalIdentity.canonicalKey(source.fingerprint()).takeIf { !it.startsWith("title:") }
        }
        val canonicalKey = externalKeys.minWithOrNull(
            compareBy<String> { externalProviderRank(it.substringBefore(':')) }.thenBy { it },
        ) ?: CanonicalIdentity.canonicalKey(lead.fingerprint())
        return CanonicalMediaGroup(
            canonicalKey = canonicalKey,
            primaryTitle = lead.title,
            type = lead.type,
            year = sources.firstNotNullOfOrNull { it.year },
            sources = sources,
        )
    }

    private fun externalProviderRank(provider: String): Int =
        CanonicalIdentity.Provider.entries.indexOfFirst { it.key == provider }
            .takeIf { it >= 0 } ?: Int.MAX_VALUE

    private fun SourceMediaRef.fingerprint(): CanonicalIdentity.Fingerprint {
        val ids = externalId.orEmpty().trim().let { raw ->
            val separator = raw.indexOf(':')
            if (separator <= 0 || separator == raw.lastIndex) emptyMap()
            else mapOf(raw.substring(0, separator) to raw.substring(separator + 1))
        }
        return CanonicalIdentity.Fingerprint(
            title = title,
            year = year,
            type = type,
            externalIds = ids,
        )
    }
}
