package dev.endlesssea.app.local

import java.util.Locale

/**
 * §bibliotheque-locale — déduction du titre d'un contenu local.
 *
 * Le défaut corrigé ici : le titre d'un dossier était **toujours** le nom du
 * dossier. Un film isolé déposé dans « Téléchargements », « Films » ou « video »
 * prenait donc le nom de ce dossier au lieu du sien.
 *
 * Règle retenue :
 *  - un dossier contenant **un seul fichier vidéo** décrit un film : le titre
 *    vient du nom du fichier ;
 *  - un dossier contenant plusieurs fichiers décrit une série : le titre vient
 *    du dossier, sauf si ce dossier porte un nom générique (« Download »,
 *    « Videos »…), auquel cas on retombe sur la partie commune des fichiers.
 *
 * Dans les deux cas le nom est nettoyé des étiquettes de publication
 * (résolution, codec, source, groupe), comme le font les scanners de
 * médiathèque, en **conservant l'année** qui sert à l'appariement des fiches.
 */
object LocalTitleGuess {

    /** Dossiers qui ne désignent jamais une œuvre. */
    private val GENERIC_FOLDERS = setOf(
        "download", "downloads", "telechargement", "telechargements", "téléchargement", "téléchargements",
        "video", "videos", "vidéo", "vidéos", "movies", "films", "film", "movie", "series", "séries",
        "anime", "animes", "animé", "animés", "media", "médias", "medias", "dcim", "camera",
        "documents", "temp", "tmp", "new folder", "nouveau dossier", "sdcard", "storage", "emulated",
    )

