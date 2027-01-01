package dev.endlesssea.player

/**
 * Android GLSL ES sanitizer + Anime4K / Upscaler / Shader / Color Filter / Post-FX / PlayerFlow / Ambient
 * unified configuration contracts.
 */
object GlslSanitizer {

    private val SCALAR_LITERAL = Regex("""-?\d+(?:\.\d+)?""")
    private val VEC_FN_START = Regex("""\b(max|min|pow)\(""")
    private val PRECISION_HEADER = Regex("""precision\s+(lowp|mediump|highp)\s+float\s*;""")
    private val VERSION_DIRECTIVE = Regex("""(?m)^#version\s+\d+.*$""")

    /**
     * Normalizes desktop mpv/GLSL custom `.glsl`/`.hook` shaders for Android OpenGL ES drivers :
     * ensures valid float precision, widens scalar literals in nested/vector `max/min/pow`, and strips desktop-only pragmas.
     *
     * ## À n'utiliser que pour un shader à UNE passe
     *
     * Cette fonction **efface** les directives `//!HOOK`, `//!BIND`,
     * `//!SAVE`, `//!WIDTH`… en les transformant en commentaires ordinaires.
     * C'est acceptable pour un fichier qui ne contient qu'une passe, où ces
     * lignes n'apportent rien.
     *
     * Ce ne l'est pas pour un vrai shader mpv. Anime4K enchaîne sept passes
     * qui se transmettent des textures intermédiaires par `SAVE`/`BIND` et
     * doublent la résolution par `WIDTH HOOKED.w 2 *`. Effacer ces lignes
     * revient à coller sept fonctions `hook` dans un seul fichier, où
     * seule la dernière compte, à la résolution d'entrée. C'est la raison
     * pour laquelle l'Anime4K de l'application ne ressemblait pas à celui de
     * mpv : le graphe de passes était détruit au moment de la lecture.
     *
     * Pour un shader multi-passes, passer par
     * [dev.endlesssea.player.shaders.MpvUserShader] puis
     * [dev.endlesssea.player.shaders.MpvShaderPlan], qui lisent ces
     * directives au lieu de les jeter.
     */
    fun sanitizeForAndroid(source: String): String {
        if (source.isBlank()) return ""
        var out = source
            .replace("\r\n", "\n")
            .replace("//!DESC", "// DESC")
            .replace("//!HOOK", "// HOOK")
            .replace("//!BIND", "// BIND")
            .replace("//!SAVE", "// SAVE")
            .replace("//!WHEN", "// WHEN")
            .replace("//!WIDTH", "// WIDTH")
            .replace("//!HEIGHT", "// HEIGHT")
            .replace("//!COMPONENTS", "// COMPONENTS")

        out = promoteScalars(out)

        if (!PRECISION_HEADER.containsMatchIn(out)) {
            // highp n'est pas garanti en fragment ES 2.0.
            val header = "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n" +
                "#else\nprecision mediump float;\n#endif"
            val verMatch = VERSION_DIRECTIVE.find(out)
            out = if (verMatch != null) {
                out.replaceRange(verMatch.range, "${verMatch.value}\n$header")
            } else {
                "$header\n$out"
            }
        }
        return out
    }

    /** Vrai si la source contient plusieurs passes : ne pas la passer ici. */
    fun isMultiPass(source: String): Boolean =
        Regex("(?m)^\\s*//!HOOK\\b").findAll(source).count() > 1 ||
            source.contains("//!SAVE")

