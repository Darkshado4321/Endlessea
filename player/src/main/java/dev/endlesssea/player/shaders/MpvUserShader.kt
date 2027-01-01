package dev.endlesssea.player.shaders

/**
 * Lecture du format de shader utilisateur de mpv (`.glsl` / `.hook`).
 *
 * ## Pourquoi ce fichier existe
 *
 * `GlslSanitizer` transformait `//!HOOK` en `// HOOK`, `//!BIND` en
 * `// BIND`, et ainsi de suite. Autrement dit il **effaçait** les
 * directives. Or ces directives ne sont pas de la décoration : elles
 * décrivent le graphe de passes. Anime4K officiel enchaîne sept passes qui
 * s'écrivent et se relisent mutuellement par `//!SAVE` et `//!BIND`. En
 * commentant ces lignes, on obtenait un unique bloc de code dont seule la
 * dernière fonction `hook` servait — d'où un Anime4K qui ne ressemblait
 * pas à celui de mpv. Ce n'était pas un réglage mal choisi, c'était le
 * graphe entier qui disparaissait à la lecture.
 *
 * Ce fichier lit donc le format pour de bon.
 *
 * ## Le format
 *
 * Un fichier est une suite de blocs. Chaque bloc commence par des lignes
 * `//!DIRECTIVE argument` et se poursuit par du code GLSL jusqu'à la
 * directive suivante.
 *
 * | Directive | Rôle |
 * | --- | --- |
 * | `HOOK <étape>` | où la passe s'insère (`LUMA`, `CHROMA`, `RGB`, `MAIN`, `OUTPUT`…) ; répétable |
 * | `BIND <nom>` | texture lue par la passe ; `HOOKED` = celle du point d'accroche |
 * | `SAVE <nom>` | nomme le résultat pour qu'une passe suivante le lise |
 * | `WIDTH` / `HEIGHT` | taille de sortie, en notation polonaise inverse |
 * | `COMPONENTS <n>` | nombre de composantes utiles |
 * | `WHEN <expr>` | condition d'exécution, même notation |
 * | `OFFSET <x> <y>` ou `ALIGN_TO_REF` | décalage d'échantillonnage |
 * | `DESC <texte>` | libellé lisible |
 *
 * Le code d'une passe définit `vec4 hook`, et accède à une texture liée
 * `X` par `X_tex(coord)`, `X_texOff(décalage)`, `X_pos`, `X_size`, `X_pt`,
 * `X_mul`.
 */
object MpvUserShader {

    /** Une passe : ses directives déjà interprétées, et son code GLSL. */
    data class Pass(
        val hooks: List<String>,
        val binds: List<String>,
        val save: String?,
        val width: String?,
        val height: String?,
        val components: Int?,
        val whenExpr: String?,
        val offset: Pair<Float, Float>?,
        val alignToRef: Boolean,
        val desc: String?,
        val body: String,
    ) {
        /** Point d'accroche principal ; `MAIN` si le fichier n'en nomme aucun. */
        val primaryHook: String get() = hooks.firstOrNull() ?: "MAIN"

        /** Nom de sortie ; par convention mpv, `HOOKED` quand `SAVE` est absent. */
        val output: String get() = save ?: "HOOKED"

        /**
         * Une passe ne sert à rien si elle n'exécute aucun code. Le mot
         * « hook » dans un commentaire ne suffit pas : il faut la
         * définition `vec4 hook`, sinon le fragment généré appelle une
         * fonction absente et toute la chaîne est refusée par le pilote.
         */
        val isRunnable: Boolean get() = Regex("""vec4\s+hook\s*\(""").containsMatchIn(body)
    }

    /** Un fichier lu : son nom, ses passes, et ce qu'on n'a pas su lire. */
    data class Program(
        val name: String,
        val passes: List<Pass>,
        val warnings: List<String>,
    ) {
        val isEmpty: Boolean get() = passes.isEmpty()

        /** Libellé affichable : le premier `DESC` rencontré, sinon le nom. */
        val label: String
            get() = passes.firstNotNullOfOrNull { it.desc?.takeIf(String::isNotBlank) } ?: name
    }

    private val DIRECTIVE = Regex("""^\s*//!\s*([A-Z_]+)\s*(.*)$""")

