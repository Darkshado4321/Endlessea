package dev.endlesssea.app.ui.theme

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * §3 — choix de la couleur retenue dans une affiche.
 *
 * L'extracteur de palette rend plusieurs échantillons ; prendre simplement le
 * plus répandu donne presque toujours un gris sombre, car les affiches sont
 * majoritairement composées de fonds neutres. Le résultat serait un thème
 * « boue » identique pour tous les films.
 *
 * On note donc chaque échantillon, en préférant une couleur **franche** et
 * **ni trop sombre ni trop claire** — une couleur quasi noire ou quasi
 * blanche ne fait pas un accent lisible — tout en tenant compte de sa
 * présence dans l'image.
 *
 * Tout est calculé en Kotlin pur, sans `android.graphics` : ces fonctions
 * restent ainsi testables en test unitaire ordinaire, sans Robolectric.
 */
object CoverColorChoice {

    /** Un échantillon rendu par l'extracteur. [population] = nombre de pixels. */
    data class Swatch(val argb: Int, val population: Int)

    /**
     * Retient la meilleure couleur, ou `null` si aucune n'est exploitable
     * (affiche entièrement grise, par exemple). Rendre `null` est un résultat
     * valable : mieux vaut garder le thème de l'utilisateur qu'imposer un
     * gris sale.
     */
    fun pick(swatches: List<Swatch>): Int? {
        val usable = swatches.filter { it.population > 0 }
        if (usable.isEmpty()) return null
        val maxPop = usable.maxOf { it.population }.toFloat()
        var best: Swatch? = null
        var bestScore = 0f
        for (s in usable) {
            val score = score(s, maxPop)
            if (score > bestScore) {
                bestScore = score
                best = s
            }
        }
        return best?.argb
    }

    /**
     * Note d'un échantillon, entre 0 et 1. Une note nulle signifie
     * « inutilisable », et non « peu intéressant » : un tel échantillon est
     * écarté même s'il est le seul.
     */
    fun score(swatch: Swatch, maxPopulation: Float): Float {
        val (h, s, l) = toHsl(swatch.argb)
        @Suppress("UNUSED_EXPRESSION") h
        // Une couleur trop desaturee n'est pas un accent, c'est un gris.
        if (s < MIN_SATURATION) return 0f
        // Trop sombre : indistinguable du fond. Trop claire : illisible sur
        // fond clair. Dans les deux cas l'accent disparait.
        if (l < MIN_LIGHTNESS || l > MAX_LIGHTNESS) return 0f
        // On vise une clarte mediane : plus on s'en ecarte, moins on note.
        val lightnessFit = 1f - (abs(l - IDEAL_LIGHTNESS) / 0.5f).coerceIn(0f, 1f)
        val presence = if (maxPopulation <= 0f) 0f else (swatch.population / maxPopulation).coerceIn(0f, 1f)
        return s * 0.5f + lightnessFit * 0.3f + presence * 0.2f
    }

    /** Teinte (0-360), saturation (0-1), clarté (0-1). */
    fun toHsl(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f
        if (delta == 0f) return Triple(0f, 0f, l)
        // Le denominateur s'annule sur le blanc et le noir purs, deja
        // ecartes ci-dessus par delta == 0.
        val s = delta / (1f - abs(2f * l - 1f))
        val h = when (maxC) {
            r -> 60f * (((g - b) / delta) % 6f)
            g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        return Triple(if (h < 0f) h + 360f else h, s.coerceIn(0f, 1f), l)
    }

    /**
     * Rend la couleur opaque. Un échantillon partiellement transparent
     * appliqué en accent donnerait une teinte délavée imprévisible.
     */
    fun opaque(argb: Int): Int = argb or 0xFF000000.toInt()

    private const val MIN_SATURATION = 0.20f
    private const val MIN_LIGHTNESS = 0.18f
    private const val MAX_LIGHTNESS = 0.82f
    private const val IDEAL_LIGHTNESS = 0.50f
}
