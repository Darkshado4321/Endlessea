package dev.endlesssea.player

import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test

/**
 * Chantier G — moteur actif/libmpv : qui joue réellement, les réglages
 * mpv/shaders/Anime4K atteignent-ils un moteur vivant, l'état affiché
 * ment-il ? Logique pure uniquement, non compilé (consigne).
 */
class ReliabilityGEngineTest {

    @Before
    fun setUp() = MpvRuntimeStatus.resetForTests()

    private fun config(
        engine: PlaybackEngineChoice = PlaybackEngineChoice.PLAYER,
        gpuNext: Boolean = false,
        useVulkan: Boolean = false,
        embed: Boolean = false,
    ) = PlayerRenderConfig(
        playbackEngine = engine,
        gpuNext = gpuNext,
        useVulkan = useVulkan,
        mediacodecEmbed = embed,
    )

    @Test
    fun `advanced choice without initialized mpv is media3 fallback, not gpu-next`() {
        val backend = PlayerRenderPolicy.resolve(
            config(gpuNext = true, useVulkan = true),
            vulkanSupported = true,
            mpvActive = false,
        )
        assertThat(backend.actualEngine).isEqualTo(ActualPlaybackEngine.MEDIA3)
        assertThat(backend.voBackend).isEqualTo("media3")
        assertThat(backend.gpuApi).isEqualTo("media3")
        assertThat(backend.mpvVoBackend).isEqualTo("gpu-next")
        assertThat(backend.isMpvFallback).isTrue()
        assertThat(backend.reason).contains("Media3")
        assertThat(backend.zeroCopyHwPlusAvailable).isFalse()
        assertThat(backend.purpleScreenWarning).isFalse()
    }

    @Test
    fun `initialized mpv with advanced choice really plays in libmpv`() {
        val backend = PlayerRenderPolicy.resolve(
            config(gpuNext = true, useVulkan = true),
            vulkanSupported = true,
            mpvActive = true,
        )
        assertThat(backend.actualEngine).isEqualTo(ActualPlaybackEngine.LIBMPV)
        assertThat(backend.voBackend).isEqualTo("gpu-next")
        assertThat(backend.gpuApi).isEqualTo("vulkan")
        assertThat(backend.zeroCopyHwPlusAvailable).isTrue()
        assertThat(backend.isMpvFallback).isFalse()
    }

    @Test
    fun `initialized mpv does not hijack a native media3 choice`() {
        val backend = PlayerRenderPolicy.resolve(
            config(engine = PlaybackEngineChoice.NATIVE),
            vulkanSupported = false,
            mpvActive = true,
        )
        assertThat(backend.actualEngine).isEqualTo(ActualPlaybackEngine.MEDIA3)
        assertThat(backend.voBackend).isEqualTo("media3")
        assertThat(backend.isMpvFallback).isFalse()
    }

    @Test
    fun `auto routing to advanced still falls back visibly without mpv`() {
        val backend = PlayerRenderPolicy.resolve(
            config(engine = PlaybackEngineChoice.AUTO),
            vulkanSupported = false,
            isHlsOrDash = false,
            mpvActive = false,
        )
        assertThat(backend.activeEngine).isEqualTo(PlaybackEngineChoice.PLAYER)
        assertThat(backend.isMpvFallback).isTrue()
        val hls = PlayerRenderPolicy.resolve(
            config(engine = PlaybackEngineChoice.AUTO),
            vulkanSupported = false,
            isHlsOrDash = true,
            mpvActive = false,
        )
        assertThat(hls.activeEngine).isEqualTo(PlaybackEngineChoice.NATIVE)
        assertThat(hls.isMpvFallback).isFalse()
    }

    @Test
    fun `gpu-next does not cut media3 anime4k while mpv is inactive`() {
        // Le défaut signalé : cocher GPU Next (réglage mpv) coupait
        // Anime4K Media3 hors Vulkan, sans rien afficher.
        val backend = PlayerRenderPolicy.resolve(
            config(gpuNext = true, useVulkan = false),
            vulkanSupported = false,
            mpvActive = false,
        )
        assertThat(backend.anime4kAllowed).isTrue()
        assertThat(backend.mpvOpenglPboDisabled).isTrue()
        assertThat(backend.openglPboDisabled).isFalse()
    }

    @Test
    fun `anime4k is incompatible with gpu-next in libmpv, vulkan or not`() {
        for (vulkan in listOf(false, true)) {
            val backend = PlayerRenderPolicy.resolve(
                config(gpuNext = true, useVulkan = vulkan),
                vulkanSupported = vulkan,
                mpvActive = true,
            )
            assertThat(backend.anime4kAllowed).isFalse()
        }
        val gpu = PlayerRenderPolicy.resolve(
            config(gpuNext = false),
            vulkanSupported = false,
            mpvActive = true,
        )
        assertThat(gpu.anime4kAllowed).isTrue()
    }

    @Test
    fun `mediacodec embed without mpv is media3 with effects and subtitles cut`() {
        val backend = PlayerRenderPolicy.resolve(
            config(embed = true),
            vulkanSupported = true,
            mpvActive = false,
        )
        assertThat(backend.actualEngine).isEqualTo(ActualPlaybackEngine.MEDIA3)
        assertThat(backend.voBackend).isEqualTo("media3")
        assertThat(backend.mpvVoBackend).isEqualTo("mediacodec_embed")
        assertThat(backend.subtitlesAndOsdDisabled).isTrue()
        assertThat(backend.anime4kAllowed).isFalse()
        assertThat(backend.reason).contains("mpv")
    }

