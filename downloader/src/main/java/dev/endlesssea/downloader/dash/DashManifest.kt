package dev.endlesssea.downloader.dash

/** A static DASH manifest reduced to the tracks this downloader can assemble. DRM and live streams are rejected. */
data class DashSegment(
    val idx: Int,
    val url: String,
    /** Init à écrire avant ce segment (changement de période). */
    val initUrl: String? = null,
    val initByteRange: Pair<Long, Long>? = null,
    /** Plage d'octets dans [url] (`mediaRange` / `SegmentBase`). */
    val byteRangeOffset: Long? = null,
    val byteRangeLength: Long? = null,
)

data class DashTrack(
    val kind: String,
    val mime: String,
    val height: Int,
    val bandwidth: Long,
    val language: String?,
    val codecs: String,
    val initUrl: String?,
    val segments: List<DashSegment>,
    val durationSeconds: Double = 0.0,
) {
    /** Taille estimée par débit × durée de présentation, 0 si inconnue. */
    val estimatedBytes: Long get() = if (bandwidth > 0 && durationSeconds > 0)
        (bandwidth * durationSeconds / 8.0).toLong() else 0L

    val muxedAudio: Boolean
        get() = codecs.split(',').any { codec ->
            val c = codec.trim().lowercase()
            c.startsWith("mp4a") || c.startsWith("ac-3") || c.startsWith("ec-3") ||
                c.startsWith("opus") || c.startsWith("vorbis") || c.startsWith("mp3")
        }
}

data class DashPlan(
    val video: DashTrack,
    val audio: DashTrack?,
    val subtitles: List<DashTrack>,
    val audios: List<DashTrack> = listOfNotNull(audio),
)

open class DashError(message: String) : Exception(message)

private const val MAX_SEGMENTS = 8_000

fun dashPlan(mpd: String, manifestUrl: String, requestedHeight: Int = 0): DashPlan {
    val root = runCatching { parseXml(mpd) }.getOrElse { throw DashError("Manifeste DASH illisible") }
    if (!root.name.equals("MPD", true)) throw DashError("Ce document n'est pas un manifeste DASH")
    if (root.attrs["type"].equals("dynamic", true) && isoDurationSeconds(root.attrs["mediaPresentationDuration"]) == null) {
        throw DashError("Flux DASH en direct sans durée finie : enregistrement progressif indisponible")
    }
    val presentation = isoDurationSeconds(root.attrs["mediaPresentationDuration"])
    val periods = root.children.filter { it.name.equals("Period", true) }
    if (periods.isEmpty()) throw DashError("Manifeste DASH sans période")
    // §tranche15 : toutes les périodes sont assemblées (avant, seule la
    // première était lue et le fichier tronqué était marqué terminé).
    val perPeriod = periods.map { period ->
        val periodDuration = isoDurationSeconds(period.attrs["duration"])
            ?: if (periods.size == 1) presentation else null
        val base = baseStack(manifestUrl, listOf(root, period))
        val videos = mutableListOf<DashTrack>()
        val audios = mutableListOf<DashTrack>()
        val texts = mutableListOf<DashTrack>()
        period.children.filter { it.name.equals("AdaptationSet", true) }.forEach { set ->
            val kind = adaptationKind(set)
            val setBase = baseStack(base, listOf(set))
            val template = inheritedTemplate(period, set)
            set.children.filter { it.name.equals("Representation", true) }.forEach { rep ->
                if (isProtected(set) || isProtected(rep)) return@forEach
                val track = representationTrack(kind, set, rep, template, setBase, periodDuration)
                    ?: return@forEach
                when (kind) {
                    "video" -> videos += track
                    "audio" -> audios += track
                    "text" -> texts += track
                }
            }
        }
        Triple(videos, audios, texts)
    }
    val videoParts = perPeriod.map { (videos, _, _) -> selectVideo(videos, requestedHeight) }
    if (videoParts.any { it == null }) {
        throw DashError(
            if (perPeriod.all { it.first.isEmpty() })
                "Aucune piste vidéo DASH téléchargeable (DRM ou manifeste incomplet)"
            else "Aucune qualité ${requestedHeight}p identifiable. Choisis une autre qualité.",
        )
    }
    val video = mergePeriodTracks(videoParts.filterNotNull())
    val audioTracks = if (video.muxedAudio) emptyList() else mergeByLanguage(
        perPeriod.map { it.second },
    )
    val audio = audioTracks.maxByOrNull { it.bandwidth }
    val subtitles = mergeByLanguage(perPeriod.map { it.third })
        .filter { it.segments.isNotEmpty() }
        .distinctBy { it.language ?: it.segments.firstOrNull()?.url }
        .take(10)
    return DashPlan(video, audio, subtitles, audioTracks)
}

