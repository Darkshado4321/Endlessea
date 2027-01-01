package dev.endlesssea.player

import android.content.Context
import android.view.Surface
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import java.io.File
import java.lang.reflect.Method

/**
 * Native libmpv + libass bridge implementing [ExternalPlayerBridge].
 * Uses dev.jdtech.mpv:libmpv via runtime reflection so native ASS/SSA styling,
 * embedded/custom fonts, and hardware decoding work seamlessly when native `.so`
 * libraries are present, with automatic graceful fallback to Media3 + GLSL shaders.
 *
 * Fiabilité (chantier D) :
 *  - [supports] ne promet mpv que si le moteur est **initialisé**. Des
 *    bibliothèques présentes mais un moteur jamais démarré (état actuel
 *    de l'application : `initializeIfNeeded` sans appelant) ne doivent
 *    pas détourner une lecture de Media3 vers un pont qui ne rend rien.
 *  - [isAvailable] ne met en cache que le succès : après le
 *    téléchargement des natifs dans les réglages, le pont doit les voir
 *    sans redémarrage du processus.
 *  - Toutes les options (application, utilisateur, shaders) sont
 *    filtrées avant `init`: une option invalide posée telle quelle
 *    faisait échouer mpv en silence ou, pire, pouvait charger un script.
 *  - Un échec d'initialisation détruit l'instance partielle, marque
 *    [MpvRuntimeStatus.Reason.INIT_FAILED] (repli Media3 visible) et
 *    laisse un nouvel essai possible.
 *  - [release] met à jour [MpvRuntimeStatus]: sans cela les réglages
 *    d'image restaient « actifs » après la destruction du moteur.
 */
/** Bilan d'initialisation libmpv : ce qui a été posé, ce qui a été écarté et pourquoi. */
data class MpvInitReport(
    val voBackend: String,
    val optionsApplied: List<String> = emptyList(),
    val optionsDropped: List<String> = emptyList(),
    val shadersApplied: Int = 0,
    val shadersDropped: List<String> = emptyList(),
    val anime4kBlockedByGpuNext: Boolean = false,
) {
    /** Phrase affichable quand quelque chose a été écarté, sinon vide. */
    fun notice(): String = buildString {
        if (anime4kBlockedByGpuNext) {
            append("Anime4K est incompatible avec gpu-next : ses shaders n'ont pas été appliqués. ")
        }
        val otherDropped = shadersDropped.filterNot { it.contains("anime4k", ignoreCase = true) }
        if (otherDropped.isNotEmpty()) {
            append("Shaders non appliqués : ${otherDropped.joinToString(", ")}. ")
        }
        if (optionsDropped.isNotEmpty()) {
            append("Options mpv refusées : ${optionsDropped.joinToString(", ")}.")
        }
    }.trim()
}

/** Bilan d'application d'options à un moteur déjà initialisé (ou non). */
data class MpvLiveApplyResult(
    val applied: List<String> = emptyList(),
    val refusedByEngine: List<String> = emptyList(),
    val restartRequired: List<String> = emptyList(),
    val unknown: List<String> = emptyList(),
    val notAppliedEngineInactive: List<String> = emptyList(),
    val inactiveReason: String = "",
) {
    val allApplied: Boolean
        get() = refusedByEngine.isEmpty() && restartRequired.isEmpty() &&
            unknown.isEmpty() && notAppliedEngineInactive.isEmpty()

    /** Phrase affichable quand tout n'a pas été appliqué, sinon vide. */
    fun notice(): String = buildString {
        if (notAppliedEngineInactive.isNotEmpty()) {
            append(inactiveReason.ifBlank { "Moteur mpv inactif : réglages non appliqués." })
            append(' ')
        }
        if (restartRequired.isNotEmpty()) {
            append("Redémarrage du moteur requis pour : ${restartRequired.joinToString(", ")}. ")
        }
        if (refusedByEngine.isNotEmpty()) {
            append("Refusées par mpv : ${refusedByEngine.joinToString(", ")}. ")
        }
        if (unknown.isNotEmpty()) {
            append("Options inconnues ou invalides : ${unknown.joinToString(", ")}.")
        }
    }.trim()
}

class LibMpvPlayerBridge(context: Context) : ExternalPlayerBridge {
    private val appContext = context.applicationContext
    override val engineId: String = "libmpv"

    private val mpvClass: Class<*>? by lazy {
        runCatching { Class.forName("is.xyz.mpv.MPVLib") }
            .recoverCatching { Class.forName("dev.jdtech.mpv.MPVLib") }
            .getOrNull()
    }

