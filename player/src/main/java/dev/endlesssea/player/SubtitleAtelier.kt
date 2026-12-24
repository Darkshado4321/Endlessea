package dev.endlesssea.player

import java.nio.charset.Charset
import kotlin.math.roundToLong

/**
 * Tranche 14-N — sous-titres « atelier » : encodage choisi, vitesse
 * propre, position/taille au doigt. Logique pure + décodage.
 *
 * Portée honnête : vitesse et encodage agissent sur les pistes externes
 * (fichier local, téléchargées, second sous-titre) dont le texte est
 * relu par l'application. Une piste embarquée dans la vidéo est décodée
 * par Media3 : ni sa vitesse ni son encodage ne sont modifiables ici,
 * et l'interface le dit au lieu de promettre.
 */

/** Encodage texte des sous-titres externes ; AUTO = détection existante. */
enum class SubtitleEncodingChoice(val id: String, val label: String, val charsetName: String?) {
    AUTO("auto", "Automatique", null),
    UTF_8("utf-8", "UTF-8", "UTF-8"),
    UTF_16LE("utf-16le", "UTF-16 LE", "UTF-16LE"),
    UTF_16BE("utf-16be", "UTF-16 BE", "UTF-16BE"),
    WINDOWS_1252("windows-1252", "Windows-1252 (français ancien)", "windows-1252"),
    ISO_8859_1("iso-8859-1", "ISO-8859-1", "ISO-8859-1"),
    ISO_8859_2("iso-8859-2", "ISO-8859-2", "ISO-8859-2"),
    WINDOWS_1251("windows-1251", "Windows-1251 (cyrillique)", "windows-1251"),
    SHIFT_JIS("shift_jis", "Shift_JIS (japonais)", "Shift_JIS"),
    EUC_JP("euc-jp", "EUC-JP (japonais)", "EUC-JP"),
    GBK("gbk", "GBK (chinois simplifié)", "GBK"),
    BIG5("big5", "Big5 (chinois traditionnel)", "Big5"),
    EUC_KR("euc-kr", "EUC-KR (coréen)", "EUC-KR");

    companion object {
        fun of(id: String?): SubtitleEncodingChoice =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

data class DecodedSubtitle(val text: String, val encodingUsed: String, val forced: Boolean)

/**
 * Décode avec l'encodage choisi ; AUTO délègue au détecteur existant.
 * Un encodage forcé indisponible sur l'appareil retombe sur la
 * détection, et [DecodedSubtitle.forced] dit la vérité.
 */
fun decodeSubtitleBytes(
    bytes: ByteArray,
    choice: SubtitleEncodingChoice,
): DecodedSubtitle {
    val name = choice.charsetName
    if (name != null) {
        val charset = runCatching { Charset.forName(name) }.getOrNull()
        if (charset != null) {
            val text = String(bytes, charset).trimStart('\uFEFF')
            return DecodedSubtitle(text, name, forced = true)
        }
    }
    val detected = dev.endlesssea.core.subtitle.SubtitleEncodingDetector.decode(bytes)
    return DecodedSubtitle(detected.text, detected.charsetName, forced = false)
}

/** Vitesse propre des sous-titres : bornes serrées, 1 = normale. */
const val MIN_SUBTITLE_SPEED = 0.8f
const val MAX_SUBTITLE_SPEED = 1.25f

fun sanitizeSubtitleSpeed(speed: Float): Float =
    if (speed.isFinite()) speed.coerceIn(MIN_SUBTITLE_SPEED, MAX_SUBTITLE_SPEED) else 1f

/**
 * Transformation d'horodatage : décalage + vitesse.
 * Vitesse 1,05 = les répliques arrivent progressivement plus tôt
 * (dérive corrigée quand la piste est d'une autre édition).
 */
fun transformSubtitleTimeMs(timeMs: Long, offsetMs: Long, speed: Float): Long {
    val safeSpeed = sanitizeSubtitleSpeed(speed).toDouble()
    val scaled = (timeMs.coerceAtLeast(0L) / safeSpeed).roundToLong()
    return (scaled + offsetMs).coerceAtLeast(0L)
}

/** Position effective pour chercher une réplique du second sous-titre. */
fun subtitleLookupPositionMs(positionMs: Long, offsetMs: Long, speed: Float): Long {
    val safeSpeed = sanitizeSubtitleSpeed(speed).toDouble()
    return ((positionMs - offsetMs).coerceAtLeast(0L) * safeSpeed).roundToLong()
}

/**
 * Position verticale au doigt : fraction depuis le bas (0 = collé en
 * bas, 0,5 = milieu). Glisser vers le haut augmente la fraction.
 */
fun subtitleBottomAfterDrag(
    currentBottomFraction: Float,
    dragDeltaYPx: Float,
    surfaceHeightPx: Float,
): Float {
    if (!currentBottomFraction.isFinite() || !dragDeltaYPx.isFinite() ||
        !surfaceHeightPx.isFinite() || surfaceHeightPx <= 0f
    ) {
        return currentBottomFraction.finiteOr(0.10f).coerceIn(0f, 0.5f)
    }
    val next = currentBottomFraction - dragDeltaYPx / surfaceHeightPx
    return next.coerceIn(0f, 0.5f)
}

/** Taille au pincement : multiplicateur borné par-dessus l'échelle réglée. */
fun subtitleScaleAfterPinch(currentMultiplier: Float, pinchZoom: Float): Float {
    if (!pinchZoom.isFinite() || pinchZoom <= 0f) {
        return currentMultiplier.finiteOr(1f).coerceIn(0.6f, 2.2f)
    }
    return (currentMultiplier.finiteOr(1f) * pinchZoom).coerceIn(0.6f, 2.2f)
}

private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

/** Libellé vitesse sous-titres, ex. « ×1,02 ». */
fun subtitleSpeedLabel(speed: Float): String {
    val safe = sanitizeSubtitleSpeed(speed)
    return if (safe == 1f) {
        "normale (×1)"
    } else {
        "×" + "%.2f".format(java.util.Locale.FRANCE, safe)
    }
}