/** Concatène les pistes de périodes successives, init de chaque période portée par son premier segment. */
private fun mergePeriodTracks(parts: List<DashTrack>): DashTrack {
    if (parts.size == 1) return parts.single()
    val segments = mutableListOf<DashSegment>()
    parts.forEachIndexed { periodIndex, part ->
        part.segments.forEachIndexed { segmentIndex, segment ->
            segments += segment.copy(
                idx = segments.size,
                initUrl = segment.initUrl
                    ?: if (periodIndex > 0 && segmentIndex == 0) part.initUrl else null,
            )
        }
    }
    if (segments.size > MAX_SEGMENTS) throw DashError("Flux DASH trop long (${segments.size} segments)")
    val first = parts.first()
    return first.copy(
        segments = segments,
        durationSeconds = parts.sumOf { it.durationSeconds },
    )
}

/** Une piste par langue : meilleur débit par période, puis concaténation des périodes. */
private fun mergeByLanguage(perPeriod: List<List<DashTrack>>): List<DashTrack> {
    val languages = perPeriod.flatMap { tracks -> tracks.map { it.language } }.distinct()
    return languages.mapNotNull { language ->
        val parts = perPeriod.map { tracks ->
            tracks.filter { it.language == language }.maxByOrNull { it.bandwidth }
        }
        if (parts.any { it == null }) null else mergePeriodTracks(parts.filterNotNull())
    }
}

private fun selectVideo(videos: List<DashTrack>, requestedHeight: Int): DashTrack? {
    if (videos.isEmpty()) return null
    if (requestedHeight <= 0) return videos.maxByOrNull { it.bandwidth }
    videos.filter { it.height == requestedHeight }.maxByOrNull { it.bandwidth }?.let { return it }
    val lower = videos.filter { it.height in 1..requestedHeight }
        .sortedWith(compareBy({ it.height }, { it.bandwidth })).lastOrNull()
    return lower ?: videos.minByOrNull { kotlin.math.abs(it.height - requestedHeight) }
}

