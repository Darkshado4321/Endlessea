package dev.endlesssea.player.shaders

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Transforme des shaders lus en un **plan d'exécution** : la liste ordonnée
 * des passes, la taille de la cible de rendu de chacune, et le GLSL complet
 * à compiler.
 *
 * Séparer le plan du rendu a une raison pratique : le plan est du calcul
 * pur, donc testable sur la machine de la CI, sans GPU ni appareil. Les
 * erreurs qui comptent ici — une passe ×2 rendue à ×1, une texture lue
 * avant d'être écrite, une boucle — sont toutes détectables sans allumer un
 * écran.
 */
object MpvShaderPlan {

    /** Taille de rendu d'une passe, en pixels. */
    data class Size(val width: Int, val height: Int)

    /** Une passe prête à exécuter. */
    data class PlannedPass(
        val desc: String,
        val hook: String,
        /** Textures lues, dans l'ordre des unités d'échantillonnage. */
        val binds: List<String>,
        /** Nom sous lequel le résultat est publié. */
        val output: String,
        val size: Size,
        /** Source GLSL ES 2.0 complète, prête pour `glShaderSource`. */
        val fragmentSource: String,
    )

    data class Plan(
        val passes: List<PlannedPass>,
        val warnings: List<String>,
    ) {
        val isEmpty: Boolean get() = passes.isEmpty()
    }

    /**
     * Nombre maximal de passes exécutées.
     *
     * Anime4K en qualité maximale tourne autour de sept passes ; un empilement
     * de shaders utilisateur peut en demander bien plus. Au-delà de cette
     * limite on ne protège plus la qualité mais la batterie et la mémoire :
     * chaque passe est un rendu plein écran supplémentaire à chaque image.
     */
    const val MAX_PASSES = 24

    /**
     * Construit le plan.
     *
     * @param programs shaders activés, dans l'ordre choisi par l'utilisateur.
     * @param sourceWidth largeur de la vidéo décodée.
     * @param sourceHeight hauteur de la vidéo décodée.
     * @param targetWidth largeur de la surface d'affichage.
     * @param targetHeight hauteur de la surface d'affichage.
     */
    fun build(
        programs: List<MpvUserShader.Program>,
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int,
    ): Plan {
        val warnings = mutableListOf<String>()
        val planned = mutableListOf<PlannedPass>()

        if (sourceWidth <= 0 || sourceHeight <= 0) {
            return Plan(emptyList(), listOf("taille vidéo inconnue, aucune passe planifiée"))
        }

        // Textures disponibles et leur taille courante. `MAIN` et `HOOKED`
        // suivent la dernière passe exécutée : c'est la sémantique de mpv,
        // où accrocher la même étape deux fois chaîne les passes.
        val sizes = mutableMapOf(
            "MAIN" to Size(sourceWidth, sourceHeight),
            "LUMA" to Size(sourceWidth, sourceHeight),
            "CHROMA" to Size(max(1, sourceWidth / 2), max(1, sourceHeight / 2)),
            "RGB" to Size(sourceWidth, sourceHeight),
            "NATIVE" to Size(sourceWidth, sourceHeight),
            "OUTPUT" to Size(targetWidth, targetHeight),
        )

        for (program in programs) {
            warnings += program.warnings.map { "${program.name} : $it" }
            for (pass in program.passes) {
                if (planned.size >= MAX_PASSES) {
                    warnings += "${program.name} : limite de $MAX_PASSES passes atteinte, suite ignorée"
                    break
                }
                val hook = pass.primaryHook
                val hookedSize = sizes[hook] ?: sizes["MAIN"]!!

                // Une passe ne peut lire que ce qui existe déjà. Lire une
                // texture jamais écrite donnerait du noir à l'écran sans la
                // moindre erreur de compilation : il faut le dire ici.
                val missing = pass.binds.filter { it != "HOOKED" && it !in sizes }
                if (missing.isNotEmpty()) {
                    warnings += "${program.name} : passe « ${pass.desc ?: hook} » lit " +
                        "${missing.joinToString(", ")} qui n'existe pas encore — passe ignorée"
                    continue
                }

                val vars = sizeVars(sizes, hookedSize, targetWidth, targetHeight)
                if (!MpvUserShader.evalWhen(pass.whenExpr, vars)) continue

                val w = pass.width?.let { MpvUserShader.evalSize(it, vars) }
                    ?.roundToInt()?.coerceAtLeast(1) ?: hookedSize.width
                val h = pass.height?.let { MpvUserShader.evalSize(it, vars) }
                    ?.roundToInt()?.coerceAtLeast(1) ?: hookedSize.height
                if (pass.width != null && MpvUserShader.evalSize(pass.width, vars) == null) {
                    warnings += "${program.name} : WIDTH « ${pass.width} » inévaluable, taille d'entrée conservée"
                }
                val size = Size(w, h)

                val binds = pass.binds.ifEmpty { listOf("HOOKED") }
                planned += PlannedPass(
                    desc = pass.desc ?: "${program.name} / $hook",
                    hook = hook,
                    binds = binds,
                    output = pass.output,
                    size = size,
                    fragmentSource = generateFragment(pass, binds, hook, sizes, hookedSize),
                )

                // Publication du résultat pour les passes suivantes.
                val outName = pass.output
                if (outName == "HOOKED") sizes[hook] = size else sizes[outName] = size
                if (hook == "MAIN" || outName == "MAIN") sizes["MAIN"] = size
            }
        }
        return Plan(planned, warnings)
    }

