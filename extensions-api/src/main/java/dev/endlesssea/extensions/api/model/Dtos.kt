package dev.endlesssea.extensions.api.model

import dev.endlesssea.extensions.api.permission.ExtensionPermission

/** API major version the app implements. Extensions declare the one they target. */
const val API_VERSION: Int = 1

enum class MediaType { ANIME, MOVIE, SERIES, OVA, ONA, SPECIAL, OTHER }

enum class MediaStatus { ONGOING, COMPLETED, UPCOMING, HIATUS, CANCELLED, UNKNOWN }

/** Normalized video qualities (selection matrix, spec §5). */
enum class Quality(val label: String, val pixels: Int) {
    Q360("360p", 360), Q480("480p", 480), Q720("720p", 720),
    Q1080("1080p", 1080), Q1440("1440p", 1440), Q4K("2160p", 2160), UNKNOWN("?", 0);

    companion object {
        /**
         * §corpus-J : le corpus réel déclare `Q720`, `720p`, parfois un débit
         * (`2500kbps`, issu de l'expansion HLS). L'ancien parseur gardait tous
         * les chiffres : `2500kbps` devenait Q4K et `1080x720` aussi. On
         * n'accepte qu'une hauteur explicite (`Q720`, `720p`, `720`, `4K`).
         */
        fun fromLabel(raw: String?): Quality {
            // §chantier-E : les sources réelles écrivent aussi « HD », « FHD »,
            // « 720p60 », « 1280x720 » ou « 720p (HD) ». Un débit (« 2500kbps »)
            // reste refusé : ce n'est pas une hauteur.
            val label = raw?.trim()?.uppercase()?.replace(" ", "").orEmpty()
            if (label.isEmpty() || label == "UNKNOWN" || label == "AUTO") return UNKNOWN
            when (label) {
                "4K", "UHD", "2160P", "Q2160" -> return Q4K
                "2K", "QHD", "1440P", "Q1440" -> return Q1440
                "FHD", "FULLHD", "1080P", "Q1080" -> return Q1080
                "HD", "720P", "Q720" -> return Q720
                "SD", "480P", "Q480" -> return Q480
                "360P", "Q360" -> return Q360
            }
            if (label.contains("KBPS") || label.contains("MBPS") || label.contains("KBIT")) {
                return UNKNOWN
            }
            val height = DIMENSION_LABEL.find(label)?.groupValues?.getOrNull(2)?.toIntOrNull()
                ?: HEIGHT_LABEL.find(label)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: label.toIntOrNull()
                ?: return UNKNOWN
            if (height !in 144..4320) return UNKNOWN
            return entries.filter { it != UNKNOWN }
                .minByOrNull { kotlin.math.abs(it.pixels - height) } ?: UNKNOWN
        }

        // « 720p », « Q720 », « 720p60 », « 720p(HD) » : hauteur en tête seulement.
        private val HEIGHT_LABEL = Regex("""^(?:Q)?(\d{3,4})P?(?:\d{2,3})?(?:\(.*\))?$""")
        // « 1280x720 » : la hauteur est le second nombre.
        private val DIMENSION_LABEL = Regex("""^(\d{3,4})[X×](\d{3,4})$""")
    }
}

enum class AudioLang(val iso: String) { VOSTFR("vostfr"), VF("vf"), VO("vo"), MULTI("multi"), OTHER("?") }

enum class StreamType {
    DIRECT_FILE, HLS, DASH, TORRENT, EMBED;

