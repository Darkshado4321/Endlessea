package dev.endlesssea.data.backup

import org.json.JSONArray
import org.json.JSONObject

/**
 * §p6-backup (ES-143) — import de sauvegardes d'autres applications, dans
 * les formats **lisibles** seulement : aucun nouveau format d'extension,
 * aucune bibliothèque ajoutée.
 *
 * Formats reconnus (détection par le contenu, jamais par l'extension) :
 *  - export XML MyAnimeList (`<myanimelist>`: entrées anime et manga) ;
 *  - export JSON AniList (listes d'entrées avec média typé) ;
 *  - sauvegarde JSON favoris/historique (objets
 *    « manga » : lus pour compter, presque tout y est de la lecture) ;
 *  - JSON générique : tableau d'objets `{title, progress, status, type}`;
 *  - CSV générique avec en-tête `title,progress,status,type` (colonnes
 *    optionnelles sauf title, guillemets RFC 4180 de base).
 *
 * Consigne « sans manga » : toute entrée de lecture (manga, manhwa,
 * manhua, webtoon, novel, light novel…) est **ignorée et comptée**, jamais
 * importée, et le compte est montré dans l'aperçu avant toute écriture.
 *
 * Le format binaire protobuf compressé de certaines sauvegardes tierces
 * (`.tachibk`) n'est pas lisible sans schéma ni bibliothèque : il est
 * détecté (gzip) et refusé avec explication, pas deviné.
 *
 * Logique pure : aucun accès base ici. La fusion (doublons, progression
 * max, statut le plus riche) est planifiée par [ForeignImportMerger] et
 * exécutée par le module app dans le profil actif.
 */
object ForeignBackupImport {

    const val MAX_BYTES = 20L * 1024L * 1024L
    const val MAX_ENTRIES = 20_000

    enum class SourceFormat(val label: String) {
        MAL_XML("Export XML MyAnimeList"),
        ANILIST_JSON("Export JSON AniList"),
        FAVORITES_JSON("Sauvegarde JSON favoris/historique"),
        GENERIC_JSON("JSON générique"),
        GENERIC_CSV("CSV générique"),
    }

    /** Une entrée vidéo importable, normalisée. */
    data class Entry(
        val title: String,
        val type: String, // ANIME / FILMS / SERIES / OVA / ONA
        val progress: Int = 0,
        val totalEpisodes: Int? = null,
        val status: String = "PLANNING", // WATCHING/COMPLETED/PLANNING/DROPPED/PAUSED
        val favorite: Boolean = false,
        val year: Int? = null,
        val posterUrl: String? = null,
        val score: Double? = null,
    )

    data class Preview(
        val format: SourceFormat,
        val entries: List<Entry>,
        /** Entrées de lecture ignorées (sans manga), comptées. */
        val mangaIgnored: Int,
        /** Entrées illisibles ou sans titre, comptées. */
        val unreadable: Int,
        /** Doublons internes au fichier (même titre+type), fusionnés. */
        val internalDuplicates: Int,
    ) {
        val importableCount: Int get() = entries.size
    }

    /** Vrai si le contenu ressemble à un conteneur binaire compressé. */
    fun looksBinary(raw: String): Boolean {
        if (raw.isEmpty()) return false
        // En-tête gzip relu en texte (1f 8b) ou densité de caractères de contrôle.
        if (raw.length >= 2 && raw[0].code == 0x1F && raw[1].code == 0x8B) return true
        val sample = raw.take(512)
        val control = sample.count { it.code < 9 || it.code in 14..31 }
        return control > sample.length / 10
    }

    fun isReadingType(raw: String?): Boolean {
        val type = raw?.trim()?.uppercase().orEmpty()
        return type in setOf(
            "MANGA", "MANHWA", "MANHUA", "WEBTOON", "NOVEL", "LIGHT_NOVEL",
            "LIGHTNOVEL", "BOOK", "COMIC", "ONE_SHOT", "DOUJINSHI",
        ) || type.contains("MANGA") || type.contains("NOVEL")
    }

