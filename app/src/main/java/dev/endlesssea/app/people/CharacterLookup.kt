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
    /**
     * §personnes : vrai quand la fiche decrit une PERSONNE (doubleur,
     * interprete, auteur) et non un personnage. la référence unifie les deux
     * sous un seul modele, ce qui rend la navigation croisee gratuite :
     * personnage -> sa voix -> les autres roles de cette voix.
     */
    val isPerson: Boolean = false,
    /** Metier, quand il est connu : « Doubleur », « Realisateur »... */
    val occupation: String? = null,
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

    private companion object {
        const val TMDB = "https://api.themoviedb.org/3"
        const val TMDB_IMG = "https://image.tmdb.org/t/p/w500"
        /** Meme clef publique que le moteur d'extensions (ES.tmdb). */
        const val TMDB_PUBLIC_KEY = "f3d757824f08ea2cff45eb8f47ca3a1e"
    }

    /**
     * AniList ne connait que l'animation japonaise : pour une serie ou un film
     * en prises de vues reelles, la recherche y revient toujours vide. On
     * bascule alors sur TMDB, qui indexe les castings de tout le reste.
     *
     * @param tmdbKey clef TMDB du compte de l'utilisateur, sinon celle du
     *   moteur d'extensions.
     */
    suspend fun profile(
        name: String,
        fromTitle: String? = null,
        tmdbKey: String? = null,
    ): CharacterProfile = withContext(Dispatchers.IO) {
        val fromAniList = runCatching { fetch(name, fromTitle) }.getOrNull()
        if (fromAniList != null && fromAniList.error == null) return@withContext fromAniList
        val fromTmdb = runCatching { fetchTmdb(name, fromTitle, tmdbKey) }.getOrNull()
        fromTmdb
            ?: fromAniList
            ?: CharacterProfile(name = name, error = "Fiche du personnage indisponible")
    }

    // --- Repli TMDB --------------------------------------------------------

    private fun fetchTmdb(name: String, fromTitle: String?, key: String?): CharacterProfile? {
        val apiKey = key?.takeIf { it.isNotBlank() } ?: TMDB_PUBLIC_KEY
        // 1. Le nom affiche est le plus souvent celui du PERSONNAGE. On part de
        //    l'oeuvre d'origine pour retrouver qui l'interprete.
        var personId: Int? = null
        var playedBy: String? = null
        var role: String? = null
        if (!fromTitle.isNullOrBlank()) {
            val q = enc(fromTitle)
            for (kind in listOf("tv", "movie")) {
                val found = getJson("$TMDB/search/$kind?api_key=$apiKey&query=$q&language=fr-FR")
                    ?.optJSONArray("results")?.optJSONObject(0)?.optInt("id")?.takeIf { it > 0 }
                    ?: continue
                val cast = getJson("$TMDB/$kind/$found/credits?api_key=$apiKey&language=fr-FR")
                    ?.optJSONArray("cast") ?: continue
                for (i in 0 until cast.length()) {
                    val c = cast.optJSONObject(i) ?: continue
                    val character = c.optString("character").orEmpty()
                    val actor = c.optString("name").orEmpty()
                    if (character.equalsLoose(name) || actor.equalsLoose(name)) {
                        personId = c.optInt("id").takeIf { it > 0 }
                        playedBy = actor.takeIf { it.isNotBlank() }
                        role = character.takeIf { it.isNotBlank() }
                        break
                    }
                }
                if (personId != null) break
            }
        }
        // 2. Sinon le nom est peut-etre directement celui de l'interprete.
        if (personId == null) {
            val hit = getJson("$TMDB/search/person?api_key=$apiKey&query=${enc(name)}&language=fr-FR")
                ?.optJSONArray("results")?.optJSONObject(0)
            personId = hit?.optInt("id")?.takeIf { it > 0 }
            playedBy = hit?.optString("name")?.takeIf { it.isNotBlank() }
        }
        val id = personId ?: return null

        val person = getJson("$TMDB/person/$id?api_key=$apiKey&language=fr-FR") ?: return null
        var bio = person.optString("biography").orEmpty()
        if (bio.isBlank()) {
            // Beaucoup de fiches n'ont pas de biographie traduite.
            bio = getJson("$TMDB/person/$id?api_key=$apiKey&language=en-US")
                ?.optString("biography").orEmpty()
        }
        val photo = person.optString("profile_path").takeIf { it.isNotBlank() && it != "null" }

        // 3. « Apparait dans » : les roles les plus vus d'abord. Le tri par
        //    popularite remontait les plateaux de television, pas les oeuvres.
        val credits = getJson("$TMDB/person/$id/combined_credits?api_key=$apiKey&language=fr-FR")
            ?.optJSONArray("cast")
        val appearances = buildList {
            for (i in 0 until (credits?.length() ?: 0)) {
                val m = credits?.optJSONObject(i) ?: continue
                val label = listOfNotNull(
                    m.optString("title").takeIf { it.isNotBlank() && it != "null" },
                    m.optString("name").takeIf { it.isNotBlank() && it != "null" },
                ).firstOrNull() ?: continue
                val date = listOfNotNull(
                    m.optString("release_date").takeIf { it.length >= 4 },
                    m.optString("first_air_date").takeIf { it.length >= 4 },
                ).firstOrNull()
                add(
                    Triple(
                        m.optInt("vote_count"),
                        CharacterAppearance(
                            title = label,
                            coverUrl = m.optString("poster_path")
                                .takeIf { it.isNotBlank() && it != "null" }?.let { "$TMDB_IMG$it" },
                            year = date?.take(4)?.toIntOrNull(),
                            format = when (m.optString("media_type")) {
                                "tv" -> "SERIE"
                                "movie" -> "FILM"
                                else -> null
                            },
                        ),
                        m.optString("character").orEmpty(),
                    ),
                )
            }
        }.sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.title }
            .take(24)

        val shown = role ?: name
        return CharacterProfile(
            name = shown,
            nativeName = playedBy?.takeIf { !it.equalsLoose(shown) },
            imageUrl = photo?.let { "$TMDB_IMG$it" },
            description = bio.cleanAniListMarkup(),
            appearances = appearances,
            voiceActor = playedBy?.takeIf { !it.equalsLoose(shown) },
        )
    }

    private fun enc(v: String) = java.net.URLEncoder.encode(v.trim(), "UTF-8")

    private fun getJson(url: String): JSONObject? = runCatching {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            response.body?.string()?.takeIf { it.isNotBlank() }?.let(::JSONObject)
        }
    }.getOrNull()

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

    /**
     * §personnes : fiche d'une PERSONNE (doubleur, interprete, auteur).
     *
     * la référence ne filtre deliberement pas `media` par type : un doubleur
     * d'animation a souvent des roles en manga audio ou en jeu, et filtrer
     * renvoie des fiches vides. On garde donc tout.
     */
    suspend fun personProfile(name: String): CharacterProfile = withContext(Dispatchers.IO) {
        runCatching { parseStaff(post(staffQuery(name)), name) }
            .getOrNull()
            ?: CharacterProfile(name = name, isPerson = true, error = "Fiche indisponible")
    }

    internal fun parseStaff(body: String, name: String): CharacterProfile {
        val page = JSONObject(body).optJSONObject("data")?.optJSONObject("Page")
            ?: return CharacterProfile(name = name, isPerson = true, error = "Réponse inattendue d'AniList")
        val list = page.optJSONArray("staff")
        if (list == null || list.length() == 0) {
            return CharacterProfile(name = name, isPerson = true, error = "Aucune fiche trouvée pour cette personne")
        }
        val st = list.optJSONObject(0)
            ?: return CharacterProfile(name = name, isPerson = true, error = "Aucune fiche trouvée")
        val nameObj = st.optJSONObject("name")
        val nodes = st.optJSONObject("characterMedia")?.optJSONArray("nodes")
            ?: st.optJSONObject("staffMedia")?.optJSONArray("nodes")
        val works = buildList {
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
            imageUrl = st.optJSONObject("image")?.optString("large")?.takeIf { it.isNotBlank() && it != "null" },
            description = st.optString("description").orEmpty().cleanAniListMarkup(),
            favourites = st.optInt("favourites"),
            appearances = works,
            isPerson = true,
            // primaryOccupations est un TABLEAU chez AniList : un optString
            // direct rendrait le JSON brut « ["Voice Actor"] » a l'ecran.
            occupation = st.optJSONArray("primaryOccupations")
                ?.optString(0)
                ?.takeIf { it.isNotBlank() && it != "null" },
        )
    }

    private fun staffQuery(name: String): String {
        val safe = JSONObject.quote(name)
        return """
            query { Page(perPage: 3) { staff(search: $safe, sort: SEARCH_MATCH) {
                name { full native }
                image { large }
                description(asHtml: false)
                favourites
                primaryOccupations
                characterMedia(perPage: 24, sort: POPULARITY_DESC) { nodes {
                    title { romaji english native }
                    coverImage { large }
                    seasonYear
                    format
                } }
            } } }
        """.trimIndent()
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

// §optimisation-vitesse : Regex pré-compilés une fois. [equalsLoose] est
// appelé pour chaque comparaison de noms de personnages ; [cleanAniListMarkup]
// pour chaque description.
private val reLooseMarks = Regex("""\p{M}+""")
private val reLooseNonAlphaNum = Regex("""[^a-z0-9]+""")
private val reBrTag = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
private val reHtmlTag = Regex("""<[^>]+>""")
private val reWarnTilde = Regex("""~!|!~""")
private val reBoldUnderscore = Regex("""__([^_]+)__""")
private val reBoldStar = Regex("""\*\*([^*]+)\*\*""")
private val reManyNewlines = Regex("""\n{3,}""")

/** Comparaison de noms tolerante aux accents, casse et ponctuation. */
internal fun String.equalsLoose(other: String): Boolean {
    fun norm(v: String) = java.text.Normalizer.normalize(v, java.text.Normalizer.Form.NFD)
        .replace(reLooseMarks, "")
        .lowercase()
        .replace(reLooseNonAlphaNum, " ")
        .trim()
    val a = norm(this)
    val b = norm(other)
    return a.isNotEmpty() && b.isNotEmpty() && (a == b || a.contains(b) || b.contains(a))
}

/** AniList renvoie du pseudo-markdown : on le ramene a du texte lisible. */
internal fun String.cleanAniListMarkup(): String = this
    .replace(reBrTag, "\n")
    .replace(reHtmlTag, "")
    .replace(reWarnTilde, "")
    .replace(reBoldUnderscore, "$1")
    .replace(reBoldStar, "$1")
    .replace(reManyNewlines, "\n\n")
    .trim()
