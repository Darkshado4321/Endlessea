package dev.endlesssea.player

import android.content.Context
import android.view.Surface
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import java.lang.reflect.Method

/**
 * Native libmpv + libass bridge implementing [ExternalPlayerBridge].
 * Uses dev.jdtech.mpv:libmpv via runtime reflection so native ASS/SSA styling,
 * embedded/custom fonts, and hardware decoding work seamlessly when native `.so`
 * libraries are present, with automatic graceful fallback to Media3 + GLSL shaders.
 */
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

    /**
     * §mpv-rendu-réel : le pont a-t-il réellement chargé libmpv ? EsPlayer s'en
     * sert pour décider s'il peut confier le rendu à mpv (sinon Media3 reste
     * aux commandes, sans régression).
     */
    val isInitialized: Boolean get() = initialized

    @Volatile
    private var nativeReady: Boolean? = null

    override fun isAvailable(): Boolean {
        nativeReady?.let { return it }
        val clazz = mpvClass
        if (clazz == null) {
            nativeReady = false
            return false
        }
        // L'ancien code considerait MPV disponible des lors que la CLASSE
        // existait, meme si la bibliotheque native n'avait pas pu etre
        // chargee. Depuis que les .so sont telecharges a la demande, ce repli
        // est faux : la classe est toujours la, les natifs pas forcement, et
        // l'application aurait annonce un lecteur avance inexistant avant
        // d'echouer a la lecture. La disponibilite exige desormais un
        // chargement natif reussi.
        val ok = runCatching {
            System.loadLibrary("mpv")
            true
        }.getOrElse {
            // Absent de l'APK : tenter les bibliotheques installees a part.
            MpvNativeInstaller.loadInstalled(appContext)
        }
        nativeReady = ok
        // §image : la presence des natifs conditionne l'activation des
        // reglages d'image, qui sans eux n'ont aucun effet.
        MpvRuntimeStatus.markNativesPresent(ok)
        return ok
    }

    override fun supports(link: VideoLink): Boolean {
        if (!isAvailable()) return false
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
    fun initializeIfNeeded(
        config: PlayerRenderConfig,
        fontsDir: String? = null,
        renderOptions: List<Pair<String, String>> = emptyList(),
        shaderPaths: List<String> = emptyList(),
    ): Boolean {
        if (!isAvailable()) return false
        if (initialized) return true
        val clazz = mpvClass ?: return false
        return runCatching {
            clazz.getMethod("create", Context::class.java).invoke(null, appContext)
            setOptionString("config", "no")
            setOptionString("vo", if (config.gpuNext) "gpu-next" else "gpu")
            setOptionString("gpu-api", if (config.useVulkan) "vulkan" else "opengl")
            setOptionString("hwdec", config.requestedDecoder.confValue.ifBlank { "auto-copy" })
            setOptionString("sub-ass", "yes")
            setOptionString("sub-ass-force-margins", "no")
            setOptionString("embeddedfonts", "yes")
            fontsDir?.takeIf { it.isNotBlank() }?.let { setOptionString("sub-fonts-dir", it) }
            // §image : AUDIT — « config=no » ci-dessus empeche libmpv de lire
            // le moindre fichier de configuration. Les reglages d'image
            // (tone mapping, deband, nettete) etaient donc generes, affiches
            // en apercu dans les reglages, et jamais appliques. On les pose
            // maintenant un par un, seule voie qui fonctionne avec config=no.
            renderOptions.forEach { (key, value) ->
                runCatching { setOptionString(key, value) }
            }
            // Chaine de remasterisation : les shaders doivent etre des
            // fichiers sur le disque, libmpv ne sait pas lire dans un APK.
            if (shaderPaths.isNotEmpty()) {
                val chain = RemasterPreset.glslShadersOption(shaderPaths)
                if (chain.isNotEmpty()) runCatching { setOptionString("glsl-shaders", chain) }
            }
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
            initialized = false
            MpvRuntimeStatus.markInitialized(false)
        }.getOrDefault(false)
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
        setOptionString("sub-ass-override", overrideMode.ifBlank { "no" })
        fontsDir?.takeIf { it.isNotBlank() }?.let { setOptionString("sub-fonts-dir", it) }
    }

    override fun setAudioDelayMs(delayMs: Long) {
        if (!initialized) return
        setPropertyDouble("audio-delay", delayMs / 1000.0)
    }

    override fun setSubtitleDelayMs(delayMs: Long) {
        setSubDelayMs(delayMs)
    }

    fun setSubDelayMs(ms: Long) {
        if (!initialized) return
        setPropertyDouble("sub-delay", ms / 1000.0)
    }

    fun command(vararg args: String): Boolean {
        if (!initialized) return false
        val clazz = mpvClass ?: return false
        return runCatching {
            val m = clazz.getMethod("command", Array<String>::class.java)
            m.invoke(null, args)
            true
        }.getOrDefault(false)
    }

    fun setOptionString(name: String, value: String): Boolean {
        val clazz = mpvClass ?: return false
        return runCatching {
            val m = clazz.getMethod("setOptionString", String::class.java, String::class.java)
            m.invoke(null, name, value)
            true
        }.getOrDefault(false)
    }

    /** Borne de sûreté pour les conversions position → secondes (24 h). */
    private val MAX_POSITION_MS = 86_400_000L

    /**
     * Un chemin utilisable par mpv : non vide, sans caractère de contrôle, pas
     * démesuré. Évite de passer une chaîne vide ou un blob binaire à
     * `sub-add`, que mpv rejetterait en silence.
     */
    private fun isPlausiblePath(path: String?): Boolean {
        val p = path?.trim().orEmpty()
        if (p.isEmpty() || p.length > 4096) return false
        return p.none { it.code < 0x20 || it.code == 0x7F }
    }

    /** Modes `sub-ass-override` acceptés par mpv ; tout le reste retombe sur « yes ». */
    private fun assOverrideOrDefault(mode: String): String =
        mode.trim().lowercase().takeIf {
            it in setOf("no", "yes", "scale", "force", "strip")
        } ?: "yes"

    /** Propriété booléenne mpv (`set_property <nom> <flag>`). */
    private fun setPropertyBoolean(name: String, value: Boolean): Boolean {
        val clazz = mpvClass ?: return false
        return runCatching {
            invokeMethod(
                clazz,
                "setPropertyBoolean",
                arrayOf(String::class.java, Boolean::class.javaPrimitiveType!!),
                arrayOf<Any>(name, value),
            )
            true
        }.getOrDefault(false)
    }

    private fun setPropertyDouble(name: String, value: Double): Boolean {
        val clazz = mpvClass ?: return false
        return runCatching {
            val m = clazz.getMethod("setPropertyDouble", String::class.java, Double::class.javaPrimitiveType)
            m.invoke(null, name, value)
            true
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

    override fun release() {
        if (!initialized) return
        val clazz = mpvClass
        initialized = false
        if (clazz != null) {
            runCatching { clazz.getMethod("destroy").invoke(null) }
        }
    }
}
