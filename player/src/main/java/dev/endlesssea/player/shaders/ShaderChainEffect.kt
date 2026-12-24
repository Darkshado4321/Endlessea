package dev.endlesssea.player.shaders

import android.content.Context
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import java.util.concurrent.atomic.AtomicReference

/**
 * Effet Media3 qui exécute une chaîne de shaders multi-passes.
 *
 * ## Pourquoi un effet séparé de `LiveVideoEffect`
 *
 * `LiveVideoEffect` fonctionne. Son gros shader applique couleur, netteté,
 * deband, tone mapping et HDR, et il a déjà sa mécanique de repli par
 * paliers quand un pilote refuse les 308 lignes. Y greffer le multi-passes
 * reviendrait à mêler deux systèmes de repli dans un seul fichier, et à
 * risquer de casser ce qui marche pour ajouter ce qui manque.
 *
 * Les deux effets sont donc chaînés par Media3 : la chaîne de shaders
 * d'abord — agrandissement et restauration travaillent mieux avant toute
 * correction colorimétrique — puis `LiveVideoEffect`.
 *
 * ## Le repli
 *
 * Si la chaîne ne peut pas s'exécuter, cet effet **ne disparaît pas**: il
 * recopie l'image telle quelle. Se retirer de la liste ferait rebâtir tout
 * le processeur d'images de Media3 en pleine lecture, ce qui est
 * exactement l'enchaînement qui provoquait les écrans noirs traités par
 * `dropVideoEffects`. Une recopie coûte un rendu plein écran ; une image
 * noire coûte la séance.
 */
