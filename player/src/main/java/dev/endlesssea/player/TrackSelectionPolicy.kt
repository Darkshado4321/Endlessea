package dev.endlesssea.player

/**
 * Chantier H — politique pure de choix automatique des pistes audio et
 * sous-titres, inspirée de ForcedTracksPlayer (la référence : les
 * sous-titres « forced » ne doivent pas s'imposer), du
 * des aides de sélection de pistes et des dialogues de pistes
 * des références, sans copier leur code.
 *
 * Règles :
 *  - audio : langue préférée d'abord, piste par défaut, plus de canaux
 *    si l'appareil sait les rendre, commentaires dépriorisés ;
 *  - sous-titres : si l'audio est dans une langue comprise et que le
 *    mode est « forcés seulement », ne prendre qu'une piste forced de
 *    la langue préférée (panneaux/traductions partielles) ; sinon
 *    langue préférée, SDH selon préférence d'accessibilité, forced
 *    dépriorisés en mode complet ;
 *  - un choix manuel mémorisé par série gagne toujours (l'appelant
 *    passe [rememberedId]; s'il existe encore, on le respecte).
 *
 * Hook : au démarrage d'une lecture, mapper les pistes Media3/mpv vers
 * [Track], appliquer l'id retourné (ou null = aucune piste texte).
 */
object TrackSelectionPolicy {

    data class Track(
        val id: String,
        /** Code langue brut (« fr », « fre », « fr-FR », « und »…). */
        val language: String?,
        val label: String = "",
        val isDefault: Boolean = false,
        val isForced: Boolean = false,
        val isHearingImpaired: Boolean = false,
        /** Piste commentaire du réalisateur, etc. */
        val isCommentary: Boolean = false,
        val channels: Int = 0,
        val bitrateBps: Long = 0L,
    )

    /** Normalise vers un code base 2 lettres quand c'est connu. */
    fun baseLanguage(raw: String?): String {
        val s = raw?.trim()?.lowercase().orEmpty()
            .substringBefore('-').substringBefore('_')
        return when (s) {
            "fre", "fra" -> "fr"
            "eng" -> "en"
            "jpn" -> "ja"
            "kor" -> "ko"
            "chi", "zho" -> "zh"
            "ger", "deu" -> "de"
            "spa" -> "es"
            "ita" -> "it"
            "por" -> "pt"
            "rus" -> "ru"
            "ara" -> "ar"
            "und", "unk", "" -> ""
            else -> s.take(2)
        }
    }

    private fun languageScore(trackLang: String?, preferred: List<String>): Int {
        val base = baseLanguage(trackLang)
        if (base.isEmpty()) return 0
        val index = preferred.map { baseLanguage(it) }.indexOf(base)
        return if (index >= 0) 1_000 - index * 100 else 0
    }

    /** Meilleure piste audio, ou null si aucune. */
    fun chooseAudio(
        tracks: List<Track>,
        preferredLanguages: List<String>,
        maxChannels: Int = 8,
        rememberedId: String? = null,
    ): Track? {
        if (tracks.isEmpty()) return null
        rememberedId?.let { id -> tracks.firstOrNull { it.id == id }?.let { return it } }
        return tracks.maxByOrNull { track ->
            var score = languageScore(track.language, preferredLanguages)
            if (track.isDefault) score += 50
            if (track.isCommentary) score -= 500
            // Plus de canaux seulement si l'appareil peut les rendre.
            score += minOf(track.channels, maxChannels.coerceAtLeast(1)) * 2
            if (track.channels > maxChannels) score -= 20
            score += (track.bitrateBps / 100_000L).toInt().coerceAtMost(20)
            score
        }
    }

    enum class SubtitleMode { OFF, FORCED_ONLY, ALWAYS }

    /**
     * Meilleure piste de sous-titres selon le mode, ou null.
     * [audioLanguage] sert à décider si les forcés suffisent.
     */
    fun chooseSubtitles(
        tracks: List<Track>,
        preferredLanguages: List<String>,
        mode: SubtitleMode,
        audioLanguage: String?,
        preferHearingImpaired: Boolean = false,
        rememberedId: String? = null,
    ): Track? {
        if (mode == SubtitleMode.OFF || tracks.isEmpty()) return null
        rememberedId?.let { id -> tracks.firstOrNull { it.id == id }?.let { return it } }
        val audioBase = baseLanguage(audioLanguage)
        val audioUnderstood = audioBase.isNotEmpty() &&
            audioBase in preferredLanguages.map { baseLanguage(it) }
        val candidates = when {
            mode == SubtitleMode.FORCED_ONLY && audioUnderstood ->
                tracks.filter { it.isForced }
            mode == SubtitleMode.FORCED_ONLY ->
                // Audio non compris : des forcés seuls ne suffisent pas,
                // on bascule sur des sous-titres complets.
                tracks.filter { !it.isForced }.ifEmpty { tracks }
            else -> tracks
        }
        if (candidates.isEmpty()) return null
        return candidates.maxByOrNull { track ->
            var score = languageScore(track.language, preferredLanguages)
            if (track.isDefault) score += 30
            if (mode == SubtitleMode.ALWAYS && track.isForced) score -= 80
            if (preferHearingImpaired && track.isHearingImpaired) score += 40
            if (!preferHearingImpaired && track.isHearingImpaired) score -= 25
            if (track.isCommentary) score -= 300
            score
        }
    }
}
