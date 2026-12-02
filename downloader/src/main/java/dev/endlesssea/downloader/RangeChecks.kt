package dev.endlesssea.downloader

/**
 * A partial response is usable only when its start matches the requested offset
 * and, when both sides announce a total, those totals match. A missing header is
 * not treated as a conflict.
 */
fun contentRangeConflicts(header: String?, requestStart: Long, expectedTotal: Long): Boolean {
    if (header.isNullOrBlank()) return false
    val spec = header.substringAfter("bytes", header).trim()
    val start = spec.substringBefore('/').substringBefore('-').trim().toLongOrNull() ?: return false
    if (start != requestStart) return true
    val total = spec.substringAfter('/', "").trim().toLongOrNull()
    return expectedTotal > 0 && total != null && total != expectedTotal
}

/** Resume only when every claimed byte is still in the partial file. */
fun directPartCanResume(exists: Boolean, length: Long, claimedEnd: Long): Boolean {
    if (claimedEnd <= 0) return true
    return exists && length >= claimedEnd
}

fun claimedDownloadEnd(startBytes: List<Long>, downloadedBytes: List<Long>): Long {
    var end = 0L
    for (i in startBytes.indices) {
        val got = downloadedBytes.getOrElse(i) { 0L }
        if (got > 0) end = maxOf(end, startBytes[i] + got)
    }
    return end
}
