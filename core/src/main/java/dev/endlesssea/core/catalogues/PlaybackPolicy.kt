package dev.endlesssea.core.catalogues

/**
 * §chantier-I — politiques de lecture : action par catégorie de segment et
 * préférence de codec. Logique pure NON branchée.
 *
 * Idées vérifiées dans le code de la référence (MIT, Android TV,
 * `SponsorBlockData` / `MediaTrack`) :
 *  - chaque catégorie de segment a sa propre action (sauter, sauter avec
 *    message, proposer un bouton, ne rien faire), des marqueurs colorés
 *    optionnels sur la barre de progression, une durée ignorée minimale et
 *    l'option « ne pas re-sauter un segment déjà sauté » ;
 *  - la préférence de codec est un poids (VP9/AVC/AV1) inversable par
 *    l'utilisateur (« AVC plutôt que VP9 » pour les TV faibles), appliqué
 *    seulement à qualité comparable.
 * EndlessSea a déjà ses segments (intro/récap/générique) : ceci ajoute la
 * couche « politique par catégorie » et le choix de codec explicable,
 * sans aucune base communautaire embarquée ni appel réseau.
 */
object PlaybackPolicy {

    enum class SegmentCategory { INTRO, RECAP, CREDITS, PREVIEW, SPONSOR, FILLER, CUSTOM }

    enum class SegmentAction {
        /** Sauter automatiquement, sans message. */
        SKIP_SILENT,
        /** Sauter automatiquement et le dire (toast discret). */
        SKIP_WITH_NOTICE,
        /** Ne pas sauter : proposer un bouton « Passer ». */
        SHOW_BUTTON,
        /** Ignorer complètement cette catégorie. */
        IGNORE,
    }

    data class Segment(
        val category: SegmentCategory,
        val startMs: Long,
        val endMs: Long,
    ) {
        val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
        fun contains(positionMs: Long): Boolean = positionMs in startMs until endMs
    }

    data class Policy(
        val actions: Map<SegmentCategory, SegmentAction> = DEFAULT_ACTIONS,
        /** Segments plus courts que ceci : jamais sautés automatiquement. */
        val minAutoSkipMs: Long = 3_000L,
        /** Ne pas re-sauter un segment que l'utilisateur a déjà passé/revu. */
        val dontSkipAgain: Boolean = true,
        /** Catégories dessinées sur la barre de progression. */
        val markedCategories: Set<SegmentCategory> = SegmentCategory.entries.toSet(),
    ) {
        fun actionFor(category: SegmentCategory): SegmentAction =
            actions[category] ?: SegmentAction.SHOW_BUTTON
    }

    val DEFAULT_ACTIONS: Map<SegmentCategory, SegmentAction> = mapOf(
        SegmentCategory.INTRO to SegmentAction.SHOW_BUTTON,
        SegmentCategory.RECAP to SegmentAction.SHOW_BUTTON,
        SegmentCategory.CREDITS to SegmentAction.SHOW_BUTTON,
        SegmentCategory.PREVIEW to SegmentAction.IGNORE,
        SegmentCategory.SPONSOR to SegmentAction.SHOW_BUTTON,
        SegmentCategory.FILLER to SegmentAction.IGNORE,
        SegmentCategory.CUSTOM to SegmentAction.SHOW_BUTTON,
    )

    sealed interface Decision {
        data object None : Decision
        data class AutoSkip(val segment: Segment, val withNotice: Boolean) : Decision
        data class OfferButton(val segment: Segment) : Decision
    }

    /**
     * Décision à une position donnée. [alreadySkipped] = clés
     * « catégorie:début » déjà sautées dans cette session ; avec
     * `dontSkipAgain`, revenir en arrière dans un segment ne le re-saute
     * pas (l'utilisateur l'a visiblement voulu).
     */
    fun decide(
        positionMs: Long,
        segments: List<Segment>,
        policy: Policy = Policy(),
        alreadySkipped: Set<String> = emptySet(),
    ): Decision {
        val segment = segments
            .filter { it.contains(positionMs) && it.durationMs > 0 }
            .minByOrNull { it.durationMs }
            ?: return Decision.None
        return when (policy.actionFor(segment.category)) {
            SegmentAction.IGNORE -> Decision.None
            SegmentAction.SHOW_BUTTON -> Decision.OfferButton(segment)
            SegmentAction.SKIP_SILENT, SegmentAction.SKIP_WITH_NOTICE -> {
                val key = "${segment.category}:${segment.startMs}"
                when {
                    segment.durationMs < policy.minAutoSkipMs ->
                        Decision.OfferButton(segment)
                    policy.dontSkipAgain && key in alreadySkipped ->
                        Decision.OfferButton(segment)
                    else -> Decision.AutoSkip(
                        segment,
                        withNotice = policy.actionFor(segment.category) ==
                            SegmentAction.SKIP_WITH_NOTICE,
                    )
                }
            }
        }
    }

