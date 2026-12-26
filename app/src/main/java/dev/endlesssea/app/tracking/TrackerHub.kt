package dev.endlesssea.app.tracking

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Créneau du programme, de préférence issu de la liste du tracker. */
data class AiringSlot(
    val mediaId: String,
    val title: String,
    val posterUrl: String?,
    val episode: Int,
    val airingAtEpochSec: Long,
    val fromLibrary: Boolean,
    /** anime, series ou film. Le calendrier public ne dépend pas d'un compte. */
    val kind: String = "anime",
    val detail: String? = null,
)

data class NewsArticle(
    val title: String,
    val url: String,
    val summary: String,
    val published: String?,
    /** Miniature éditoriale quand la source en fournit une. */
    val imageUrl: String? = null,
)

data class ThemeVideo(val label: String, val url: String)

data class ThemeSong(
    val kind: String,
    val sequence: Int?,
    val title: String,
    val videoUrl: String?,
    val artist: String? = null,
    val qualities: List<ThemeVideo> = emptyList(),
)

data class TitleExtras(
    val connected: Boolean = false,
    val loading: Boolean = false,
    val anilistId: Int? = null,
    val malId: Int? = null,
    val trailerUrl: String? = null,
    val nextEpisode: Int? = null,
    val nextAiringAtEpochSec: Long? = null,
    val news: List<NewsArticle> = emptyList(),
    val themes: List<ThemeSong> = emptyList(),
    val error: String? = null,
) {
    val openings get() = themes.filter { it.kind == "OP" }
    val endings get() = themes.filter { it.kind == "ED" }
    val hasContent get() = nextEpisode != null || news.isNotEmpty() || themes.isNotEmpty() || !trailerUrl.isNullOrBlank()
}

data class ScheduleDay(
    val key: String,
    val label: String,
    val slots: List<AiringSlot>,
)

private val DAY_KEY = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val DAY_LABEL = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.FRENCH)
private val HOUR_LABEL = DateTimeFormatter.ofPattern("HH:mm")