    /** Nom de texture/point d'accroche valide en GLSL généré. */
    val TEXTURE_NAME = Regex("[A-Z_][A-Z0-9_]{0,63}")

    /** Passes lues au maximum par fichier (le plan en exécute 24). */
    const val MAX_PARSED_PASSES = 64

    /** Jetons au maximum dans une expression WIDTH/HEIGHT/WHEN. */
    const val MAX_EXPR_TOKENS = 64

    /**
     * Découpe une source en passes.
     *
     * Règle de découpage : une directive qui suit du **code** ouvre une
     * nouvelle passe ; une directive qui suit une directive complète
     * l'en-tête courant. C'est ainsi que mpv distingue deux passes
     * consécutives sans marqueur de fin.
     */
    fun parse(name: String, source: String): Program {
        val warnings = mutableListOf<String>()
        val passes = mutableListOf<Pass>()

        var hooks = mutableListOf<String>()
        var binds = mutableListOf<String>()
        var save: String? = null
        var width: String? = null
        var height: String? = null
        var components: Int? = null
        var whenExpr: String? = null
        var offset: Pair<Float, Float>? = null
        var alignToRef = false
        var desc: String? = null
        val body = StringBuilder()
        var sawHeader = false
        var sawBody = false
        var sawCompute = false

        fun flush() {
            if (!sawHeader && body.isBlank()) return
            if (sawCompute) {
                // L'avertissement disait « passe ignorée » mais la passe
                // était quand même planifiée comme fragment : rendu faux
                // ou refus du pilote. Elle est maintenant vraiment écartée.
                hooks = mutableListOf(); binds = mutableListOf()
                save = null; width = null; height = null; components = null
                whenExpr = null; offset = null; alignToRef = false; desc = null
                body.setLength(0); sawHeader = false; sawBody = false
                sawCompute = false
                return
            }
            if (passes.size >= MAX_PARSED_PASSES) {
                if (warnings.none { it.contains("passes lues") }) {
                    warnings += "limite de $MAX_PARSED_PASSES passes lues atteinte, suite ignorée"
                }
            } else passes += Pass(
                hooks = hooks.toList(),
                binds = binds.toList(),
                save = save,
                width = width,
                height = height,
                components = components,
                whenExpr = whenExpr,
                offset = offset,
                alignToRef = alignToRef,
                desc = desc,
                body = body.toString().trim(),
            )
            hooks = mutableListOf(); binds = mutableListOf()
            save = null; width = null; height = null; components = null
            whenExpr = null; offset = null; alignToRef = false; desc = null
            body.setLength(0); sawHeader = false; sawBody = false
            sawCompute = false
        }

        for (raw in source.replace("\r\n", "\n").split('\n')) {
            val m = DIRECTIVE.find(raw)
            if (m == null) {
                if (raw.isNotBlank()) sawBody = true
                body.append(raw).append('\n')
                continue
            }
            // Une directive après du code signifie : passe suivante.
            if (sawBody) flush()
            sawHeader = true
            val key = m.groupValues[1]
            val arg = m.groupValues[2].trim()
            when (key) {
                // Premier jeton seulement, en majuscules : « HOOK MAIN extra »
                // ou « BIND hooked » produisaient des noms de textures
                // invalides dans le GLSL généré (refus de toute la chaîne).
                // BIND et SAVE normalisés ensemble : le graphe est préservé.
                "HOOK" -> arg.firstToken()?.let { hooks += it }
                "BIND" -> arg.firstToken()?.let { if (it !in binds) binds += it }
                "SAVE" -> save = arg.firstToken()
                "WIDTH" -> width = arg.ifEmpty { null }
                "HEIGHT" -> height = arg.ifEmpty { null }
                "COMPONENTS" -> components = arg.toIntOrNull()?.takeIf { it in 1..4 }
                    ?: run { warnings += "COMPONENTS illisible ou hors 1..4 : « $arg »"; null }
                "WHEN" -> whenExpr = arg.ifEmpty { null }
                "DESC" -> desc = arg.ifEmpty { null }
                "ALIGN_TO_REF" -> alignToRef = true
                "OFFSET" -> {
                    val parts = arg.split(Regex("\\s+")).filter(String::isNotEmpty)
                    if (parts.size == 1 && parts[0].equals("ALIGN_TO_REF", true)) {
                        alignToRef = true
                    } else {
                        val x = parts.getOrNull(0)?.toFloatOrNull()
                        val y = parts.getOrNull(1)?.toFloatOrNull()
                        if (x != null && y != null && x.isFinite() && y.isFinite() &&
                            x in -4f..4f && y in -4f..4f
                        ) offset = x to y
                        else warnings += "OFFSET illisible : « $arg »"
                    }
                }
                // Directives de calcul GPU : nous rendons en ES 2.0, qui n'a
                // pas de compute shader. Mieux vaut ignorer la passe que
                // produire un rendu faux en la traitant comme un fragment.
                "COMPUTE" -> {
                    sawCompute = true
                    warnings += "passe COMPUTE ignorée (OpenGL ES 2.0 n'a pas de compute shader)"
                }
                else -> warnings += "directive inconnue : $key"
            }
        }
        flush()

        val runnable = passes.filter { it.isRunnable }
        if (runnable.size != passes.size) {
            warnings += "${passes.size - runnable.size} bloc(s) sans fonction hook() ignoré(s)"
        }
        return Program(name, runnable, warnings)
    }