private fun representationTrack(
    kind: String,
    set: XmlNode,
    rep: XmlNode,
    parentTemplate: XmlNode?,
    setBase: String,
    periodDuration: Double?,
): DashTrack? {
    val mime = rep.attrs["mimeType"] ?: set.attrs["mimeType"] ?: defaultMime(kind)
    val codecs = rep.attrs["codecs"] ?: set.attrs["codecs"] ?: ""
    val height = (rep.attrs["height"] ?: set.attrs["height"])?.toIntOrNull() ?: 0
    val bandwidth = (rep.attrs["bandwidth"] ?: set.attrs["bandwidth"])?.toLongOrNull() ?: 0L
    val lang = rep.attrs["lang"] ?: set.attrs["lang"]
    val base = baseStack(setBase, listOf(rep))
    val template = rep.children.firstOrNull { it.name.equals("SegmentTemplate", true) } ?: parentTemplate
    val list = rep.children.firstOrNull { it.name.equals("SegmentList", true) }
        ?: set.children.firstOrNull { it.name.equals("SegmentList", true) }
    val segmentBase = rep.children.firstOrNull { it.name.equals("SegmentBase", true) }
        ?: set.children.firstOrNull { it.name.equals("SegmentBase", true) }
    val segments = when {
        list != null -> segmentList(list, base)
        template != null -> segmentTemplate(template, rep, base, periodDuration)
        segmentBase != null -> {
            // Fichier unique indexé : le télécharger entier est exact
            // (init + index + médias y sont déjà), sans recopier de plage.
            val url = rep.children.firstOrNull { it.name.equals("BaseURL", true) }?.text
                ?.takeIf { it.isNotBlank() }
                ?: set.children.firstOrNull { it.name.equals("BaseURL", true) }?.text
                    ?.takeIf { it.isNotBlank() }
            url?.let { listOf(DashSegment(0, resolveUrl(base, it))) }
        }
        else -> {
            val url = rep.children.firstOrNull { it.name.equals("BaseURL", true) }?.text?.takeIf { it.isNotBlank() }
                ?: set.children.firstOrNull { it.name.equals("BaseURL", true) }?.text?.takeIf { it.isNotBlank() }
            url?.let { listOf(DashSegment(0, resolveUrl(base, it))) }
        }
    } ?: return null
    if (segments.isEmpty()) return null
    val initNode = list?.children?.firstOrNull { it.name.equals("Initialization", true) }
    val init = template?.attrs?.get("initialization")
        ?.let { substitute(it, rep, template.attrs["startNumber"]?.toIntOrNull() ?: 1, 0) }
        ?.let { resolveUrl(base, it) }
        ?: initNode?.attrs?.get("sourceURL")?.let { resolveUrl(base, it) }
    val withInitRange = if (init != null && initNode?.attrs?.get("range") != null && segments.isNotEmpty()) {
        val range = parseRange(initNode.attrs["range"])
        listOf(segments.first().copy(initUrl = init, initByteRange = range)) + segments.drop(1)
    } else {
        segments
    }
    return DashTrack(
        kind, mime, height, bandwidth, lang, codecs,
        if (withInitRange.firstOrNull()?.initUrl != null) null else init,
        withInitRange, periodDuration ?: 0.0,
    )
}

private fun parseRange(raw: String?): Pair<Long, Long>? {
    val parts = raw?.split('-') ?: return null
    val start = parts.getOrNull(0)?.trim()?.toLongOrNull()?.takeIf { it >= 0 } ?: return null
    val end = parts.getOrNull(1)?.trim()?.toLongOrNull()?.takeIf { it >= start } ?: return null
    return start to (end - start + 1)
}

private fun segmentList(list: XmlNode, base: String): List<DashSegment> =
    list.children.filter { it.name.equals("SegmentURL", true) }.mapIndexed { index, node ->
        val media = node.attrs["media"] ?: node.text
        val range = parseRange(node.attrs["mediaRange"])
        DashSegment(
            index, resolveUrl(base, media),
            byteRangeOffset = range?.first, byteRangeLength = range?.second,
        )
    }.take(MAX_SEGMENTS)

private fun segmentTemplate(template: XmlNode, rep: XmlNode, base: String, periodDuration: Double?): List<DashSegment> {
    val timeline = template.children.firstOrNull { it.name.equals("SegmentTimeline", true) }
    val timescale = template.attrs["timescale"]?.toLongOrNull()?.takeIf { it > 0 } ?: 1L
    val startNumber = template.attrs["startNumber"]?.toIntOrNull() ?: 1
    val media = template.attrs["media"] ?: return emptyList()
    if (timeline != null) {
        val out = mutableListOf<DashSegment>()
        var number = startNumber
        var time = 0L
        timeline.children.filter { it.name.equals("S", true) }.forEach { s ->
            if (out.size >= MAX_SEGMENTS) return@forEach
            s.attrs["t"]?.toLongOrNull()?.let { time = it }
            val duration = s.attrs["d"]?.toLongOrNull()?.takeIf { it > 0 } ?: return@forEach
            val declaredRepeats = s.attrs["r"]?.toIntOrNull() ?: 0
            val repeats = if (declaredRepeats < 0) {
                // r="-1" : répéter jusqu'à la fin de la période.
                val endTime = periodDuration?.let { (it * timescale).toLong() }
                    ?: throw DashError("Timeline DASH sans fin déclarée (r=-1 sans durée de période)")
                if (endTime <= time) 0
                else ((endTime - time + duration - 1) / duration - 1)
                    .coerceIn(0L, MAX_SEGMENTS.toLong()).toInt()
            } else {
                declaredRepeats.coerceIn(0, MAX_SEGMENTS)
            }
            repeat(repeats + 1) {
                if (out.size >= MAX_SEGMENTS) return@repeat
                out += DashSegment(out.size, resolveUrl(base, substitute(media, rep, number, time)))
                number++
                time += duration
            }
        }
        return out
    }
    val segmentSeconds = (template.attrs["duration"]?.toDoubleOrNull() ?: return emptyList()) / timescale
    val total = periodDuration ?: return emptyList()
    if (segmentSeconds <= 0.05 || total <= 0) return emptyList()
    val count = kotlin.math.ceil(total / segmentSeconds).toInt().coerceIn(1, MAX_SEGMENTS)
    val pto = template.attrs["presentationTimeOffset"]?.toLongOrNull()?.takeIf { it >= 0 } ?: 0L
    val segmentTicks = (segmentSeconds * timescale).toLong().coerceAtLeast(1)
    return (0 until count).map { index ->
        DashSegment(
            index,
            resolveUrl(base, substitute(media, rep, startNumber + index, pto + index * segmentTicks)),
        )
    }
}

