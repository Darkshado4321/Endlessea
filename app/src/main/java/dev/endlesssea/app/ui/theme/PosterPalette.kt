package dev.endlesssea.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Tranche 14-J — couleur dynamique tirée de l'affiche / du fond d'écran
 * (backdrop) du titre consulté ou en cours de lecture.
 *
 * Reconstruction originale, en code propre : aucun code, asset, logo,
 * police ni texte d'une autre application. Le principe retenu est celui
 * qu'on retrouve dans plusieurs lecteurs et fiches de référence (palette
 * adaptative depuis l'artwork), réécrit ici de zéro :
 *
 * 1. **Échantillonnage borné** ([sampleAndQuantize]) : au plus
 *    [MAX_SAMPLES] pixels lus, regroupés en au plus [MAX_COLORS]
 *    échantillons — jamais l'affiche pleine résolution.
 * 2. **Choix de la graine** ([CoverColorChoice.pick]) : une couleur
 *    franche plutôt que le gris dominant des fonds d'affiche.
 * 3. **Spécification pure** ([PosterPalette.fromSwatches] /
 *    [PosterPalette.fromSeed]) : accent, fond, surfaces, verre teinté,
 *    chips, barres et barre de progression dérivés de la graine, avec
 *    contraste WCAG vérifié par calcul ([contrastRatio]), repli `null`
 *    sans image exploitable (le thème de l'utilisateur reste en place),
 *    intensité 0..1 et désactivation franche.
 * 4. **Respect du thème utilisateur**: clair/sombre suivent le mode
 *    choisi ; en AMOLED le fond et la surface restent noir pur, seuls
 *    l'accent, les conteneurs (teinte faible), les chips et le verre
 *    sont teintés ; mouvement réduit = transition instantanée.
 *
 * Tout le calcul est en Kotlin pur (ARGB `Int`), testable en test
 * unitaire ordinaire. La partie Compose ([LocalPosterPalette],
 * [PosterPaletteProvider], [PosterPaletteScope]) ne fait que publier la
 * spécification et animer le passage d'une affiche à l'autre.
 */

/** Couleurs du thème utilisateur servant de base au mélange. */
data class PosterBaseColors(
    val primary: Int,
    val background: Int,
    val surface: Int,
    val surfaceContainer: Int,
    val onSurface: Int,
) {
    companion object {
        /** Base sombre par défaut (repli quand aucun schéma n'est connu). */
        val DARK = PosterBaseColors(
            primary = 0xFFB9C1FF.toInt(),
            background = 0xFF141B2D.toInt(),
            surface = 0xFF192238.toInt(),
            surfaceContainer = 0xFF1D2740.toInt(),
            onSurface = 0xFFF3F6FC.toInt(),
        )

        /** Base claire par défaut. */
        val LIGHT = PosterBaseColors(
            primary = 0xFF005C7A.toInt(),
            background = 0xFFF4F9FC.toInt(),
            surface = 0xFFFBFDFF.toInt(),
            surfaceContainer = 0xFFEDF3F8.toInt(),
            onSurface = 0xFF11151C.toInt(),
        )
    }
}

/**
 * Palette complète dérivée d'une affiche. Toutes les couleurs sont des
 * ARGB opaques ; [glassAlpha] est l'alpha à appliquer à [glassTint]
 * pour obtenir un verre teinté mais lisible sur vidéo claire comme
 * sombre (plancher de lisibilité, jamais un voile quasi transparent).
 */
data class PosterPaletteSpec(
    /** Graine retenue dans l'affiche. */
    val seed: Int,
    /** Accent principal (boutons pleins, liens, progression lue). */
    val accent: Int,
    /** Texte/icône sur [accent] — contraste ≥ 4,5 garanti par calcul. */
    val onAccent: Int,
    /** Conteneur d'accent (chip sélectionné doux, carte mise en avant). */
    val accentContainer: Int,
    val onAccentContainer: Int,
    /** Second accent (autre teinte de l'affiche ou dérivé à +40°). */
    val secondaryAccent: Int,
    /** Teinte de fond d'écran (noir pur en AMOLED). */
    val backgroundTint: Int,
    /** Teinte de surface (noir pur en AMOLED). */
    val surfaceTint: Int,
    /** Teinte de conteneur (faiblement teintée même en AMOLED). */
    val surfaceContainerTint: Int,
    /** Couleur du verre teinté, à poser avec [glassAlpha]. */
    val glassTint: Int,
    val glassAlpha: Float,
    /** Chip sélectionné / au repos. */
    val chipSelectedBg: Int,
    val chipSelectedFg: Int,
    val chipIdleBg: Int,
    val chipIdleFg: Int,
    /** Barres (haut/bas, dock) et contours teintés. */
    val barTint: Int,
    val outlineTint: Int,
    /** Barre de progression : partie lue et tampon. */
    val seekPlayed: Int,
    val seekBuffered: Int,
    /** Intensité effectivement appliquée (0..1, après sanitation). */
    val intensity: Float,
    val dark: Boolean,
    val amoled: Boolean,
) {
    val accentColor: Color get() = Color(accent)
    val onAccentColor: Color get() = Color(onAccent)
    val accentContainerColor: Color get() = Color(accentContainer)
    val onAccentContainerColor: Color get() = Color(onAccentContainer)
    val secondaryAccentColor: Color get() = Color(secondaryAccent)
    val backgroundTintColor: Color get() = Color(backgroundTint)
    val surfaceTintColor: Color get() = Color(surfaceTint)
    val surfaceContainerTintColor: Color get() = Color(surfaceContainerTint)

    /** Verre teinté prêt à poser (couleur + alpha plancher). */
    val glassColor: Color get() = Color(glassTint).copy(alpha = glassAlpha)
    val chipSelectedBgColor: Color get() = Color(chipSelectedBg)
    val chipSelectedFgColor: Color get() = Color(chipSelectedFg)
    val chipIdleBgColor: Color get() = Color(chipIdleBg)
    val chipIdleFgColor: Color get() = Color(chipIdleFg)
    val barTintColor: Color get() = Color(barTint)
    val outlineTintColor: Color get() = Color(outlineTint)
    val seekPlayedColor: Color get() = Color(seekPlayed)
    val seekBufferedColor: Color get() = Color(seekBuffered)
}

object PosterPalette {

    /** Pixels lus au maximum, quelle que soit la taille de l'image. */
    const val MAX_SAMPLES = 4096

    /** Échantillons conservés au maximum après quantification. */
    const val MAX_COLORS = 16

    /** Intensité par défaut : franche mais pas criarde. */
    const val DEFAULT_INTENSITY = 0.65f

    /** Plancher d'alpha du verre teinté (lisibilité sur vidéo claire). */
    const val GLASS_ALPHA_FLOOR = 0.72f

    /** Sanitation d'une intensité venue d'un réglage (NaN/infini = 0). */
    fun sanitizeIntensity(intensity: Float): Float =
        if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 0f

    /**
     * Échantillonne [pixels] (ARGB, [width]×[height]) de façon bornée et
     * regroupe les couleurs proches. Les pixels quasi transparents sont
     * ignorés : ils ne disent rien de l'affiche. Résultat trié par
     * population décroissante, au plus [maxColors] échantillons.
     */
    fun sampleAndQuantize(
        pixels: IntArray,
        width: Int,
        height: Int,
        maxSamples: Int = MAX_SAMPLES,
        maxColors: Int = MAX_COLORS,
    ): List<CoverColorChoice.Swatch> {
        if (pixels.isEmpty() || width <= 0 || height <= 0) return emptyList()
        val total = minOf(pixels.size.toLong(), width.toLong() * height.toLong())
        if (total <= 0L) return emptyList()
        val budget = maxSamples.coerceAtLeast(1)
        // Pas d'échantillonnage : on lit au plus `budget` pixels, répartis
        // sur toute l'image plutôt que concentrés en haut à gauche.
        val stride = maxOf(1L, (total + budget - 1L) / budget)
        // Regroupement 4 bits par canal (4096 seaux max) + moyennes réelles.
        val buckets = HashMap<Int, LongArray>()
        var index = 0L
        while (index < total) {
            val argb = pixels[index.toInt()]
            val alpha = (argb ushr 24) and 0xFF
            if (alpha >= 128) {
                val r = (argb shr 16) and 0xFF
                val g = (argb shr 8) and 0xFF
                val b = argb and 0xFF
                val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
                val acc = buckets.getOrPut(key) { LongArray(4) }
                acc[0] += r.toLong()
                acc[1] += g.toLong()
                acc[2] += b.toLong()
                acc[3] += 1L
            }
            index += stride
        }
        if (buckets.isEmpty()) return emptyList()
        return buckets.values
            .map { acc ->
                val n = acc[3].coerceAtLeast(1L)
                val r = (acc[0] / n).toInt()
                val g = (acc[1] / n).toInt()
                val b = (acc[2] / n).toInt()
                CoverColorChoice.Swatch(
                    argb = 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b,
                    population = n.toInt(),
                )
            }
            .sortedByDescending { it.population }
            .take(maxColors.coerceAtLeast(1))
    }

    /**
     * Palette depuis les échantillons d'une affiche, ou `null` si la
     * fonctionnalité est désactivée, l'intensité nulle, ou aucune couleur
     * exploitable (affiche grise, absente, illisible) : dans tous ces cas
     * le thème de l'utilisateur reste intégralement en place.
     */
    fun fromSwatches(
        swatches: List<CoverColorChoice.Swatch>,
        base: PosterBaseColors,
        dark: Boolean,
        amoled: Boolean = false,
        intensity: Float = DEFAULT_INTENSITY,
        enabled: Boolean = true,
    ): PosterPaletteSpec? {
        val seed = CoverColorChoice.pick(swatches) ?: return null
        return fromSeed(
            seedArgb = seed,
            base = base,
            dark = dark,
            amoled = amoled,
            intensity = intensity,
            enabled = enabled,
            secondarySeedArgb = secondarySeed(swatches, seed),
        )
    }

    /** Palette depuis une graine déjà choisie (mêmes replis que ci-dessus). */
    fun fromSeed(
        seedArgb: Int,
        base: PosterBaseColors,
        dark: Boolean,
        amoled: Boolean = false,
        intensity: Float = DEFAULT_INTENSITY,
        enabled: Boolean = true,
        secondarySeedArgb: Int? = null,
    ): PosterPaletteSpec? {
        val strength = sanitizeIntensity(intensity)
        if (!enabled || strength <= 0.001f) return null
        val seed = CoverColorChoice.opaque(seedArgb)
        val (hue, sat, _) = CoverColorChoice.toHsl(seed)
        // Une graine quasi grise ne fait pas une palette : repli honnête.
        if (sat < 0.12f) return null
        val vividSat = sat.coerceIn(0.35f, 0.92f)

        // Fonds et surfaces : teinte de l'affiche, clarté du thème.
        val backgroundTint = when {
            amoled -> 0xFF000000.toInt()
            dark -> blend(base.background, hslToArgb(hue, vividSat * 0.45f, 0.07f), strength * 0.9f)
            else -> blend(base.background, hslToArgb(hue, vividSat * 0.5f, 0.94f), strength * 0.85f)
        }
        val surfaceTint = when {
            amoled -> 0xFF000000.toInt()
            dark -> blend(base.surface, hslToArgb(hue, vividSat * 0.42f, 0.11f), strength * 0.85f)
            else -> blend(base.surface, hslToArgb(hue, vividSat * 0.45f, 0.97f), strength * 0.8f)
        }
        val surfaceContainerTint = when {
            // AMOLED : conteneurs à peine teintés, le noir reste dominant.
            amoled -> blend(0xFF000000.toInt(), hslToArgb(hue, vividSat * 0.5f, 0.10f), strength * 0.35f)
            dark -> blend(base.surfaceContainer, hslToArgb(hue, vividSat * 0.45f, 0.14f), strength * 0.85f)
            else -> blend(base.surfaceContainer, hslToArgb(hue, vividSat * 0.5f, 0.92f), strength * 0.8f)
        }

        // Accent : clarté cible selon le thème, mélangé à l'accent de
        // l'utilisateur selon l'intensité (à faible intensité on reste
        // proche de son choix, à 1 l'affiche règne).
        val accentTarget = hslToArgb(hue, vividSat, if (dark) 0.68f else 0.38f)
        var accent = blend(base.primary, accentTarget, 0.35f + 0.65f * strength)
        // Lisible comme texte sur fond et surface (WCAG AA, 4,5).
        accent = readableColor(accent, listOf(backgroundTint, surfaceTint), 4.5)
        val onAccent = bestForegroundOn(accent)

        val accentContainer = blend(
            surfaceContainerTint,
            accent,
            if (dark) 0.30f * strength + 0.08f else 0.22f * strength + 0.06f,
        )
        val onAccentContainer = readableColor(
            if (dark) hslToArgb(hue, vividSat * 0.7f, 0.88f) else hslToArgb(hue, vividSat * 0.8f, 0.20f),
            listOf(accentContainer),
            4.5,
        )

        val secondaryHue = secondarySeedArgb
            ?.let { CoverColorChoice.toHsl(CoverColorChoice.opaque(it)).first }
            ?: ((hue + 40f) % 360f)
        var secondary = hslToArgb(secondaryHue, vividSat * 0.85f, if (dark) 0.70f else 0.40f)
        secondary = readableColor(secondary, listOf(backgroundTint, surfaceTint), 4.5)

        // Verre teinté : base sombre (ou claire) teintée, alpha plancher
        // pour rester lisible sur une vidéo claire comme sombre.
        val glassTint = if (dark) {
            hslToArgb(hue, vividSat * 0.40f, 0.09f)
        } else {
            hslToArgb(hue, vividSat * 0.35f, 0.96f)
        }
        val glassAlpha = (GLASS_ALPHA_FLOOR + 0.18f * strength).coerceIn(GLASS_ALPHA_FLOOR, 0.92f)

        val chipIdleBg = glassTint
        val chipIdleFg = readableColor(
            if (dark) 0xFFFFFFFF.toInt() else 0xFF11151C.toInt(),
            listOf(chipIdleBg),
            4.5,
        )

        return PosterPaletteSpec(
            seed = seed,
            accent = accent,
            onAccent = onAccent,
            accentContainer = accentContainer,
            onAccentContainer = onAccentContainer,
            secondaryAccent = secondary,
            backgroundTint = backgroundTint,
            surfaceTint = surfaceTint,
            surfaceContainerTint = surfaceContainerTint,
            glassTint = glassTint,
            glassAlpha = glassAlpha,
            chipSelectedBg = accent,
            chipSelectedFg = onAccent,
            chipIdleBg = chipIdleBg,
            chipIdleFg = chipIdleFg,
            barTint = backgroundTint,
            outlineTint = blend(accent, backgroundTint, 0.45f),
            seekPlayed = accent,
            seekBuffered = blend(accent, if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt(), 0.45f),
            intensity = strength,
            dark = dark,
            amoled = amoled,
        )
    }

    /**
     * Seconde teinte de l'affiche : meilleur échantillon dont la teinte
     * s'écarte d'au moins 35° de la graine, sinon `null` (dérivé +40°).
     */
    fun secondarySeed(swatches: List<CoverColorChoice.Swatch>, seedArgb: Int): Int? {
        val seedHue = CoverColorChoice.toHsl(CoverColorChoice.opaque(seedArgb)).first
        val usable = swatches.filter { it.population > 0 }
        if (usable.isEmpty()) return null
        val maxPop = usable.maxOf { it.population }.toFloat()
        return usable
            .filter { hueDistance(CoverColorChoice.toHsl(it.argb).first, seedHue) >= 35f }
            .maxByOrNull { CoverColorChoice.score(it, maxPop) }
            ?.takeIf { CoverColorChoice.score(it, maxPop) > 0f }
            ?.argb
            ?.let(CoverColorChoice::opaque)
    }

    /** Distance angulaire entre deux teintes (0..180). */
    fun hueDistance(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    /** Mélange linéaire de deux ARGB opaques, [t] = part de [to]. */
    fun blend(from: Int, to: Int, t: Float): Int {
        val f = if (t.isFinite()) t.coerceIn(0f, 1f) else 0f
        fun channel(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return (a + (b - a) * f).roundToInt().coerceIn(0, 255)
        }
        return 0xFF000000.toInt() or
            (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** HSL (teinte 0..360, saturation/clarté 0..1) vers ARGB opaque. */
    fun hslToArgb(hue: Float, saturation: Float, lightness: Float): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun channel(v: Float): Int = ((v + m) * 255f).roundToInt().coerceIn(0, 255)
        return 0xFF000000.toInt() or
            (channel(r1) shl 16) or (channel(g1) shl 8) or channel(b1)
    }

    /**
     * Noir pur ou blanc, celui qui contraste le plus sur [background].
     * §tranche15-C : noir pur (pas quasi-noir) — le meilleur des deux
     * atteint toujours au moins √21 ≈ 4,58:1 (WCAG AA garanti), ce que
     * 0xFF0B0D12 ne garantissait pas sur certains accents moyens.
     */
    fun bestForegroundOn(background: Int): Int {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        return if (contrastRatio(white, background) >= contrastRatio(black, background)) {
            white
        } else {
            black
        }
    }
}

/**
 * Cache borné des échantillons par URL d'affiche : revisiter une fiche
 * ou relancer le même titre ne redécode pas l'image. LRU strict
 * ([maxEntries] entrées), sûr entre fils d'exécution.
 */
class PosterPaletteCache(private val maxEntries: Int = 48) {

    private val entries = object : LinkedHashMap<String, List<CoverColorChoice.Swatch>>(
        16, 0.75f, true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, List<CoverColorChoice.Swatch>>,
        ): Boolean = size > maxEntries.coerceAtLeast(1)
    }

    @Synchronized
    fun get(key: String): List<CoverColorChoice.Swatch>? = entries[key]

    @Synchronized
    fun put(key: String, swatches: List<CoverColorChoice.Swatch>) {
        if (key.isNotBlank()) entries[key] = swatches
    }

    @Synchronized
    fun clear() = entries.clear()

    @Synchronized
    fun size(): Int = entries.size
}

/** Palette d'affiche courante, ou `null` = thème utilisateur seul. */
val LocalPosterPalette = compositionLocalOf<PosterPaletteSpec?> { null }

/**
 * Publie [spec] dans [LocalPosterPalette] avec transition douce d'une
 * affiche à l'autre. Mouvement réduit ([animationsEnabled] faux) =
 * bascule instantanée. `null` publie `null`: repli thème utilisateur.
 */
@Composable
fun PosterPaletteProvider(
    spec: PosterPaletteSpec?,
    animationsEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val animated = if (spec == null) {
        null
    } else {
        val animationSpec: androidx.compose.animation.core.AnimationSpec<Color> =
            if (animationsEnabled) tween(durationMillis = 450) else snap()
        val accent by animateColorAsState(spec.accentColor, animationSpec, label = "posterAccent")
        val background by animateColorAsState(
            spec.backgroundTintColor, animationSpec, label = "posterBackground",
        )
        val glass by animateColorAsState(
            Color(spec.glassTint), animationSpec, label = "posterGlass",
        )
        val container by animateColorAsState(
            spec.accentContainerColor, animationSpec, label = "posterContainer",
        )
        spec.copy(
            accent = accent.toArgb(),
            chipSelectedBg = accent.toArgb(),
            seekPlayed = accent.toArgb(),
            backgroundTint = background.toArgb(),
            barTint = background.toArgb(),
            glassTint = glass.toArgb(),
            chipIdleBg = glass.toArgb(),
            accentContainer = container.toArgb(),
        )
    }
    CompositionLocalProvider(LocalPosterPalette provides animated, content = content)
}

/**
 * Extrait (hors fil UI, via [CoverThemeController.extractSwatches]) et
 * mémorise la palette de [imageUrl]. Rend `null` tant que l'extraction
 * n'a pas abouti, si désactivé, ou sans couleur exploitable.
 */
@Composable
fun rememberPosterPalette(
    imageUrl: String?,
    enabled: Boolean,
    intensity: Float,
    dark: Boolean,
    amoled: Boolean,
    base: PosterBaseColors,
): PosterPaletteSpec? {
    val context = LocalContext.current
    var swatches by remember(imageUrl, enabled) {
        mutableStateOf<List<CoverColorChoice.Swatch>>(emptyList())
    }
    LaunchedEffect(imageUrl, enabled) {
        swatches = if (!enabled || imageUrl.isNullOrBlank()) {
            emptyList()
        } else {
            CoverThemeController.extractSwatches(context, imageUrl)
        }
    }
    return remember(swatches, intensity, dark, amoled, base, enabled) {
        PosterPalette.fromSwatches(swatches, base, dark, amoled, intensity, enabled)
    }
}

/**
 * Hook prêt à brancher sur un écran fiche (ou tout écran affichant une
 * affiche) — point d'entrée documenté pour le coordinateur :
 *
 * ```
 * PosterPaletteScope(
 *     ownerId = "details:$mediaId",
 *     imageUrl = backdropUrl ?: posterUrl,
 *     enabled = followCoverTheme,
 *     intensity = posterColorIntensity, // 0..1, 0 = désactivé
 *     dark = darkTheme,
 *     amoled = amoledTheme,
 *) { /* contenu de la fiche : LocalPosterPalette.current est prêt */ }
 * ```
 *
 * Effets : extrait la palette hors fil UI (cache borné), la publie dans
 * [LocalPosterPalette] avec transition douce, et déclare la graine au
 * thème global ([CoverThemeController]) pour que fond/accent/barres de
 * toute l'app suivent. Ne pas combiner avec
 * [CoverThemeController.FollowCover] pour le même [ownerId]: ce hook le
 * remplace. Sans [imageUrl], hérite de la palette déjà déclarée par
 * l'écran précédent (cas du lecteur lancé depuis une fiche) sans la
 * retirer en sortie.
 */
@Composable
fun PosterPaletteScope(
    ownerId: String,
    imageUrl: String?,
    enabled: Boolean,
    intensity: Float = PosterPalette.DEFAULT_INTENSITY,
    dark: Boolean = true,
    amoled: Boolean = false,
    animationsEnabled: Boolean = true,
    base: PosterBaseColors? = null,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val effectiveBase = base ?: remember(scheme, dark) {
        PosterBaseColors(
            primary = scheme.primary.toArgb(),
            background = scheme.background.toArgb(),
            surface = scheme.surface.toArgb(),
            surfaceContainer = scheme.surfaceContainer.toArgb(),
            onSurface = scheme.onSurface.toArgb(),
        )
    }
    val context = LocalContext.current
    var swatches by remember(ownerId, imageUrl, enabled) {
        mutableStateOf<List<CoverColorChoice.Swatch>>(emptyList())
    }
    val declares = enabled && !imageUrl.isNullOrBlank()
    LaunchedEffect(ownerId, imageUrl, enabled) {
        if (!declares) {
            swatches = emptyList()
            return@LaunchedEffect
        }
        val extracted = CoverThemeController.extractSwatches(context, imageUrl!!)
        swatches = extracted
        CoverThemeController.push(
            ownerId,
            CoverColorChoice.pick(extracted)?.let(CoverColorChoice::opaque),
            extracted,
        )
    }
    DisposableEffect(ownerId, declares) {
        onDispose { if (declares) CoverThemeController.pop(ownerId) }
    }
    val spec = if (declares) {
        remember(swatches, intensity, dark, amoled, effectiveBase) {
            PosterPalette.fromSwatches(swatches, effectiveBase, dark, amoled, intensity, enabled = true)
        }
    } else if (enabled) {
        // Héritage : palette de l'écran précédent (fiche -> lecteur).
        val inheritedSeed = CoverThemeController.appliedArgb
        val inheritedSwatches = CoverThemeController.appliedSwatches
        remember(inheritedSeed, inheritedSwatches, intensity, dark, amoled, effectiveBase) {
            when {
                inheritedSwatches.isNotEmpty() -> PosterPalette.fromSwatches(
                    inheritedSwatches, effectiveBase, dark, amoled, intensity, enabled = true,
                )
                inheritedSeed != null -> PosterPalette.fromSeed(
                    inheritedSeed, effectiveBase, dark, amoled, intensity, enabled = true,
                )
                else -> null
            }
        }
    } else {
        null
    }
    PosterPaletteProvider(spec, animationsEnabled, content)
}
