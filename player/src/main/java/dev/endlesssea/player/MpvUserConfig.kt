package dev.endlesssea.player

/**
 * §es-103 tranche 3 — `mpv.conf` / `input.conf` utilisateur, bornés et
 * validés.
 *
 * Contexte honnête : libmpv tourne avec `config=no` (voir
 * `LibMpvPlayerBridge`) et n'est aujourd'hui pas initialisé du tout
 * (`MpvRuntimeStatus`) ; aucun fichier de configuration n'est donc lu.
 * Ce qui est livré ici n'est pas un éditeur fantôme :
 *  - un parseur strict, en liste blanche, qui refuse tout ce qui peut
 *    exécuter, écrire ou charger (scripts, `include`, chemins, `vf`/`af`
 *    arbitraires, `input-ipc-server`…) ;
 *  - les options validées sont posées une par une par le pont
 *    (`setOptionString`) au démarrage du moteur, après les options de
 *    l'application, uniquement pour les clés en liste blanche ;
 *  - l'interface dit explicitement que tant que le moteur mpv n'est pas
 *    actif, ces réglages restent sans effet (même honnêteté que les
 *    réglages d'image existants).
 *
 * Bornes : 16 Kio par fichier, 128 lignes utiles, valeurs sans retour à
 * la ligne ni caractère de contrôle.
 */
object MpvUserConfig {

    const val MAX_BYTES = 16 * 1024
    const val MAX_LINES = 128
    const val MAX_VALUE_CHARS = 200

    /**
     * Options mpv admises : image, sous-titres, audio, lecture. Tout ce
     * qui touche au système de fichiers, au réseau ou à l'exécution est
     * absent volontairement.
     */
    val ALLOWED_OPTIONS: Set<String> = setOf(
        // image
        "deband", "deband-iterations", "deband-threshold", "deband-range",
        "deband-grain", "sharpen", "tone-mapping", "tone-mapping-param",
        "target-peak", "hdr-compute-peak", "gamut-mapping-mode",
        "inverse-tone-mapping", "scale", "cscale", "dscale", "tscale",
        "correct-downscaling", "sigmoid-upscaling", "deinterlace",
        "video-rotate", "brightness", "contrast", "saturation", "gamma",
        "hue", "target-colorspace-hint",
        // sous-titres
        "sub-delay", "sub-scale", "sub-pos", "sub-color", "sub-border-size",
        "sub-shadow-offset", "sub-ass-override", "sub-auto", "sub-visibility",
        "secondary-sub-delay",
        // audio / lecture
        "audio-delay", "volume", "volume-max", "audio-pitch-correction",
        "speed", "keep-open", "pause", "mute", "aid", "sid", "vid",
        "cache", "demuxer-max-bytes", "hr-seek",
    )

    private val SCALERS = setOf(
        "bilinear", "bicubic_fast", "oversample", "spline16", "spline36",
        "spline64", "sinc", "lanczos", "ginseng", "ewa_lanczos",
        "ewa_hanning", "ewa_ginseng", "ewa_lanczossharp", "ewa_lanczossoft",
        "haasnsoft", "bicubic", "bcspline", "catmull_rom", "mitchell",
        "robidoux", "robidouxsharp", "box", "nearest", "triangle",
        "gaussian", "quadric", "hermite", "hanning", "hamming", "blackman",
        "kaiser", "jinc", "linear",
    )

    /** Commandes input.conf admises (liaison touche -> action lecteur). */
    val ALLOWED_COMMANDS: Set<String> = setOf(
        "seek", "cycle", "set", "add", "multiply", "quit", "show-text",
        "screenshot", "frame-step", "frame-back-step", "ab-loop",
        "playlist-next", "playlist-prev", "sub-seek", "audio-reload",
    )

    data class Parsed(
        /** Options validées, dans l'ordre du fichier. */
        val options: List<Pair<String, String>> = emptyList(),
        /** Liaisons input.conf validées : touche -> commande complète. */
        val bindings: List<Pair<String, String>> = emptyList(),
        /** Lignes refusées, avec le motif — affichées, jamais silencieuses. */
        val rejected: List<String> = emptyList(),
    ) {
        val isClean: Boolean get() = rejected.isEmpty()
    }