    fun skipKey(segment: Segment): String = "${segment.category}:${segment.startMs}"

    /** Segments à dessiner sur la barre, fusionnés si chevauchants même catégorie. */
    fun markers(segments: List<Segment>, policy: Policy = Policy()): List<Segment> {
        val visible = segments
            .filter { it.category in policy.markedCategories && it.durationMs > 0 }
            .sortedWith(compareBy({ it.category.ordinal }, { it.startMs }))
        val out = ArrayList<Segment>()
        for (segment in visible) {
            val last = out.lastOrNull()
            if (last != null && last.category == segment.category &&
                segment.startMs <= last.endMs
            ) {
                out[out.lastIndex] = last.copy(endMs = maxOf(last.endMs, segment.endMs))
            } else {
                out += segment
            }
        }
        return out.sortedBy { it.startMs }
    }

    // ── Préférence de codec (poids inversable, idée de référence) ──────────

    enum class VideoCodec { AV1, VP9, HEVC, AVC, UNKNOWN }

    data class TrackOption(
        val id: String,
        val codec: VideoCodec,
        val heightPx: Int,
        val bitrateKbps: Int = 0,
        /** Décodage matériel disponible sur cet appareil pour ce codec. */
        val hardwareDecoded: Boolean = true,
    )

    data class CodecPreference(
        /** Ordre de préférence, du plus au moins souhaité. */
        val order: List<VideoCodec> = listOf(
            VideoCodec.AV1, VideoCodec.VP9, VideoCodec.HEVC, VideoCodec.AVC,
        ),
        /** TV faible : privilégier le décodage matériel avant le codec. */
        val preferHardwareDecoding: Boolean = true,
        /** Hauteur maximale souhaitée (0 = illimitée). */
        val maxHeightPx: Int = 0,
    )

    fun codecOf(raw: String?): VideoCodec {
        val value = raw?.lowercase().orEmpty()
        return when {
            "av01" in value || "av1" in value -> VideoCodec.AV1
            "vp09" in value || "vp9" in value -> VideoCodec.VP9
            "hev" in value || "hvc" in value || "h265" in value || "x265" in value ->
                VideoCodec.HEVC
            "avc" in value || "h264" in value || "x264" in value -> VideoCodec.AVC
            else -> VideoCodec.UNKNOWN
        }
    }

    /**
     * Classe les pistes : d'abord le plafond de hauteur, puis décodage
     * matériel (si demandé), puis poids de codec, puis hauteur/débit.
     * Stable : à égalité, l'ordre d'arrivée est conservé.
     */
    fun rankTracks(
        tracks: List<TrackOption>,
        preference: CodecPreference = CodecPreference(),
    ): List<TrackOption> {
        fun codecWeight(codec: VideoCodec): Int {
            val index = preference.order.indexOf(codec)
            return if (index < 0) 0 else preference.order.size - index
        }
        return tracks
            .filter { it.id.isNotBlank() }
            .sortedWith(
                compareByDescending<TrackOption> {
                    preference.maxHeightPx <= 0 || it.heightPx <= preference.maxHeightPx
                }.thenByDescending {
                    !preference.preferHardwareDecoding || it.hardwareDecoded
                }.thenByDescending { codecWeight(it.codec) }
                    .thenByDescending { it.heightPx }
                    .thenByDescending { it.bitrateKbps },
            )
    }

    /** Explication courte du premier choix, pour l'interface (« AV1 · 1080p · matériel »). */
    fun explainChoice(track: TrackOption): String = buildList {
        add(track.codec.name)
        if (track.heightPx > 0) add("${track.heightPx}p")
        add(if (track.hardwareDecoded) "décodage matériel" else "décodage logiciel")
    }.joinToString(" · ")
}