fun formatAiringHour(epochSec: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochSecond(epochSec).atZone(zone).format(HOUR_LABEL)

fun groupSchedule(
    slots: List<AiringSlot>,
    nowSec: Long = System.currentTimeMillis() / 1000,
    zone: ZoneId = ZoneId.systemDefault(),
): List<ScheduleDay> {
    val today = Instant.ofEpochSecond(nowSec).atZone(zone).toLocalDate()
    return slots.sortedBy { it.airingAtEpochSec }
        .groupBy { Instant.ofEpochSecond(it.airingAtEpochSec).atZone(zone).toLocalDate() }
        .entries
        .sortedBy { it.key }
        .map { (date, daySlots) ->
            val label = when (date) {
                today -> "Aujourd'hui"
                today.plusDays(1) -> "Demain"
                else -> date.format(DAY_LABEL).replaceFirstChar { it.titlecase(Locale.FRENCH) }
            }
            ScheduleDay(date.format(DAY_KEY), label, daySlots)
        }
}

fun parseAniListLibrarySchedule(body: String): List<AiringSlot> = runCatching {
    val list = JSONObject(body).optJSONObject("data")
        ?.optJSONObject("Page")
        ?.optJSONArray("mediaList")
        ?: return emptyList()
    (0 until list.length()).mapNotNull { index ->
        val row = list.optJSONObject(index) ?: return@mapNotNull null
        val media = row.optJSONObject("media") ?: return@mapNotNull null
        val next = media.optJSONObject("nextAiringEpisode") ?: return@mapNotNull null
        val whenSec = next.optLong("airingAt")
        if (whenSec <= 0L) return@mapNotNull null
        airingFromMedia(media, next.optInt("episode"), whenSec, fromLibrary = true)
    }
}.getOrDefault(emptyList())

fun parseAniListWeekSchedule(body: String): List<AiringSlot> = runCatching {
    val page = JSONObject(body).optJSONObject("data")?.optJSONObject("Page") ?: return emptyList()
    val list = page.optJSONArray("airingSchedules") ?: return emptyList()
    (0 until list.length()).mapNotNull { index ->
        val row = list.optJSONObject(index) ?: return@mapNotNull null
        val media = row.optJSONObject("media") ?: return@mapNotNull null
        val whenSec = row.optLong("airingAt")
        if (whenSec <= 0L) return@mapNotNull null
        airingFromMedia(media, row.optInt("episode"), whenSec, fromLibrary = false)
    }
}.getOrDefault(emptyList())

fun anilistWeekHasNext(body: String): Boolean = runCatching {
    JSONObject(body).optJSONObject("data")?.optJSONObject("Page")
        ?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true
}.getOrDefault(false)

fun parseAniListViewerId(body: String): Int? = runCatching {
    JSONObject(body).optJSONObject("data")?.optJSONObject("Viewer")?.optInt("id")?.takeIf { it > 0 }
}.getOrNull()

fun parseMalWatchingTitles(body: String): List<String> = runCatching {
    val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
    (0 until data.length()).mapNotNull { index ->
        data.optJSONObject(index)?.optJSONObject("node")?.optString("title")?.takeIf { it.isNotBlank() }
    }
}.getOrDefault(emptyList())

fun markLibrarySlots(week: List<AiringSlot>, libraryIds: Set<String>, libraryTitles: Set<String>): List<AiringSlot> {
    val titles = libraryTitles.map { normalizeTitle(it) }.toSet()
    return week.map { slot ->
        if (slot.mediaId in libraryIds || normalizeTitle(slot.title) in titles) slot.copy(fromLibrary = true) else slot
    }
}

private fun rssImageUrl(block: String): String? {
    val candidates = listOf(
        Regex("""(?is)<media:content[^>]+url=[\"']([^\"']+)[\"']"""),
        Regex("""(?is)<media:thumbnail[^>]+url=[\"']([^\"']+)[\"']"""),
        Regex("""(?is)<enclosure[^>]+url=[\"']([^\"']+)[\"'][^>]*type=[\"']image/[^\"']+[\"']"""),
        Regex("""(?is)<img[^>]+src=[\"']([^\"']+)[\"']"""),
    )
    return candidates.asSequence()
        .mapNotNull { it.find(block)?.groupValues?.getOrNull(1) }
        .map { it.replace("&amp;", "&").trim() }
        .firstOrNull { it.startsWith("https://") }
}

fun parseAnnRss(xml: String): List<NewsArticle> {
    val items = Regex("(?s)<item>(.*?)</item>").findAll(xml)
    return items.mapNotNull { match ->
        val block = match.groupValues[1]
        val title = rssText(block, "title")
        val url = rssText(block, "link")
        if (title.isBlank() || !url.startsWith("https://")) return@mapNotNull null
        NewsArticle(
            title = title,
            url = url,
            summary = rssText(block, "description").replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim().take(280),
            published = rssText(block, "pubDate").takeIf { it.isNotBlank() },
            imageUrl = rssImageUrl(block),
        )
    }.take(24).toList()
}

fun parseJikanNews(body: String): List<NewsArticle> = runCatching {
    val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
    (0 until data.length()).mapNotNull { index ->
        val row = data.optJSONObject(index) ?: return@mapNotNull null
        val url = row.optString("url")
        val title = row.optString("title")
        if (title.isBlank() || !url.startsWith("https://")) return@mapNotNull null
        NewsArticle(
            title = title,
            url = url,
            summary = row.optString("excerpt").replace(Regex("\\s+"), " ").trim().take(280),
            published = row.optString("date").takeIf { it.isNotBlank() },
            imageUrl = row.optJSONObject("images")
                ?.optJSONObject("jpg")
                ?.optString("image_url")
                ?.takeIf { it.startsWith("https://") },
        )
    }.take(8)
}.getOrDefault(emptyList())

/**
 * §11 musique — source de repli pour les génériques.
 *
 * AnimeThemes.moe est la meilleure source : elle donne les fichiers vidéo,
 * donc l'écoute et le téléchargement. Mais elle est **unique**, et quand elle
 * ne répond pas, la section musique est entièrement vide — l'utilisateur ne
 * sait même pas que le titre a un opening.
 *
 * Jikan (MyAnimeList) n'a pas de fichiers, mais il a les **noms** des
 * chansons et leurs interprètes. Mieux vaut « Opening 1 — Guren no Yumiya,
 * par Linked Horizon, métadonnées seulement » que rien du tout : la fiche
 * reste informative, et le nom suffit à chercher le morceau ailleurs.
 *
 * Le format de Jikan est une phrase, pas une structure :
 *
 *     1 : "Guren no Yumiya" by Linked Horizon (eps 1-13)
 *
 * Les champs sont donc extraits du texte, avec toutes ses irrégularités :
 * numéro parfois absent, guillemets parfois droits et parfois typographiques,
 * « by » parfois manquant, plage d'épisodes facultative.
 */
fun parseJikanThemes(body: String): List<ThemeSong> = runCatching {
    val data = JSONObject(body).optJSONObject("data") ?: return emptyList()
    buildList {
        addAll(jikanThemeList(data.optJSONArray("openings"), "OP"))
        addAll(jikanThemeList(data.optJSONArray("endings"), "ED"))
    }
}.getOrDefault(emptyList())

private fun jikanThemeList(array: JSONArray?, kind: String): List<ThemeSong> {
    if (array == null) return emptyList()
    return (0 until array.length()).mapNotNull { index ->
        parseJikanThemeLine(array.optString(index), kind)
    }.distinctBy { "${it.sequence}:${it.title}" }
}

/** Visible pour les tests : toute la fragilité du repli tient dans cette ligne de texte. */
internal fun parseJikanThemeLine(raw: String?, kind: String): ThemeSong? {
    var line = raw?.trim().orEmpty()
    if (line.isBlank() || line == "null") return null

    // « 1:... » — le numero, quand il est la.
    var sequence: Int? = null
    val numbered = Regex("""^(\d{1,2})\s*[:.]\s*(.+)$""").find(line)
    if (numbered != null) {
        sequence = numbered.groupValues[1].toIntOrNull()
        line = numbered.groupValues[2].trim()
    }

    // « (eps 1-13) » en fin de ligne : utile a l'oeil, parasite dans un titre.
    line = line.replace(Regex("""\s*\((?:eps?|ep)\.?\s*[^)]*\)\s*$""", RegexOption.IGNORE_CASE), "").trim()

    // Les guillemets peuvent etre droits ou typographiques selon les fiches.
    // ATTENTION : dans une chaine brute Kotlin, \uXXXX n'est PAS interprete.
    // Les guillemets typographiques sont donc ecrits litteralement.
    val quoted = Regex("""["“‘]([^"”’]+)["”’]""").find(line)
    var title: String
    var artist: String?
    if (quoted != null) {
        title = quoted.groupValues[1].trim()
        val after = line.substring(quoted.range.last + 1).trim()
        artist = after.removePrefix("by").trim().ifBlank { null }
    } else {
        // Sans guillemets, « by » separe encore le titre de l'interprete.
        val split = Regex("""\sby\s""", RegexOption.IGNORE_CASE).split(line, limit = 2)
        title = split[0].trim()
        artist = split.getOrNull(1)?.trim()?.ifBlank { null }
    }
    // Un interprete vide ne doit pas s'afficher comme une chaine mysterieuse.
    artist = artist?.trim(',', '-', ' ')?.takeIf { it.isNotBlank() && it != "null" }
    if (title.isBlank()) return null
    return ThemeSong(kind = kind, sequence = sequence, title = title, videoUrl = null, artist = artist)
}

fun parseAniListMediaExtras(body: String): TitleExtras = runCatching {
    val data = JSONObject(body).optJSONObject("data") ?: return TitleExtras()
    val media = data.optJSONObject("Media")
        ?: data.optJSONObject("Page")?.optJSONArray("media")?.optJSONObject(0)
        ?: return TitleExtras()
    val trailer = media.optJSONObject("trailer")
    val site = trailer?.optString("site").orEmpty()
    val trailerId = trailer?.optString("id").orEmpty()
    val trailerUrl = when {
        trailerId.isBlank() || trailerId == "null" -> null
        site.equals("youtube", true) || site.isBlank() ->
            trailerId.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }?.let { "https://www.youtube.com/watch?v=$it" }
        else -> null
    }
    val next = media.optJSONObject("nextAiringEpisode")
    TitleExtras(
        anilistId = media.optInt("id").takeIf { it > 0 },
        malId = media.optInt("idMal").takeIf { it > 0 },
        trailerUrl = trailerUrl,
        nextEpisode = next?.optInt("episode")?.takeIf { it > 0 },
        nextAiringAtEpochSec = next?.optLong("airingAt")?.takeIf { it > 0L },
    )
}.getOrDefault(TitleExtras())