private fun substitute(pattern: String, rep: XmlNode, number: Int, time: Long): String {
    var out = pattern
    out = Regex("""\${'$'}Number(?:%0(\d+)d)?\${'$'}""").replace(out) { match ->
        val width = match.groupValues[1].toIntOrNull()
        if (width == null) number.toString() else number.toString().padStart(width, '0')
    }
    out = out.replace("\$Time$", time.toString())
        .replace("\$RepresentationID$", rep.attrs["id"].orEmpty())
        .replace("\$Bandwidth$", rep.attrs["bandwidth"].orEmpty())
    return out
}

private fun inheritedTemplate(period: XmlNode, set: XmlNode): XmlNode? =
    set.children.firstOrNull { it.name.equals("SegmentTemplate", true) }
        ?: period.children.firstOrNull { it.name.equals("SegmentTemplate", true) }

private fun adaptationKind(set: XmlNode): String {
    val mime = (set.attrs["mimeType"] ?: "").lowercase()
    val content = (set.attrs["contentType"] ?: "").lowercase()
    return when {
        content == "audio" || mime.startsWith("audio/") -> "audio"
        content == "text" || mime.startsWith("text/") || mime.contains("ttml") || mime.contains("vtt") -> "text"
        else -> "video"
    }
}

private fun defaultMime(kind: String) = when (kind) {
    "audio" -> "audio/mp4"
    "text" -> "text/vtt"
    else -> "video/mp4"
}

private fun isProtected(node: XmlNode): Boolean =
    node.children.any { it.name.equals("ContentProtection", true) }

private fun baseStack(start: String, nodes: List<XmlNode>): String {
    var current = start
    nodes.forEach { node ->
        node.children.firstOrNull { it.name.equals("BaseURL", true) }?.text?.takeIf { it.isNotBlank() }?.let {
            current = resolveUrl(current, it)
        }
    }
    return current
}

internal fun resolveUrl(base: String, child: String): String {
    val value = child.trim()
    if (value.startsWith("http://") || value.startsWith("https://")) return value
    return runCatching { java.net.URL(java.net.URL(base), value).toString() }.getOrDefault(value)
}

internal fun isoDurationSeconds(raw: String?): Double? {
    if (raw.isNullOrBlank()) return null
    val match = Regex(
        """P(?:(\d+(?:\.\d+)?)W)?(?:(\d+(?:\.\d+)?)D)?(?:T(?:(\d+(?:\.\d+)?)H)?(?:(\d+(?:\.\d+)?)M)?(?:(\d+(?:\.\d+)?)S)?)?""",
    ).matchEntire(raw.trim()) ?: return null
    val weeks = match.groupValues[1].toDoubleOrNull() ?: 0.0
    val days = match.groupValues[2].toDoubleOrNull() ?: 0.0
    val hours = match.groupValues[3].toDoubleOrNull() ?: 0.0
    val minutes = match.groupValues[4].toDoubleOrNull() ?: 0.0
    val seconds = match.groupValues[5].toDoubleOrNull() ?: 0.0
    return (weeks * 604_800 + days * 86_400 + hours * 3600 + minutes * 60 + seconds)
        .takeIf { it > 0 }
}