    @Volatile
    private var initialized = false

    /** Vrai seulement après un `init` réussi et avant [release]. */
    val isInitialized: Boolean get() = initialized

    /**
     * Dernier rapport d'initialisation : options/shaders réellement posés
     * et écartés (incompatibilités comprises). Sans lui, un shader
     * Anime4K écarté sous gpu-next ou une option invalide disparaissait
     * en silence — exactement le « réglage sans effet » signalé.
     */
    @Volatile
    var lastInitReport: MpvInitReport? = null
        private set

    @Volatile
    private var nativesLoaded = false

    override fun isAvailable(): Boolean {
        if (nativesLoaded) return true
        val clazz = mpvClass
        if (clazz == null) {
            MpvRuntimeStatus.markNativesPresent(false)
            return false
        }
        // L'ancien code considerait MPV disponible des lors que la CLASSE
        // existait, meme si la bibliotheque native n'avait pas pu etre
        // chargee. Depuis que les.so sont telecharges a la demande, ce repli
        // est faux : la classe est toujours la, les natifs pas forcement, et
        // l'application aurait annonce un lecteur avance inexistant avant
        // d'echouer a la lecture. La disponibilite exige desormais un
        // chargement natif reussi.
        // Seul le succès est mémorisé : un échec avant téléchargement des
        // natifs ne doit pas condamner le pont jusqu'au redémarrage.
        val ok = runCatching {
            System.loadLibrary("mpv")
            true
        }.getOrElse {
            // Absent de l'APK : tenter les bibliotheques installees a part.
            MpvNativeInstaller.loadInstalled(appContext)
        }
        if (ok) nativesLoaded = true
        // §image : la presence des natifs conditionne l'activation des
        // reglages d'image, qui sans eux n'ont aucun effet.
        // Chantier G : des.so installés mais refusés au chargement ne
        // sont pas « absents » — le dire évite un re-téléchargement inutile.
        if (!ok && MpvNativeInstaller.isInstalled(appContext)) {
            MpvRuntimeStatus.markNativesUnloadable()
        } else {
            MpvRuntimeStatus.markNativesPresent(ok)
        }
        return ok
    }

    override fun supports(link: VideoLink): Boolean {
        // Natifs présents ≠ moteur prêt. Tant que personne n'a initialisé
        // le pont, la réponse honnête est non : Media3 assure la lecture.
        if (!initialized) return false
        return link.subtitles.any {
            it.format == dev.endlesssea.extensions.api.model.SubtitleFormat.ASS ||
                it.format == dev.endlesssea.extensions.api.model.SubtitleFormat.SSA
        } || link.streamType != StreamType.DASH
    }