fun parseAnimeThemes(body: String): List<ThemeSong> = runCatching {
    val root = JSONObject(body)
    val anime = root.optJSONArray("anime")
        ?: root.optJSONObject("anime")?.let { JSONArray().put(it) }
        ?: return emptyList()
    buildList {
        for (i in 0 until anime.length()) {
            val themes = anime.optJSONObject(i)?.optJSONArray("animethemes") ?: continue
            for (j in 0 until themes.length()) {
                val theme = themes.optJSONObject(j) ?: continue
                val kind = theme.optString("type").uppercase(Locale.ROOT)
                if (kind != "OP" && kind != "ED") continue
                val song = theme.optJSONObject("song")
                val title = song?.optString("title").orEmpty().ifBlank { theme.optString("slug") }
                val artist = songArtist(song)
                val videos = themeVideos(theme.optJSONArray("animethemeentries"))
                add(ThemeSong(kind, theme.optInt("sequence").takeIf { it > 0 }, title.ifBlank { kind }, videos.firstOrNull()?.url, artist, videos))
            }
        }
    }.distinctBy { "${it.kind}:${it.sequence}:${it.title}" }
}.getOrDefault(emptyList())

private fun songArtist(song: JSONObject?): String? {
    val artists = song?.optJSONArray("artists") ?: return null
    return (0 until artists.length()).mapNotNull { index ->
        artists.optJSONObject(index)?.optString("name")?.takeIf { it.isNotBlank() && it != "null" }
            ?: artists.optString(index).takeIf { it.isNotBlank() && it != "null" }
    }.distinct().take(2).joinToString(", ").takeIf { it.isNotBlank() }
}

