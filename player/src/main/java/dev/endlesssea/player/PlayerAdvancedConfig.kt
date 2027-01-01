package dev.endlesssea.player

import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import java.util.Locale

enum class PlayerProfile(val id: String, val label: String) {
    FAST("fast", "Fast"),
    DEFAULT("default", "Default"),
    HIGH_QUALITY("high-quality", "High Quality"),
    GPU_HQ("gpu-hq", "GPU HQ"),
    LOW_LATENCY("low-latency", "Low Latency"),
    SW_FAST("sw-fast", "SW Fast");

    companion object {
        fun of(id: String?): PlayerProfile = entries.firstOrNull { it.id == id } ?: FAST
    }
}

enum class RequestedDecoder(val id: String, val label: String, val confValue: String) {
    AUTO_POLICY("", "Auto (politique de rendu)", ""),
    AUTO_COPY("auto-copy", "Auto (auto-copy)", "auto-copy"),
    AUTO("auto", "Auto (auto)", "auto"),
    SW("no", "SW (no)", "no"),
    HW("mediacodec-copy", "HW (mediacodec-copy)", "mediacodec-copy"),
    HW_PLUS("mediacodec", "HW+ (mediacodec zéro-copie)", "mediacodec");

    companion object {
        fun of(id: String?): RequestedDecoder = entries.firstOrNull { it.id == id } ?: AUTO_POLICY
    }
}