    /**
     * @param renderOptions options d'image a poser avant `init`
     *   (voir `HdrToysConfigGenerator.buildMpvOptions`).
     * @param shaderPaths shaders de remasterisation DEJA installes sur le
     *   disque, dans l'ordre d'application.
     */
    @Synchronized
    fun initializeIfNeeded(
        config: PlayerRenderConfig,
        fontsDir: String? = null,
        renderOptions: List<Pair<String, String>> = emptyList(),
        shaderPaths: List<String> = emptyList(),
        // §es-103 : options mpv.conf utilisateur déjà validées en liste
        // blanche (MpvUserConfig) ; re-filtrées ici par défense en
        // profondeur, posées après les options de l'application.
        userOptions: List<Pair<String, String>> = emptyList(),
    ): Boolean {
        if (initialized) return true
        if (!isAvailable()) return false
        val clazz = mpvClass ?: return false
        var created = false
        return runCatching {
            clazz.getMethod("create", Context::class.java).invoke(null, appContext)
            created = true
            setOptionString("config", "no")
            setOptionString("sub-ass", "yes")
            setOptionString("sub-ass-force-margins", "no")
            setOptionString("embeddedfonts", "yes")
            fontsDir?.takeIf { isPlausiblePath(it) }
                ?.let { setOptionString("sub-fonts-dir", it) }
            // Chantier G : les options viennent du backend **résolu**
            // (vo/gpu-api/décodeur/PBO arbitrés par PlayerRenderPolicy),
            // pas des valeurs brutes de la config. Avant, gpu-next sans
            // Vulkan partait sans le correctif opengl-pbo, mediacodecEmbed
            // était ignoré, HW+ était posé même sans chemin zéro-copie, et
            // attachSurface(config) initialisait sans aucune option
            // d'image. « config=no » empêche libmpv de lire un fichier :
            // poser les options une par une est la seule voie.
            val backend = PlayerRenderPolicy.resolve(
                config = config,
                vulkanSupported = PlayerRenderPolicy.isVulkanSupported(appContext),
                mpvActive = true,
            )
            val requestedOptions = HdrToysConfigGenerator.buildMpvOptions(config, backend) +
                renderOptions
            val appOptions = sanitizeAppOptions(requestedOptions)
            val cleanUserOptions = MpvUserConfig.sanitizeOptions(userOptions)
            appOptions.forEach { (key, value) -> setOptionString(key, value) }
            cleanUserOptions.forEach { (key, value) -> setOptionString(key, value) }
            val finalVo = (cleanUserOptions + appOptions).lastOrNull { it.first == "vo" }?.second
                ?: backend.mpvVoBackend
            // Chaine de remasterisation : les shaders doivent etre des
            // fichiers sur le disque, libmpv ne sait pas lire dans un APK.
            // Un chemin absent ou illisible faisait échouer la chaîne
            // entière ; on ne pose que les fichiers réellement présents.
            val presentShaders = sanitizeShaderPaths(shaderPaths) { File(it).isFile }
            // Incompatibilités connues, écartées **visiblement** (rapport
            // ci-dessous) plutôt que posées puis ignorées par mpv :
            // Anime4K sous gpu-next (refus inconditionnel côté la référence),
            // tout shader sous mediacodec_embed (pas de passe GL).
            val (shaders, droppedShaders) = presentShaders.partition { path ->
                when {
                    finalVo == "mediacodec_embed" -> false
                    finalVo == "gpu-next" && path.contains("anime4k", ignoreCase = true) -> false
                    else -> true
                }
            }
            if (shaders.isNotEmpty()) {
                val chain = RemasterPreset.glslShadersOption(shaders)
                if (chain.isNotEmpty()) setOptionString("glsl-shaders", chain)
            }
            val appliedKeys = (appOptions + cleanUserOptions).map { it.first }.distinct()
            lastInitReport = MpvInitReport(
                voBackend = finalVo,
                optionsApplied = appliedKeys,
                optionsDropped = (requestedOptions + userOptions)
                    .map { it.first.trim().lowercase() }
                    .filter { it !in appliedKeys }
                    .distinct(),
                shadersApplied = shaders.size,
                shadersDropped = droppedShaders.map { File(it).name },
                anime4kBlockedByGpuNext = finalVo == "gpu-next" &&
                    droppedShaders.any { it.contains("anime4k", ignoreCase = true) },
            )
            clazz.getMethod("init").invoke(null)
            initialized = true
            // §image : l'ecran de reglages s'aligne sur cet etat. Tant que
            // cette ligne n'est pas atteinte, les reglages d'image sont
            // presentes comme inactifs plutot que faussement reglables.
            MpvRuntimeStatus.markInitialized(true)
            true
        }.onFailure { err ->
            EsLog.e(
                "Player",
                "LibMpvBridge",
                "Initialisation libmpv impossible, repli Media3",
                (err.message ?: err.javaClass.simpleName).take(240),
                recoverable = true,
            )
            // Instance partielle : la détruire, sinon un nouvel essai
            // rappellerait `create` sur un moteur à moitié initialisé.
            if (created) runCatching { clazz.getMethod("destroy").invoke(null) }
            initialized = false
            MpvRuntimeStatus.markInitFailed()
        }.getOrDefault(false)
    }

    /**
     * Applique des options au moteur **actif** quand c'est possible
     * (chantier G). Avant, tout changement de réglage mpv après
     * l'initialisation partait soit nulle part, soit en `setOptionString`
     * aveugle dont le résultat était ignoré.
     *
     * Rend un bilan explicite : appliquées, refusées par mpv, exigeant un
     * redémarrage du moteur (vo/gpu-api/hwdec…), inconnues. Si le moteur
     * n'est pas initialisé, rien n'est « appliqué » : tout est rendu en
     * [MpvLiveApplyResult.notAppliedEngineInactive] avec le motif, pour
     * que l'écran annonce le repli Media3 au lieu d'un faux succès.
     */
    fun applyLiveOptions(options: List<Pair<String, String>>): MpvLiveApplyResult {
        val clean = sanitizeAppOptions(options) + MpvUserConfig.sanitizeOptions(options)
        val deduped = clean.distinctBy { it.first }
        if (!initialized) {
            return MpvLiveApplyResult(
                notAppliedEngineInactive = deduped.map { it.first },
                inactiveReason = MpvRuntimeStatus.explanation(),
            )
        }
        val (live, restart, unknown) = MpvUserConfig.partitionByTiming(deduped)
        val applied = mutableListOf<String>()
        val refused = mutableListOf<String>()
        for ((key, value) in live) {
            if (setOptionString(key, value)) applied += key else refused += key
        }
        val droppedAtSanitize = options.map { it.first.trim().lowercase() }
            .filter { key -> deduped.none { it.first == key } }
        return MpvLiveApplyResult(
            applied = applied,
            refusedByEngine = refused,
            restartRequired = restart.map { it.first },
            unknown = (unknown.map { it.first } + droppedAtSanitize).distinct(),
        )
    }