private fun themeVideos(entries: JSONArray?): List<ThemeVideo> {
    if (entries == null) return emptyList()
    val found = mutableListOf<ThemeVideo>()
    for (i in 0 until entries.length()) {
        val videos = entries.optJSONObject(i)?.optJSONArray("videos") ?: continue
        for (j in 0 until videos.length()) {
            val video = videos.optJSONObject(j) ?: continue
            val link = video.optString("link")
            val ext = link.substringAfterLast('.').substringBefore('?').lowercase()
            if (!link.startsWith("https://") || ext !in setOf("mp4", "webm", "m3u8")) continue
            val label = video.optInt("resolution").takeIf { it > 0 }?.let { "${it}p" }
                ?: video.optString("source").takeIf { it.isNotBlank() && it != "null" }
                ?: ext.uppercase(Locale.ROOT)
            found += ThemeVideo(label, link)
        }
    }
    return found.distinctBy { it.url }.sortedByDescending { it.label.filter(Char::isDigit).toIntOrNull() ?: 0 }
}

fun parseTvMazeSchedule(body: String): List<AiringSlot> = runCatching {
    val list = JSONArray(body)
    (0 until list.length()).mapNotNull { index ->
        val row = list.optJSONObject(index) ?: return@mapNotNull null
        val show = row.optJSONObject("show") ?: row.optJSONObject("_embedded")?.optJSONObject("show") ?: return@mapNotNull null
        val title = show.optString("name")
        if (title.isBlank() || title == "null") return@mapNotNull null
        val stamp = row.optString("airstamp").ifBlank { row.optString("airdate") }
        val whenSec = runCatching { Instant.parse(stamp).epochSecond }.getOrElse {
            runCatching {
                java.time.LocalDate.parse(row.optString("airdate")).atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
            }.getOrDefault(0L)
        }
        if (whenSec <= 0L) return@mapNotNull null
        val season = row.optInt("season")
        val number = row.optInt("number")
        val image = row.optJSONObject("image")?.optString("medium")
            ?: show.optJSONObject("image")?.optString("medium")
        AiringSlot(
            mediaId = "tvmaze:" + show.optInt("id"),
            title = title,
            posterUrl = image?.takeIf { it.startsWith("https://") },
            episode = number,
            airingAtEpochSec = whenSec,
            fromLibrary = false,
            kind = "series",
            detail = buildString {
                append("Série")
                if (season > 0 && number > 0) append(" · S$season E$number")
            },
        )
    }
}.getOrDefault(emptyList())