    companion object {
        /**
         * §corpus-J : le corpus réel déclare `streamType : "MP4"` (hors contrat)
         * pour tout ce qui n'est pas `.m3u8` — y compris du DASH. On normalise
         * les alias connus, puis on retombe sur l'extension du chemin (jamais
         * la query : `?file=x.m3u8` sur un MP4 signée trompait l'ancien
         * `contains`). Un type déclaré explicite du contrat fait foi, sauf
         * l'alias générique fichier direct contredit par `.m3u8`/`.mpd`.
         */
        fun fromDeclaredOrInfer(declared: String?, url: String): StreamType {
            val path = url.substringBefore('?').substringBefore('#').lowercase()
            val inferred = when {
                path.endsWith(".m3u8") -> HLS
                path.endsWith(".mpd") -> DASH
                url.startsWith("magnet:", ignoreCase = true) -> TORRENT
                else -> DIRECT_FILE
            }
            return when (declared?.trim()?.uppercase()) {
                "HLS", "M3U8", "APPLICATION/X-MPEGURL", "APPLICATION/VND.APPLE.MPEGURL" -> HLS
                "DASH", "MPD", "APPLICATION/DASH+XML" -> DASH
                "TORRENT", "MAGNET", "APPLICATION/X-BITTORRENT" -> TORRENT
                "EMBED", "IFRAME" -> EMBED
                // MIME fichier explicite : l'URL tranche si elle dit HLS/DASH.
                "VIDEO/MP4", "VIDEO/WEBM", "VIDEO/X-MATROSKA", "VIDEO/QUICKTIME" ->
                    if (inferred == HLS || inferred == DASH) inferred else DIRECT_FILE
                // Alias fichier du corpus : l'URL tranche si elle dit HLS/DASH.
                "MP4", "MOV", "WEBM", "MKV", "DIRECT", "FILE", "DIRECT_FILE" ->
                    if (inferred == HLS || inferred == DASH) inferred else DIRECT_FILE
                else -> inferred
            }
        }
    }
}

enum class SubtitleFormat { SRT, ASS, SSA, VTT, UNKNOWN }

/** Nature d'un résultat renvoyé par la recherche d'un site. */
enum class SearchResultKind { MEDIA, CHANNEL, GENRE, PERFORMER, STUDIO }

/** A catalog row item (home rows + search results). */
data class SearchItem(
    val id: String,
    val title: String,
    val altTitles: List<String> = emptyList(),
    val url: String,                 // opaque key handed back to EsExtension.load()
    val posterUrl: String? = null,
    val type: MediaType,
    val year: Int? = null,
) {
    /** Champ additif hors constructeur (apiVersion 1 compatible) : badge ⭐ sur la vignette. */
    var rating: Double? = null

    /** Champ additif : langues audio proposées (badge VF / VOSTFR sur la vignette). */
    var audioLangs: List<AudioLang> = emptyList()

    /** Champ additif : genres principaux (filtrage local des résultats). */
    var genres: List<String> = emptyList()

    /** Nature du résultat. Une recherche peut rendre une facette du site
     * (genre, chaîne, interprète ou studio) plutôt qu'une fiche média. */
    var resultKind: SearchResultKind = SearchResultKind.MEDIA

    /** Requête opaque à renvoyer à la même extension quand une facette est ouverte. */
    var actionQuery: String? = null

    /**
     * §es-038 : vraie bannière/backdrop paysage quand la source en fournit
     * une (hero, rangées larges). Champ additif hors constructeur, comme
     * [rating]: les extensions existantes restent compatibles et le
     * repli affiche recadrée reste explicite côté application.
     */
    var bannerUrl: String? = null
}

/** Page container : `page` starts at 1 (spec §2 pagination). */
data class PagedResult<T>(val items: List<T>, val page: Int, val hasNextPage: Boolean)

data class Season(val number: Int, val name: String? = null, val episodes: List<Episode> = emptyList()) {
    /** Affiche de saison, hors constructeur pour rester compatible avec les extensions déjà compilées. */
    var posterUrl: String? = null
    /** Nom d'arc quand la source en fournit un. Sinon l'application lit [name] s'il n'est pas un simple « Saison N ». */
    var arcName: String? = null
}


data class Episode(
    val id: String,
    val number: Float,
    val season: Int? = null,
    val title: String? = null,
    val thumbnailUrl: String? = null,
    val durationMs: Long? = null,
    val data: String,                // opaque payload handed back to loadLinks()
)

data class ServerRef(val id: String, val name: String)

