package dev.endlesssea.app.ui.extensions

import java.text.Normalizer

/**
 * Recherche locale tolérante pour les catalogues d'extensions.
 *
 * Les grands index restent utilisables parce qu'ils cherchent dans plusieurs
 * facettes à la fois et classent les correspondances au lieu de faire un
 * simple `contains`. Ici, aucun appel réseau ni index lourd : accents,
 * ponctuation et ordre des mots sont normalisés, puis chaque terme doit être
 * présent dans le nom, la description, l'identifiant ou les langues.
 *
 * @return un score de pertinence, ou `null` si l'entrée ne correspond pas.
 */
internal fun extensionSearchScore(
    name: String,
    description: String,
    id: String,
    languages: Collection<String>,
    query: String,
): Int? {
    val q = normalizeCatalogText(query)
    if (q.isBlank()) return 0

    val normalizedName = normalizeCatalogText(name)
    val normalizedDescription = normalizeCatalogText(description)
    val normalizedId = normalizeCatalogText(id)
    val normalizedLanguages = normalizeCatalogText(languages.joinToString(" "))
    val haystack = "$normalizedName $normalizedDescription $normalizedId $normalizedLanguages"
    val terms = q.split(' ').filter(String::isNotBlank)
    if (terms.any { it !in haystack }) return null

    var score = when {
        normalizedName == q -> 1_200
        normalizedName.startsWith(q) -> 900
        q in normalizedName -> 700
        normalizedId == q -> 620
        normalizedId.startsWith(q) -> 540
        q in normalizedId -> 460
        q in normalizedDescription -> 300
        else -> 160
    }
    terms.forEach { term ->
        score += when {
            normalizedName.startsWith(term) -> 90
            term in normalizedName -> 65
            term in normalizedId -> 35
            term in normalizedLanguages -> 20
            else -> 10
        }
    }
    // À score égal, les noms courts et précis passent avant les longues
    // descriptions qui contiennent le terme par hasard.
    score -= (normalizedName.length / 12).coerceAtMost(30)
    return score
}

internal fun normalizeCatalogText(value: String): String = Normalizer
    .normalize(value, Normalizer.Form.NFD)
    .replace("\\p{Mn}+".toRegex(), "")
    .lowercase()
    .replace("[^a-z0-9]+".toRegex(), " ")
    .trim()
    .replace("\\s+".toRegex(), " ")
