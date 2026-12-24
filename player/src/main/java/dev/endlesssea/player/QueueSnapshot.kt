package dev.endlesssea.player

/**
 * Tranche 14-N — instantané de file restaurable.
 *
 * Ne contient que des identifiants stables, des titres et des réglages
 * de lecture : jamais d'URL de flux, d'en-tête, de cookie ni de clé.
 * Un identifiant qui ressemble à une URL est rejeté à l'encodage comme
 * au décodage. Borné (file, titres, taille totale) pour tenir dans un
 * état sauvegardé Android.
 */
data class QueueSnapshotItem(
    val mediaId: String?,
    val episodeId: String?,
    val title: String,
    val season: Int? = null,
    val episodeNumber: Float? = null,
)

data class QueueSnapshot(
    val items: List<QueueSnapshotItem> = emptyList(),
    val index: Int = -1,
    val positionMs: Long = 0L,
    val speed: Float = 1f,
    val subtitleDelayMs: Long = 0L,
    val subtitleSpeed: Float = 1f,
    val audioTrackLabel: String? = null,
    val subtitleTrackLabel: String? = null,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val savedAtMs: Long = 0L,
) {
    val isValid: Boolean
        get() = items.isNotEmpty() && index in items.indices

    /** Encodage texte compact, une ligne par élément, champs échappés. */
    fun encode(): String {
        val safeItems = items.take(MAX_ITEMS).mapNotNull { item ->
            val media = cleanId(item.mediaId)
            val episode = cleanId(item.episodeId)
            if (media == null && episode == null) {
                null
            } else {
                item.copy(mediaId = media, episodeId = episode, title = cleanTitle(item.title))
            }
        }
        if (safeItems.isEmpty()) return ""
        val safeIndex = index.coerceIn(0, safeItems.lastIndex)
        val header = listOf(
            "ESQ1",
            safeIndex.toString(),
            positionMs.coerceAtLeast(0L).toString(),
            sanitizeSpeed(speed).toString(),
            subtitleDelayMs.coerceIn(-30_000L, 30_000L).toString(),
            sanitizeSubtitleSpeed(subtitleSpeed).toString(),
            escape(audioTrackLabel.orEmpty().take(80)),
            escape(subtitleTrackLabel.orEmpty().take(80)),
            decoderMode.id,
            savedAtMs.coerceAtLeast(0L).toString(),
        ).joinToString("\t")
        val lines = safeItems.map { item ->
            listOf(
                escape(item.mediaId.orEmpty()),
                escape(item.episodeId.orEmpty()),
                escape(item.title),
                item.season?.toString().orEmpty(),
                item.episodeNumber?.toString().orEmpty(),
            ).joinToString("\t")
        }
        return (listOf(header) + lines).joinToString("\n").take(MAX_ENCODED_CHARS)
    }

    companion object {
        const val MAX_ITEMS = 200
        const val MAX_ENCODED_CHARS = 64_000

        fun decode(raw: String?): QueueSnapshot? {
            if (raw.isNullOrBlank() || raw.length > MAX_ENCODED_CHARS) return null
            val lines = raw.lineSequence().filter { it.isNotBlank() }.toList()
            if (lines.size < 2) return null
            val header = lines.first().split("\t")
            if (header.firstOrNull() != "ESQ1" || header.size < 10) return null
            val items = lines.drop(1).take(MAX_ITEMS).mapNotNull { line ->
                val parts = line.split("\t")
                if (parts.size < 3) return@mapNotNull null
                val media = cleanId(unescape(parts[0]))
                val episode = cleanId(unescape(parts[1]))
                if (media == null && episode == null) return@mapNotNull null
                QueueSnapshotItem(
                    mediaId = media,
                    episodeId = episode,
                    title = cleanTitle(unescape(parts[2])),
                    season = parts.getOrNull(3)?.toIntOrNull()?.takeIf { it in 0..999 },
                    episodeNumber = parts.getOrNull(4)?.toFloatOrNull()
                        ?.takeIf { it.isFinite() && it in 0f..10_000f },
                )
            }
            if (items.isEmpty()) return null
            val index = header[1].toIntOrNull()?.coerceIn(0, items.lastIndex) ?: 0
            return QueueSnapshot(
                items = items,
                index = index,
                positionMs = header[2].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                speed = sanitizeSpeed(header[3].toFloatOrNull() ?: 1f),
                subtitleDelayMs = header[4].toLongOrNull()
                    ?.coerceIn(-30_000L, 30_000L) ?: 0L,
                subtitleSpeed = sanitizeSubtitleSpeed(header[5].toFloatOrNull() ?: 1f),
                audioTrackLabel = unescape(header[6]).takeIf { it.isNotBlank() },
                subtitleTrackLabel = unescape(header[7]).takeIf { it.isNotBlank() },
                decoderMode = DecoderMode.of(header[8]),
                savedAtMs = header[9].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
            )
        }

        private fun sanitizeSpeed(speed: Float): Float =
            if (speed.isFinite()) speed.coerceIn(0.25f, 4f) else 1f

        private fun cleanId(raw: String?): String? {
            val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
            if (clean.contains("://") || clean.contains('\n') || clean.contains('\t')) {
                return null
            }
            return clean.take(200)
        }

        private fun cleanTitle(raw: String): String =
            raw.replace('\n', ' ').replace('\t', ' ').trim().take(160)

        private fun escape(raw: String): String =
            raw.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

        private fun unescape(raw: String): String {
            val out = StringBuilder()
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                if (c == '\\' && i + 1 < raw.length) {
                    when (raw[i + 1]) {
                        't' -> out.append('\t')
                        'n' -> out.append('\n')
                        '\\' -> out.append('\\')
                        else -> out.append(raw[i + 1])
                    }
                    i += 2
                } else {
                    out.append(c)
                    i += 1
                }
            }
            return out.toString()
        }
    }
}
