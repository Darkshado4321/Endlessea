package dev.endlesssea.player

import java.util.Locale

/**
 * Tranche 14-N — nommage clair des pistes.
 *
 * Avant : `label ?: language ?: "Piste N"` — un code « jpn » ou un
 * libellé technique brut. Ici : langue en français, rôle quand il est
 * connu (forcé, malentendant, commentaire), canaux et codec pour
 * l'audio, numéro seulement pour départager les doublons.
 * Logique pure, aucun nom d'autre application.
 */
data class TrackNameInput(
    val label: String? = null,
    val language: String? = null,
    val forced: Boolean = false,
    val hearingImpaired: Boolean = false,
    val commentary: Boolean = false,
    val isDefault: Boolean = false,
    val channelCount: Int = 0,
    val codec: String? = null,
    val bitrateBps: Int = 0,
)

/** Nom de langue en français depuis un code ISO, sinon le code en clair. */
fun languageDisplayName(code: String?): String? {
    val clean = code?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        ?: return null
    if (clean in setOf("und", "unknown", "zxx")) return null
    val base = clean.substringBefore('-').substringBefore('_')
    val known = LANGUAGE_NAMES[base]
    if (known != null) return known
    val locale = runCatching { Locale.forLanguageTag(clean) }.getOrNull()
    val display = locale?.getDisplayLanguage(Locale.FRENCH)?.trim()
    return display?.takeIf { it.isNotBlank() && !it.equals(clean, ignoreCase = true) }
        ?.replaceFirstChar { it.uppercase(Locale.FRENCH) }
        ?: clean.uppercase(Locale.ROOT)
}

private val LANGUAGE_NAMES = mapOf(
    "fr" to "Français", "fre" to "Français", "fra" to "Français",
    "en" to "Anglais", "eng" to "Anglais",
    "ja" to "Japonais", "jpn" to "Japonais",
    "ko" to "Coréen", "kor" to "Coréen",
    "zh" to "Chinois", "chi" to "Chinois", "zho" to "Chinois",
    "es" to "Espagnol", "spa" to "Espagnol",
    "de" to "Allemand", "ger" to "Allemand", "deu" to "Allemand",
    "it" to "Italien", "ita" to "Italien",
    "pt" to "Portugais", "por" to "Portugais",
    "ru" to "Russe", "rus" to "Russe",
    "ar" to "Arabe", "ara" to "Arabe",
    "hi" to "Hindi", "hin" to "Hindi",
    "nl" to "Néerlandais", "dut" to "Néerlandais", "nld" to "Néerlandais",
    "pl" to "Polonais", "pol" to "Polonais",
    "tr" to "Turc", "tur" to "Turc",
    "vi" to "Vietnamien", "vie" to "Vietnamien",
    "th" to "Thaï", "tha" to "Thaï",
    "id" to "Indonésien", "ind" to "Indonésien",
    "sv" to "Suédois", "swe" to "Suédois",
    "da" to "Danois", "dan" to "Danois",
    "fi" to "Finnois", "fin" to "Finnois",
    "no" to "Norvégien", "nor" to "Norvégien",
    "uk" to "Ukrainien", "ukr" to "Ukrainien",
    "cs" to "Tchèque", "cze" to "Tchèque", "ces" to "Tchèque",
    "el" to "Grec", "gre" to "Grec", "ell" to "Grec",
    "he" to "Hébreu", "heb" to "Hébreu",
)

/** Libellé technique nettoyé : pas d'URL, pas de chemin, borné. */
fun cleanTrackLabel(raw: String?): String? {
    val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
    if (clean.contains("://")) return null
    val noPath = clean.substringAfterLast('/').substringAfterLast('\\')
    return noPath.take(80).trim().takeIf { it.isNotBlank() }
}

fun channelLabel(channelCount: Int): String? = when (channelCount) {
    1 -> "mono"
    2 -> "stéréo"
    3 -> "2.1"
    6 -> "5.1"
    8 -> "7.1"
    in 4..16 -> "$channelCount canaux"
    else -> null
}