    private fun sizeVars(
        sizes: Map<String, Size>,
        hooked: Size,
        targetWidth: Int,
        targetHeight: Int,
    ): Map<String, Float> {
        val vars = mutableMapOf<String, Float>()
        for ((name, s) in sizes) {
            vars["$name.w"] = s.width.toFloat()
            vars["$name.h"] = s.height.toFloat()
        }
        vars["HOOKED.w"] = hooked.width.toFloat()
        vars["HOOKED.h"] = hooked.height.toFloat()
        vars["NATIVE_CROPPED.w"] = hooked.width.toFloat()
        vars["NATIVE_CROPPED.h"] = hooked.height.toFloat()
        vars["OUTPUT.w"] = targetWidth.toFloat()
        vars["OUTPUT.h"] = targetHeight.toFloat()
        return vars
    }

    /**
     * Écrit le fragment shader ES 2.0 d'une passe.
     *
     * Le code utilisateur attend un vocabulaire précis — `X_tex`, `X_texOff`,
     * `X_pos`, `X_size`, `X_pt`, `X_mul` — qui n'existe pas en GLSL ES. On le
     * fabrique en préambule pour chaque texture liée, puis on appelle
     * `hook()`. C'est ce préambule qui permet aux fichiers Anime4K officiels
     * de compiler sans être retouchés.
     */
    private fun generateFragment(
        pass: MpvUserShader.Pass,
        binds: List<String>,
        hook: String,
        sizes: Map<String, Size>,
        hookedSize: Size,
    ): String = buildString {
        append("precision highp float;\n")
        append("varying vec2 v_texCoord;\n")
        for (b in binds) {
            val n = if (b == "HOOKED") "HOOKED" else b
            append("uniform sampler2D ${n}_raw;\n")
            append("uniform vec2 ${n}_size_u;\n")
            append("uniform vec2 ${n}_pt_u;\n")
        }
        append('\n')
        for (b in binds) {
            val n = if (b == "HOOKED") "HOOKED" else b
            val s = if (b == "HOOKED") hookedSize else (sizes[b] ?: hookedSize)
            append("#define ${n}_size ${n}_size_u\n")
            append("#define ${n}_pt ${n}_pt_u\n")
            append("#define ${n}_pos v_texCoord\n")
            append("#define ${n}_mul 1.0\n")
            append("vec4 ${n}_tex(vec2 p) { return texture2D(${n}_raw, p); }\n")
            append("vec4 ${n}_texOff(vec2 o) { return texture2D(${n}_raw, v_texCoord + o * ${n}_pt_u); }\n")
            append("// ${n} : ${s.width}x${s.height}\n")
        }
        // `HOOKED` doit toujours exister : beaucoup de shaders l'utilisent
        // même sans l'avoir déclaré en BIND.
        if (binds.none { it == "HOOKED" }) {
            val first = binds.first()
            append("#define HOOKED_raw ${first}_raw\n")
            append("#define HOOKED_size ${first}_size_u\n")
            append("#define HOOKED_pt ${first}_pt_u\n")
            append("#define HOOKED_pos v_texCoord\n")
            append("#define HOOKED_mul 1.0\n")
            append("#define HOOKED_tex ${first}_tex\n")
            append("#define HOOKED_texOff ${first}_texOff\n")
        }
        append("#define gl_FragCoord_es v_texCoord\n")
        append("\n// --- code du shader « ${pass.desc ?: hook} » ---\n")
        append(stripDesktopIsms(pass.body))
        append("\n\nvoid main() { gl_FragColor = hook(); }\n")
    }

    /**
     * Retire ce qui n'existe pas en OpenGL ES 2.0.
     *
     * On ne touche **pas** aux directives `//!` : elles ont déjà été lues et
     * ne survivent pas jusqu'ici. C'était l'erreur de l'ancien nettoyeur, qui
     * les effaçait avant que quiconque les ait interprétées.
     */
    private fun stripDesktopIsms(body: String): String = body
        .replace(Regex("(?m)^#version\\s+\\d+.*$"), "")
        .replace(Regex("(?m)^\\s*//!.*$"), "")
        .replace(Regex("(?m)^\\s*#extension\\s+.*$"), "")
        .trim()
}