    private fun promoteScalars(code: String): String {
        val sb = StringBuilder(code.length + 16)
        var cursor = 0
        while (cursor < code.length) {
            val match = VEC_FN_START.find(code, cursor)
            if (match == null) {
                sb.append(code, cursor, code.length)
                break
            }
            sb.append(code, cursor, match.range.first)
            val fn = match.groupValues[1]
            val openParen = match.range.last
            var depth = 1
            var i = openParen + 1
            var topComma = -1
            var extraComma = false
            while (i < code.length && depth > 0) {
                when (code[i]) {
                    '(' -> depth++
                    ')' -> depth--
                    ',' -> if (depth == 1) {
                        if (topComma < 0) topComma = i else extraComma = true
                    }
                }
                i++
            }
            if (depth != 0) {
                sb.append(code, match.range.first, code.length)
                break
            }
            val closeParen = i - 1
            if (topComma < 0 || extraComma) {
                val inner = promoteScalars(code.substring(openParen + 1, closeParen))
                sb.append(fn).append('(').append(inner).append(')')
            } else {
                val arg1 = promoteScalars(code.substring(openParen + 1, topComma).trim())
                val arg2Raw = code.substring(topComma + 1, closeParen).trim()
                val arg2 = if (SCALAR_LITERAL.matches(arg2Raw)) {
                    val widened = if ('.' in arg2Raw) arg2Raw else "$arg2Raw.0"
                    val vecType = when {
                        "vec4" in arg1 -> "vec4"
                        "vec3" in arg1 -> "vec3"
                        "vec2" in arg1 -> "vec2"
                        else -> null
                    }
                    if (vecType != null) "$vecType($widened)" else widened
                } else {
                    promoteScalars(arg2Raw)
                }
                sb.append(fn).append('(').append(arg1).append(", ").append(arg2).append(')')
            }
            cursor = closeParen + 1
        }
        return sb.toString()
    }
}

enum class Anime4KMode(val id: String, val label: String, val shaderCode: Int, val description: String) {
    OFF("off", "Désactivé", 0, "Rendu natif sans reconstruction"),
    MODE_A("a", "Mode A (Netteté & traits)", 1, "Restaure lignes et textures sur anime compressé"),
    MODE_B("b", "Mode B (Nettoyage léger)", 2, "Restauration douce des artefacts 720p/1080p"),
    MODE_C("c", "Mode C (Anti-bruit)", 3, "Lisse le bruit de compression avant agrandissement"),
    MODE_A_PLUS("a+", "Mode A+ (Ultra A)", 4, "Reconstruction forte, une passe (approximation, pas l'Anime4K mpv)"),
    MODE_B_PLUS("b+", "Mode B+ (Ultra B)", 5, "Nettoyage + affinage, une passe (approximation)"),
    MODE_C_PLUS("c+", "Mode C+ (Ultra C)", 6, "Anti-bruit fort + contours, une passe (approximation)");

    companion object {
        fun of(id: String?): Anime4KMode = entries.firstOrNull { it.id == id } ?: OFF
    }
}

enum class Anime4KTier(val id: String, val label: String, val sharpenGain: Float) {
    FAST("fast", "Rapide (éco batterie)", 0.65f),
    BALANCED("balanced", "Équilibré", 1.0f),
    HIGH("high", "Haute qualité", 1.35f);

