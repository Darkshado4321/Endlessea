package dev.endlesssea.player

/** Immutable frame snapshot; changes never replace the GL program or its output buffers. */
data class LiveVideoSettings(
    val brightness: Float = 0f, val saturation: Float = 0f, val hue: Float = 0f,
    val contrast: Float = 1f, val gamma: Float = 1f, val temperature: Float = 0f,
    val sharpness: Float = 0f,
    /** 0 = native. 720, 1080, 1440, or 2160 raises a smaller frame toward that height. */
    val targetHeight: Int = 0,
    val debandMode: Int = 0,
    val debandThreshold: Float = 48f,
    val debandGrain: Float = 32f,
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
    fun bounded() = copy(
        brightness = brightness.coerceIn(-1f, 1f),
        saturation = saturation.coerceIn(-1f, 1f),
        hue = hue.coerceIn(-180f, 180f),
        contrast = contrast.coerceIn(0f, 2f),
        gamma = gamma.coerceIn(.1f, 4f),
        temperature = temperature.coerceIn(-1f, 1f),
        sharpness = sharpness.coerceIn(0f, 2f),
        targetHeight = if (targetHeight in setOf(720, 1080, 1440, 2160)) targetHeight else 0,
        debandMode = debandMode.coerceIn(0, 2),
        debandThreshold = debandThreshold.coerceIn(0f, 200f),
        debandGrain = debandGrain.coerceIn(0f, 200f),
        hdrToneMapMode = hdrToneMapMode.coerceIn(0, 4),
        hdrBoost = hdrBoost.coerceIn(0f, 1f),
        astraShadowWeight = astraShadowWeight.coerceIn(0f, 1f),
        astraExposure = astraExposure.coerceIn(-4f, 4f),
        gamutMode = gamutMode.coerceIn(0, 3),
        anime4kMode = anime4kMode.coerceIn(0, 6),
        anime4kStrength = anime4kStrength.coerceIn(0f, 1.5f),
        fxMode = fxMode.coerceIn(0, 14),
        bloomStrength = bloomStrength.coerceIn(0f, 1f),
        scanlines = scanlines.coerceIn(0f, 1f),
        vignette = vignette.coerceIn(0f, 1f),
    )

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

data class VideoFrameBounds(val width: Float, val height: Float)

/** Source aspect ratio is independent from the processed/output surface dimensions.
 * Modes: 0 = fit, 1 = cover/crop, 2 = stretch, 3 = fit over a separate backdrop.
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
