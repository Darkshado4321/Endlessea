package dev.endlesssea.player.shaders

import android.opengl.GLES20
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi

/**
 * Exécute un [MpvShaderPlan.Plan]: plusieurs passes OpenGL enchaînées, avec
 * leurs textures intermédiaires.
 *
 * ## Pourquoi un exécuteur à nous
 *
 * Media3 sait déjà enchaîner des effets, et chaque `GlEffect` possède sa
 * propre cible de rendu. On pourrait donc croire qu'il suffit d'émettre un
 * effet par passe. C'est faux, et la raison tient en un mot : `BIND`.
 *
 * La chaîne de Media3 est **linéaire** — chaque étape reçoit exactement la
 * sortie de la précédente. Or une passe mpv peut relire une texture
 * sauvegardée trois passes plus tôt :
 *
 * ```
 * //!BIND HOOKED
 * //!BIND LINELUMA     <- écrite par la première passe
 * //!BIND GRAD         <- écrite par la deuxième
 * ```
 *
 * Anime4K fait exactement cela : la passe d'agrandissement relit à la fois
 * l'image d'origine et la carte de contours calculée au début. Une chaîne
 * linéaire ne peut pas l'exprimer. Il faut conserver les résultats
 * intermédiaires et pouvoir les relier à n'importe quelle passe suivante —
 * d'où le registre de textures nommées de cette classe.
 *
 * ## Prudence volontaire
 *
 * Ce code ne peut pas être vérifié par la CI : il demande un vrai pilote
 * GPU. Il est donc écrit pour **échouer visiblement mais sans casse**:
 * toute erreur de compilation ou de complétude de framebuffer désactive la
 * chaîne entière et laisse l'image passer intacte, plutôt que d'afficher un
 * écran noir. La raison de l'échec est conservée dans [lastError] pour que
 * l'interface puisse le dire au lieu de laisser croire à un réglage sans
 * effet — le défaut déjà rencontré avec les paliers de `LiveVideoEffect`.
 */
@UnstableApi
class MpvShaderRuntime {

    /**
     * Sommets d'un quadrilatère plein écran, et coordonnées de texture.
     *
     * L'axe Y des coordonnées n'est pas inversé : les textures
     * intermédiaires sont écrites et relues par ce même code, donc dans la
     * même convention. Inverser ici retournerait l'image à chaque passe, et
     * un nombre pair de passes masquerait le défaut — le pire des cas,
     * puisqu'il n'apparaîtrait qu'avec certains shaders.
     */
    private val vertexSource = """
        attribute vec4 a_position;
        attribute vec2 a_texcoord;
        varying vec2 v_texCoord;
        void main() {
            gl_Position = a_position;
            v_texCoord = a_texcoord;
        }
    """.trimIndent()

    private class Target(val texture: Int, val fbo: Int, val width: Int, val height: Int)

    private val programs = mutableListOf<GlProgram?>()
    private val targets = mutableListOf<Target>()
    /** Textures nommées disponibles aux passes suivantes. */
    private val named = mutableMapOf<String, Target>()
    private var plan: MpvShaderPlan.Plan? = null
    private var failed = false

    var lastError: String? = null
        private set

    /** Nombre de passes réellement compilées et prêtes. */
    val passCount: Int get() = if (failed) 0 else programs.count { it != null }

    /**
     * Compile le plan. À appeler sur le fil GL.
     *
     * @return true si toutes les passes sont prêtes.
     */
    fun prepare(newPlan: MpvShaderPlan.Plan): Boolean {
        release()
        plan = newPlan
        failed = false
        lastError = null
        if (newPlan.isEmpty) return false

        for (pass in newPlan.passes) {
            val program = try {
                GlProgram(vertexSource, pass.fragmentSource)
            } catch (t: Throwable) {
                // Un pilote qui refuse une passe refusera probablement le
                // reste de la chaîne, et une chaîne amputée d'une passe ne
                // donne pas « un peu moins d'effet » : elle donne un rendu
                // faux, car les passes suivantes lisent une texture qui
                // n'a jamais été écrite. Tout ou rien est ici le seul
                // comportement honnête.
                fail("passe « ${pass.desc} » refusée par le pilote : ${(t.message ?: t.javaClass.simpleName).take(300)}")
                return false
            }
            programs += program
            val target = createTarget(pass.size.width, pass.size.height)
            if (target == null) {
                fail("impossible d'allouer la cible ${pass.size.width}x${pass.size.height} pour « ${pass.desc} »")
                return false
            }
            targets += target
        }
        return true
    }

    private fun fail(reason: String) {
        lastError = reason
        failed = true
        dev.endlesssea.core.diag.EsLog.e(
            "Player", "MpvShaderRuntime", "chaine de shaders desactivee", reason, recoverable = true,
        )
        release()
    }