    /** Parse un contenu type mpv.conf (`clé=valeur`, `#` = commentaire). */
    fun parseMpvConf(raw: String): Parsed {
        val (lines, sizeError) = boundedLines(raw)
        if (sizeError != null) return Parsed(rejected = listOf(sizeError))
        val options = mutableListOf<Pair<String, String>>()
        val rejected = mutableListOf<String>()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val eq = trimmed.indexOf('=')
            if (eq <= 0) {
                rejected += "« $trimmed » : forme attendue clé=valeur"
                continue
            }
            val key = trimmed.substring(0, eq).trim().lowercase()
            val value = normalizeValue(key, trimmed.substring(eq + 1).trim())
            val problem = valueProblem(key, value)
            when {
                key !in ALLOWED_OPTIONS ->
                    rejected += "« $key » : option non admise (liste blanche image/sous-titres/audio)"
                value.isEmpty() || value.length > MAX_VALUE_CHARS ->
                    rejected += "« $key » : valeur vide ou trop longue"
                value.any { it.isISOControl() } || value.contains("://") ->
                    rejected += "« $key » : valeur refusée (contrôle ou URL)"
                problem != null ->
                    rejected += "« $key » : $problem"
                else -> {
                    // Doublon : mpv garde la dernière valeur ; on fait de
                    // même pour ne pas poser deux valeurs contradictoires.
                    options.removeAll { it.first == key }
                    options += key to value
                }
            }
        }
        return Parsed(options = options, rejected = rejected)
    }

    /** Parse un contenu type input.conf (`TOUCHE commande arguments`). */
    fun parseInputConf(raw: String): Parsed {
        val (lines, sizeError) = boundedLines(raw)
        if (sizeError != null) return Parsed(rejected = listOf(sizeError))
        val bindings = mutableListOf<Pair<String, String>>()
        val rejected = mutableListOf<String>()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val parts = trimmed.split(Regex("\\s+"), limit = 3)
            if (parts.size < 2) {
                rejected += "« $trimmed » : forme attendue TOUCHE commande"
                continue
            }
            val key = parts[0]
            val command = parts[1].lowercase()
            val rest = parts.getOrNull(2).orEmpty()
            val problem = commandProblem(command, rest)
            when {
                !key.matches(Regex("[A-Za-z0-9_\\-+]{1,24}")) ->
                    rejected += "« $key » : touche non admise"
                command !in ALLOWED_COMMANDS ->
                    rejected += "« $command » : commande non admise (liste blanche lecteur)"
                rest.length > MAX_VALUE_CHARS || rest.any { it.isISOControl() } ||
                    rest.contains("://") || rest.contains("/") && command == "screenshot" ->
                    rejected += "« $trimmed » : arguments refusés"
                problem != null ->
                    rejected += "« $trimmed » : $problem"
                else -> bindings += key to (command + if (rest.isEmpty()) "" else " $rest")
            }
        }
        return Parsed(bindings = bindings, rejected = rejected)
    }

    /**
     * Assainit des options déjà parsées (défense en profondeur du pont
     * libmpv) : même liste blanche et mêmes bornes de valeurs que
     * [parseMpvConf], doublons réduits à la dernière valeur.
     */
    fun sanitizeOptions(
        options: List<Pair<String, String>>,
    ): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        for ((rawKey, rawValue) in options) {
            val key = rawKey.trim().lowercase()
            val value = normalizeValue(key, rawValue.trim())
            if (key !in ALLOWED_OPTIONS) continue
            if (value.isEmpty() || value.length > MAX_VALUE_CHARS) continue
            if (value.any { it.isISOControl() } || value.contains("://")) continue
            if (valueProblem(key, value) != null) continue
            out.removeAll { it.first == key }
            out += key to value
            if (out.size >= MAX_LINES) break
        }
        return out
    }

    /**
     * Alias acceptés à la saisie, normalisés vers la valeur mpv réelle.
     * « bt2390 » (id stocké côté application) n'est pas une valeur mpv :
     * sans normalisation l'option était écartée en silence.
     */
    fun normalizeValue(key: String, value: String): String = when {
        key == "tone-mapping" && value.equals("bt2390", ignoreCase = true) -> "bt.2390"
        key == "tone-mapping" && value.equals("bt2446a", ignoreCase = true) -> "bt.2446a"
        else -> value
    }

    /**
     * Options modifiables sur un moteur mpv **déjà initialisé** (chantier
     * G). Tout le reste (vo, gpu-api, hwdec, profil…) exige un
     * redémarrage du moteur : les poser après `init` et annoncer
     * « appliqué » serait un réglage fantôme de plus.
     */
    val LIVE_OPTIONS: Set<String> = setOf(
        "deband", "deband-iterations", "deband-threshold", "deband-range",
        "deband-grain", "sharpen", "tone-mapping", "tone-mapping-param",
        "target-peak", "hdr-compute-peak", "gamut-mapping-mode",
        "inverse-tone-mapping", "scale", "cscale", "dscale", "tscale",
        "correct-downscaling", "sigmoid-upscaling", "deinterlace",
        "video-rotate", "brightness", "contrast", "saturation", "gamma",
        "hue", "target-colorspace-hint", "sub-delay", "sub-scale",
        "sub-pos", "sub-color", "sub-border-size", "sub-shadow-offset",
        "sub-ass-override", "sub-visibility", "secondary-sub-delay",
        "audio-delay", "volume", "volume-max", "audio-pitch-correction",
        "speed", "pause", "mute", "aid", "sid", "vid", "keep-open",
        "glsl-shaders",
    )

    /** Options qui n'agissent qu'à l'initialisation du moteur mpv. */
    val RESTART_REQUIRED_OPTIONS: Set<String> = setOf(
        "config", "profile", "vo", "gpu-api", "opengl-pbo",
        "vulkan-frame-import", "hwdec", "dovi-profile7", "sub-ass",
        "sub-ass-force-margins", "embeddedfonts", "sub-fonts-dir",
        "sub-auto", "cache", "demuxer-max-bytes", "hr-seek",
    )

    enum class OptionTiming { LIVE, RESTART_REQUIRED, UNKNOWN }

    fun optionTiming(key: String): OptionTiming = when (key.trim().lowercase()) {
        in LIVE_OPTIONS -> OptionTiming.LIVE
        in RESTART_REQUIRED_OPTIONS -> OptionTiming.RESTART_REQUIRED
        else -> OptionTiming.UNKNOWN
    }

    /** Sépare des options validées en (applicables en direct, redémarrage requis, inconnues). */
    fun partitionByTiming(
        options: List<Pair<String, String>>,
    ): Triple<List<Pair<String, String>>, List<Pair<String, String>>, List<Pair<String, String>>> {
        val live = mutableListOf<Pair<String, String>>()
        val restart = mutableListOf<Pair<String, String>>()
        val unknown = mutableListOf<Pair<String, String>>()
        for (option in options) {
            when (optionTiming(option.first)) {
                OptionTiming.LIVE -> live += option
                OptionTiming.RESTART_REQUIRED -> restart += option
                OptionTiming.UNKNOWN -> unknown += option
            }
        }
        return Triple(live, restart, unknown)
    }

    // Options booléennes mpv (yes/no, true/false acceptés par mpv).
    private val BOOLEAN_OPTIONS = setOf(
        "deband", "hdr-compute-peak", "inverse-tone-mapping",
        "correct-downscaling", "sigmoid-upscaling", "deinterlace",
        "target-colorspace-hint", "sub-visibility", "audio-pitch-correction",
        "pause", "mute",
    )

    // Options numériques avec plage plausible. Sans ces bornes, une
    // valeur comme speed=99999, volume=100000 ou brightness=abc était
    // acceptée par le parseur puis rejetée (ou appliquée brutalement)
    // par mpv au démarrage — échec silencieux ou lecture cassée.
    private val NUMERIC_RANGES: Map<String, ClosedFloatingPointRange<Double>> = mapOf(
        "deband-iterations" to 1.0..16.0,
        "deband-threshold" to 0.0..4096.0,
        "deband-range" to 1.0..64.0,
        "deband-grain" to 0.0..4096.0,
        "sharpen" to -2.0..2.0,
        "tone-mapping-param" to 0.0..10.0,
        "target-peak" to 0.0..10_000.0,
        "video-rotate" to 0.0..270.0,
        "brightness" to -100.0..100.0,
        "contrast" to -100.0..100.0,
        "saturation" to -100.0..100.0,
        "gamma" to -100.0..100.0,
        "hue" to -100.0..100.0,
        "sub-delay" to -600.0..600.0,
        "secondary-sub-delay" to -600.0..600.0,
        "audio-delay" to -600.0..600.0,
        "sub-scale" to 0.1..10.0,
        "sub-pos" to 0.0..150.0,
        "sub-border-size" to 0.0..10.0,
        "sub-shadow-offset" to 0.0..10.0,
        "volume" to 0.0..200.0,
        "volume-max" to 100.0..200.0,
        "speed" to 0.1..8.0,
        "demuxer-max-bytes" to 0.0..2_147_483_648.0,
    )

    private val ENUM_OPTIONS: Map<String, Set<String>> = mapOf(
        "tone-mapping" to setOf(
            "auto", "clip", "mobius", "reinhard", "hable", "gamma",
            "linear", "bt.2390", "bt.2446a", "spline", "st2094-40",
            "st2094-10",
        ),
        "gamut-mapping-mode" to setOf(
            "auto", "clip", "perceptual", "relative", "saturation",
            "absolute", "desaturate", "darken", "warn", "linear",
        ),
        "scale" to SCALERS,
        "cscale" to SCALERS,
        "dscale" to SCALERS,
        "tscale" to setOf(
            "oversample", "linear", "catmull_rom", "mitchell", "gaussian",
            "bicubic", "sinc", "lanczos", "spline",
        ),
        "sub-ass-override" to setOf("no", "yes", "force", "scale", "strip"),
        "sub-auto" to setOf("no", "exact", "fuzzy", "all"),
        "keep-open" to setOf("yes", "no", "always"),
        "cache" to setOf("yes", "no", "auto"),
        "hr-seek" to setOf("yes", "no", "always", "default"),
    )

    /** Motif de refus d'une valeur, ou null si elle est plausible. */
    fun valueProblem(key: String, value: String): String? {
        val v = value.trim()
        return when {
            key in BOOLEAN_OPTIONS ->
                if (v.lowercase() in setOf("yes", "no", "true", "false")) null
                else "valeur booléenne attendue (yes/no), reçu « $v »"
            key == "video-rotate" ->
                if (v in setOf("0", "90", "180", "270")) null
                else "rotation attendue parmi 0/90/180/270, reçu « $v »"
            key in NUMERIC_RANGES -> {
                val range = NUMERIC_RANGES.getValue(key)
                val n = v.toDoubleOrNull()
                when {
                    n == null || !n.isFinite() ->
                        "valeur numérique attendue, reçu « $v »"
                    n !in range ->
                        "valeur hors plage (${range.start}..${range.endInclusive}), reçu « $v »"
                    else -> null
                }
            }
            key in ENUM_OPTIONS ->
                if (v.lowercase() in ENUM_OPTIONS.getValue(key)) null
                else "valeur non admise pour cette option, reçu « $v »"
            key in setOf("aid", "sid", "vid") ->
                if (v.lowercase() in setOf("auto", "no") ||
                    (v.toIntOrNull()?.let { it in 0..64 } == true)
                ) null else "identifiant de piste attendu (auto/no/0..64), reçu « $v »"
            key == "sub-color" ->
                if (v.matches(Regex("#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?"))) null
                else "couleur attendue au format #RRGGBB, reçu « $v »"
            else -> null
        }
    }

    // Propriétés qu'une liaison input.conf peut toucher via
    // set/add/multiply/cycle. Sans cette borne, « x set vf … » ou
    // « x cycle vo » passait la liste blanche des commandes et pouvait
    // casser la lecture ou charger un filtre arbitraire.
    private val BINDABLE_PROPERTIES = setOf(
        "pause", "mute", "volume", "speed", "sub-delay", "audio-delay",
        "sub-visibility", "sid", "aid", "vid", "fullscreen", "ontop",
        "deband", "sharpen", "brightness", "contrast", "saturation",
        "gamma", "hue", "sub-scale", "sub-pos", "video-rotate",
        "loop-file", "loop-playlist", "ab-loop-a", "ab-loop-b",
    )

    private fun commandProblem(command: String, rest: String): String? {
        val args = rest.split(Regex("\\s+")).filter(String::isNotEmpty)
        return when (command) {
            "set", "add", "multiply", "cycle" -> {
                val property = args.firstOrNull()?.lowercase()
                when {
                    property == null -> "propriété manquante"
                    property !in BINDABLE_PROPERTIES ->
                        "propriété « $property » non admise en liaison"
                    command != "cycle" && args.size < 2 -> "valeur manquante"
                    // Expansion de propriété ${...}: peut exfiltrer des
                    // chemins/URL dans un show-text ou une valeur.
                    rest.contains("\${") -> "expansion de propriété refusée"
                    else -> null
                }
            }
            "seek" -> {
                val amount = args.firstOrNull()?.toDoubleOrNull()
                if (amount == null || !amount.isFinite() || amount !in -86_400.0..86_400.0) {
                    "déplacement seek invalide ou hors plage"
                } else null
            }
            "show-text" ->
                if (rest.contains("\${")) "expansion de propriété refusée" else null
            "screenshot" ->
                // Pas d'argument chemin : le dossier de capture est celui
                // de l'application, pas celui du fichier de liaisons.
                if (args.isEmpty() || args.all { it in setOf("video", "window", "subtitles") }) null
                else "arguments screenshot refusés"
            else -> null
        }
    }

    private fun boundedLines(raw: String): Pair<List<String>, String?> {
        if (raw.toByteArray(Charsets.UTF_8).size > MAX_BYTES) {
            return emptyList<String>() to
                "fichier trop gros (limite ${MAX_BYTES / 1024} Kio) : rien n'est appliqué"
        }
        val lines = raw.lines()
        if (lines.count { it.isNotBlank() } > MAX_LINES) {
            return emptyList<String>() to
                "trop de lignes (limite $MAX_LINES) : rien n'est appliqué"
        }
        return lines to null
    }
}
