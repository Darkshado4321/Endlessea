package dev.endlesssea.player

/** Immutable frame snapshot ; changes never replace the GL program or its output buffers. */
data class LiveVideoSettings(
    val brightness: Float = 0f, val saturation: Float = 0f, val hue: Float = 0f,
    val contrast: Float = 1f, val gamma: Float = 1f, val temperature: Float = 0f,
    val sharpness: Float = 0f,
    /** 0 = native. 720, 1080, 1440, or 2160 raises a smaller frame toward that height. */
    val targetHeight: Int = 0,
    val debandMode: Int = 0,
    val debandThreshold: Float = 48f,
    val debandGrain: Float = 8f,   // §grain : 32 se voyait a l'oeil nu
    /** Iterations demandees (0..16) : module la force du deband, voir LiveVideoEffect. */
    val debandIterations: Int = 1,
    /** Portee d'echantillonnage du deband (1..64, 16 = rayon historique). */
    val debandRange: Int = 16,
    val hdrToneMapMode: Int = 0,
    val hdrBoost: Float = 0f,
    val astraShadowWeight: Float = 0.4f,
    val astraExposure: Float = 0f,
    val gamutMode: Int = 0,
    val anime4kMode: Int = 0,
    val anime4kStrength: Float = 1f,
    val fxMode: Int = 0,
    val bloomStrength: Float = 0f,
    val scanlines: Float = 0f,
    val vignette: Float = 0f,
) {
    /**
     * Bornes + valeurs non finies remplacees par le neutre.
     * `Float.coerceIn` laisse passer NaN (toutes les comparaisons sont
     * fausses) : un NaN venu d'une preference corrompue partait en uniforme
     * et noircissait l'image sans message.
     */
    fun bounded() = copy(
        brightness = brightness.finiteOr(0f).coerceIn(-1f, 1f),
        saturation = saturation.finiteOr(0f).coerceIn(-1f, 1f),
        hue = hue.finiteOr(0f).coerceIn(-180f, 180f),
        contrast = contrast.finiteOr(1f).coerceIn(0f, 2f),
        gamma = gamma.finiteOr(1f).coerceIn(.1f, 4f),
        temperature = temperature.finiteOr(0f).coerceIn(-1f, 1f),
        sharpness = sharpness.finiteOr(0f).coerceIn(0f, 2f),
        targetHeight = if (targetHeight in setOf(720, 1080, 1440, 2160)) targetHeight else 0,
        debandMode = debandMode.coerceIn(0, 2),
        debandThreshold = debandThreshold.finiteOr(48f).coerceIn(0f, 200f),
        debandIterations = debandIterations.coerceIn(0, 16),
        debandRange = debandRange.coerceIn(1, 64),
        debandGrain = debandGrain.finiteOr(8f).coerceIn(0f, 200f),
        hdrToneMapMode = hdrToneMapMode.coerceIn(0, 4),
        hdrBoost = hdrBoost.finiteOr(0f).coerceIn(0f, 1f),
        astraShadowWeight = astraShadowWeight.finiteOr(0.4f).coerceIn(0f, 1f),
        astraExposure = astraExposure.finiteOr(0f).coerceIn(-4f, 4f),
        gamutMode = gamutMode.coerceIn(0, 3),
        anime4kMode = anime4kMode.coerceIn(0, 6),
        anime4kStrength = anime4kStrength.finiteOr(1f).coerceIn(0f, 1.5f),
        fxMode = fxMode.coerceIn(0, 14),
        bloomStrength = bloomStrength.finiteOr(0f).coerceIn(0f, 1f),
        scanlines = scanlines.finiteOr(0f).coerceIn(0f, 1f),
        vignette = vignette.finiteOr(0f).coerceIn(0f, 1f),
    )

    /**
     * Traitements reellement demandes par ces reglages, en clair.
     * Sert a afficher un etat verifiable (« Anime4K + deband actifs »)
     * plutot qu'un interrupteur coche dont on ignore s'il agit.
     */
    fun activeFeatures(): List<String> = buildList {
        if (targetHeight != 0) add("upscale ${targetHeight}p")
        if (anime4kMode != 0) add("Anime4K mode $anime4kMode")
        if (debandMode != 0) add("deband")
        if (hdrToneMapMode != 0) add("tone mapping HDR")
        if (hdrBoost > 0.001f) add("boost HDR")
        if (gamutMode != 0) add("gamut")
        if (fxMode != 0) add("post-FX $fxMode")
        if (sharpness > 0.001f) add("nettete")
        if (bloomStrength > 0.001f) add("bloom")
        if (scanlines > 0.001f) add("scanlines")
        if (vignette > 0.001f) add("vignette")
        if (kotlin.math.abs(brightness) > 0.001f || kotlin.math.abs(saturation) > 0.001f ||
            kotlin.math.abs(hue) > 0.01f || kotlin.math.abs(contrast - 1f) > 0.001f ||
            kotlin.math.abs(gamma - 1f) > 0.001f || kotlin.math.abs(temperature) > 0.001f
        ) add("couleur")
    }

    fun isIdentity(): Boolean =
        kotlin.math.abs(brightness) <= 0.001f &&
            kotlin.math.abs(saturation) <= 0.001f &&
            kotlin.math.abs(hue) <= 0.01f &&
            kotlin.math.abs(contrast - 1f) <= 0.001f &&
            kotlin.math.abs(gamma - 1f) <= 0.001f &&
            kotlin.math.abs(temperature) <= 0.001f &&
            sharpness <= 0.001f &&
            targetHeight == 0 &&
            debandMode == 0 &&
            hdrToneMapMode == 0 &&
            hdrBoost <= 0.001f &&
            gamutMode == 0 &&
            anime4kMode == 0 &&
            fxMode == 0 &&
            bloomStrength <= 0.001f &&
            scanlines <= 0.001f &&
            vignette <= 0.001f
}

