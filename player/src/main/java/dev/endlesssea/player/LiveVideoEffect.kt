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
    override fun toGlShaderProgram(context: Context, useHdr: Boolean) = object : BaseGlShaderProgram(useHdr, 1) {
        /**
         * §12-12 : sur certains pilotes (realme / Android 12) le shader complet
         * — 295 lignes, une trentaine d'uniformes — ne compile pas, et TOUS les
         * effets tombaient d'un coup (ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED).
         *
         * On tente donc le shader complet, puis on se rabat sur une version
         * minimale (couleur seule) qui compile partout. L'utilisateur garde
         * luminosite, contraste, saturation, teinte et gamma au lieu de tout
         * perdre. Le message d'erreur reel du pilote est journalise : sans lui,
         * le diagnostic ne disait que « refuses par l'appareil ».
         */
        private var basicOnly = false
        private val program = try {
            GlProgram(context, "shaders/vertex_es2.glsl", "shaders/live_video_es2.glsl")
        } catch (e: Throwable) {
            dev.endlesssea.core.diag.EsLog.e(
                "Player", "LiveVideoEffect", "shader complet refuse",
                (e.message ?: e.javaClass.simpleName).take(400), recoverable = true,
            )
            basicOnly = true
            GlProgram(context, "shaders/vertex_es2.glsl", "shaders/live_video_basic_es2.glsl")
        }
        private var width = 1
        private var height = 1
        private var outWidth = 1
        private var outHeight = 1
        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            width = inputWidth.coerceAtLeast(1); height = inputHeight.coerceAtLeast(1)
            // Le shader de repli ne sait pas agrandir : on garde la taille source.
            val target = if (basicOnly) 0 else settings.get().targetHeight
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
                if (basicOnly) {
                    // Le shader de repli ne declare que ces six uniformes.
                    program.setFloatUniform("uBrightness", s.brightness)
                    program.setFloatUniform("uSaturation", s.saturation)
                    program.setFloatUniform("uHue", s.hue * .017453292f)
                    program.setFloatUniform("uContrast", s.contrast)
                    program.setFloatUniform("uGamma", s.gamma)
                    program.setFloatUniform("uTemperature", s.temperature)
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