    @Test
    fun `reality exposes fallback and whether mpv options would apply`() {
        val cfg = config(gpuNext = true)
        val backend = PlayerRenderPolicy.resolve(cfg, vulkanSupported = false, mpvActive = false)
        val reality = PlaybackEngineReality.of(
            cfg, backend, mpvReason = MpvRuntimeStatus.Reason.NOT_INITIALIZED,
        )
        assertThat(reality.fallbackVisible).isTrue()
        assertThat(reality.mpvOptionsApply).isFalse()
        assertThat(reality.anime4kBlockedByGpuNext).isFalse()
        assertThat(reality.detail).contains("Media3")

        val mpvBackend = PlayerRenderPolicy.resolve(cfg, vulkanSupported = false, mpvActive = true)
        val mpvReality = PlaybackEngineReality.of(
            cfg, mpvBackend, mpvReason = MpvRuntimeStatus.Reason.ACTIVE,
        )
        assertThat(mpvReality.mpvOptionsApply).isTrue()
        assertThat(mpvReality.anime4kBlockedByGpuNext).isTrue()
    }

    @Test
    fun `tone mapping is generated in mpv syntax and survives sanitizing`() {
        val cfg = PlayerRenderConfig(nativeToneMapping = NativeToneMapper.BT2390)
        val backend = PlayerRenderPolicy.resolve(cfg, vulkanSupported = false, mpvActive = true)
        val options = HdrToysConfigGenerator.buildMpvOptions(cfg, backend).toMap()
        assertThat(options["tone-mapping"]).isEqualTo("bt.2390")
        val sanitized = LibMpvPlayerBridge.sanitizeAppOptions(options.toList()).toMap()
        assertThat(sanitized["tone-mapping"]).isEqualTo("bt.2390")
        // L'alias stocké saisi à la main est normalisé, pas écarté.
        assertThat(
            MpvUserConfig.sanitizeOptions(listOf("tone-mapping" to "bt2446a")),
        ).containsExactly("tone-mapping" to "bt.2446a")
        assertThat(
            MpvUserConfig.parseMpvConf("tone-mapping=bt2390").options,
        ).containsExactly("tone-mapping" to "bt.2390")
    }

    @Test
    fun `mpv options carry the intended vo even while media3 plays`() {
        val cfg = config(gpuNext = true, useVulkan = true)
        val backend = PlayerRenderPolicy.resolve(cfg, vulkanSupported = true, mpvActive = false)
        val options = HdrToysConfigGenerator.buildMpvOptions(cfg, backend).toMap()
        assertThat(options["vo"]).isEqualTo("gpu-next")
        assertThat(options["gpu-api"]).isEqualTo("vulkan")
    }

    @Test
    fun `live options are separated from restart-required ones`() {
        val (live, restart, unknown) = MpvUserConfig.partitionByTiming(
            listOf(
                "deband" to "yes",
                "sharpen" to "0.5",
                "vo" to "gpu-next",
                "hwdec" to "mediacodec",
                "script" to "evil.lua",
            ),
        )
        assertThat(live.map { it.first }).containsExactly("deband", "sharpen")
        assertThat(restart.map { it.first }).containsExactly("vo", "hwdec")
        assertThat(unknown.map { it.first }).containsExactly("script")
    }

    @Test
    fun `runtime status is observable and distinguishes unloadable natives`() {
        assertThat(MpvRuntimeStatus.state.value)
            .isEqualTo(MpvRuntimeStatus.Reason.NATIVES_MISSING)
        MpvRuntimeStatus.markNativesPresent(true)
        assertThat(MpvRuntimeStatus.state.value)
            .isEqualTo(MpvRuntimeStatus.Reason.NOT_INITIALIZED)
        assertThat(MpvRuntimeStatus.isActive).isFalse()
        MpvRuntimeStatus.markNativesUnloadable()
        assertThat(MpvRuntimeStatus.reason)
            .isEqualTo(MpvRuntimeStatus.Reason.NATIVES_UNLOADABLE)
        assertThat(MpvRuntimeStatus.explanation()).contains("Media3")
        MpvRuntimeStatus.markNativesPresent(true)
        MpvRuntimeStatus.markInitialized(true)
        assertThat(MpvRuntimeStatus.state.value).isEqualTo(MpvRuntimeStatus.Reason.ACTIVE)
        assertThat(MpvRuntimeStatus.activeExplanation()).contains("libmpv")
    }

    @Test
    fun `init and live reports announce what was dropped`() {
        val report = MpvInitReport(
            voBackend = "gpu-next",
            optionsDropped = listOf("vo-inconnu"),
            shadersDropped = listOf("Anime4K_Restore.glsl"),
            anime4kBlockedByGpuNext = true,
        )
        assertThat(report.notice()).contains("Anime4K")
        assertThat(report.notice()).contains("gpu-next")

        val live = MpvLiveApplyResult(
            applied = listOf("deband"),
            restartRequired = listOf("vo"),
        )
        assertThat(live.allApplied).isFalse()
        assertThat(live.notice()).contains("Redémarrage")

        val inactive = MpvLiveApplyResult(
            notAppliedEngineInactive = listOf("deband"),
            inactiveReason = "Moteur mpv inactif.",
        )
        assertThat(inactive.allApplied).isFalse()
        assertThat(inactive.notice()).contains("inactif")
    }

    @Test
    fun `player stats defaults announce media3, not a fictional advanced engine`() {
        val stats = PlayerStats()
        assertThat(stats.voBackend).isEqualTo("media3")
        assertThat(stats.activeEngineLabel).isEqualTo("Media3")
        assertThat(stats.actualEngineId).isEqualTo("media3")
        assertThat(stats.engineFallbackNotice).isEmpty()
    }
}
