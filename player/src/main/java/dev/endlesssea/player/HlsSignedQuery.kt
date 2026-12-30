package dev.endlesssea.player

import okhttp3.HttpUrl

/**
 * Some HLS CDNs sign only the master URL and expect the same query on every
 * relative rendition, audio, subtitle and segment request. RFC URL resolution
 * normally drops that query. Keep it only for unsigned children under the same
 * HLS directory; absolute/cross-host URLs and children with their own query are untouched.
 */
internal fun inheritHlsSignedQuery(root: HttpUrl, requested: HttpUrl): HttpUrl {
    if (root.querySize == 0 || requested.querySize > 0) return requested
    if (root.scheme != requested.scheme || root.host != requested.host || root.port != requested.port) return requested
    val directory = root.encodedPath.substringBeforeLast('/', missingDelimiterValue = "/") + "/"
    if (!requested.encodedPath.startsWith(directory)) return requested
    return requested.newBuilder().encodedQuery(root.encodedQuery).build()
}
