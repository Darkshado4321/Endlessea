package dev.endlesssea.app.people

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Une oeuvre dans laquelle un personnage apparait. */
data class CharacterAppearance(
    val title: String,
    val coverUrl: String? = null,
    val year: Int? = null,
    val format: String? = null,
)

/** Fiche complete d'un personnage, telle qu'affichee en touchant un casting. */
data class CharacterProfile(
    val name: String,
    val nativeName: String? = null,
    val imageUrl: String? = null,
    val description: String = "",
    val favourites: Int = 0,
    val appearances: List<CharacterAppearance> = emptyList(),
    val voiceActor: String? = null,
    val error: String? = null,
    val loading: Boolean = false,
)

/**
 * Va chercher sur AniList de quoi remplir une fiche de personnage.
 *
 * Les castings etaient affiches mais inertes : on voyait un nom et une photo
 * sans pouvoir aller plus loin. On interroge AniList par nom, en restreignant
 * a l'oeuvre d'origine quand elle est connue, pour eviter les homonymes.
 */
class CharacterLookup(private val http: OkHttpClient) {

    suspend fun profile(name: String, fromTitle: String? = null): CharacterProfile =
        withContext(Dispatchers.IO) {
            runCatching { fetch(name, fromTitle) }.getOrElse {
                CharacterProfile(name = name, error = "Fiche du personnage indisponible")
            }
        }

    private fun fetch(name: String, fromTitle: String?): CharacterProfile {
        val body = post(query(name))
        val page = JSONObject(body)
            .optJSONObject("data")?.optJSONObject("Page")
            ?: return CharacterProfile(name = name, error = "Réponse inattendue d'AniList")
        val chars = page.optJSONArray("characters")
        if (chars == null || chars.length() == 0) {
            return CharacterProfile(name = name, error = "Aucune fiche trouvée pour ce personnage")
        }

        // Plusieurs personnages peuvent porter le meme nom : on retient celui
        // dont une des oeuvres correspond a la fiche d'ou l'on vient.
        var best = chars.optJSONObject(0)
        if (!fromTitle.isNullOrBlank()) {
            val needle = fromTitle.lowercase()
            for (i in 0 until chars.length()) {
                val c = chars.optJSONObject(i) ?: continue
                val nodes = c.optJSONObject("media")?.optJSONArray("nodes") ?: continue
                val hit = (0 until nodes.length()).any { j ->
                    val titles = nodes.optJSONObject(j)?.optJSONObject("title")
                    listOfNotNull(
                        titles?.optString("romaji"),
                        titles?.optString("english"),
                        titles?.optString("native"),
                    ).any { it.isNotBlank() && (it.lowercase().contains(needle) || needle.contains(it.lowercase())) }
                }
                if (hit) { best = c; break }
            }
        }
        val c = best ?: return CharacterProfile(name = name, error = "Aucune fiche trouvée")

        val nameObj = c.optJSONObject("name")
        val nodes = c.optJSONObject("media")?.optJSONArray("nodes")
        val appearances = buildList {
            for (i in 0 until (nodes?.length() ?: 0)) {
                val m = nodes?.optJSONObject(i) ?: continue
                val titles = m.optJSONObject("title")
                val label = listOfNotNull(
                    titles?.optString("english")?.takeIf { it.isNotBlank() && it != "null" },
                    titles?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" },
                ).firstOrNull() ?: continue
                add(
                    CharacterAppearance(
                        title = label,
                        coverUrl = m.optJSONObject("coverImage")?.optString("large")?.takeIf { it.isNotBlank() && it != "null" },
                        year = m.optInt("seasonYear").takeIf { it > 0 },
                        format = m.optString("format").takeIf { it.isNotBlank() && it != "null" },
                    ),
                )
            }
        }.distinctBy { it.title }

        return CharacterProfile(
            name = nameObj?.optString("full")?.takeIf { it.isNotBlank() && it != "null" } ?: name,
            nativeName = nameObj?.optString("native")?.takeIf { it.isNotBlank() && it != "null" },
            imageUrl = c.optJSONObject("image")?.optString("large")?.takeIf { it.isNotBlank() && it != "null" },
            description = c.optString("description").orEmpty().cleanAniListMarkup(),
            favourites = c.optInt("favourites"),
            appearances = appearances,
        )
    }

    private fun query(name: String): String {
        val safe = JSONObject.quote(name)
        return """
            query { Page(perPage: 5) { characters(search: $safe, sort: SEARCH_MATCH) {
                name { full native }
                image { large }
                description(asHtml: false)
                favourites
                media(perPage: 24, sort: POPULARITY_DESC) { nodes {
                    title { romaji english native }
                    coverImage { large }
                    seasonYear
                    format
                } }
            } } }
        """.trimIndent()
    }

    private fun post(query: String): String {
        val payload = JSONObject().put("query", query).toString()
        val request = Request.Builder().url("https://graphql.anilist.co")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json")
            .build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("AniList indisponible")
            response.body?.string().orEmpty()
        }
    }
}

/** AniList renvoie du pseudo-markdown : on le ramene a du texte lisible. */
internal fun String.cleanAniListMarkup(): String = this
    .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
    .replace(Regex("<[^>]+>"), "")
    .replace(Regex("~!|!~"), "")
    .replace(Regex("__([^_]+)__"), "$1")
    .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()