    fun attachSurface(surface: Surface?): Boolean {
        if (!initialized) return false
        val clazz = mpvClass ?: return false
        return runCatching {
            if (surface == null) {
                invokeMethod(clazz, "detachSurface")
            } else {
                invokeMethod(clazz, "attachSurface", arrayOf(Surface::class.java), arrayOf(surface))
            }
            true
        }.getOrDefault(false)
    }

    override fun attachSurface(context: Context, surface: Surface, config: PlayerRenderConfig) {
        // L'interface promettait une attache qui ne faisait rien (seule la
        // surcharge à un argument existait) : écran noir si un appelant
        // passait par le contrat. On initialise au besoin, puis on attache.
        if (!initialized && !initializeIfNeeded(config)) return
        attachSurface(surface)
    }

    override fun detachSurface() {
        attachSurface(null)
    }

    override fun loadMedia(link: VideoLink, positionMs: Long) {
        if (!initialized) return
        // En-têtes du lien : sans eux, les sources protégées répondent
        // 403 dans mpv comme dans un lecteur externe.
        val headers = ExternalPlayerLaunch.sanitizeHeaders(link.headers)
        if (headers.isNotEmpty()) {
            // Bornée pour rester sous la limite d'option du pont : une
            // chaîne trop longue serait rejetée en silence et la lecture
            // partirait sans en-têtes.
            val fields = StringBuilder()
            for ((k, v) in headers) {
                val part = "$k: $v"
                if (fields.length + part.length + 1 > 3_500) break
                if (fields.isNotEmpty()) fields.append(',')
                fields.append(part)
            }
            if (fields.isNotEmpty()) {
                setOptionString("http-header-fields", fields.toString())
            }
        }
        val startSec = (positionMs.coerceIn(0L, MAX_POSITION_MS) / 1_000.0)
        if (startSec > 0.0) {
            command("loadfile", link.url, "replace", "-1", "start=$startSec")
        } else {
            command("loadfile", link.url, "replace")
        }
        link.subtitles.take(ExternalPlayerLaunch.MAX_SUBTITLES).forEach { sub ->
            if (isPlausiblePath(sub.url) || sub.url.startsWith("http")) {
                command("sub-add", sub.url, "auto", sub.label.ifBlank { sub.lang })
            }
        }
    }

    override fun setPaused(paused: Boolean) {
        if (!initialized) return
        setPropertyBoolean("pause", paused)
    }

    override fun seekTo(positionMs: Long) {
        if (!initialized) return
        val sec = positionMs.coerceIn(0L, MAX_POSITION_MS) / 1_000.0
        command("seek", sec.toString(), "absolute")
    }

    /**
     * Position courante en ms, pour la barre de lecture.
     *
     * Le pont n'exposait aucun lecteur de propriété : sans lui, un
     * rendu mpv réel ne pouvait pas mettre à jour la position (la
     * barre restait figée à 0). On lit `time-pos` par réflexion ;
     * un moteur qui n'expose pas le getter (ou un échec) rend 0,
     * jamais une exception.
     */
    fun currentPositionMs(): Long {
        if (!initialized) return 0L
        val clazz = mpvClass ?: return 0L
        return runCatching {
            val m = clazz.getMethod("getPropertyDouble", String::class.java)
            val sec = m.invoke(null, "time-pos")
            (sec as? Number)?.toDouble()?.coerceAtLeast(0.0)?.toLong() ?: 0L
        }.getOrDefault(0L)
    }

    override fun setSpeed(speed: Float) {
        if (!initialized || !speed.isFinite()) return
        setPropertyDouble("speed", speed.coerceIn(0.1f, 8f).toDouble())
    }