fun parseAniListMovies(body: String, nowSec: Long = System.currentTimeMillis() / 1000): List<AiringSlot> = runCatching {
    val media = JSONObject(body).optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media") ?: return emptyList()
    val zone = ZoneId.systemDefault()
    (0 until media.length()).mapNotNull { index ->
        val row = media.optJSONObject(index) ?: return@mapNotNull null
        val start = row.optJSONObject("startDate") ?: return@mapNotNull null
        val year = start.optInt("year")
        val month = start.optInt("month")
        val day = start.optInt("day").takeIf { it > 0 } ?: 1
        if (year <= 0 || month <= 0) return@mapNotNull null
        val whenSec = runCatching { java.time.LocalDate.of(year, month, day).atStartOfDay(zone).toEpochSecond() }.getOrDefault(0L)
        if (whenSec <= 0L || whenSec !in (nowSec - 21 * 86400)..(nowSec + 70 * 86400)) return@mapNotNull null
        airingFromMedia(row, 1, whenSec, false)?.copy(kind = "film", detail = "Film")
    }
}.getOrDefault(emptyList())

fun parseTmdbDated(body: String, kind: String): List<AiringSlot> = runCatching {
    val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
    val zone = ZoneId.systemDefault()
    (0 until results.length()).mapNotNull { index ->
        val row = results.optJSONObject(index) ?: return@mapNotNull null
        val title = row.optString("title").ifBlank { row.optString("name") }
        if (title.isBlank() || title == "null") return@mapNotNull null
        val date = row.optString("release_date").ifBlank { row.optString("first_air_date") }
        val whenSec = runCatching { java.time.LocalDate.parse(date).atStartOfDay(zone).toEpochSecond() }.getOrDefault(0L)
        if (whenSec <= 0L) return@mapNotNull null
        val poster = row.optString("poster_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w342$it" }
        AiringSlot(
            mediaId = "tmdb:$kind:" + row.optInt("id"),
            title = title,
            posterUrl = poster,
            episode = 0,
            airingAtEpochSec = whenSec,
            fromLibrary = false,
            kind = kind,
            detail = if (kind == "film") "Film" else "Série",
        )
    }
}.getOrDefault(emptyList())