    /** Normalise un type vidéo ; null si lecture ou inconnu non vidéo. */
    fun normalizeVideoType(raw: String?): String? = when (raw?.trim()?.uppercase()) {
        null, "", "ANIME", "TV", "TV_SHORT" -> "ANIME"
        "MOVIE", "FILM", "FILMS" -> "FILMS"
        "SERIES", "SERIE", "SÉRIE", "SHOW" -> "SERIES"
        "OVA" -> "OVA"
        "ONA" -> "ONA"
        "SPECIAL", "MUSIC", "CM", "PV" -> "OVA"
        else -> if (isReadingType(raw)) null else "ANIME"
    }

    fun normalizeStatus(raw: String?): String = when (
        raw?.trim()?.uppercase()?.replace(' ', '_')?.replace('-', '_')
    ) {
        "WATCHING", "CURRENT", "IN_PROGRESS", "EN_COURS", "1" -> "WATCHING"
        "COMPLETED", "COMPLETE", "FINISHED", "TERMINÉ", "TERMINE", "2" -> "COMPLETED"
        "DROPPED", "ABANDONED", "ABANDONNÉ", "4" -> "DROPPED"
        "PAUSED", "ON_HOLD", "EN_PAUSE", "3" -> "PAUSED"
        "REPEATING", "REWATCHING" -> "WATCHING"
        else -> "PLANNING"
    }

