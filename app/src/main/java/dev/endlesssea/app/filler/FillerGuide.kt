package dev.endlesssea.app.filler

/** Indicative filler/canon/mixed marks. Empty means unknown, never a guessed badge. */
fun parseFillerHtml(html: String): Map<Int, String> {
    val found = linkedMapOf<Int, String>()
    val row = Regex("""(?is)<tr\b([^>]*)>(.*?)</tr>""")
    row.findAll(html).forEach { match ->
        val attrs = match.groupValues[1].lowercase()
        val body = match.groupValues[2]
        val numbers = episodeNumbers(body)
        val kind = when {
            attrs.contains("mixed") || body.contains("mixed", ignoreCase = true) -> "mixed"
            attrs.contains("filler") || typeCell(body).equals("filler", true) -> "filler"
            attrs.contains("manga") || attrs.contains("canon") || typeCell(body).equals("manga", true) || typeCell(body).equals("canon", true) -> "canon"
            else -> null
        } ?: return@forEach
        numbers.forEach { number -> found.putIfAbsent(number, kind) }
    }
    return found
}

private fun typeCell(body: String): String =
    Regex("""(?is)class="[^"]*Type[^"]*"[^>]*>\s*([^<]+)""").find(body)?.groupValues?.get(1)?.trim().orEmpty()

private fun episodeNumbers(body: String): List<Int> {
    val cell = Regex("""(?is)class="[^"]*Number[^"]*"[^>]*>\s*([^<]+)""").find(body)?.groupValues?.get(1)
        ?: return emptyList()
    return cell.split(Regex("""[,&]""")).flatMap { part ->
        val bounds = Regex("""(\d+)\s*[-–]\s*(\d+)""").find(part.trim())
        if (bounds != null) {
            val start = bounds.groupValues[1].toInt()
            val end = bounds.groupValues[2].toInt()
            if (end >= start && end - start <= 400) (start..end).toList() else listOf(start)
        } else listOfNotNull(Regex("""\d+""").find(part)?.value?.toIntOrNull())
    }.filter { it in 1..5000 }
}

fun fillerLabel(kind: String?): String? = when (kind) {
    "filler" -> "Filler"
    "canon" -> "Canon"
    "mixed" -> "Mixte"
    else -> null
}
