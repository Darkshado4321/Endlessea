package dev.endlesssea.player

/**
 * Tranche 14-N — presets d'égaliseur nommés par l'utilisatrice,
 * persistés (les presets intégrés existaient déjà ; ceux-ci sont les
 * siens). Encodage compact borné, aucune donnée sensible.
 */
data class EqUserPreset(
    val name: String,
    val bandsDb: List<Float>,
) {
    val sanitized: EqUserPreset
        get() = EqUserPreset(
            name = name.trim().take(40).ifBlank { "Mon preset" },
            bandsDb = List(7) { i ->
                val v = bandsDb.getOrElse(i) { 0f }
                if (v.isFinite()) v.coerceIn(-15f, 15f) else 0f
            },
        )
}

object EqUserPresetStore {
    const val MAX_PRESETS = 24

    fun encode(presets: List<EqUserPreset>): String =
        presets.take(MAX_PRESETS).joinToString("\n") { preset ->
            val p = preset.sanitized
            val safeName = p.name.replace("\t", " ").replace("\n", " ")
            safeName + "\t" + p.bandsDb.joinToString(",") {
                "%.1f".format(java.util.Locale.US, it)
            }
        }

    fun decode(raw: String?): List<EqUserPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().take(MAX_PRESETS).mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size < 2) return@mapNotNull null
            val bands = parts[1].split(",").mapNotNull { it.trim().toFloatOrNull() }
            if (bands.isEmpty()) return@mapNotNull null
            EqUserPreset(parts[0], bands).sanitized
        }.toList()
    }

    /** Ajoute ou remplace par nom (insensible à la casse), borné. */
    fun upsert(presets: List<EqUserPreset>, preset: EqUserPreset): List<EqUserPreset> {
        val p = preset.sanitized
        val rest = presets.filterNot { it.name.equals(p.name, ignoreCase = true) }
        return (rest + p).takeLast(MAX_PRESETS)
    }

    fun remove(presets: List<EqUserPreset>, name: String): List<EqUserPreset> =
        presets.filterNot { it.name.equals(name.trim(), ignoreCase = true) }
}

/** Plafond de boost volume : le boost existant (100–200 %) borné plus bas. */
fun sanitizeBoostCapPercent(cap: Int): Int = cap.coerceIn(100, 200)

fun cappedBoostPercent(requested: Int, capPercent: Int): Int =
    requested.coerceIn(100, sanitizeBoostCapPercent(capPercent))
