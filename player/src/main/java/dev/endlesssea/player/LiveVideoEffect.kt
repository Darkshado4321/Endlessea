package dev.endlesssea.player

import android.content.Context
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import java.util.concurrent.atomic.AtomicReference

/** One permanent shader. The GL thread reads the newest settings once per frame. */
@UnstableApi
class LiveVideoEffect : GlEffect {
    private val settings = AtomicReference(LiveVideoSettings())
    fun update(next: LiveVideoSettings): Boolean {
        val bounded = next.bounded()
        return settings.getAndSet(bounded) != bounded
    }

    /**
     * Palier de shader reellement obtenu sur cet appareil.
     *
     * §effets-invisibles : auparavant, quand le pilote refusait le shader
     * complet, on se rabattait SILENCIEUSEMENT sur un repli qui ne sait pas
     * agrandir. L'agrandissement et les modes image ne faisaient donc plus
     * rien, sans qu'aucun message ne le dise — l'erreur ne partait que dans
     * le journal. Le palier est desormais lisible par l'interface, qui peut
     * enfin prevenir au lieu de laisser croire a un reglage sans effet.
     */
    enum class Tier {
        /** Tous les effets : agrandissement, lissage, modes anime, HDR, bloom. */
        FULL,

        /** Agrandissement, nettete et couleur. Le reste est indisponible. */
        MID,

        /** Couleur seule. Pas d'agrandissement. */
        BASIC,
    }

    companion object {
        private val activeTier = AtomicReference(Tier.FULL)

        /** Palier en service, pour l'ecran Diagnostics et le panneau d'effets. */
        fun currentTier(): Tier = activeTier.get()

        /** Dernier refus du pilote, tel qu'il l'a formule. */
        private val lastDriverError = AtomicReference<String?>(null)
        fun lastShaderError(): String? = lastDriverError.get()
    }

    override fun toGlShaderProgram(context: Context, useHdr: Boolean) = object : BaseGlShaderProgram(useHdr, 1) {
        private var tier = Tier.FULL

        /**
         * On descend palier par palier au lieu de tomber d'un coup sur la
         * couleur seule : un pilote qui refuse les 308 lignes du shader
         * complet accepte tres souvent la version intermediaire, et
         * l'agrandissement — ce que l'utilisateur voit le plus — survit.
         */
        private val program = run {
            fun attempt(tried: Tier, asset: String): GlProgram? = try {
                GlProgram(context, "shaders/vertex_es2.glsl", asset)
            } catch (e: Throwable) {
                val msg = (e.message ?: e.javaClass.simpleName).take(400)
                lastDriverError.set(msg)
                dev.endlesssea.core.diag.EsLog.e(
                    "Player", "LiveVideoEffect", "shader refuse (${tried.name})",
                    msg, recoverable = true,
                )
                null
            }

            var p = attempt(Tier.FULL, "shaders/live_video_es2.glsl")
            if (p == null) {
                tier = Tier.MID
                p = attempt(Tier.MID, "shaders/live_video_mid_es2.glsl")
            }
            if (p == null) {
                tier = Tier.BASIC
                p = GlProgram(context, "shaders/vertex_es2.glsl", "shaders/live_video_basic_es2.glsl")
            }
            if (tier == Tier.FULL) lastDriverError.set(null)
            activeTier.set(tier)
            p
        }

        private var width = 1
        private var height = 1
        private var outWidth = 1
        private var outHeight = 1
        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            width = inputWidth.coerceAtLeast(1); height = inputHeight.coerceAtLeast(1)
            // Seul le repli « couleur seule » ne sait pas agrandir.
            val target = if (tier == Tier.BASIC) 0 else settings.get().targetHeight
            val out = upscaledOutputSize(width, height, target)
            outWidth = out.width; outHeight = out.height
            return Size(outWidth, outHeight)
        }
        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val s = settings.get()
                val scaleRatio = (outHeight.toFloat() / height.toFloat()).coerceAtLeast(1f)
                program.use()
                program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                if (tier != Tier.FULL) {
                    // Paliers de repli : couleur dans les deux cas, plus
                    // l'agrandissement et la nettete au palier intermediaire.
                    program.setFloatUniform("uBrightness", s.brightness)
                    program.setFloatUniform("uSaturation", s.saturation)
                    program.setFloatUniform("uHue", s.hue * .017453292f)
                    program.setFloatUniform("uContrast", s.contrast)
                    program.setFloatUniform("uGamma", s.gamma)
                    program.setFloatUniform("uTemperature", s.temperature)
                    if (tier == Tier.MID) {
                        program.setFloatUniform("uTexelW", 1f / width)
                        program.setFloatUniform("uTexelH", 1f / height)
                        program.setFloatUniform("uScaleRatio", scaleRatio)
                        program.setFloatUniform("uSharpness", s.sharpness)
                    }
                    program.setBufferAttribute(
                        "aFramePosition",
                        GlUtil.getNormalizedCoordinateBounds(),
                        GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
                    )
                    program.bindAttributesAndUniforms()
                    android.opengl.GLES20.glDrawArrays(android.opengl.GLES20.GL_TRIANGLE_STRIP, 0, 4)
                    GlUtil.checkGlError()
                    return
                }
                program.setFloatUniform("uTexelW", 1f / width)
                program.setFloatUniform("uTexelH", 1f / height)
                program.setFloatUniform("uInputW", width.toFloat())
                program.setFloatUniform("uInputH", height.toFloat())
                program.setFloatUniform("uOutputW", outWidth.toFloat())
                program.setFloatUniform("uOutputH", outHeight.toFloat())
                program.setFloatUniform("uScaleRatio", scaleRatio)
                program.setFloatUniform("uBrightness", s.brightness)
                program.setFloatUniform("uSaturation", s.saturation)
                program.setFloatUniform("uHue", s.hue * .017453292f)
                program.setFloatUniform("uContrast", s.contrast)
                program.setFloatUniform("uGamma", s.gamma)
                program.setFloatUniform("uTemperature", s.temperature)
                program.setFloatUniform("uSharpness", s.sharpness)
                program.setFloatUniform("uDebandStrength", when (s.debandMode) { 2 -> 1.0f; 1 -> 0.5f; else -> 0f })
                program.setFloatUniform("uDebandThreshold", s.debandThreshold)
                program.setFloatUniform("uDebandGrain", s.debandGrain)
                program.setFloatUniform("uHdrToneMapMode", s.hdrToneMapMode.toFloat())
                program.setFloatUniform("uHdrBoost", s.hdrBoost)
                program.setFloatUniform("uAstraShadowWeight", s.astraShadowWeight)
                program.setFloatUniform("uAstraExposure", s.astraExposure)
                program.setFloatUniform("uGamutMode", s.gamutMode.toFloat())
                program.setFloatUniform("uAnime4kMode", s.anime4kMode.toFloat())
                program.setFloatUniform("uAnime4kStrength", s.anime4kStrength)
                program.setFloatUniform("uFxMode", s.fxMode.toFloat())
                program.setFloatUniform("uBloomStrength", s.bloomStrength)
                program.setFloatUniform("uScanlines", s.scanlines)
                program.setFloatUniform("uVignette", s.vignette)
                program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
                program.bindAttributesAndUniforms()
                android.opengl.GLES20.glDrawArrays(android.opengl.GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()
            } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e, presentationTimeUs) }
        }
        override fun release() {
            super.release()
            try { program.delete() } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
        }
    }
}
