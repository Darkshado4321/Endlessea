package dev.endlesssea.player.subtitles

/**
 * Format de sous-titre supporté par Endless Sea.
 */
enum class SubtitleFormat(val extension: String) {
    SRT("srt"),
    ASS("ass"),
    SSA("ssa"),
    VTT("vtt"),
    UNKNOWN("txt"),
    ;

    companion object {
        fun fromFileName(name: String): SubtitleFormat {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { it.extension == ext } ?: UNKNOWN
        }
    }
}

/**
 * Représente un sous-titre externe ou local trouvé par un fournisseur.
 */
data class ExternalSubtitleCandidate(
    val id: String,
    val providerId: String,
    val label: String,
    val language: String,
    val format: SubtitleFormat,
    val uriOrUrl: String,
    val headers: Map<String, String> = emptyMap(),
)

/**
 * API optionnelle pour les fournisseurs de sous-titres (extensions indépendantes).
 * Aucun service externe n'est imposé par Endless Sea.
 */
interface SubtitleProvider {
    val id: String
    val displayName: String

    suspend fun search(
        query: String,
        language: String? = null,
        season: Int? = null,
        episode: Int? = null,
    ): List<ExternalSubtitleCandidate>
}

/**
 * Profil visuel de sous-titres personnalisable et réutilisable.
 */
data class SubtitleProfile(
    val id: String,
    val name: String,
    val textScale: Float = 1.0f,
    val bottomMarginDp: Int = 28,
    val foregroundArgb: Long = 0xFFFFFFFF,
    val outlineArgb: Long = 0xFF000000,
    val backgroundArgb: Long = 0x00000000,
)
