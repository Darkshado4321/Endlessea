package dev.endlesssea.app.people

import org.json.JSONObject

data class PersonCard(val name: String, val role: String, val imageUrl: String?)
data class RelatedTitle(val title: String, val relation: String, val anilistId: Int?)
data class TitlePeople(
    val characters: List<PersonCard> = emptyList(),
    val staff: List<PersonCard> = emptyList(),
    val related: List<RelatedTitle> = emptyList(),
    val anilistId: Int? = null,
    val error: String? = null,
)

fun parseTitlePeople(body: String): TitlePeople = runCatching {
    val media = JSONObject(body).optJSONObject("data")?.optJSONObject("Media")
        ?: return TitlePeople(error = "Fiche personnages indisponible")
    val characters = media.optJSONObject("characters")?.optJSONArray("edges")
    val staff = media.optJSONObject("staff")?.optJSONArray("edges")
    val related = media.optJSONObject("relations")?.optJSONArray("edges")
    TitlePeople(
        anilistId = media.optInt("id").takeIf { it > 0 },
        characters = (0 until (characters?.length() ?: 0)).mapNotNull { index ->
            val edge = characters?.optJSONObject(index) ?: return@mapNotNull null
            val node = edge.optJSONObject("node") ?: return@mapNotNull null
            val name = node.optJSONObject("name")?.optString("full").orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val voice = edge.optJSONArray("voiceActors")?.optJSONObject(0)?.optJSONObject("name")?.optString("full")
            PersonCard(name, listOfNotNull(edge.optString("role").takeIf { it.isNotBlank() }, voice?.let { "voix $it" }).joinToString(" · "), node.optJSONObject("image")?.optString("medium")?.takeIf { it.startsWith("https://") })
        },
        staff = (0 until (staff?.length() ?: 0)).mapNotNull { index ->
            val edge = staff?.optJSONObject(index) ?: return@mapNotNull null
            val name = edge.optJSONObject("node")?.optJSONObject("name")?.optString("full").orEmpty()
            if (name.isBlank()) return@mapNotNull null
            PersonCard(name, edge.optString("role").ifBlank { "Équipe" }, null)
        },
        related = (0 until (related?.length() ?: 0)).mapNotNull { index ->
            val edge = related?.optJSONObject(index) ?: return@mapNotNull null
            val node = edge.optJSONObject("node") ?: return@mapNotNull null
            val title = node.optJSONObject("title")?.optString("romaji").orEmpty().ifBlank { node.optJSONObject("title")?.optString("english").orEmpty() }
            if (title.isBlank()) return@mapNotNull null
            RelatedTitle(title, relationLabel(edge.optString("relationType")), node.optInt("id").takeIf { it > 0 })
        },
    )
}.getOrDefault(TitlePeople(error = "Fiche personnages illisible"))

fun relationLabel(raw: String): String = when (raw) {
    "PREQUEL" -> "Précédent"
    "SEQUEL" -> "Suite"
    "SIDE_STORY" -> "Histoire liée"
    "PARENT" -> "Œuvre mère"
    "ALTERNATIVE" -> "Version alternative"
    "SPIN_OFF" -> "Spin-off"
    "SUMMARY" -> "Résumé"
    "CHARACTER" -> "Même personnage"
    "OTHER" -> "Lié"
    else -> raw.lowercase().replace('_', ' ').replaceFirstChar { it.titlecase() }
}