    companion object {
        fun of(id: String?): Anime4KTier = entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

enum class ShaderPreset(val id: String, val label: String) {
    NONE("none", "Aucun"),
    CAS("cas", "AMD FidelityFX CAS"),
    FSRCNNX("fsrcnnx", "FSRCNNX"),
    ARTCNN("artcnn", "ArtCNN"),
    SSIM_SUPERRES("ssim_superres", "SSimSuperRes"),
    SSIM_DOWNSCALER("ssim_downscaler", "SSimDownscaler"),
    CFL("cfl", "Chroma From Luma (CfL)"),
    ANIME4K("anime4k", "Anime4K"),
    CUSTOM("custom", "Shader personnalisé (.glsl/.hook)");

    companion object {
        fun of(id: String?): ShaderPreset = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class ColorFilterPreset(
    val id: String,
    val label: String,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 0f,
    val gamma: Float = 1f,
    val temperature: Float = 0f,
    val hue: Float = 0f,
    val sharpness: Float = 0f,
) {
    NATURAL("natural", "Naturel"),
    ANIME_VIVID("anime_vivid", "Anime éclatant", contrast = 1.08f, saturation = 0.24f, sharpness = 0.35f),
    CINEMA("cinema", "Cinéma", contrast = 1.12f, saturation = -0.06f, gamma = 0.94f, temperature = 0.08f),
    WARM("warm", "Chaud", saturation = 0.08f, temperature = 0.26f),
    COOL("cool", "Froid", saturation = 0.05f, temperature = -0.24f),
    NOIR_WHITE("noir", "Noir & Blanc", contrast = 1.25f, saturation = -1.0f),
    SEPIA("sepia", "Sépia rétro", contrast = 1.05f, saturation = -0.55f, temperature = 0.42f),
    PASTEL("pastel", "Pastel doux", brightness = 0.04f, contrast = 0.92f, saturation = -0.18f, gamma = 1.08f),
    HIGH_CONTRAST("high_contrast", "Contraste fort", contrast = 1.28f, saturation = 0.14f, gamma = 0.92f),
    VIBRANT_HDR("vibrant_hdr", "HDR éclatant", contrast = 1.14f, saturation = 0.20f, gamma = 0.95f, sharpness = 0.25f),
    NIGHT_CARE("night_care", "Confort nocturne", brightness = -0.05f, contrast = 0.94f, gamma = 1.10f, temperature = 0.32f),
    CUSTOM("custom", "Personnalisé");

    companion object {
        fun of(id: String?): ColorFilterPreset = entries.firstOrNull { it.id == id } ?: NATURAL
    }
}

enum class PostProcessingFx(val id: String, val label: String, val shaderMode: Int) {
    NONE("none", "Désactivé", 0),
    NATURAL("natural", "Naturel", 1),
    VIVID("vivid", "Éclatant", 2),
    ANIME("anime", "Anime", 3),
    CLEAN("clean", "Clean (débruitage léger)", 4),
    CEL_SHADED("cel_shaded", "Cel-Shaded", 5),
    CARTOON("cartoon", "Cartoon", 6),
    CINEMATIC("cinematic", "Cinématique", 7),
    DREAMY("dreamy", "Onirique (Bloom doux)", 8),
    RETRO("retro", "Rétro", 9),
    BLOOM("bloom", "Bloom lumineux", 10),
    SCANLINES("scanlines", "Scanlines CRT", 11),
    WHITE_BALANCE("white_balance", "Balance des blancs", 12),
    FILM("film", "Grain cinéma", 13),
    VIGNETTE("vignette", "Vignette", 14);

    companion object {
        fun of(id: String?): PostProcessingFx = entries.firstOrNull { it.id == id } ?: NONE
    }
}

data class PlayerFlowConfig(
    val enabled: Boolean = false,
    val targetFps: Int = 60,
    val quality: Int = 65,
    val computeApi: String = "auto", // auto | opencl | vulkan
    val tscale: String = "oversample", // oversample | mitchell | catmull_rom | linear
) {
    fun effectiveTargetFps(displayRefreshHz: Float): Int {
        val rawCap = targetFps.coerceIn(48, 144)
        if (displayRefreshHz <= 0f) return rawCap
        val maxHz = displayRefreshHz.toInt().coerceAtLeast(48)
        return rawCap.coerceAtMost(maxHz)
    }
}

enum class AmbientStyle(val id: String, val label: String) {
    GLOW("glow", "Glow"),
    YO("yo", "Yo"),
    CINEMA("cinema", "Cinema"),
    ECHO("echo", "Echo"),
    MIRROR("mirror", "Mirror"),
    AMBILIGHT("ambilight", "Ambilight");

    companion object {
        fun of(id: String?): AmbientStyle = entries.firstOrNull { it.id == id } ?: GLOW
    }
}

enum class AmbientProfile(val id: String, val label: String, val tickMs: Long) {
    FAST("fast", "Rapide", 180L),
    BALANCED("balanced", "Équilibré", 110L),
    HQ("hq", "Haute qualité", 55L);

    companion object {
        fun of(id: String?): AmbientProfile = entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

data class AmbientConfig(
    val enabled: Boolean = false,
    val style: AmbientStyle = AmbientStyle.GLOW,
    val profile: AmbientProfile = AmbientProfile.BALANCED,
    val batterySaver: Boolean = true,
    val intensity: Float = 0.65f,
    val saturationBoost: Float = 1.25f,
    val spread: Float = 0.85f,
    val blurStrength: Float = 0.75f,
    val edgeSoftness: Float = 0.6f,
    val reactSpeed: Float = 0.55f,
    val minLumaFloor: Float = 0.08f,
    val cornerGlow: Float = 0.7f,
)
