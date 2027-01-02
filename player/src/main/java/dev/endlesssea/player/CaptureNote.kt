package dev.endlesssea.player

/** Zéro non significatif à 2 chiffres (ex. 3 → "03"). §optimisation-vitesse : pas de `"%02d".format`. */
private fun pad2(v: Long): String = if (v < 10) "0" + v else v.toString()

private fun pad2(v: Int): String = pad2(v.toLong())

/**
 * Tranche 14-N — capture utile : nom de fichier parlant et note locale
 * (titre, chapitre, horodatage, réplique courante), sans métadonnée
 * sensible par défaut. Logique pure ; le dessin des sous-titres sur
 * l'image vit côté application.
 */

/** Modèle de nom : {titre} {temps} {date} sont remplacés, bornés. */
const val DEFAULT_CAPTURE_TEMPLATE = "EndlessSea_{titre}_{temps}"

fun captureFileName(
    template: String,
    title: String,
    positionMs: Long,
    extension: String,
    epochMs: Long,
): String {
    val safeExt = extension.lowercase().takeIf { it in setOf("png", "jpg", "webp") } ?: "png"
    val safeTemplate = template.trim().take(80).ifBlank { DEFAULT_CAPTURE_TEMPLATE }
    val name = safeTemplate
        .replace("{titre}", sanitizeFilePart(title).ifBlank { "video" })
        .replace("{temps}", formatCaptureTime(positionMs))
        .replace("{date}", epochMs.coerceAtLeast(0L).toString())
    val clean = sanitizeFilePart(name).take(100).trim('-', '_', ' ')
    return (clean.ifBlank { "EndlessSea_capture" }) + "." + safeExt
}

fun sanitizeFilePart(raw: String): String =
    raw.trim()
        .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), " ")
        .replace(Regex("\\s+"), "_")
        .trim('_', '.', ' ')
        .take(80)

fun formatCaptureTime(positionMs: Long): String {
    val totalSec = (positionMs.coerceAtLeast(0L) / 1000L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) h.toString() + "-" + pad2(m) + "-" + pad2(s) else pad2(m) + "-" + pad2(s)
}

fun formatClockTime(positionMs: Long): String {
    val totalSec = (positionMs.coerceAtLeast(0L) / 1000L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) h.toString() + ":" + pad2(m) + ":" + pad2(s) else pad2(m) + ":" + pad2(s)
}

/** Note locale jointe à la capture (description MediaStore / partage). */
fun captureNote(
    title: String,
    positionMs: Long,
    chapterTitle: String?,
    subtitleLine: String?,
    includeSubtitle: Boolean,
): String = buildString {
    append(title.trim().take(160).ifBlank { "Lecture" })
    append(" · ").append(formatClockTime(positionMs))
    chapterTitle?.trim()?.takeIf { it.isNotBlank() }?.let {
        append(" · chapitre : ").append(it.take(120))
    }
    if (includeSubtitle) {
        subtitleLine?.trim()?.takeIf { it.isNotBlank() }?.let {
            append("\n« ").append(it.replace('\n', ' ').take(300)).append(" »")
        }
    }
}

/** Réplique à dessiner : bornée, sans balises, lignes limitées. */
fun captureSubtitleText(raw: String?): String? {
    val clean = raw?.replace(Regex("<[^>]+>"), "")
        ?.replace(Regex("\\{[^}]+}"), "")
        ?.lines()?.map { it.trim() }?.filter { it.isNotBlank() }
        ?.take(3)?.joinToString("\n")
        ?.take(300)
    return clean?.takeIf { it.isNotBlank() }
}
