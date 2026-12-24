package dev.endlesssea.player

/**
 * Tranche 15-D — formats de sous-titres hérités, convertis proprement en
 * SRT (le format que Media3 lit partout) au lieu d'être rejetés ou lus
 * avec le mauvais MIME.
 *
 * Avant : le sélecteur local n'acceptait que srt/vtt/ass/ssa/ttml/lrc,
 * et un `.lrc` était rattaché avec le MIME SubRip — donc illisible.
 * Les lecteurs de référence lisent aussi SBV, SAMI, MicroDVD, MPL2 et
 * SubViewer ; EndlessSea les convertit maintenant, en local, sans
 * service, sans clé, avec nettoyage des balises et réparation des
 * répliques (tri, chevauchements, durées minimales).
 *
 * Logique pure : aucun Android ici, tout est testable sans appareil.
 */

enum class LegacySubtitleFormat(val id: String, val label: String, val extensions: Set<String>) {
    SBV("sbv", "SBV", setOf("sbv")),
    SAMI("sami", "SAMI", setOf("smi", "sami")),
    MICRO_DVD("microdvd", "MicroDVD", setOf("sub")),
    MPL2("mpl2", "MPL2", setOf("mpl", "mpl2", "txt")),
    SUBVIEWER("subviewer", "SubViewer", setOf("sub")),
    LRC("lrc", "Paroles synchronisées", setOf("lrc")),
    ;

    companion object {
        /** Extensions locales acceptées par le sélecteur, tous formats confondus. */
        val LOCAL_PICKER_EXTENSIONS: Set<String> = setOf(
            "srt", "vtt", "ass", "ssa", "ttml", "dfxp",
            "sbv", "smi", "sami", "sub", "mpl", "mpl2", "lrc",
        )

        fun isLegacyExtension(name: String): Boolean {
            val ext = name.substringBefore('?').substringBefore('#')
                .substringAfterLast('.', "").lowercase()
            return ext in setOf("sbv", "smi", "sami", "sub", "mpl", "mpl2", "lrc")
        }
    }
}

data class TimedCue(val startMs: Long, val endMs: Long, val text: String)

data class SubtitleConversion(
    val format: LegacySubtitleFormat,
    val cues: List<TimedCue>,
    val srt: String,
    /** MicroDVD en images : la cadence supposée, dite à l'utilisatrice. */
    val assumedFps: Float? = null,
)

data class SubtitleRepairReport(
    val inputCues: Int,
    val outputCues: Int,
    val droppedEmpty: Int,
    val overlapsTrimmed: Int,
    val durationsExtended: Int,
    val duplicatesDropped: Int,
) {
    val changed: Boolean
        get() = droppedEmpty > 0 || overlapsTrimmed > 0 ||
            durationsExtended > 0 || duplicatesDropped > 0

    fun summaryFr(): String = if (!changed) {
        "$outputCues répliques, rien à réparer."
    } else {
        "$outputCues répliques après réparation : " +
            "$overlapsTrimmed chevauchement(s) corrigé(s), " +
            "$durationsExtended durée(s) prolongée(s), " +
            "${droppedEmpty + duplicatesDropped} réplique(s) vide(s)/double(s) retirée(s)."
    }
}

object LegacySubtitleFormats {

    const val DEFAULT_MICRO_DVD_FPS = 25f
    const val MIN_CUE_MS = 800L
    const val MAX_CUES = 20_000