    private fun createTarget(width: Int, height: Int): Target? {
        if (width !in 1..MpvShaderPlan.MAX_DIMENSION ||
            height !in 1..MpvShaderPlan.MAX_DIMENSION
        ) return null
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        if (tex[0] == 0) return null
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
        )
        // Filtrage linéaire et bords bloqués : un shader qui échantillonne
        // hors cadre doit lire le pixel du bord, pas reboucler de l'autre
        // côté de l'image. Avec GL_REPEAT, une passe de netteté ferait
        // baver le bord droit sur le bord gauche.
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        val fbo = IntArray(1)
        GLES20.glGenFramebuffers(1, fbo, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, tex[0], 0,
        )
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            GLES20.glDeleteTextures(1, tex, 0)
            GLES20.glDeleteFramebuffers(1, fbo, 0)
            return null
        }
        return Target(tex[0], fbo[0], width, height)
    }

    /**
     * Rend la chaîne.
     *
     * La dernière passe écrit dans le framebuffer **déjà lié par
     * l'appelant**: c'est Media3 qui possède la cible finale, et la lui
     * reprendre ferait disparaître l'image. Les passes intermédiaires
     * écrivent dans les cibles internes.
     *
     * @param inputTexId texture d'entrée (l'image décodée).
     * @param outWidth largeur de la cible finale.
     * @param outHeight hauteur de la cible finale.
     * @return false si la chaîne est inactive ; l'appelant doit alors
     *   dessiner lui-même, sans quoi l'écran resterait vide.
     */
    fun draw(inputTexId: Int, inputWidth: Int, inputHeight: Int, outWidth: Int, outHeight: Int): Boolean {
        val p = plan ?: return false
        if (failed || p.isEmpty || programs.size != p.passes.size) return false
        // Dimensions nulles/négatives : les uniformes 1/w deviendraient
        // infinis et le viewport invalide. Repli passthrough de l'appelant.
        if (inputTexId == 0 || inputWidth <= 0 || inputHeight <= 0 ||
            outWidth <= 0 || outHeight <= 0
        ) return false

        val previousFbo = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, previousFbo, 0)

        named.clear()
        var currentTex = inputTexId
        var currentW = inputWidth
        var currentH = inputHeight

        try {
            for ((index, pass) in p.passes.withIndex()) {
                val program = programs[index] ?: return false
                val last = index == p.passes.lastIndex
                val target = targets[index]

                if (last) {
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, previousFbo[0])
                    GLES20.glViewport(0, 0, outWidth, outHeight)
                } else {
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target.fbo)
                    GLES20.glViewport(0, 0, target.width, target.height)
                }

                program.use()
                for ((unit, bind) in pass.binds.withIndex()) {
                    val source = if (bind == "HOOKED") null else named[bind]
                    val texId = source?.texture ?: currentTex
                    val w = source?.width ?: currentW
                    val h = source?.height ?: currentH
                    program.setSamplerTexIdUniform("${bind}_raw", texId, unit)
                    program.setFloatsUniform("${bind}_size_u", floatArrayOf(w.toFloat(), h.toFloat()))
                    program.setFloatsUniform("${bind}_pt_u", floatArrayOf(1f / w, 1f / h))
                }
                program.setBufferAttribute("a_position", FULLSCREEN_POSITIONS, 4)
                program.setBufferAttribute("a_texcoord", FULLSCREEN_TEXCOORDS, 2)
                program.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()

                if (!last) {
                    // Publication : une passe sans SAVE remplace l'entrée
                    // courante, une passe avec SAVE s'ajoute au registre et
                    // laisse l'entrée inchangée. C'est la sémantique de mpv,
                    // et l'inverser ferait lire aux passes suivantes la
                    // mauvaise image sans aucune erreur visible.
                    if (pass.output == "HOOKED") {
                        currentTex = target.texture
                        currentW = target.width
                        currentH = target.height
                    } else {
                        named[pass.output] = target
                    }
                }
            }
        } catch (t: Throwable) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, previousFbo[0])
            fail("erreur de rendu : ${(t.message ?: t.javaClass.simpleName).take(300)}")
            return false
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, previousFbo[0])
        return true
    }

    fun release() {
        for (program in programs) {
            runCatching { program?.delete() }
        }
        programs.clear()
        for (t in targets) {
            runCatching {
                GLES20.glDeleteFramebuffers(1, intArrayOf(t.fbo), 0)
                GLES20.glDeleteTextures(1, intArrayOf(t.texture), 0)
            }
        }
        targets.clear()
        named.clear()
    }

    private companion object {
        /** Quadrilatère couvrant l'écran, en bande de triangles. */
        val FULLSCREEN_POSITIONS = floatArrayOf(
            -1f, -1f, 0f, 1f,
            1f, -1f, 0f, 1f,
            -1f, 1f, 0f, 1f,
            1f, 1f, 0f, 1f,
        )
        val FULLSCREEN_TEXCOORDS = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f,
        )
    }
}