    /**
     * Analyse un fichier tiers. Lève [IllegalArgumentException] avec un
     * message destiné à l'utilisateur si le format n'est pas reconnu ou
     * pas lisible ; aucune écriture n'a lieu ici.
     */
    fun parse(rawInput: String): Preview {
        val raw = rawInput.trim().trimStart('\uFEFF')
        require(raw.isNotEmpty()) { "Fichier vide" }
        require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) {
            "Fichier trop volumineux (> 20 Mio)"
        }
        require(!looksBinary(raw)) {
            "Format binaire non lisible (par exemple .tachibk compressé) : " +
                "exportez plutôt en XML, JSON ou CSV depuis l'autre application"
        }
        val parsed = when {
            raw.startsWith("<") -> parseMalXml(raw)
            raw.startsWith("{") || raw.startsWith("[") -> parseJson(raw)
            else -> parseCsv(raw)
        }
        require(parsed.entries.size + parsed.mangaIgnored + parsed.unreadable <= MAX_ENTRIES) {
            "Trop d'entrées (maximum $MAX_ENTRIES)"
        }
        return deduplicate(parsed)
    }

    private fun deduplicate(preview: Preview): Preview {
        val byKey = linkedMapOf<String, Entry>()
        var duplicates = 0
        preview.entries.forEach { entry ->
            val key = titleKey(entry.title) + "|" + entry.type
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = entry
            } else {
                duplicates++
                byKey[key] = mergeEntries(existing, entry)
            }
        }
        return preview.copy(
            entries = byKey.values.toList(),
            internalDuplicates = duplicates,
        )
    }

    /** Fusion de deux entrées du même titre : jamais de perte. */
    fun mergeEntries(a: Entry, b: Entry): Entry = a.copy(
        progress = maxOf(a.progress, b.progress),
        totalEpisodes = listOfNotNull(a.totalEpisodes, b.totalEpisodes).maxOrNull(),
        status = richerStatus(a.status, b.status),
        favorite = a.favorite || b.favorite,
        year = a.year ?: b.year,
        posterUrl = a.posterUrl ?: b.posterUrl,
        score = listOfNotNull(a.score, b.score).maxOrNull(),
    )

    fun richerStatus(a: String, b: String): String {
        fun rank(status: String): Int = when (status.uppercase()) {
            "COMPLETED" -> 5
            "WATCHING" -> 4
            "PAUSED" -> 3
            "PLANNING" -> 2
            "DROPPED" -> 1
            else -> 0
        }
        return if (rank(b) > rank(a)) b else a
    }

    fun titleKey(title: String): String = title.lowercase()
        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    // ------------------------------------------------------------ MAL XML

    private fun parseMalXml(raw: String): Preview {
        require(raw.contains("<myanimelist", ignoreCase = true)) {
            "XML non reconnu : seul l'export MyAnimeList est lisible"
        }
        var manga = 0
        var unreadable = 0
        val entries = mutableListOf<Entry>()
        // Blocs <anime>…</anime> et <manga>…</manga>, lecture tolérante
        // (pas de parseur XML : le format d'export est plat et stable).
        val blockRegex = Regex(
            """<(anime|manga)>(.*?)</\1>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        blockRegex.findAll(raw).forEach { match ->
            val kind = match.groupValues[1].lowercase()
            val body = match.groupValues[2]
            if (kind == "manga") {
                manga++
                return@forEach
            }
            fun tag(name: String): String? =
                Regex("""<$name>(.*?)</$name>""", setOf(RegexOption.DOT_MATCHES_ALL))
                    .find(body)?.groupValues?.get(1)
                    ?.let(::decodeXml)?.trim()?.takeIf { it.isNotEmpty() }
            val title = tag("series_title")
            if (title == null) {
                unreadable++
                return@forEach
            }
            val type = normalizeVideoType(tag("series_type"))
            if (type == null) {
                manga++
                return@forEach
            }
            entries += Entry(
                title = title,
                type = type,
                progress = tag("my_watched_episodes")?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                totalEpisodes = tag("series_episodes")?.toIntOrNull()?.takeIf { it > 0 },
                status = normalizeStatus(tag("my_status")),
                score = tag("my_score")?.toDoubleOrNull()?.takeIf { it > 0 },
            )
        }
        require(entries.isNotEmpty() || manga > 0) {
            "Export MyAnimeList sans entrée lisible"
        }
        return Preview(SourceFormat.MAL_XML, entries, manga, unreadable, 0)
    }

    private fun decodeXml(raw: String): String = raw
        .removePrefix("<![CDATA[").removeSuffix("]]>")
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'")
        .replace(Regex("""&#(\d+);""")) { it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: "" }
        .replace("&amp;", "&")

    // ---------------------------------------------------------------- JSON

    private fun parseJson(raw: String): Preview {
        val root: Any = runCatching {
            if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw)
        }.getOrElse {
            throw IllegalArgumentException("JSON illisible : ${it.message}")
        }
        // Sauvegarde EndlessSea : ce n'est pas un format tiers.
        if (root is JSONObject && root.optString("format") == DataBackupRepository.FORMAT_TAG) {
            throw IllegalArgumentException(
                "C'est une sauvegarde EndlessSea : utilisez l'import de sauvegarde habituel",
            )
        }
        val anilist = extractAniListEntries(root)
        if (anilist != null) return anilist
        val favorites = extractFavoritesEntries(root)
        if (favorites != null) return favorites
        val generic = extractGenericEntries(root)
        if (generic != null) return generic
        throw IllegalArgumentException(
            "JSON non reconnu : formats lisibles = AniList, favoris/historique, ou tableau " +
                "d'objets {title, progress, status, type}",
        )
    }

    /** AniList : {data:{MediaListCollection:{lists:[{entries:[…]}]}}} ou variantes plates. */
    private fun extractAniListEntries(root: Any): Preview? {
        val lists: JSONArray = when (root) {
            is JSONObject -> {
                val collection = root.optJSONObject("data")
                    ?.optJSONObject("MediaListCollection")
                    ?: root.optJSONObject("MediaListCollection")
                    ?: return null
                collection.optJSONArray("lists") ?: return null
            }
            else -> return null
        }
        var manga = 0
        var unreadable = 0
        val entries = mutableListOf<Entry>()
        for (i in 0 until lists.length()) {
            val listEntries = lists.optJSONObject(i)?.optJSONArray("entries") ?: continue
            for (j in 0 until listEntries.length()) {
                val entry = listEntries.optJSONObject(j) ?: continue
                val media = entry.optJSONObject("media")
                if (media == null) {
                    unreadable++
                    continue
                }
                if (isReadingType(media.optString("type"))) {
                    manga++
                    continue
                }
                val title = media.optJSONObject("title")?.let { t ->
                    listOf("userPreferred", "english", "romaji", "native")
                        .firstNotNullOfOrNull { key ->
                            t.optString(key).takeIf { it.isNotBlank() }
                        }
                }
                if (title == null) {
                    unreadable++
                    continue
                }
                entries += Entry(
                    title = title,
                    type = normalizeVideoType(media.optString("format")) ?: "ANIME",
                    progress = entry.optInt("progress", 0).coerceAtLeast(0),
                    totalEpisodes = media.optInt("episodes", 0).takeIf { it > 0 },
                    status = normalizeStatus(entry.optString("status")),
                    year = media.optJSONObject("startDate")
                        ?.optInt("year", 0)?.takeIf { it > 0 },
                    posterUrl = media.optJSONObject("coverImage")
                        ?.optString("large")?.takeIf { it.isNotBlank() },
                    score = entry.optDouble("score", 0.0).takeIf { it > 0 },
                )
            }
        }
        return Preview(SourceFormat.ANILIST_JSON, entries, manga, unreadable, 0)
    }

    /**
     * Favoris/historique : {categories, favourites:[{manga:{…}}], history:[…]}.
     * Application de lecture : les objets sont comptés comme ignorés, sauf
     * type vidéo explicite (rare) qui serait importé.
     */
    private fun extractFavoritesEntries(root: Any): Preview? {
        if (root !is JSONObject) return null
        val favourites = root.optJSONArray("favourites") ?: root.optJSONArray("favorites")
        val history = root.optJSONArray("history")
        if (favourites == null && history == null) return null
        var manga = 0
        var unreadable = 0
        val entries = mutableListOf<Entry>()
        fun consume(array: JSONArray?, favorite: Boolean) {
            if (array == null) return
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val work = item.optJSONObject("manga")
                    ?: item.optJSONObject("media")
                    ?: item
                val declaredType = work.optString("type")
                    .ifBlank { work.optString("contentType") }
                val title = work.optString("title").takeIf { it.isNotBlank() }
                if (title == null) {
                    unreadable++
                    continue
                }
                val videoType = declaredType.takeIf { it.isNotBlank() }
                    ?.let(::normalizeVideoType)
                if (videoType == null || declaredType.isBlank()) {
                    // Sans type vidéo explicite, un objet de ce format est de la lecture.
                    manga++
                    continue
                }
                entries += Entry(
                    title = title,
                    type = videoType,
                    progress = item.optInt("progress", 0).coerceAtLeast(0),
                    status = if (favorite) "PLANNING" else "WATCHING",
                    favorite = favorite,
                    posterUrl = work.optString("coverUrl").takeIf { it.isNotBlank() }
                        ?: work.optString("largeCoverUrl").takeIf { it.isNotBlank() },
                )
            }
        }
        consume(favourites, favorite = true)
        consume(history, favorite = false)
        return Preview(SourceFormat.FAVORITES_JSON, entries, manga, unreadable, 0)
    }

    private fun extractGenericEntries(root: Any): Preview? {
        val array: JSONArray = when (root) {
            is JSONArray -> root
            is JSONObject -> listOf("entries", "items", "library", "list")
                .firstNotNullOfOrNull { root.optJSONArray(it) } ?: return null
            else -> return null
        }
        if (array.length() == 0) return null
        // Au moins un objet avec un titre, sinon ce n'est pas ce format.
        val hasTitle = (0 until array.length()).any { i ->
            val o = array.optJSONObject(i)
            o != null && (o.has("title") || o.has("name"))
        }
        if (!hasTitle) return null
        var manga = 0
        var unreadable = 0
        val entries = mutableListOf<Entry>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i)
            if (o == null) {
                unreadable++
                continue
            }
            val title = o.optString("title").ifBlank { o.optString("name") }
                .takeIf { it.isNotBlank() }
            if (title == null) {
                unreadable++
                continue
            }
            val declared = o.optString("type").ifBlank { o.optString("format") }
            if (isReadingType(declared)) {
                manga++
                continue
            }
            entries += Entry(
                title = title,
                type = normalizeVideoType(declared) ?: "ANIME",
                progress = o.optInt("progress", o.optInt("watched", 0)).coerceAtLeast(0),
                totalEpisodes = o.optInt("totalEpisodes", o.optInt("total", 0))
                    .takeIf { it > 0 },
                status = normalizeStatus(o.optString("status")),
                favorite = o.optBoolean("favorite", o.optBoolean("favourite", false)),
                year = o.optInt("year", 0).takeIf { it > 0 },
                posterUrl = o.optString("posterUrl").ifBlank { o.optString("poster") }
                    .takeIf { it.isNotBlank() },
                score = o.optDouble("score", 0.0).takeIf { it > 0 },
            )
        }
        return Preview(SourceFormat.GENERIC_JSON, entries, manga, unreadable, 0)
    }

    // ----------------------------------------------------------------- CSV

    private fun parseCsv(raw: String): Preview {
        val lines = raw.lineSequence().filter { it.isNotBlank() }.toList()
        require(lines.size >= 2) {
            "Format non reconnu : XML MyAnimeList, JSON ou CSV avec en-tête title,…"
        }
        val header = splitCsvLine(lines.first()).map { it.trim().lowercase() }
        val titleIndex = header.indexOfFirst { it in setOf("title", "name", "titre") }
        require(titleIndex >= 0) {
            "CSV sans colonne title : en-tête attendu title,progress,status,type"
        }
        fun indexOf(vararg names: String): Int =
            header.indexOfFirst { it in names }
        val progressIndex = indexOf("progress", "watched", "episodes", "progression")
        val statusIndex = indexOf("status", "statut")
        val typeIndex = indexOf("type", "format")
        val totalIndex = indexOf("total", "totalepisodes", "total_episodes")
        val favoriteIndex = indexOf("favorite", "favourite", "favori")
        val yearIndex = indexOf("year", "annee", "année")

        var manga = 0
        var unreadable = 0
        val entries = mutableListOf<Entry>()
        lines.drop(1).forEach { line ->
            val cells = splitCsvLine(line)
            fun cell(index: Int): String? =
                if (index < 0) null else cells.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() }
            val title = cell(titleIndex)
            if (title == null) {
                unreadable++
                return@forEach
            }
            val declared = cell(typeIndex)
            if (isReadingType(declared)) {
                manga++
                return@forEach
            }
            entries += Entry(
                title = title,
                type = normalizeVideoType(declared) ?: "ANIME",
                progress = cell(progressIndex)?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                totalEpisodes = cell(totalIndex)?.toIntOrNull()?.takeIf { it > 0 },
                status = normalizeStatus(cell(statusIndex)),
                favorite = cell(favoriteIndex)?.lowercase() in setOf("true", "1", "oui", "yes"),
                year = cell(yearIndex)?.toIntOrNull()?.takeIf { it > 0 },
            )
        }
        return Preview(SourceFormat.GENERIC_CSV, entries, manga, unreadable, 0)
    }

    /** Découpage CSV avec guillemets (échappement par doublement). */
    fun splitCsvLine(line: String): List<String> {
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                inQuotes && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    cells += current.toString()
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        cells += current.toString()
        return cells
    }
}

/**
 * Plan de fusion d'un import tiers contre la bibliothèque existante du
 * profil actif. Pur : l'exécutant (module app) fournit les titres déjà
 * présents et applique le plan sans rien écraser silencieusement.
 */
object ForeignImportMerger {

    data class Plan(
        /** Entrées nouvelles à créer. */
        val toCreate: List<ForeignBackupImport.Entry>,
        /** Entrées déjà présentes : progression/statut à fusionner (max/plus riche). */
        val toMerge: List<ForeignBackupImport.Entry>,
    )

    fun plan(
        entries: List<ForeignBackupImport.Entry>,
        existingTitleKeys: Set<String>,
    ): Plan {
        val create = mutableListOf<ForeignBackupImport.Entry>()
        val merge = mutableListOf<ForeignBackupImport.Entry>()
        entries.forEach { entry ->
            if (ForeignBackupImport.titleKey(entry.title) in existingTitleKeys) {
                merge += entry
            } else {
                create += entry
            }
        }
        return Plan(create, merge)
    }
}