    /**
     * Détecte et convertit. [fps] sert uniquement au MicroDVD en images ;
     * sans cadence connue on suppose 25 i/s et on le dit ([assumedFps]).
     * Renvoie null si le contenu n'est aucun de ces formats (l'appelant
     * garde alors le comportement historique SRT/VTT/ASS/TTML).
     */
    fun convert(name: String, text: String, fps: Float? = null): SubtitleConversion? {
        val clean = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        if (clean.isBlank()) return null
        val ext = name.substringBefore('?').substringBefore('#')
            .substringAfterLast('.', "").lowercase()
        val detected = detect(ext, clean) ?: return null
        val safeFps = fps?.takeIf { it.isFinite() && it in 10f..60f }
        val cues = when (detected) {
            LegacySubtitleFormat.SBV -> parseSbv(clean)
            LegacySubtitleFormat.SAMI -> parseSami(clean)
            LegacySubtitleFormat.MICRO_DVD -> parseMicroDvd(clean, safeFps ?: DEFAULT_MICRO_DVD_FPS)
            LegacySubtitleFormat.MPL2 -> parseMpl2(clean)
            LegacySubtitleFormat.SUBVIEWER -> parseSubViewer(clean)
            LegacySubtitleFormat.LRC -> parseLrc(clean)
        }
        if (cues.isEmpty()) return null
        val repaired = repair(cues).first
        if (repaired.isEmpty()) return null
        return SubtitleConversion(
            format = detected,
            cues = repaired,
            srt = toSrt(repaired),
            assumedFps = if (detected == LegacySubtitleFormat.MICRO_DVD &&
                microDvdUsesFrames(clean)
            ) {
                safeFps ?: DEFAULT_MICRO_DVD_FPS
            } else {
                null
            },
        )
    }

    fun detect(extension: String, text: String): LegacySubtitleFormat? {
        val probe = text.removePrefix("\uFEFF").trimStart()
        return when {
            probe.contains("<SAMI", ignoreCase = true) ||
                probe.contains("<SYNC", ignoreCase = true) -> LegacySubtitleFormat.SAMI
            MICRO_DVD_LINE.containsMatchIn(probe) -> LegacySubtitleFormat.MICRO_DVD
            MPL2_LINE.containsMatchIn(probe) -> LegacySubtitleFormat.MPL2
            probe.contains("[INFORMATION]", ignoreCase = true) ||
                SUBVIEWER_LINE.containsMatchIn(probe) -> LegacySubtitleFormat.SUBVIEWER
            SBV_LINE.containsMatchIn(probe) -> LegacySubtitleFormat.SBV
            LRC_LINE.containsMatchIn(probe) -> LegacySubtitleFormat.LRC
            else -> when (extension.lowercase()) {
                "sbv" -> LegacySubtitleFormat.SBV
                "smi", "sami" -> LegacySubtitleFormat.SAMI
                "mpl", "mpl2" -> LegacySubtitleFormat.MPL2
                "lrc" -> LegacySubtitleFormat.LRC
                else -> null
            }
        }
    }

    // ---------------------------------------------------------------- SBV
    // 0:00:01.000,0:00:03.500 \n texte (parfois sur plusieurs lignes)

    private val SBV_LINE = Regex(
        """(?m)^\s*\d{1,2}:\d{2}:\d{2}\.\d{3}\s*,\s*\d{1,2}:\d{2}:\d{2}\.\d{3}\s*$""",
    )
    private val SBV_STAMP = Regex("""(\d{1,2}):(\d{2}):(\d{2})\.(\d{3})""")

    private fun parseSbv(text: String): List<TimedCue> {
        val out = mutableListOf<TimedCue>()
        var start: Long? = null
        var end: Long? = null
        val body = StringBuilder()
        fun flush() {
            val s = start; val e = end
            if (s != null && e != null) {
                cleanText(body.toString()).takeIf { it.isNotBlank() }
                    ?.let { out += TimedCue(s, e, it) }
            }
            start = null; end = null; body.setLength(0)
        }
        for (line in text.lineSequence()) {
            if (SBV_LINE.matches(line)) {
                flush()
                val stamps = SBV_STAMP.findAll(line).map { stampMs(it) }.toList()
                if (stamps.size == 2) { start = stamps[0]; end = stamps[1] }
            } else if (start != null) {
                if (body.isNotEmpty()) body.append('\n')
                body.append(line.trim())
            }
            if (out.size >= MAX_CUES) break
        }
        flush()
        return out
    }