private fun airingFromMedia(media: JSONObject, episode: Int, whenSec: Long, fromLibrary: Boolean): AiringSlot? {
    val title = media.optJSONObject("title")?.optString("userPreferred").orEmpty().ifBlank {
        media.optJSONObject("title")?.optString("romaji").orEmpty()
    }
    if (title.isBlank()) return null
    val format = media.optString("format")
    return AiringSlot(
        mediaId = media.optInt("id").toString(),
        title = title,
        posterUrl = media.optJSONObject("coverImage")?.optString("large")?.takeIf { it.startsWith("https://") },
        episode = episode,
        airingAtEpochSec = whenSec,
        fromLibrary = fromLibrary,
        kind = if (format.equals("MOVIE", true)) "film" else "anime",
        detail = formatDetail(format),
    )
}

private fun formatDetail(format: String): String? = when (format.uppercase(Locale.ROOT)) {
    "MOVIE" -> "Film"
    "TV", "TV_SHORT" -> "Série"
    "ONA" -> "ONA"
    "OVA" -> "OVA"
    "SPECIAL" -> "Spécial"
    "MUSIC" -> "Clip"
    else -> null
}

private fun rssText(block: String, tag: String): String {
    val raw = Regex("(?s)<$tag[^>]*>(.*?)</$tag>").find(block)?.groupValues?.get(1).orEmpty()
    return dev.endlesssea.core.text.HtmlEntities.decodeRequired(
        raw.removePrefix("<![CDATA[").removeSuffix("]]>").trim(),
    )
}

internal fun normalizeTitle(value: String): String = value.lowercase(Locale.ROOT)
    .replace(Regex("[^a-z0-9]+"), " ")
    .trim()

/**
 * Grille AnimeSchedule (sub ou dub). Les retards restent visibles dans le détail
 * au lieu d'être confondus avec l'heure d'origine.
 */
fun parseAnimeScheduleTimetable(json: String, audio: String): List<AiringSlot> = runCatching {
    val trimmed = json.trim()
    val array = when {
        trimmed.startsWith("[") -> JSONArray(trimmed)
        else -> JSONObject(trimmed).optJSONArray("data") ?: JSONObject(trimmed).optJSONArray("items") ?: JSONArray()
    }
    val label = if (audio.equals("dub", true)) "DUB" else "SUB"
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val title = item.optString("english").takeIf { it.isNotBlank() && it != "null" }
            ?: item.optString("title").takeIf { it.isNotBlank() && it != "null" }
            ?: item.optString("romaji").takeIf { it.isNotBlank() }
            ?: return@mapNotNull null
        val episode = item.optInt("episodeNumber", 0).takeIf { it > 0 } ?: return@mapNotNull null
        val delayedUntil = scheduleEpoch(item.optString("delayedUntil"))
        val episodeAt = scheduleEpoch(item.optString("episodeDate"))
        val at = delayedUntil ?: episodeAt ?: return@mapNotNull null
        val delay = item.optString("delayedText").takeIf { it.isNotBlank() && it != "null" }
        val route = item.optString("route").ifBlank { title }
        AiringSlot(
            mediaId = "as:$audio:$route:$episode",
            title = title,
            posterUrl = item.optString("imageVersionRoute").takeIf { it.startsWith("http") },
            episode = episode,
            airingAtEpochSec = at,
            fromLibrary = false,
            kind = "anime",
            detail = if (delay.isNullOrBlank()) label else "$label · retard : $delay",
        )
    }
}.getOrDefault(emptyList())

/** Garde le dub et les retards ; n'ajoute pas un sub déjà présent dans la semaine AniList. */
fun scheduleAdditions(existing: List<AiringSlot>, extra: List<AiringSlot>): List<AiringSlot> {
    val known = existing.map { normalizeTitle(it.title) to it.episode }.toSet()
    return extra.filter { slot ->
        val dubbed = slot.detail?.contains("DUB", ignoreCase = true) == true
        val delayed = slot.detail?.contains("retard", ignoreCase = true) == true
        dubbed || delayed || (normalizeTitle(slot.title) to slot.episode) !in known
    }
}

private fun scheduleEpoch(raw: String?): Long? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return runCatching { Instant.parse(raw).epochSecond }.getOrNull()
}