@UnstableApi
class ShaderChainEffect(
    /** Sources des shaders, dans l'ordre d'exécution : (nom, code GLSL). */
    private val sources: List<Pair<String, String>>,
) : GlEffect {

    companion object {
        /** Dernier état connu, pour que les réglages puissent le dire. */
        private val state = AtomicReference(Status())

        fun status(): Status = state.get()

        /**
         * Cible pour les passes `WIDTH OUTPUT.w` (FSR).
         * Media3 ne donne pas la taille d'ecran a configure : on visait
         * donc la taille d'entree, et FSR « agrandissait » a x1. On vise
         * x2 plafonne 2160p, comme la passe Anime4K x2 livree.
         */
        fun outputTargetSize(inputWidth: Int, inputHeight: Int): Pair<Int, Int> {
            val w = inputWidth.coerceAtLeast(1)
            val h = inputHeight.coerceAtLeast(1)
            if (h >= 2160) return w to h
            val scale = minOf(2f, 2160f / h, 3840f / w)
            return (w * scale).toInt().coerceAtLeast(w) to (h * scale).toInt().coerceAtLeast(h)
        }

        /** Vrai si une passe dimensionne sa sortie sur OUTPUT. */
        fun usesOutputSize(programs: List<MpvUserShader.Program>): Boolean =
            programs.any { prog ->
                prog.passes.any { pass ->
                    pass.width?.contains("OUTPUT") == true ||
                        pass.height?.contains("OUTPUT") == true
                }
            }

        /** Quadrilatere plein ecran du repli, meme convention que le runtime. */
        private val QUAD_POSITIONS = floatArrayOf(
            -1f, -1f, 0f, 1f,
            1f, -1f, 0f, 1f,
            -1f, 1f, 0f, 1f,
            1f, 1f, 0f, 1f,
        )
        private val QUAD_TEXCOORDS = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f,
        )

        /**
         * Ce que l'utilisateur doit pouvoir lire dans les réglages.
         *
         * Le défaut déjà rencontré avec les paliers de `LiveVideoEffect`
         * était de se rabattre en silence : l'utilisateur voyait un réglage
         * coché sans effet et n'avait aucun moyen de savoir pourquoi. Tout
         * ce qui suit existe pour que l'interface puisse répondre.
         */
        data class Status(
            val requestedPasses: Int = 0,
            val activePasses: Int = 0,
            val error: String? = null,
            val warnings: List<String> = emptyList(),
            /** Vrai entre configure et release : distingue « actif » de « derniere lecture ». */
            val running: Boolean = false,
            val outputWidth: Int = 0,
            val outputHeight: Int = 0,
        ) {
            val active: Boolean get() = running && activePasses > 0
            /** Vrai quand on a demandé quelque chose qui ne s'exécute pas. */
            val silentlyInactive: Boolean get() = requestedPasses > 0 && activePasses == 0
        }
    }

    /**
     * Passthrough utilisé quand la chaîne est hors service.
     *
     * `v_texCoord` plutôt que les attributs de Media3 : ce programme doit
     * partager la convention de coordonnées de [MpvShaderRuntime], sinon
     * l'image serait retournée dans le cas de repli — et seulement dans ce
     * cas, ce qui serait très difficile à relier à sa cause.
     */
    private val passthroughVertex = """
        attribute vec4 a_position;
        attribute vec2 a_texcoord;
        varying vec2 v_texCoord;
        void main() { gl_Position = a_position; v_texCoord = a_texcoord; }
    """.trimIndent()

    private val passthroughFragment = """
        precision mediump float;
        uniform sampler2D u_tex;
        varying vec2 v_texCoord;
        void main() { gl_FragColor = texture2D(u_tex, v_texCoord); }
    """.trimIndent()

    /**
     * Media3 demande si l'effet peut être ignoré. Répondre `true` quand la
     * liste est vide évite un rendu plein écran inutile par image.
     */
    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = sources.isEmpty()

    override fun toGlShaderProgram(context: Context, useHdr: Boolean) =
        object : BaseGlShaderProgram(useHdr, 1) {

            private val runtime = MpvShaderRuntime()
            private var passthrough: GlProgram? = null
            private var prepared = false
            private var released = false
            private var inWidth = 1
            private var inHeight = 1
            private var outWidth = 1
            private var outHeight = 1

            override fun configure(inputWidth: Int, inputHeight: Int): Size {
                released = false
                inWidth = inputWidth.coerceAtLeast(1)
                inHeight = inputHeight.coerceAtLeast(1)
                prepared = false
                runtime.release()

                val programs = sources.map { (name, src) -> MpvUserShader.parse(name, src) }
                val (targetW, targetH) = if (usesOutputSize(programs)) {
                    outputTargetSize(inWidth, inHeight)
                } else {
                    inWidth to inHeight
                }
                // La taille de sortie est celle de la dernière passe. Elle
                // doit être connue ici : Media3 alloue la cible d'après
                // cette valeur, et la corriger plus tard est impossible.
                val plan = MpvShaderPlan.build(programs, inWidth, inHeight, targetW, targetH)
                val last = plan.passes.lastOrNull()
                outWidth = last?.size?.width ?: inWidth
                outHeight = last?.size?.height ?: inHeight

                // Deuxième planification, maintenant que la taille de sortie
                // est connue : un shader qui écrit `WIDTH OUTPUT.w` a besoin
                // de la vraie valeur. Sans ce second passage, FSR rendrait à
                // la taille d'entrée et n'agrandirait rien.
                val finalPlan = MpvShaderPlan.build(programs, inWidth, inHeight, targetW, targetH)
                // La taille rendue à Media3 doit être celle du plan final :
                // sinon la dernière passe dessine dans un viewport qui ne
                // correspond pas à sa cible (image recadrée/étirée).
                finalPlan.passes.lastOrNull()?.let {
                    outWidth = it.size.width
                    outHeight = it.size.height
                }
                val ok = runtime.prepare(finalPlan)
                prepared = true

                state.set(
                    Status(
                        // Passes demandées par les shaders activés, pas
                        // seulement celles planifiées : si toutes sont
                        // écartées (texture manquante, WHEN, nom invalide),
                        // l'ancien compteur tombait à 0 et les réglages
                        // n'annonçaient rien alors que rien ne s'exécutait.
                        requestedPasses = programs.sumOf { it.passes.size },
                        activePasses = if (ok) runtime.passCount else 0,
                        error = runtime.lastError,
                        warnings = finalPlan.warnings + if (
                            usesOutputSize(programs) && (targetW != inWidth || targetH != inHeight)
                        ) {
                            listOf(
                                "passes OUTPUT rendues en ${targetW}x$targetH " +
                                    "(x2 plafonne 2160p, taille d'ecran inconnue de Media3)",
                            )
                        } else {
                            emptyList()
                        },
                        running = true,
                        outputWidth = outWidth,
                        outputHeight = outHeight,
                    ),
                )
                return Size(outWidth, outHeight)
            }

            override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
                // Après release, Media3 ne devrait plus appeler, mais un
                // appel tardif ne doit pas recréer un programme GL sur un
                // contexte en cours de destruction.
                if (released) return
                try {
                    if (prepared && runtime.passCount > 0) {
                        if (runtime.draw(inputTexId, inWidth, inHeight, outWidth, outHeight)) {
                            return
                        }
                        // Echec en cours de lecture : sans cette mise a
                        // jour, status continuait d'annoncer des passes
                        // actives alors que l'image passait en passthrough.
                        val s = state.get()
                        state.set(
                            s.copy(
                                activePasses = 0,
                                error = runtime.lastError
                                    ?: "chaine de shaders interrompue pendant la lecture",
                            ),
                        )
                    }
                    drawPassthrough(inputTexId)
                } catch (e: GlUtil.GlException) {
                    throw VideoFrameProcessingException(e, presentationTimeUs)
                }
            }

            private fun drawPassthrough(inputTexId: Int) {
                val p = passthrough ?: GlProgram(passthroughVertex, passthroughFragment)
                    .also { passthrough = it }
                p.use()
                p.setSamplerTexIdUniform("u_tex", inputTexId, 0)
                p.setBufferAttribute("a_position", QUAD_POSITIONS, 4)
                p.setBufferAttribute("a_texcoord", QUAD_TEXCOORDS, 2)
                p.bindAttributesAndUniforms()
                android.opengl.GLES20.glDrawArrays(android.opengl.GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()
            }

            override fun release() {
                released = true
                prepared = false
                super.release()
                runtime.release()
                runCatching { passthrough?.delete() }
                passthrough = null
                // Conserver le dernier verdict (les reglages l'affichent
                // comme « derniere lecture ») mais ne plus pretendre actif.
                state.set(state.get().copy(running = false))
            }
        }

}
