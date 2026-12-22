package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.extensions.loader.SharedExtractorRegistry

/** Transforme un lien saisi manuellement en candidat téléchargeable, sans état UI. */
internal object DetailsExtraResolver {
    suspend fun resolve(
        raw: String,
        sharedExtractors: SharedExtractorRegistry,
        allowNsfw: Boolean,
    ): VideoLink? {
        val trimmed = raw.trim()
        val direct = dev.endlesssea.app.downloads.ExtraFiles.mediaUrl(trimmed)
        if (direct != null) {
            val type = when (dev.endlesssea.app.downloads.ExtraFiles.streamType(direct)) {
                "HLS" -> StreamType.HLS
                "DASH" -> StreamType.DASH
                else -> StreamType.DIRECT_FILE
            }
            return VideoLink(
                url = direct,
                streamType = type,
                quality = Quality.UNKNOWN,
                server = "Extra",
            )
        }
        val extracted = runCatching {
            sharedExtractors.resolveEmbed(trimmed, allowNsfw = allowNsfw)
        }.getOrDefault(emptyList())
        extracted.firstOrNull { it.streamType != StreamType.EMBED }
            ?.let { return it }
        extracted.firstOrNull()?.let { return it }
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            VideoLink(
                url = trimmed,
                streamType = StreamType.EMBED,
                quality = Quality.UNKNOWN,
                server = "Extra",
            )
        } else null
    }
}