    // --------------------------------------------------------------- SAMI
    // <SYNC Start=1000><P Class=FRCC>texte ; fin = SYNC suivant ou &nbsp;

    private val SAMI_SYNC = Regex(
        """<SYNC\s+Start\s*=\s*"?(\d+)"?[^>]*>(.*?)(?=<SYNC\s|\z)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private fun parseSami(text: String): List<TimedCue> {
        val chunks = SAMI_SYNC.findAll(text).mapNotNull { m ->
            val start = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            start to cleanText(m.groupValues[2])
        }.toList()
        val out = mutableListOf<TimedCue>()
        for (i in chunks.indices) {
            val (start, body) = chunks[i]
            if (body.isBlank()) continue
            val nextStart = chunks.getOrNull(i + 1)?.first
            val end = when {
                nextStart != null && nextStart > start -> nextStart
                else -> start + 3_000L
            }
            out += TimedCue(start, end, body)
            if (out.size >= MAX_CUES) break
        }
        return out
    }

    // ----------------------------------------------------------- MicroDVD
    // {100}{200}texte|deuxième ligne   (images)  ou  {00:00:04}{00:00:08}

    private val MICRO_DVD_LINE = Regex("""(?m)^\{[^}]+\}\{[^}]+\}.+""")
    private val MICRO_DVD_CUE = Regex("""^\{([^}]+)\}\{([^}]+)\}(.*)$""")

    private fun microDvdUsesFrames(text: String): Boolean =
        text.lineSequence().firstOrNull { MICRO_DVD_LINE.matches(it.trim()) }
            ?.let { MICRO_DVD_CUE.matchEntire(it.trim())?.groupValues?.get(1)?.contains(':') == false }
            ?: false

    private fun parseMicroDvd(text: String, fps: Float): List<TimedCue> {
        val out = mutableListOf<TimedCue>()
        for (raw in text.lineSequence()) {
            val m = MICRO_DVD_CUE.matchEntire(raw.trim()) ?: continue
            val start = microDvdTime(m.groupValues[1], fps) ?: continue
            val end = microDvdTime(m.groupValues[2], fps) ?: continue
            val body = cleanText(m.groupValues[3].replace('|', '\n'))
            if (body.isBlank()) continue
            out += TimedCue(start, maxOf(end, start + MIN_CUE_MS), body)
            if (out.size >= MAX_CUES) break
        }
        return out
    }

    private fun microDvdTime(raw: String, fps: Float): Long? {
        val v = raw.trim()
        if (v.contains(':')) {
            val parts = v.split(':').map { it.toLongOrNull() ?: return null }
            return when (parts.size) {
                3 -> ((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000)
                2 -> ((parts[0] * 60 + parts[1]) * 1000)
                else -> null
            }
        }
        val frames = v.toLongOrNull() ?: return null
        if (frames < 0) return null
        return (frames * 1000.0 / fps).toLong()
    }

    // --------------------------------------------------------------- MPL2
    // [100][200]texte|suite   (dixièmes de seconde)

    private val MPL2_LINE = Regex("""(?m)^\[\d+\]\[\d+\].+""")
    private val MPL2_CUE = Regex("""^\[(\d+)\]\[(\d+)\](.*)$""")

    private fun parseMpl2(text: String): List<TimedCue> {
        val out = mutableListOf<TimedCue>()
        for (raw in text.lineSequence()) {
            val m = MPL2_CUE.matchEntire(raw.trim()) ?: continue
            val start = m.groupValues[1].toLong() * 100L
            val end = m.groupValues[2].toLong() * 100L
            val body = cleanText(m.groupValues[3].replace('|', '\n'))
            if (body.isBlank()) continue
            out += TimedCue(start, maxOf(end, start + MIN_CUE_MS), body)
            if (out.size >= MAX_CUES) break
        }
        return out
    }

    // ---------------------------------------------------------- SubViewer
    // 00:00:01.00,00:00:03.50 \n texte[br]suite

    private val SUBVIEWER_LINE = Regex(
        """(?m)^\s*\d{1,2}:\d{2}:\d{2}\.\d{2}\s*,\s*\d{1,2}:\d{2}:\d{2}\.\d{2}\s*$""",
    )
    private val SUBVIEWER_STAMP = Regex("""(\d{1,2}):(\d{2}):(\d{2})\.(\d{2})""")

    private fun parseSubViewer(text: String): List<TimedCue> {
        val out = mutableListOf<TimedCue>()
        var start: Long? = null
        var end: Long? = null
        val body = StringBuilder()
        fun flush() {
            val s = start; val e = end
            if (s != null && e != null) {
                cleanText(body.toString().replace("[br]", "\n", ignoreCase = true))
                    .takeIf { it.isNotBlank() }
                    ?.let { out += TimedCue(s, e, it) }
            }
            start = null; end = null; body.setLength(0)
        }
        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            when {
                SUBVIEWER_LINE.matches(trimmed) -> {
                    flush()
                    val stamps = SUBVIEWER_STAMP.findAll(trimmed).map {
                        val g = it.groupValues
                        ((g[1].toLong() * 3600 + g[2].toLong() * 60 + g[3].toLong()) * 1000) +
                            g[4].toLong() * 10L
                    }.toList()
                    if (stamps.size == 2) { start = stamps[0]; end = stamps[1] }
                }
                trimmed.startsWith("[") && start == null -> Unit // en-tête
                start != null && trimmed.isNotEmpty() -> {
                    if (body.isNotEmpty()) body.append('\n')
                    body.append(trimmed)
                }
            }
            if (out.size >= MAX_CUES) break
        }
        flush()
        return out
    }

    // ---------------------------------------------------------------- LRC
    // [00:01.50]texte  (plusieurs horodatages possibles, [offset:±ms])

    private val LRC_LINE = Regex("""(?m)^\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?\].*""")
    private val LRC_STAMP = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")
    private val LRC_OFFSET = Regex("""(?im)^\[offset:\s*([+-]?\d+)\s*\]""")
    private val LRC_WORD_STAMP = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")

    private fun parseLrc(text: String): List<TimedCue> {
        val offset = LRC_OFFSET.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val points = mutableListOf<Pair<Long, String>>()
        for (raw in text.lineSequence()) {
            val stamps = LRC_STAMP.findAll(raw).toList()
            if (stamps.isEmpty()) continue
            val body = cleanText(
                raw.replace(LRC_STAMP, "").replace(LRC_WORD_STAMP, ""),
            )
            if (body.isBlank()) continue
            for (stamp in stamps) {
                val g = stamp.groupValues
                val frac = g[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                val ms = (g[1].toLong() * 60 + g[2].toLong()) * 1000 + frac - offset
                points += ms.coerceAtLeast(0L) to body
            }
        }
        val sorted = points.sortedBy { it.first }
        return sorted.mapIndexed { i, (start, body) ->
            val next = sorted.getOrNull(i + 1)?.first
            val end = when {
                next != null && next > start -> minOf(next, start + 8_000L)
                else -> start + 4_000L
            }
            TimedCue(start, maxOf(end, start + MIN_CUE_MS), body)
        }.take(MAX_CUES)
    }

    // ------------------------------------------------------------- commun

    private fun stampMs(m: MatchResult): Long {
        val g = m.groupValues
        return ((g[1].toLong() * 3600 + g[2].toLong() * 60 + g[3].toLong()) * 1000) +
            g[4].toLong()
    }

    /** Retire balises, entités HTML courantes et espaces superflus. */
    fun cleanText(raw: String): String {
        var s = raw
            .replace(Regex("""(?i)<br\s*/?>"""), "\n")
            .replace(Regex("""<[^>]+>"""), "")
            .replace(Regex("""\{\\[^}]*\}"""), "")
        s = s.replace("&nbsp;", " ", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&#39;", "'")
            .replace("&apos;", "'", ignoreCase = true)
        return s.lineSequence()
            .map { it.trim().replace(Regex("""[ \t]{2,}"""), " ") }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .trim()
    }

    /**
     * Réparation inédite, appliquée à la conversion et proposée sur les
     * pistes externes : tri, bornes, chevauchements raccourcis (jamais
     * la réplique suivante déplacée), durée minimale, vides/doubles
     * retirés. Renvoie les répliques et le compte rendu chiffré.
     */
    fun repair(cues: List<TimedCue>): Pair<List<TimedCue>, SubtitleRepairReport> {
        var droppedEmpty = 0
        var duplicates = 0
        var overlaps = 0
        var extended = 0
        val seen = HashSet<String>()
        val cleaned = mutableListOf<TimedCue>()
        for (cue in cues.sortedWith(compareBy({ it.startMs }, { it.endMs }))) {
            val body = cue.text.trim()
            if (body.isBlank()) { droppedEmpty++; continue }
            val start = cue.startMs.coerceAtLeast(0L)
            var end = cue.endMs
            if (end < start + MIN_CUE_MS) { end = start + MIN_CUE_MS; extended++ }
            val key = "$start|$end|${body.lowercase()}"
            if (!seen.add(key)) { duplicates++; continue }
            cleaned += TimedCue(start, end, body)
        }
        val out = mutableListOf<TimedCue>()
        for (cue in cleaned) {
            val prev = out.lastOrNull()
            if (prev != null && prev.endMs > cue.startMs) {
                val trimmedEnd = cue.startMs
                if (trimmedEnd > prev.startMs) {
                    out[out.lastIndex] = prev.copy(endMs = trimmedEnd)
                    overlaps++
                } else {
                    // Même instant de départ : garder la première, dite.
                    duplicates++
                    continue
                }
            }
            out += cue
        }
        return out to SubtitleRepairReport(
            inputCues = cues.size,
            outputCues = out.size,
            droppedEmpty = droppedEmpty,
            overlapsTrimmed = overlaps,
            durationsExtended = extended,
            duplicatesDropped = duplicates,
        )
    }

    fun toSrt(cues: List<TimedCue>): String = buildString {
        cues.forEachIndexed { i, cue ->
            append(i + 1).append('\n')
            append(srtStamp(cue.startMs)).append(" --> ").append(srtStamp(cue.endMs)).append('\n')
            append(cue.text.trim()).append("\n\n")
        }
    }

    private fun srtStamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val h = clamped / 3_600_000L
        val m = (clamped % 3_600_000L) / 60_000L
        val s = (clamped % 60_000L) / 1000L
        val milli = clamped % 1000L
        return "%02d:%02d:%02d,%03d".format(h, m, s, milli)
    }

    /** Parse un SRT simple (pour la réparation d'une piste externe). */
    fun parseSrt(text: String): List<TimedCue> {
        val out = mutableListOf<TimedCue>()
        val blocks = text.removePrefix("\uFEFF").replace("\r\n", "\n")
            .split(Regex("""\n\s*\n"""))
        val stamp = Regex(
            """(\d{1,2}):(\d{2}):(\d{2})[.,](\d{3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[.,](\d{3})""",
        )
        for (block in blocks) {
            val m = stamp.find(block) ?: continue
            val g = m.groupValues
            fun ms(a: Int) =
                ((g[a].toLong() * 3600 + g[a + 1].toLong() * 60 + g[a + 2].toLong()) * 1000) +
                    g[a + 3].toLong()
            val body = block.substring(m.range.last + 1).trim()
            if (body.isNotBlank()) out += TimedCue(ms(1), ms(5), body)
            if (out.size >= MAX_CUES) break
        }
        return out
    }
}