    /** Étiquettes de publication à retirer d'un nom. */
    /**
     * Étiquettes de publication à retirer d'un nom.
     *
     * Deux subtilités : le nom du groupe de publication est collé au codec
     * (« x264-GROUPE ») et doit partir avec lui ; les pistes audio portent un
     * nombre de canaux séparé (« DDP5 1 ») qu'il faut absorber, sinon un « 1 »
     * orphelin reste dans le titre.
     *
     * ATTENTION : en Java/Kotlin, [RegexOption.COMMENTS] ignore les espaces
     * **y compris à l'intérieur des classes de caractères** — contrairement à
     * Python ou Perl. Un `[ ._-]` écrit ici devient silencieusement `[._-]` et
     * cesse de reconnaître l'espace. Toujours écrire `\s`, jamais un espace
     * littéral, dans les classes de ce motif.
     */
    private val NOISE = Regex(
        """(?ix)
        (?:^|[\s._\-\[(])
        (?:
          \d{3,4}p | \d{3,4}i | 4k | uhd | hdr10\+? | hdr | dolby\s?vision | dv |
          (?: x264 | x265 | h\.?264 | h\.?265 | hevc | avc | av1 | xvid | divx )(?:-\w+)? |
          (?: aac | ac3 | eac3 | ddp? | dts(?:-hd)? | truehd )(?:[\s._-]?\d(?:[\s._-]\d)?)? |
          flac | opus | mp3 |
          web-?dl | web-?rip | blu-?ray | br-?rip | bd-?rip | hd-?tv | dvd-?rip | hdrip | camrip | remux |
          multi | vostfr | vf | vo | vf2 | vfq | truefrench | french | english | subfrench | dual(?:-?audio)? |
          10bits? | 8bits? | 60fps | repack | proper | extended | uncut | remastered
        )
        (?=$|[\s._\-\])])""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.COMMENTS),
    )

    private val YEAR = Regex("""\b(19\d{2}|20\d{2})\b""")
    private val BRACKETS = Regex("""[\[{(][^\[\]{}()]*[]})]""")
    private val EPISODE_MARK = Regex("""(?i)\b(?:s\d{1,2})?\s?[e](?:p(?:isode)?)?\s?\d{1,4}\b|\bs\d{1,2}\b|\bsaison\s*\d{1,2}\b|\bseason\s*\d{1,2}\b""")
    private val VIDEO_EXT = setOf(
        "mp4", "mkv", "avi", "mov", "m4v", "webm", "ts", "m2ts", "flv", "wmv", "mpg", "mpeg", "3gp", "ogv",
    )

    /**
     * Titre d'un dossier local.
     *
     * [folderName] nom brut du dossier, [fileNames] noms bruts des fichiers
     * vidéo qu'il contient (sans chemin).
     */
    fun forFolder(folderName: String, fileNames: List<String>): String {
        val videos = fileNames.filter { it.substringAfterLast('.', "").lowercase(Locale.ROOT) in VIDEO_EXT }
            .ifEmpty { fileNames }
        val folderIsGeneric = isGenericFolder(folderName)

        // Un seul fichier : c'est son nom qui décrit l'œuvre, pas celui du dossier.
        if (videos.size == 1) {
            val fromFile = clean(stripExtension(videos.first()))
            if (fromFile.isNotBlank()) return fromFile
        }
        if (!folderIsGeneric) {
            val fromFolder = clean(folderName)
            if (fromFolder.isNotBlank()) return fromFolder
        }
        // Dossier générique et plusieurs fichiers : préfixe commun des noms.
        val common = commonPrefixTitle(videos)
        if (common.isNotBlank()) return common
        return clean(folderName).ifBlank { folderName.ifBlank { "Dossier" } }
    }

    fun isGenericFolder(folderName: String): Boolean {
        val normalized = folderName.trim().trimEnd('/').substringAfterLast('/')
            .lowercase(Locale.ROOT).replace('_', ' ').replace('.', ' ').trim()
        return normalized.isEmpty() || normalized in GENERIC_FOLDERS
    }

    fun stripExtension(name: String): String {
        val ext = name.substringAfterLast('.', "")
        return if (ext.length in 2..4 && ext.all { it.isLetterOrDigit() }) name.substringBeforeLast('.') else name
    }

    /**
     * Nettoie un nom brut : séparateurs, étiquettes de publication, crochets.
     * L'année est préservée et replacée à la fin entre parenthèses.
     */
    fun clean(raw: String): String {
        if (raw.isBlank()) return ""
        val year = YEAR.find(raw)?.groupValues?.get(1)
        var text = raw.replace('_', ' ')
        // Les points séparent les mots dans les noms de publication, mais pas
        // dans « Dr. Stone » : on ne les remplace que s'il n'y a aucun espace.
        if (!text.contains(' ')) text = text.replace('.', ' ')
        text = BRACKETS.replace(text, " ")
        text = NOISE.replace(text, " ")
        if (year != null) text = text.replace(year, " ")
        // Coupe le groupe de publication en fin de nom (« ... - GROUPE »).
        text = text.trim().trimEnd('-', '–', '.', ' ')
        text = text.replace(Regex("""\s{2,}"""), " ").trim(' ', '-', '–', '.', ',')
        if (text.isBlank()) text = raw.trim()
        return if (year != null && !text.contains(year)) "$text ($year)" else text
    }

    /** Titre déduit de la partie commune des noms de fichiers d'un même dossier. */
    fun commonPrefixTitle(names: List<String>): String {
        if (names.isEmpty()) return ""
        if (names.size == 1) return clean(stripExtension(names.first()))
        val cleaned = names.map { stripExtension(it).replace('_', ' ').replace('.', ' ') }
        var prefix = cleaned.first()
        cleaned.drop(1).forEach { other ->
            prefix = prefix.commonPrefixWith(other, ignoreCase = true)
        }
        // On coupe sur le dernier mot entier pour ne pas garder « One Pie ».
        val trimmed = prefix.trim().substringBeforeLast(' ', prefix.trim())
        val withoutEpisode = EPISODE_MARK.replace(trimmed, " ")
        return clean(withoutEpisode)
    }
}
