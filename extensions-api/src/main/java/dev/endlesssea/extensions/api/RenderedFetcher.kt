package dev.endlesssea.extensions.api

/** Host capability used by extensions that need the DOM after page JavaScript ran. */
fun interface RenderedFetcher {
    /** Returns null when rendering is unavailable so the caller can use native HTTP. */
    suspend fun render(request: EsRequest, waitMs: Long): EsResponse?
}