/** Facteur de force du deband selon les iterations demandees (1 = historique). */
fun debandStrengthFactor(iterations: Int): Float {
    val i = iterations.coerceIn(0, 16)
    return if (i <= 1) 0.25f + 0.75f * i else (1f + 0.25f * (i - 1)).coerceAtMost(2f)
}

private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

data class VideoFrameBounds(val width: Float, val height: Float)

/** Source aspect ratio is independent from the processed/output surface dimensions.
 * Modes : 0 = fit, 1 = cover/crop, 2 = stretch, 3 = fit over a separate backdrop.
 */
fun videoFrameBounds(width: Float, height: Float, sourceAspect: Float, mode: Int): VideoFrameBounds {
    if (mode == 2 || width <= 0f || height <= 0f || !sourceAspect.isFinite() || sourceAspect <= 0f)
        return VideoFrameBounds(width, height)
    val fitWidth = if (width / height > sourceAspect) height * sourceAspect else width
    val fitHeight = fitWidth / sourceAspect
    val scale = if (mode == 1) maxOf(width / fitWidth, height / fitHeight) else 1f
    return VideoFrameBounds(fitWidth * scale, fitHeight * scale)
}

/** Pan only as far as an edge of the transformed picture, including pinch on top of the framing mode. */
fun videoPanLimits(width: Float, height: Float, sourceAspect: Float, mode: Int, zoom: Float): VideoFrameBounds {
    if (width <= 0f || height <= 0f) return VideoFrameBounds(0f, 0f)
    val aspect = sourceAspect.takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)
    val fit = videoFrameBounds(width, height, aspect, 0)
    val display = videoDisplayScale(width, height, aspect, mode)
    val pinch = zoom.takeIf { it.isFinite() }?.coerceIn(1f, 12f) ?: 1f
    val shownW = fit.width * display.scaleX * pinch
    val shownH = fit.height * display.scaleY * pinch
    return VideoFrameBounds(kotlin.math.abs(shownW - width) / 2f, kotlin.math.abs(shownH - height) / 2f)
}

data class VideoOutputSize(val width: Int, val height: Int)

