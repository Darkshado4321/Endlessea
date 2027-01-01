package dev.endlesssea.player

/** Une réplique de sous-titre, temps en millisecondes. */
data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

/**
 * §es-104/105 tranche 3 — parseur SRT/VTT partagé.
 *
 * Extrait du parseur privé d'`EsPlayer` (double sous-titre) pour que
 * l'AutoSync local lise exactement les mêmes répliques que le lecteur,
 * au lieu d'un second parseur qui divergerait. Borné : au plus
 * [MAX_CUES] répliques, textes tronqués, répliques invalides ignorées.
 *
 * Fiabilité (chantier C) : certains SRT/VTT n'ont pas de ligne vide entre
 * deux répliques — le corps d'une réplique s'arrête donc aussi devant la
 * ligne d'horodatage suivante (et son numéro d'ordre éventuel), au lieu de
 * l'avaler comme texte et de perdre la réplique suivante. Les blocs VTT
 * NOTE/STYLE/REGION sont sautés, les répliques à durée négative ou nulle
 * et les horodatages invraisemblables (> 12 h, fichier corrompu ou autre
 * format) sont ignorés plutôt que d'écraser l'alignement AutoSync.
 */
object SubtitleCueParser {
    const val MAX_CUES = 20_000
    const val MAX_TEXT_CHARS = 500

    /** Au-delà, ce n'est plus un horodatage de film mais une donnée corrompue. */
    const val MAX_CUE_MS = 12L * 60L * 60L * 1_000L

    private val TIME_REGEX = Regex(
        """(\d{1,2}:)?(\d{1,2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}:)?(\d{1,2}):(\d{2})[,.](\d{1,3})""",
    )
    private val TAG_REGEX = Regex("<[^>]+>")
    private val ASS_TAG_REGEX = Regex("""\{[^}]*\}""")
    private val INDEX_REGEX = Regex("""\d{1,6}""")

    fun parse(text: String): List<SubtitleCue> {
        if (text.isBlank()) return emptyList()
        val lines = text.removePrefix("\uFEFF").lines()
        val out = ArrayList<SubtitleCue>()
        var i = 0
        while (i < lines.size && out.size < MAX_CUES) {
            val trimmed = lines[i].trim()
            // Blocs WebVTT non dialogués : leur contenu n'est pas une réplique.
            if (trimmed.startsWith("NOTE", ignoreCase = true) ||
                trimmed.equals("STYLE", ignoreCase = true) ||
                trimmed.equals("REGION", ignoreCase = true)
            ) {
                i++
                while (i < lines.size && lines[i].isNotBlank()) i++
                continue
            }
            val m = TIME_REGEX.find(lines[i])
            if (m == null) {
                i++
                continue
            }
            val sMs = tsMs(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
            val eMs = tsMs(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
            i++
            val body = mutableListOf<String>()
            while (i < lines.size && lines[i].isNotBlank()) {
                // Réplique suivante sans ligne vide de séparation : on
                // s'arrête avant son horodatage (ou son numéro d'ordre).
                if (TIME_REGEX.containsMatchIn(lines[i])) break
                if (INDEX_REGEX.matches(lines[i].trim()) &&
                    i + 1 < lines.size && TIME_REGEX.containsMatchIn(lines[i + 1])
                ) break
                val clean = lines[i]
                    .replace(TAG_REGEX, "")
                    .replace(ASS_TAG_REGEX, "")
                    .replace("\\N", "\n")
                    .trim()
                if (clean.isNotEmpty()) body += clean
                i++
            }
            if (body.isNotEmpty() && eMs > sMs && sMs in 0..MAX_CUE_MS && eMs <= MAX_CUE_MS) {
                out += SubtitleCue(sMs, eMs, body.joinToString("\n").take(MAX_TEXT_CHARS))
            }
        }
        return out
    }

    private fun tsMs(h: String, m: String, s: String, ms: String): Long {
        val hours = h.trimEnd(':').toLongOrNull() ?: 0L
        val minutes = m.toLongOrNull() ?: 0L
        val seconds = s.toLongOrNull() ?: 0L
        if (minutes > 59L || seconds > 59L) return -1L
        // Fraction VTT/SRT : 1 à 3 chiffres, ".5" vaut 500 ms, pas 5 ms.
        val fraction = ms.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return ((hours * 60 + minutes) * 60 + seconds) * 1_000L + fraction
    }
}