    override fun setAssOverrideMode(mode: String) {
        if (!initialized) return
        setOptionString("sub-ass-override", assOverrideOrDefault(mode))
    }

    override fun setCustomFontDir(path: String?) {
        if (!initialized) return
        path?.takeIf { isPlausiblePath(it) }?.let { setOptionString("sub-fonts-dir", it) }
    }

    override fun addSubtitle(path: String) {
        if (!initialized) return
        if (isPlausiblePath(path) || path.startsWith("http")) {
            command("sub-add", path, "auto")
        }
    }

    fun configureAssAndFonts(fontsDir: String?, overrideMode: String) {
        if (!initialized) return
        setOptionString("sub-ass", "yes")
        setOptionString("sub-ass-override", assOverrideOrDefault(overrideMode))
        fontsDir?.takeIf { isPlausiblePath(it) }
            ?.let { setOptionString("sub-fonts-dir", it) }
    }

    override fun setAudioDelayMs(delayMs: Long) {
        if (!initialized) return
        setPropertyDouble("audio-delay", clampDelayMs(delayMs) / 1000.0)
    }

    override fun setSubtitleDelayMs(delayMs: Long) {
        setSubDelayMs(delayMs)
    }

    fun setSubDelayMs(ms: Long) {
        if (!initialized) return
        setPropertyDouble("sub-delay", clampDelayMs(ms) / 1000.0)
    }

    fun command(vararg args: String): Boolean {
        if (!initialized || args.isEmpty() || args.size > MAX_COMMAND_ARGS) return false
        // Liste blanche : ce pont ne doit pas devenir un moyen d'exécuter
        // `load-script`, `run` ou un `set` arbitraire depuis un réglage.
        if (args[0] !in ALLOWED_COMMANDS) return false
        if (args.any { it.length > MAX_ARG_CHARS || it.any({ c -> c.isISOControl() }) }) return false
        val clazz = mpvClass ?: return false
        return runCatching {
            val m = clazz.getMethod("command", Array<String>::class.java)
            isSuccessCode(m.invoke(null, args))
        }.getOrDefault(false)
    }

    fun setOptionString(name: String, value: String): Boolean {
        // Même garde que l'initialisation : seules les options connues de
        // l'application ou de la liste blanche utilisateur passent.
        val key = name.trim().lowercase()
        if (key !in APP_OPTIONS && key !in MpvUserConfig.ALLOWED_OPTIONS &&
            key != "http-header-fields"
        ) return false
        if (value.length > MAX_OPTION_VALUE_CHARS ||
            value.any({ c -> c.isISOControl() })
        ) return false
        val clazz = mpvClass ?: return false
        return runCatching {
            val m = clazz.getMethod("setOptionString", String::class.java, String::class.java)
            isSuccessCode(m.invoke(null, key, value))
        }.getOrDefault(false)
    }

    private fun setPropertyDouble(name: String, value: Double): Boolean {
        if (!value.isFinite()) return false
        val clazz = mpvClass ?: return false
        return runCatching {
            val m = clazz.getMethod("setPropertyDouble", String::class.java, Double::class.javaPrimitiveType)
            isSuccessCode(m.invoke(null, name, value))
        }.getOrDefault(false)
    }

    private fun setPropertyBoolean(name: String, value: Boolean): Boolean {
        val clazz = mpvClass ?: return false
        return runCatching {
            val m = clazz.getMethod(
                "setPropertyBoolean", String::class.java, Boolean::class.javaPrimitiveType,
            )
            isSuccessCode(m.invoke(null, name, value))
        }.getOrDefault(false)
    }

    private fun invokeMethod(
        clazz: Class<*>,
        name: String,
        paramTypes: Array<Class<*>> = emptyArray(),
        args: Array<Any> = emptyArray(),
    ) {
        val m: Method = clazz.getMethod(name, *paramTypes)
        m.invoke(null, *args)
    }

    @Synchronized
    override fun release() {
        if (!initialized) {
            MpvRuntimeStatus.markInitialized(false)
            return
        }
        val clazz = mpvClass
        initialized = false
        lastInitReport = null
        // Sans ceci, les réglages d'image restaient annoncés actifs alors
        // que le moteur n'existait plus (réglage fantôme).
        MpvRuntimeStatus.markInitialized(false)
        if (clazz != null) {
            runCatching { clazz.getMethod("destroy").invoke(null) }
        }
    }