/** Pure target-height upscaling math shared by LiveVideoEffect and unit tests. */
fun upscaledOutputSize(inputWidth: Int, inputHeight: Int, targetHeight: Int): VideoOutputSize {
    val w = inputWidth.coerceAtLeast(1)
    val h = inputHeight.coerceAtLeast(1)
    if (targetHeight !in setOf(720, 1080, 1440, 2160) || h >= targetHeight) {
        return VideoOutputSize(w, h)
    }
    val scale = targetHeight.toFloat() / h
    val maxW = (targetHeight * 16 / 9).coerceIn(1280, 3840)
    val outW = (w * scale).toInt().coerceIn(1, maxW)
    val outH = (h * (outW.toFloat() / w)).toInt().coerceIn(1, targetHeight)
    return VideoOutputSize(outW, outH)
}

// §player-cinema : prereglages d'image appliques en un tap (paquet Cinema v3.2).
// Additif : n'enleve rien aux fonctions de geometrie existantes.

enum class CinemaPicturePreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val settings: LiveVideoSettings,
) {
    ORIGINAL(
        id = "original",
        label = "Original",
        subtitle = "Aucun traitement GPU",
        settings = LiveVideoSettings(),
    ),
    CINEMA(
        id = "cinema",
        label = "Cinéma",
        subtitle = "Noirs profonds, ACES filmique & deband doux",
        settings = LiveVideoSettings(
            contrast = 1.08f,
            saturation = 0.06f,
            gamma = 0.98f,
            temperature = 0.04f,
            sharpness = 0.32f,
            debandMode = 1,
            debandThreshold = 52f,
            debandGrain = 24f,
            hdrToneMapMode = 2,
            hdrBoost = 0.08f,
            vignette = 0.14f,
        ),
    ),
    CINEMA_SHARP(
        id = "cinema_sharp",
        label = "Cinéma Net+",
        subtitle = "Détails fins RCAS & upscale 1080p sans halo",
        settings = LiveVideoSettings(
            contrast = 1.11f,
            saturation = 0.09f,
            gamma = 0.97f,
            sharpness = 0.72f,
            targetHeight = 1080,
            debandMode = 1,
            debandThreshold = 56f,
            debandGrain = 18f,
            hdrToneMapMode = 4,
            hdrBoost = 0.12f,
            astraShadowWeight = 0.38f,
            gamutMode = 1,
            vignette = 0.08f,
        ),
    ),
    ANIME(
        id = "anime",
        label = "Anime HD",
        subtitle = "Lignes nettes Anime4K, dégradés propres",
        settings = LiveVideoSettings(
            contrast = 1.06f,
            saturation = 0.14f,
            sharpness = 0.48f,
            targetHeight = 1080,
            debandMode = 2,
            debandThreshold = 68f,
            debandGrain = 16f,
            anime4kMode = 3,
            anime4kStrength = 0.85f,
            gamutMode = 1,
        ),
    ),
    VIVID(
        id = "vivid",
        label = "Éclatant",
        subtitle = "Couleurs riches & contraste dynamique",
        settings = LiveVideoSettings(
            contrast = 1.14f,
            saturation = 0.22f,
            sharpness = 0.45f,
            hdrToneMapMode = 1,
            hdrBoost = 0.18f,
            gamutMode = 2,
        ),
    ),
    NIGHT(
        id = "night",
        label = "Nuit",
        subtitle = "Tons chauds, éblouissement réduit",
        settings = LiveVideoSettings(
            brightness = -0.06f,
            contrast = 0.96f,
            gamma = 1.12f,
            temperature = 0.22f,
            saturation = -0.08f,
            sharpness = 0.20f,
            debandMode = 1,
        ),
    ),
    NATURAL(
        id = "natural",
        label = "Naturel",
        subtitle = "Netteté subtile, fidélité colorimétrique",
        settings = LiveVideoSettings(
            contrast = 1.03f,
            sharpness = 0.28f,
            debandMode = 1,
            debandThreshold = 42f,
            debandGrain = 12f,
        ),
    ),
}