data class MediaDetails(
    val id: String,
    val url: String,
    val title: String,
    val altTitles: List<String> = emptyList(),
    val synopsis: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val type: MediaType,
    val year: Int? = null,
    val status: MediaStatus = MediaStatus.UNKNOWN,
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val episodeCount: Int? = null,
    val durationMin: Int? = null,
    val seasons: List<Season> = emptyList(),
    val servers: List<ServerRef> = emptyList(),
    val languages: List<AudioLang> = emptyList(),
    val externalIds: Map<String, String> = emptyMap(),
) {
    /**
     * Champs enrichis ajoutés hors constructeur (compatibilité binaire apiVersion 1) :
     * les extensions existantes continuent de fonctionner sans recompilation ;
     * les nouvelles peuvent peupler personnages/doubleurs/bande-annonce.
     */
    var characters: List<CharacterCredit> = emptyList()
    var trailerUrl: String? = null
    /** Note sur 10 (TMDB/AniList/source) — badge ⭐ de la fiche. Champ additif hors constructeur. */
    var rating: Double? = null
    /** Nombre de votes associé à [rating]. */
    var ratingCount: Int? = null
    /** Relations/recommandations fournies par le site source, prioritaires sur les enrichisseurs. */
    var related: List<RelatedMediaRef> = emptyList()
}

/** Relation vers une fiche du même site. Champ additif pour préserver la compatibilité API v1. */
data class RelatedMediaRef(
    val title: String,
    val url: String? = null,
    val relationType: String = "RELATED",
    val posterUrl: String? = null,
    val year: Int? = null,
)

/** Personnage + voix du doublage (ex. AniList/fragment anime). */
data class CharacterCredit(
    val name: String,
    val role: String = "",            // « Principal », « Secondaire »…
    val voiceActor: String? = null,
    val voiceActorLang: String? = null, // « JA », « FR »…
    val imageUrl: String? = null,
)

data class SubtitleTrack(
    val url: String,
    val lang: String,                // BCP-47
    val label: String = lang,
    val format: SubtitleFormat,
) {
    /** Champs additifs hors constructeur (compatibilité binaire apiVersion 1). */
    var isForced: Boolean = false
    var isDefault: Boolean = false

    /** En-têtes requis pour récupérer le fichier (même hôte que le flux en général). */
    var headers: Map<String, String> = emptyMap()
}

data class VideoLink(
    val url: String,
    val streamType: StreamType,
    val quality: Quality = Quality.UNKNOWN,
    val server: String,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val audioLang: AudioLang = AudioLang.OTHER,
) {
    /**
     * §chantier-E — métadonnées de flux hors constructeur (compatibilité
     * binaire apiVersion 1) : le lecteur n'a plus à deviner le MIME, le
     * débit ou l'expiration d'un lien signé. `null`/`0` = non déclaré,
     * jamais une valeur inventée.
     */
    var mimeType: String? = null
    var bitrateKbps: Int = 0
    var width: Int = 0
    var height: Int = 0
    var codec: String? = null
    var isLive: Boolean = false

    /** Expiration connue du lien signé (epoch ms), 0 = inconnue. */
    var expiresAtMs: Long = 0L

    /** MIME effectif : déclaré, sinon déduit du type de flux (jamais forcé mp4 sur du HLS). */
    fun effectiveMimeType(): String? = mimeType?.takeIf { it.isNotBlank() } ?: when (streamType) {
        StreamType.HLS -> "application/x-mpegURL"
        StreamType.DASH -> "application/dash+xml"
        else -> null
    }
}

/**
 * Copie qui préserve les champs additifs hors constructeur de [VideoLink]
 * (le `copy` généré les perd : MIME/débit/expiration disparaissaient
 * lors de l'expansion d'embed ou du renommage de serveur).
 */