    companion object {
        private const val MAX_POSITION_MS = 24L * 60 * 60 * 1_000
        private const val MAX_COMMAND_ARGS = 8
        private const val MAX_ARG_CHARS = 4_096
        private const val MAX_OPTION_VALUE_CHARS = 4_096
        const val MAX_SHADERS = 16

        private val ALLOWED_COMMANDS = setOf(
            "loadfile", "seek", "cycle", "set", "add", "sub-add",
            "sub-remove", "playlist-next", "playlist-prev", "frame-step",
            "frame-back-step", "ab-loop", "screenshot", "stop",
        )

        /** Options que l'application elle-même peut poser avant `init`. */
        val APP_OPTIONS: Set<String> = setOf(
            "config", "profile", "vo", "gpu-api", "opengl-pbo",
            "vulkan-frame-import", "hwdec", "keep-open", "dovi-profile7",
            "deband", "deband-iterations", "deband-threshold",
            "deband-range", "deband-grain", "tone-mapping", "target-peak",
            "hdr-compute-peak", "gamut-mapping-mode",
            "inverse-tone-mapping", "sharpen", "sub-ass",
            "sub-ass-force-margins", "sub-ass-override", "embeddedfonts",
            "sub-fonts-dir", "glsl-shaders",
        )

        private val APP_ENUM_VALUES: Map<String, Set<String>> = mapOf(
            "vo" to setOf("gpu", "gpu-next", "mediacodec_embed"),
            "gpu-api" to setOf("opengl", "vulkan", "direct"),
            "hwdec" to setOf(
                "auto-copy", "auto", "no", "mediacodec-copy", "mediacodec",
                "auto-safe",
            ),
            "opengl-pbo" to setOf("yes", "no"),
            "vulkan-frame-import" to setOf("auto", "direct", "compute", "fragment"),
            "config" to setOf("yes", "no"),
            "sub-ass" to setOf("yes", "no"),
            "sub-ass-force-margins" to setOf("yes", "no"),
            "embeddedfonts" to setOf("yes", "no"),
        )

        /**
         * Filtre les options d'application : clés connues, valeurs
         * plausibles (énumérations et plages partagées avec
         * [MpvUserConfig]), doublons réduits à la dernière valeur.
         * Logique pure, testable sans natifs.
         */
        fun sanitizeAppOptions(
            options: List<Pair<String, String>>,
        ): List<Pair<String, String>> {
            val out = mutableListOf<Pair<String, String>>()
            for ((rawKey, rawValue) in options) {
                val key = rawKey.trim().lowercase()
                val value = rawValue.trim()
                if (key !in APP_OPTIONS) continue
                if (value.isEmpty() || value.length > 512) continue
                if (value.any({ c -> c.isISOControl() })) continue
                val allowed = APP_ENUM_VALUES[key]
                if (allowed != null && value.lowercase() !in allowed) continue
                if (key in MpvUserConfig.ALLOWED_OPTIONS &&
                    MpvUserConfig.valueProblem(key, value) != null
                ) continue
                out.removeAll { it.first == key }
                out += key to value
            }
            return out
        }

        /**
         * Ne garde que les shaders réellement présents, bornés en nombre.
         * Un chemin contenant `:` casserait le séparateur de la chaîne
         * `glsl-shaders` et ferait échouer toute la chaîne.
         */
        fun sanitizeShaderPaths(
            paths: List<String>,
            exists: (String) -> Boolean,
        ): List<String> = paths
            .map { it.trim() }
            .filter { path ->
                path.isNotEmpty() && path.length <= 1_024 &&
                    !path.contains(':') && !path.contains('\n') &&
                    (path.endsWith(".glsl", ignoreCase = true) ||
                        path.endsWith(".hook", ignoreCase = true)) &&
                    exists(path)
            }
            .distinct()
            .take(MAX_SHADERS)

        /** Délai audio/sous-titres borné : ±10 min, comme mpv.conf. */
        fun clampDelayMs(delayMs: Long): Long = delayMs.coerceIn(-600_000L, 600_000L)

        fun assOverrideOrDefault(mode: String): String =
            mode.trim().lowercase()
                .takeIf { it in setOf("no", "yes", "force", "scale", "strip") }
                ?: "no"

        fun isPlausiblePath(path: String): Boolean =
            path.isNotBlank() && path.length <= 1_024 &&
                path.none({ c -> c.isISOControl() })

        /** mpv rend un code d'erreur entier (0 = succès) ou rien. */
        internal fun isSuccessCode(result: Any?): Boolean =
            result == null || result == true ||
                (result is Number && result.toInt() == 0)
    }
}