/** Codec court et lisible depuis un MIME ou un identifiant de codec. */
fun codecDisplayName(codec: String?): String? {
    val clean = codec?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        ?: return null
    return when {
        clean.contains("eac3") || clean.contains("ec-3") -> "Dolby Digital+"
        clean.contains("ac3") || clean.contains("ac-3") -> "Dolby Digital"
        clean.contains("dts") -> "DTS"
        clean.contains("truehd") || clean.contains("mlp") -> "TrueHD"
        clean.contains("opus") -> "Opus"
        clean.contains("vorbis") -> "Vorbis"
        clean.contains("flac") -> "FLAC"
        clean.contains("aac") || clean.contains("mp4a") -> "AAC"
        clean.contains("mp3") || clean.contains("mpeg") && clean.contains("audio") -> "MP3"
        clean.contains("avc") || clean.contains("h264") -> "H.264"
        clean.contains("hev") || clean.contains("hvc") || clean.contains("h265") -> "H.265"
        clean.contains("av01") || clean.contains("av1") -> "AV1"
        clean.contains("vp9") -> "VP9"
        clean.contains("vp8") -> "VP8"
        clean.contains("dvhe") || clean.contains("dvh1") -> "Dolby Vision"
        else -> null
    }
}

/**
 * Nom complet d'une piste audio : « Japonais · 5.1 · DTS »,
 * « Français (commentaire) », repli « Piste audio N ».
 */
fun audioTrackDisplayName(input: TrackNameInput, index: Int): String {
    val lang = languageDisplayName(input.language)
    val label = cleanTrackLabel(input.label)
    val base = when {
        lang != null -> lang
        label != null && !label.equals(input.language, ignoreCase = true) -> label
        else -> "Piste audio ${index + 1}"
    }
    val roles = buildList {
        if (input.commentary) add("commentaire")
        if (input.hearingImpaired) add("malentendant")
        if (input.isDefault) add("par défaut")
    }
    val details = listOfNotNull(
        channelLabel(input.channelCount),
        codecDisplayName(input.codec),
        if (input.bitrateBps >= 16_000) "${input.bitrateBps / 1000} kb/s" else null,
    )
    return buildString {
        append(base)
        if (roles.isNotEmpty()) append(" (").append(roles.joinToString(", ")).append(")")
        if (details.isNotEmpty()) append(" · ").append(details.joinToString(" · "))
        // Libellé d'origine utile quand il précise sans répéter la langue.
        if (lang != null && label != null &&
            !label.equals(lang, ignoreCase = true) &&
            !label.equals(input.language, ignoreCase = true) &&
            label.length <= 40
        ) {
            append(" — ").append(label)
        }
    }
}

/** Nom d'une piste de sous-titres : « Français forcé », « Anglais SDH ». */
fun subtitleTrackDisplayName(input: TrackNameInput, index: Int): String {
    val lang = languageDisplayName(input.language)
    val label = cleanTrackLabel(input.label)
    val base = when {
        lang != null -> lang
        label != null && !label.equals(input.language, ignoreCase = true) -> label
        else -> "Sous-titres ${index + 1}"
    }
    val roles = buildList {
        if (input.forced) add("forcé")
        if (input.hearingImpaired) add("malentendant")
        if (input.commentary) add("commentaire")
        if (input.isDefault) add("par défaut")
    }
    return if (roles.isEmpty()) base else "$base (${roles.joinToString(", ")})"
}

/**
 * Départage les doublons d'affichage par un numéro, sans renommer les
 * pistes déjà distinctes. L'ordre est conservé.
 */
fun dedupeTrackNames(names: List<String>): List<String> {
    val counts = names.groupingBy { it }.eachCount()
    val seen = mutableMapOf<String, Int>()
    return names.map { name ->
        if ((counts[name] ?: 0) <= 1) {
            name
        } else {
            val n = (seen[name] ?: 0) + 1
            seen[name] = n
            "$name · $n"
        }
    }
}

/** Langue devinée depuis un nom de fichier voisin (« film.fr.srt »). */
fun guessSidecarLanguage(fileName: String): String? {
    val parts = fileName.substringAfterLast('/').lowercase(Locale.ROOT)
        .split('.').dropLast(1)
    return parts.lastOrNull { it in LANGUAGE_NAMES || it in setOf("sdh", "forced") }
        ?.takeIf { it in LANGUAGE_NAMES }
}

fun sidecarSubtitleDisplayName(fileName: String, index: Int): String {
    val lang = guessSidecarLanguage(fileName)
    val lower = fileName.lowercase(Locale.ROOT)
    return subtitleTrackDisplayName(
        TrackNameInput(
            label = fileName.substringBeforeLast('.').substringAfterLast('.'),
            language = lang,
            forced = lower.contains(".forced") || lower.contains("forced."),
            hearingImpaired = looksHearingImpaired(fileName, lang),
        ),
        index,
    )
}