enum class VulkanFrameImport(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    DIRECT("direct", "Direct (direct sampling)"),
    COMPUTE("compute", "Compute (compute shader)"),
    FRAGMENT("fragment", "Fragment (fragment shader)");

    companion object {
        fun of(id: String?): VulkanFrameImport = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class DoviProfile7Mode(val id: String, val label: String) {
    AUTOMATIC("automatic", "Automatic"),
    PRESERVE("preserve", "Preserve (enhancement layer)"),
    HDR10("hdr10", "Hdr10 (base HDR10 seule)"),
    PROFILE81("profile81", "Profile81 (convertir 8.1)");

    companion object {
        fun of(id: String?): DoviProfile7Mode = entries.firstOrNull { it.id == id } ?: AUTOMATIC
    }
}

enum class PlaybackEngineChoice(val id: String, val label: String) {
    AUTO("auto", "Auto (routage intelligent)"),

    // Chantier G : « Lecteur avancé » laissait croire à un second moteur
    // toujours présent. En réalité PLAYER ne joue en libmpv que si le pont
    // est initialisé ; sinon c'est Media3 (effets GPU Media3 compris).
    PLAYER("player", "Avancé · mpv si actif, sinon Media3"),
    NATIVE("native", "Media3 (natif)");

    companion object {
        fun of(id: String?): PlaybackEngineChoice = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class DebandMode(val id: String, val label: String) {
    NONE("none", "Désactivé"),
    CPU("cpu", "CPU"),
    GPU("gpu", "GPU");

    companion object {
        fun of(id: String?): DebandMode = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class HdrScreenMode(val id: String, val label: String) {
    OFF("off", "Désactivé"),
    LINEAR("linear", "Linear"),
    PQ("pq", "PQ (ST.2084)"),
    HLG("hlg", "HLG"),
    BT2020("bt2020", "BT.2020"),
    LINEAR_HDR("linear_hdr", "Linear HDR");

    companion object {
        fun of(id: String?): HdrScreenMode = entries.firstOrNull { it.id == id } ?: OFF
    }
}

enum class HdrToysToneMapper(val id: String, val label: String, val shaderMode: Int) {
    ASTRA("astra", "ASTRA (adaptatif perceptuel)", 1),
    BT2390("bt2390", "BT.2390", 2),
    REINHARD("reinhard", "Reinhard", 3),
    LINEAR("linear", "Linear", 4);

    companion object {
        fun of(id: String?): HdrToysToneMapper = entries.firstOrNull { it.id == id } ?: ASTRA
    }
}

enum class HdrToysGamutMapper(val id: String, val label: String, val shaderMode: Int) {
    BOTTOSSON("bottosson", "Bottosson", 1),
    CLIP("clip", "Clip", 2),
    JEDYPOD("jedypod", "Jedypod", 3);

    companion object {
        fun of(id: String?): HdrToysGamutMapper = entries.firstOrNull { it.id == id } ?: BOTTOSSON
    }
}

enum class NativeToneMapper(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    CLIP("clip", "Clip"),
    MOBIUS("mobius", "Mobius"),
    REINHARD("reinhard", "Reinhard"),
    HABLE("hable", "Hable"),
    GAMMA("gamma", "Gamma"),
    LINEAR("linear", "Linear"),
    SPLINE("spline", "Spline"),
    BT2390("bt2390", "BT.2390"),
    BT2446A("bt2446a", "BT.2446a"),
    ST2094_40("st2094-40", "ST2094-40"),
    ST2094_10("st2094-10", "ST2094-10");

    /**
     * Valeur attendue par mpv. L'id stocké (« bt2390 ») n'est pas une
     * valeur mpv valide (« bt.2390 ») : l'option générée était écartée
     * en silence par la validation du pont, réglage sans effet.
     * L'id stocké ne change pas (préférences préservées).
     */
    val mpvValue: String
        get() = when (this) {
            BT2390 -> "bt.2390"
            BT2446A -> "bt.2446a"
            else -> id
        }

    companion object {
        fun of(id: String?): NativeToneMapper = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class GamutMappingMode(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    CLIP("clip", "Clip"),
    PERCEPTUAL("perceptual", "Perceptual"),
    RELATIVE("relative", "Relative"),
    SATURATION("saturation", "Saturation"),
    ABSOLUTE("absolute", "Absolute"),
    DESATURATE("desaturate", "Desaturate"),
    DARKEN("darken", "Darken"),
    WARN("warn", "Warn"),
    LINEAR("linear", "Linear");

    companion object {
        fun of(id: String?): GamutMappingMode = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

data class AstraParams(
    val refWhite: Float = 203f,
    val contrastRatio: Float = 1000f,
    val autoExpAnchor: Float = 0.6f,
    val autoExpLimitNeg: Float = 2.3f,
    val autoExpLimitPos: Float = 0f,
    val autoExpLimitInput: Boolean = true,
    val exposureValue: Float = 0f,
    val shadowWeight: Float = 0.4f,
)

data class PlayerRenderConfig(
    val profile: PlayerProfile = PlayerProfile.FAST,
    val tryHwDec: Boolean = true,
    val requestedDecoder: RequestedDecoder = RequestedDecoder.AUTO_POLICY,
    val mediacodecEmbed: Boolean = false,
    val gpuNext: Boolean = false,
    val useVulkan: Boolean = false,
    val vulkanFrameImport: VulkanFrameImport = VulkanFrameImport.AUTO,
    val dolbyVisionDirect: Boolean = false,
    val doviProfile7: DoviProfile7Mode = DoviProfile7Mode.AUTOMATIC,
    val keepVideoFrameBetweenFiles: Boolean = true,
    val useYuv420p: Boolean = false,
    val playbackEngine: PlaybackEngineChoice = PlaybackEngineChoice.AUTO,
    val debandMode: DebandMode = DebandMode.NONE,
    val debandIterations: Int = 1,
    val debandThreshold: Int = 48,
    val debandRange: Int = 16,
    val debandGrain: Int = 32,
    val hdrScreenOutput: Boolean = false,
    val hdrScreenMode: HdrScreenMode = HdrScreenMode.OFF,
    val boostSdrToHdr: Boolean = true,
    val liquidGlassInHdr: Boolean = false,
    val enableHdrToys: Boolean = false,
    val hdrToysToneMapping: HdrToysToneMapper = HdrToysToneMapper.ASTRA,
    val hdrToysGamutMapping: HdrToysGamutMapper = HdrToysGamutMapper.BOTTOSSON,
    val astra: AstraParams = AstraParams(),
    val nativeToneMapping: NativeToneMapper = NativeToneMapper.AUTO,
    val targetPeak: Int = 0,
    val hdrComputePeak: Boolean = true,
    val gamutMappingMode: GamutMappingMode = GamutMappingMode.AUTO,
    val inverseToneMapping: Boolean = false,
    val mpvSharpen: Float = 0f,
)

/** Moteur qui décode/rend réellement, par opposition au choix demandé. */
enum class ActualPlaybackEngine(val id: String, val label: String) {
    MEDIA3("media3", "Media3"),
    LIBMPV("libmpv", "libmpv"),
}

data class ResolvedRenderBackend(
    /** Choix résolu (AUTO routé), pas une preuve du moteur réel. */
    val activeEngine: PlaybackEngineChoice,
    /**
     * Sortie vidéo **réelle**. Avant le chantier G, ce champ valait
     * « gpu »/« gpu-next »/« mediacodec_embed » même quand libmpv n'avait
     * jamais été initialisé : les statistiques affichaient un VO mpv
     * pendant une lecture Media3. Il vaut « media3 » tant que mpv ne
     * joue pas ; le VO mpv visé reste dans [mpvVoBackend] pour la
     * génération d'options/conf.
     */
    val voBackend: String,
    /** API graphique réelle (« media3 » hors libmpv), voir [voBackend]. */
    val gpuApi: String,
    val effectiveDecoder: RequestedDecoder,
    val zeroCopyHwPlusAvailable: Boolean,
    /** Anime4K autorisé sur le moteur **réel** (Media3 GL ou libmpv). */
    val anime4kAllowed: Boolean,
    val debandEffective: DebandMode,
    val openglPboDisabled: Boolean,
    val purpleScreenWarning: Boolean,
    val subtitlesAndOsdDisabled: Boolean,
    val vulkanSupported: Boolean,
    val reason: String,
    /** Moteur réel ; MEDIA3 tant que le pont libmpv n'est pas initialisé. */
    val actualEngine: ActualPlaybackEngine = ActualPlaybackEngine.MEDIA3,
    /** Vrai si libmpv est initialisé (voir [MpvRuntimeStatus]). */
    val mpvActive: Boolean = false,
    /** VO mpv demandé, à poser à l'initialisation du pont. */
    val mpvVoBackend: String = voBackend,
    /** gpu-api mpv demandé, à poser à l'initialisation du pont. */
    val mpvGpuApi: String = gpuApi,
    /** Correctif opengl-pbo=no à poser si mpv démarre en gpu-next/OpenGL. */
    val mpvOpenglPboDisabled: Boolean = openglPboDisabled,
) {
    /**
     * Libellé honnête du moteur réel, pour HUD/statistiques/réglages.
     * §affichage : on expose des termes utilisateur (« Moteur intégré » /
     * « Moteur avancé »), pas le nom de librairie interne (Media3/libmpv)
     * qui est du jargon incompréhensible pour l'utilisateur.
     */
    val actualEngineLabel: String
        get() = when (actualEngine) {
            ActualPlaybackEngine.LIBMPV -> "Moteur avancé (mpv)"
            ActualPlaybackEngine.MEDIA3 ->
                if (activeEngine == PlaybackEngineChoice.NATIVE) "Moteur intégré"
                else "Moteur intégré (avancé inactif)"
        }

    /** Vrai quand l'utilisateur a demandé l'avancé mais joue en Media3. */
    val isMpvFallback: Boolean
        get() = activeEngine == PlaybackEngineChoice.PLAYER &&
            actualEngine == ActualPlaybackEngine.MEDIA3
}

object PlayerRenderPolicy {

    fun isVulkanSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        return runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        }.getOrDefault(false)
    }

    fun isDolbyVisionSupported(context: Context): Boolean {
        return probeCodecs().any {
            it.mimeType.equals("video/dolby-vision", ignoreCase = true) && it.supported
        }
    }

    fun resolve(
        config: PlayerRenderConfig,
        vulkanSupported: Boolean,
        isHlsOrDash: Boolean = false,
        isDolbyVisionStream: Boolean = false,
        perVideoEngineOverride: PlaybackEngineChoice? = null,
        // Chantier G : la résolution doit savoir si libmpv joue vraiment.
        // Sans ce paramètre, elle annonçait vo=gpu-next/Vulkan/HW+ pendant
        // une lecture Media3 (le pont n'a aucun appelant d'initialisation
        // dans le chemin de lecture actuel).
        mpvActive: Boolean = MpvRuntimeStatus.isActive,
    ): ResolvedRenderBackend {
        val chosenEngine = perVideoEngineOverride ?: config.playbackEngine
        val activeEngine = when (chosenEngine) {
            PlaybackEngineChoice.AUTO ->
                if (isHlsOrDash || isDolbyVisionStream) PlaybackEngineChoice.NATIVE else PlaybackEngineChoice.PLAYER
            else -> chosenEngine
        }
        // libmpv ne joue que s'il est initialisé ET demandé : un pont
        // initialisé ne détourne pas une lecture « Media3 natif », et un
        // choix « Avancé » sans pont initialisé reste du Media3.
        val actualEngine = if (mpvActive && activeEngine == PlaybackEngineChoice.PLAYER) {
            ActualPlaybackEngine.LIBMPV
        } else {
            ActualPlaybackEngine.MEDIA3
        }
        val mpvPlays = actualEngine == ActualPlaybackEngine.LIBMPV

        if (config.mediacodecEmbed) {
            return ResolvedRenderBackend(
                activeEngine = activeEngine,
                voBackend = if (mpvPlays) "mediacodec_embed" else "media3",
                gpuApi = if (mpvPlays) "direct" else "media3",
                effectiveDecoder = RequestedDecoder.HW_PLUS,
                zeroCopyHwPlusAvailable = mpvPlays,
                anime4kAllowed = false,
                debandEffective = DebandMode.NONE,
                openglPboDisabled = false,
                purpleScreenWarning = false,
                subtitlesAndOsdDisabled = true,
                vulkanSupported = vulkanSupported,
                reason = if (mpvPlays) {
                    "MediaCodec Embed actif (moteur avancé) : vidéo directe à l'écran, sous-titres/OSD désactivés."
                } else {
                    "Lecture réelle : moteur intégré. Le moteur mpv (MediaCodec Embed) est inactif ; " +
                        "ce réglage coupe dès maintenant les effets GPU du moteur intégré et masque sous-titres/OSD."
                },
                actualEngine = actualEngine,
                mpvActive = mpvActive,
                mpvVoBackend = "mediacodec_embed",
                mpvGpuApi = "direct",
                mpvOpenglPboDisabled = false,
            )
        }

        val effectiveVulkan = config.useVulkan && vulkanSupported
        val effectiveGpuNext = config.gpuNext
        val mpvVoBackend = if (effectiveGpuNext) "gpu-next" else "gpu"
        val mpvGpuApi = if (effectiveVulkan) "vulkan" else "opengl"
        val zeroCopyHwPlus = mpvPlays && effectiveGpuNext && effectiveVulkan
        // Écran violet et correctif PBO : phénomènes libmpv uniquement.
        // Les annoncer pendant une lecture Media3 était un faux diagnostic.
        val purpleWarning = mpvPlays && effectiveGpuNext && !effectiveVulkan
        val mpvPboDisabled = effectiveGpuNext && !effectiveVulkan
        // Anime4K est incompatible avec gpu-next **dans libmpv** (vérifié
        // dans le code la référence : refus inconditionnel, sans exception
        // Vulkan). Sur Media3, Anime4K est un effet GL Media3 : un
        // gpu-next fictif ne doit pas le couper. L'ancien calcul
        // (!gpuNext || vulkan) coupait Anime4K Media3 dès que gpu-next
        // était coché sans Vulkan, sans rien afficher.
        val anime4kAllowed = !(mpvPlays && effectiveGpuNext)

        val baseDecoder = when {
            !config.tryHwDec -> RequestedDecoder.SW
            config.requestedDecoder == RequestedDecoder.AUTO_POLICY ->
                if (zeroCopyHwPlus) RequestedDecoder.HW_PLUS else RequestedDecoder.AUTO_COPY
            config.requestedDecoder == RequestedDecoder.HW_PLUS && !zeroCopyHwPlus ->
                RequestedDecoder.HW
            else -> config.requestedDecoder
        }

        val effectiveDeband = if (config.debandMode == DebandMode.CPU && baseDecoder == RequestedDecoder.HW_PLUS) {
            DebandMode.GPU
        } else {
            config.debandMode
        }

        val reason = when {
            purpleWarning ->
                "moteur avancé gpu-next sans Vulkan : correctif opengl-pbo=no posé, Anime4K incompatible avec gpu-next (désactivé)."
            mpvPlays && zeroCopyHwPlus ->
                "Moteur réel : moteur avancé (mpv) gpu-next + Vulkan — chemin zéro-copie HW+ disponible, Anime4K incompatible avec gpu-next."
            mpvPlays ->
                "Moteur réel : moteur avancé (mpv · $mpvVoBackend · $mpvGpuApi · décodeur ${baseDecoder.id.ifBlank { "auto" }})."
            activeEngine == PlaybackEngineChoice.NATIVE ->
                "Moteur réel : moteur intégré (chapitres, sous-titres doubles, HDR natif)."
            else ->
                "Moteur réel : moteur intégré — le moteur avancé/mpv demandé n'est pas actif, repli moteur intégré. " +
                    "Les réglages mpv (vo=$mpvVoBackend, profil, GPU Next, Vulkan) sont sans effet ; " +
                    "Anime4K et les shaders passent par les effets GPU du moteur intégré."
        }

        return ResolvedRenderBackend(
            activeEngine = activeEngine,
            voBackend = if (mpvPlays) mpvVoBackend else "media3",
            gpuApi = if (mpvPlays) mpvGpuApi else "media3",
            effectiveDecoder = baseDecoder,
            zeroCopyHwPlusAvailable = zeroCopyHwPlus,
            anime4kAllowed = anime4kAllowed,
            debandEffective = effectiveDeband,
            openglPboDisabled = purpleWarning,
            purpleScreenWarning = purpleWarning,
            subtitlesAndOsdDisabled = false,
            vulkanSupported = vulkanSupported,
            reason = reason,
            actualEngine = actualEngine,
            mpvActive = mpvActive,
            mpvVoBackend = mpvVoBackend,
            mpvGpuApi = mpvGpuApi,
            mpvOpenglPboDisabled = mpvPboDisabled,
        )
    }
}

/**
 * État moteur réel exposé aux écrans (chantier G) : une seule phrase vraie
 * sur qui joue, si le repli Media3 doit être annoncé, et si Anime4K est
 * bloqué — et par quoi. Logique pure, testée sans appareil.
 */
data class EngineReality(
    val actualEngine: ActualPlaybackEngine,
    val label: String,
    val detail: String,
    /** Repli visible : avancé demandé, Media3 joue. */
    val fallbackVisible: Boolean,
    /** Les options mpv posées maintenant auraient un effet. */
    val mpvOptionsApply: Boolean,
    /** Anime4K bloqué par l'incompatibilité libmpv gpu-next. */
    val anime4kBlockedByGpuNext: Boolean,
)

object PlaybackEngineReality {

    fun of(
        config: PlayerRenderConfig,
        backend: ResolvedRenderBackend,
        mpvReason: MpvRuntimeStatus.Reason = MpvRuntimeStatus.reason,
        gpuEffectsActive: Boolean? = null,
    ): EngineReality {
        val mpvPlays = backend.actualEngine == ActualPlaybackEngine.LIBMPV
        val detail = when {
            mpvPlays -> backend.reason
            backend.isMpvFallback ->
                backend.reason + " " + MpvRuntimeStatus.explanation(mpvReason)
            gpuEffectsActive == true ->
                "Moteur réel : moteur intégré, effets GPU actifs (shaders/Anime4K en direct)."
            gpuEffectsActive == false ->
                "Moteur réel : moteur intégré, aucun effet GPU actif."
            else -> backend.reason
        }
        return EngineReality(
            actualEngine = backend.actualEngine,
            label = backend.actualEngineLabel,
            detail = detail,
            fallbackVisible = backend.isMpvFallback,
            mpvOptionsApply = mpvPlays,
            anime4kBlockedByGpuNext = mpvPlays && config.gpuNext && !config.mediacodecEmbed,
        )
    }
}

object HdrToysConfigGenerator {
    /**
     * §image — options mpv sous forme de paires, à poser une par une.
     *
     * AUDIT : `LibMpvPlayerBridge` appelle `setOptionString("config", "no")`,
     * donc libmpv ne lit **aucun** fichier de configuration. Le contenu de
     * [buildPlayerConf] n'était affiché qu'en aperçu dans les réglages et
     * n'atteignait jamais le lecteur : tone mapping, deband, netteté et
     * shaders HDR étaient réglables sans aucun effet sur l'image.
     *
     * Cette fonction rend les mêmes réglages sous une forme que le pont peut
     * appliquer directement. Elle est pure, donc vérifiable par des tests,
     * et reste alignée sur [buildPlayerConf] — un test compare les deux.
     *
     * Les clés `vf-add` et `include` sont volontairement exclues : la
     * première n'est pas une option mais une commande de filtre, la seconde
     * n'a plus de sens sans fichier de configuration.
     */
    fun buildMpvOptions(
        config: PlayerRenderConfig,
        backend: ResolvedRenderBackend,
    ): List<Pair<String, String>> = buildList {
        add("profile" to config.profile.id)
        add("hwdec" to backend.effectiveDecoder.confValue.ifBlank { if (config.tryHwDec) "auto-copy" else "no" })
        add("vo" to backend.mpvVoBackend)
        if (!config.mediacodecEmbed) {
            add("gpu-api" to backend.mpvGpuApi)
            if (backend.mpvOpenglPboDisabled) add("opengl-pbo" to "no")
            if (backend.mpvGpuApi == "vulkan") add("vulkan-frame-import" to config.vulkanFrameImport.id)
        }
        if (config.keepVideoFrameBetweenFiles) add("keep-open" to "yes")
        add("dovi-profile7" to config.doviProfile7.id)
        when (backend.debandEffective) {
            DebandMode.NONE -> add("deband" to "no")
            // gradfun est un filtre video, pas une option : il ne peut pas
            // etre pose par setOptionString et reste du ressort du conf.
            DebandMode.CPU -> Unit
            DebandMode.GPU -> {
                add("deband" to "yes")
                add("deband-iterations" to config.debandIterations.coerceIn(1, 8).toString())
                add("deband-threshold" to config.debandThreshold.coerceIn(0, 256).toString())
                add("deband-range" to config.debandRange.coerceIn(1, 64).toString())
                add("deband-grain" to config.debandGrain.coerceIn(0, 256).toString())
            }
        }
        add("tone-mapping" to config.nativeToneMapping.mpvValue)
        if (config.targetPeak > 0) add("target-peak" to config.targetPeak.coerceAtMost(10_000).toString())
        add("hdr-compute-peak" to if (config.hdrComputePeak) "yes" else "no")
        add("gamut-mapping-mode" to config.gamutMappingMode.id)
        if (config.inverseToneMapping) add("inverse-tone-mapping" to "yes")
        if (config.mpvSharpen > 0.01f) add("sharpen" to "%.2f".format(Locale.US, config.mpvSharpen.coerceIn(0f, 1.5f)))
    }

    fun buildPlayerConf(config: PlayerRenderConfig, backend: ResolvedRenderBackend): String = buildString {
        appendLine("profile=${config.profile.id}")
        appendLine("hwdec=${backend.effectiveDecoder.confValue.ifBlank { if (config.tryHwDec) "auto-copy" else "no" }}")
        appendLine("vo=${backend.mpvVoBackend}")
        if (config.mediacodecEmbed) {
            appendLine("# mediacodec_embed bloque gpu-next, Vulkan, deband, YUV420P et Anime4K")
        } else {
            appendLine("gpu-api=${backend.mpvGpuApi}")
            if (backend.mpvOpenglPboDisabled) {
                appendLine("opengl-pbo=no")
            }
            if (backend.mpvGpuApi == "vulkan") {
                appendLine("vulkan-frame-import=${config.vulkanFrameImport.id}")
            }
        }
        if (config.keepVideoFrameBetweenFiles) {
            appendLine("keep-open=yes")
        }
        if (config.useYuv420p && !config.mediacodecEmbed) {
            appendLine("vf-add=format=yuv420p")
        }
        appendLine("dovi-profile7=${config.doviProfile7.id}")
        when (backend.debandEffective) {
            DebandMode.NONE -> appendLine("deband=no")
            DebandMode.CPU -> appendLine("vf-add=gradfun")
            DebandMode.GPU -> {
                appendLine("deband=yes")
                appendLine("deband-iterations=${config.debandIterations.coerceIn(1, 8)}")
                appendLine("deband-threshold=${config.debandThreshold.coerceIn(0, 256)}")
                appendLine("deband-range=${config.debandRange.coerceIn(1, 64)}")
                appendLine("deband-grain=${config.debandGrain.coerceIn(0, 256)}")
            }
        }
        appendLine("tone-mapping=${config.nativeToneMapping.mpvValue}")
        if (config.targetPeak > 0) appendLine("target-peak=${config.targetPeak.coerceAtMost(10_000)}")
        appendLine("hdr-compute-peak=${if (config.hdrComputePeak) "yes" else "no"}")
        appendLine("gamut-mapping-mode=${config.gamutMappingMode.id}")
        if (config.inverseToneMapping) appendLine("inverse-tone-mapping=yes")
        if (config.mpvSharpen > 0.01f) appendLine("sharpen=${"%.2f".format(Locale.US, config.mpvSharpen.coerceIn(0f, 1.5f))}")
        if (config.enableHdrToys) {
            appendLine("include=hdr-toys.conf")
        }
    }

    fun buildHdrToysConf(config: PlayerRenderConfig): String = buildString {
        appendLine("# Generated EndlessSea hdr-toys.conf")
        appendLine("glsl-shader=shaders/hdr-toys/utils/color.glsl")
        appendLine("glsl-shader=shaders/hdr-toys/transfer-function/pq.glsl")
        appendLine("glsl-shader=shaders/hdr-toys/transfer-function/hlg.glsl")
        when (config.hdrToysToneMapping) {
            HdrToysToneMapper.ASTRA -> {
                appendLine("glsl-shader=shaders/hdr-toys/tone-mapping/astra.glsl")
                appendLine("glsl-shader-opts=astra_ref_white=${config.astra.refWhite}")
                appendLine("glsl-shader-opts=astra_contrast_ratio=${config.astra.contrastRatio}")
                appendLine("glsl-shader-opts=astra_auto_exp_anchor=${config.astra.autoExpAnchor}")
                appendLine("glsl-shader-opts=astra_auto_exp_limit_neg=${config.astra.autoExpLimitNeg}")
                appendLine("glsl-shader-opts=astra_auto_exp_limit_pos=${config.astra.autoExpLimitPos}")
                appendLine("glsl-shader-opts=astra_auto_exp_limit_input=${config.astra.autoExpLimitInput}")
                appendLine("glsl-shader-opts=astra_ev=${config.astra.exposureValue}")
                appendLine("glsl-shader-opts=astra_shadow_weight=${config.astra.shadowWeight}")
            }
            else -> appendLine("# tone-mapping=${config.hdrToysToneMapping.id}")
        }
        if (config.hdrToysGamutMapping == HdrToysGamutMapper.BOTTOSSON) {
            appendLine("glsl-shader=shaders/hdr-toys/gamut-mapping/bottosson.glsl")
        } else {
            appendLine("# gamut-mapping=${config.hdrToysGamutMapping.id}")
        }
    }
}

data class Media3ChapterSegment(
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val categoryLabel: String,
)

data class AudioCapabilityInfo(
    val mimeType: String,
    val label: String,
    val supported: Boolean,
    val hardwareAccelerated: Boolean,
)

data class PlaybackHandoffState(
    val positionMs: Long,
    val audioTrackId: String?,
    val subtitleTrackLabel: String?,
    val subtitleDelayMs: Long,
    val audioDelayMs: Long = 0L,
    val rotationDegrees: Int,
    val engineChoice: PlaybackEngineChoice,
)

@Volatile
private var cachedCodecProbe: List<MediaCodecEntry>? = null

/** Enumeration MediaCodecList couteuse et appelee depuis l'UI : mise en
 *  cache processus (la liste des codecs ne change pas en cours de session). */
fun probeCodecs(): List<MediaCodecEntry> {
    cachedCodecProbe?.let { return it }
    val result = probeCodecsUncached()
    cachedCodecProbe = result
    return result
}

private fun probeCodecsUncached(): List<MediaCodecEntry> {
    val list = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.toList() }.getOrDefault(emptyList())
    return list.filter { !it.isEncoder }.flatMap { info ->
        val hw = if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated else !info.name.contains("c2.android", true) && !info.name.contains("OMX.google", true)
        info.supportedTypes.map { mime ->
            MediaCodecEntry(name = info.name, mimeType = mime, supported = true, hardwareAccelerated = hw)
        }
    }
}

data class MediaCodecEntry(
    val name: String,
    val mimeType: String,
    val supported: Boolean,
    val hardwareAccelerated: Boolean,
)

fun probeMedia3AudioCapabilities(): List<AudioCapabilityInfo> {
    val codecs = probeCodecs()
    val targets = listOf(
        "audio/mp4a-latm" to "AAC",
        "audio/opus" to "Opus",
        "audio/vorbis" to "Vorbis",
        "audio/flac" to "FLAC",
        "audio/ac3" to "Dolby Digital (AC-3)",
        "audio/eac3" to "Dolby Digital Plus (E-AC-3)",
        "audio/eac3-joc" to "Dolby Atmos (E-AC-3 JOC)",
        "audio/vnd.dts" to "DTS",
        "audio/vnd.dts.hd" to "DTS-HD",
        "audio/true-hd" to "Dolby TrueHD",
    )
    return targets.map { (mime, label) ->
        val matches = codecs.filter { it.mimeType.equals(mime, ignoreCase = true) }
        AudioCapabilityInfo(
            mimeType = mime,
            label = label,
            supported = matches.isNotEmpty(),
            hardwareAccelerated = matches.any { it.hardwareAccelerated },
        )
    }
}