private data class XmlNode(
    val name: String,
    val attrs: Map<String, String>,
    val children: List<XmlNode>,
    val text: String,
)

private fun parseXml(raw: String): XmlNode = XmlReader(raw.removePrefix("\uFEFF")).parseRoot()

private class XmlReader(private val s: String) {
    private var i = 0

    fun parseRoot(): XmlNode {
        skipMisc()
        if (i >= s.length || s[i] != '<') throw DashError("Manifeste DASH vide")
        return parseElement()
    }

    private var depth = 0

    private fun parseElement(): XmlNode {
        if (++depth > 64) throw DashError("Manifeste DASH trop imbriqué")
        try {
            return parseElementInner()
        } finally {
            depth--
        }
    }

    private fun parseElementInner(): XmlNode {
        i++
        val name = readName()
        val attrs = linkedMapOf<String, String>()
        while (i < s.length) {
            skipWs()
            if (s.startsWith("/>", i)) {
                i += 2
                return XmlNode(local(name), attrs, emptyList(), "")
            }
            if (s.getOrNull(i) == '>') {
                i++
                break
            }
            val attr = readName()
            skipWs()
            if (s.getOrNull(i) == '=') {
                i++
                skipWs()
                attrs[local(attr)] = readQuoted()
            }
        }
        val children = mutableListOf<XmlNode>()
        val text = StringBuilder()
        while (i < s.length) {
            if (s.startsWith("</", i)) {
                i = s.indexOf('>', i).let { if (it < 0) s.length else it + 1 }
                break
            }
            if (s.startsWith("<!--", i)) {
                i = s.indexOf("-->", i).let { if (it < 0) s.length else it + 3 }
                continue
            }
            if (s.startsWith("<![CDATA[", i)) {
                val end = s.indexOf("]]>", i)
                text.append(s.substring(i + 9, if (end < 0) s.length else end))
                i = if (end < 0) s.length else end + 3
                continue
            }
            if (s[i] == '<') children += parseElement()
            else {
                val start = i
                while (i < s.length && s[i] != '<') i++
                text.append(s.substring(start, i))
            }
        }
        return XmlNode(local(name), attrs, children, unescape(text.toString().trim()))
    }

    private fun skipMisc() {
        while (i < s.length) {
            skipWs()
            when {
                s.startsWith("<?", i) -> i = s.indexOf("?>", i).let { if (it < 0) s.length else it + 2 }
                s.startsWith("<!--", i) -> i = s.indexOf("-->", i).let { if (it < 0) s.length else it + 3 }
                s.startsWith("<!", i) -> {
                    // DOCTYPE avec sous-ensemble interne [ ... ] : le
                    // premier '>' ne termine pas la déclaration, et les
                    // entités internes ne sont jamais expansées.
                    val subset = s.indexOf('[', i)
                    val close = s.indexOf('>', i)
                    i = if (subset in 0 until (if (close < 0) s.length else close)) {
                        val end = s.indexOf("]>", subset)
                        if (end < 0) s.length else end + 2
                    } else if (close < 0) s.length else close + 1
                }
                else -> return
            }
        }
    }

    private fun readName(): String {
        val start = i
        while (i < s.length && s[i] !in " \t\r\n=/>") i++
        return s.substring(start, i)
    }

    private fun readQuoted(): String {
        val quote = s.getOrNull(i) ?: return ""
        if (quote != '"' && quote != '\'') return ""
        i++
        val start = i
        while (i < s.length && s[i] != quote) i++
        val value = s.substring(start, i)
        if (i < s.length) i++
        return unescape(value)
    }

    private fun skipWs() {
        while (i < s.length && s[i].isWhitespace()) i++
    }
}

private fun local(name: String) = name.substringAfter(':')

private fun unescape(value: String): String {
    val numeric = Regex("""&#(x[0-9a-fA-F]+|\d+);""").replace(value) { match ->
        val code = match.groupValues[1].let {
            if (it.startsWith("x")) it.drop(1).toIntOrNull(16) else it.toIntOrNull()
        }
        code?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) } ?: match.value
    }
    return numeric
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}