fun VideoLink.derive(
    url: String = this.url,
    streamType: StreamType = this.streamType,
    quality: Quality = this.quality,
    server: String = this.server,
    headers: Map<String, String> = this.headers,
    subtitles: List<SubtitleTrack> = this.subtitles,
    audioLang: AudioLang = this.audioLang,
): VideoLink = VideoLink(url, streamType, quality, server, headers, subtitles, audioLang).also {
    it.mimeType = mimeType
    it.bitrateKbps = bitrateKbps
    it.width = width
    it.height = height
    it.codec = codec
    it.isLive = isLive
    it.expiresAtMs = expiresAtMs
}

data class FilterSet(
    val genres: List<String> = emptyList(),
    val years: IntRange? = null,
    val types: Set<MediaType> = emptySet(),
    val languages: Set<String> = emptySet(),
    val status: MediaStatus? = null,
    val qualities: Set<Quality> = emptySet(),
    val extra: Map<String, String> = emptyMap(),
)

/** A home row request : the app asks for a named row ("recently_added", "trending", …). */
data class MainPageRequest(val category: String, val page: Int)

/** Une rangée de catalogue proposée par une extension (clé renvoyée via [MainPageRequest.category]). */
data class HomeCategory(val key: String, val title: String)

/** Carries everything the app knows back to the extension when resolving links. */
data class LinkRequest(
    val episode: Episode,
    val mediaId: String,
    val preferredServer: ServerRef? = null,   // user's pick or auto-rule result (spec §14)
)

/** Declarative per-extension settings (rendered in the app). */
data class ExtensionSetting(
    val key: String,
    val title: String,
    val summary: String? = null,
    val type: Type,
    val defaultValue: String = "",
) {
    /** Choix proposés quand [type] = LIST (libellés = valeurs). Champ additif hors constructeur. */
    var options: List<String> = emptyList()

    /**
     * §tranche15-E — champs additifs hors constructeur (compatibilité
     * binaire apiVersion 1) : bornes du curseur [Type.SLIDER], groupe
     * d'affichage. Valeurs par défaut = comportement historique.
     */
    var minValue: Float = 0f
    var maxValue: Float = 100f
    var stepValue: Float = 1f
    var category: String = ""

    enum class Type { SWITCH, TEXT, PASSWORD, LIST, SLIDER, MULTI_LIST }

    /** Valeur saine pour ce réglage, quelle que soit la saisie stockée. */
    fun sanitizeValue(raw: String): String = when (type) {
        Type.SWITCH -> if (raw == "true") "true" else "false"
        Type.LIST -> raw.takeIf { it in options } ?: defaultValue
            .takeIf { it in options } ?: options.firstOrNull().orEmpty()
        Type.MULTI_LIST -> raw.split(',').map { it.trim() }
            .filter { it in options }.distinct().joinToString(",")
        Type.SLIDER -> {
            val lo = minOf(minValue, maxValue)
            val hi = maxOf(minValue, maxValue)
            val step = stepValue.takeIf { it > 0f } ?: 1f
            val value = (raw.toFloatOrNull() ?: defaultValue.toFloatOrNull() ?: lo)
                .coerceIn(lo, hi)
            val snapped = lo + kotlin.math.round((value - lo) / step) * step
            val clean = snapped.coerceIn(lo, hi)
            if (clean == clean.toLong().toFloat()) clean.toLong().toString()
            else clean.toString()
        }
        Type.TEXT, Type.PASSWORD -> raw.take(1000)
    }
}

/** Identity/capability block, mirrors assets/extension.json (see docs/en/04). */
data class ExtensionInfo(
    val id: String,
    val name: String,
    val version: Int,
    val apiVersion: Int,
    val languages: List<String>,
    val types: Set<MediaType>,
    val permissions: Set<ExtensionPermission>,
    val author: String = "",
    val description: String = "",
    val nsfw: Boolean = false,
    /** Icône de la source (manifeste) — affichée dans l'accueil et la recherche. Additif. */
    val iconUrl: String? = null,
    /**
     * Adresse du site servi par cette source (manifeste `sourceUrl`). Additif.
     * Sert a reconnaitre a quelle extension appartient un lien colle dans la
     * recherche. Nul quand le manifeste ne la declare pas.
     */
    val sourceUrl: String? = null,
)
