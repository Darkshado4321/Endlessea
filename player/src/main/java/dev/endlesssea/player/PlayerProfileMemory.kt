package dev.endlesssea.player

import java.util.concurrent.ConcurrentHashMap

/**
 * Catégorie de contenu permettant de choisir automatiquement un profil d'image adapté.
 */
enum class MediaContentProfile(
    val label: String,
    val defaultPicturePreset: CinemaPicturePreset,
    val defaultEqPreset: EqPreset,
) {
    ANIME("Anime", CinemaPicturePreset.ANIME, EqPreset.ANIME),
    MOVIE("Film", CinemaPicturePreset.CINEMA, EqPreset.CINEMA),
    SERIES("Série", CinemaPicturePreset.CINEMA_SHARP, EqPreset.VOCAL_CLEAR),
    SPORT("Sport", CinemaPicturePreset.VIVID, EqPreset.FLAT),
    DEFAULT("Standard", CinemaPicturePreset.NATURAL, EqPreset.FLAT),
}

/**
 * Réglages mémorisés pour une vidéo précise (image, vitesse, synchro audio/sous-titres).
 */
data class PerVideoPlaybackMemory(
    val videoSettings: LiveVideoSettings,
    val playbackSpeed: Float = 1.0f,
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
)

/**
 * Mémoire locale des préférences du lecteur :
 * - Par vidéo (réglages image, vitesse, synchro audio & sous-titres)
 * - Par périphérique audio (haut-parleur, casque filaire, Bluetooth)
 * - Sélection automatique du profil selon le type de contenu (Anime, Film, Série, Sport)
 */
class PlayerProfileMemory {
    private val byVideoId = ConcurrentHashMap<String, PerVideoPlaybackMemory>()
    private val byAudioDeviceKey = ConcurrentHashMap<String, AudioProcessingConfig>()

    fun saveForVideo(videoId: String, memory: PerVideoPlaybackMemory) {
        if (videoId.isBlank()) return
        byVideoId[videoId] = memory
    }

    fun loadForVideo(videoId: String): PerVideoPlaybackMemory? = byVideoId[videoId]

    fun clearForVideo(videoId: String) {
        byVideoId.remove(videoId)
    }

    fun saveForAudioDevice(deviceKey: String, config: AudioProcessingConfig) {
        if (deviceKey.isBlank()) return
        byAudioDeviceKey[deviceKey] = config
    }

    fun loadForAudioDevice(deviceKey: String): AudioProcessingConfig? = byAudioDeviceKey[deviceKey]

    fun detectContentProfile(rawType: String?, title: String? = null): MediaContentProfile {
        val type = rawType.orEmpty().lowercase()
        val t = title.orEmpty().lowercase()
        return when {
            "anime" in type || "ova" in type || "ona" in type -> MediaContentProfile.ANIME
            "sport" in type || "match" in t || "grand prix" in t -> MediaContentProfile.SPORT
            "movie" in type || "film" in type -> MediaContentProfile.MOVIE
            "series" in type || "tv" in type || "série" in type || "serie" in type -> MediaContentProfile.SERIES
            else -> MediaContentProfile.DEFAULT
        }
    }
}