    /**
     * Évalue une expression de taille mpv, écrite en **notation polonaise
     * inverse**: `HOOKED.w 2 *` veut dire « deux fois la largeur de la
     * texture accrochée ».
     *
     * Ce détail est la raison pour laquelle on ne peut pas se contenter de
     * lire la directive : sans l'évaluer, impossible d'allouer la bonne
     * texture intermédiaire, et une passe d'agrandissement ×2 rendrait à la
     * taille d'entrée — ce qui annule silencieusement tout l'upscaling.
     *
     * @param vars tailles connues, par exemple `"HOOKED.w" to 1920f`.
     * @return la valeur, ou `null` si l'expression est inexploitable.
     */
    fun evalSize(expr: String, vars: Map<String, Float>): Float? {
        val tokens = expr.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
        if (tokens.isEmpty() || tokens.size > MAX_EXPR_TOKENS) return null
        val stack = ArrayDeque<Float>()
        for (token in tokens) {
            val literal = token.toFloatOrNull()
            // « NaN » et « Infinity » sont des littéraux Float valides en
            // Kotlin : les accepter donnait des tailles NaN/infinies.
            if (literal != null) {
                if (!literal.isFinite()) return null
                stack.addLast(literal); continue
            }
            val variable = vars[token]
            if (variable != null) { stack.addLast(variable); continue }
            // Opérateurs unaires.
            if (token == "!") {
                val a = stack.removeLastOrNull() ?: return null
                stack.addLast(if (a == 0f) 1f else 0f); continue
            }
            val b = stack.removeLastOrNull() ?: return null
            val a = stack.removeLastOrNull() ?: return null
            val r = when (token) {
                "+" -> a + b
                "-" -> a - b
                "*" -> a * b
                "/" -> if (b == 0f) return null else a / b
                "%" -> if (b == 0f) return null else a.mod(b)
                "<" -> if (a < b) 1f else 0f
                ">" -> if (a > b) 1f else 0f
                "<=" -> if (a <= b) 1f else 0f
                ">=" -> if (a >= b) 1f else 0f
                "=" -> if (a == b) 1f else 0f
                "min" -> minOf(a, b)
                "max" -> maxOf(a, b)
                else -> return null
            }
            if (!r.isFinite()) return null
            stack.addLast(r)
        }
        return if (stack.size == 1 && stack.last().isFinite()) stack.last() else null
    }

    private fun String.firstToken(): String? =
        trim().split(Regex("\\s+")).firstOrNull { it.isNotEmpty() }?.uppercase()

    /**
     * Évalue une condition `WHEN`. Une condition illisible rend `true`:
     * mieux vaut exécuter une passe de trop que désactiver en silence un
     * shader que l'utilisateur a explicitement activé.
     */
    fun evalWhen(expr: String?, vars: Map<String, Float>): Boolean {
        if (expr.isNullOrBlank()) return true
        return (evalSize(expr, vars) ?: 1f) != 0f
    }
}
