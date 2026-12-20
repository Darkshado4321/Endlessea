package dev.endlesssea.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §image : les réglages d'image doivent atteindre libmpv.
 *
 * Contexte de l'audit : le pont libmpv pose `config=no`, donc mpv ne lit
 * aucun fichier de configuration. Tout ce que produisait
 * `buildPlayerConf` restait un aperçu affiché dans les réglages.
 * `buildMpvOptions` rend les mêmes réglages sous forme applicable.
 */
class MpvOptionsTest {

    private fun backend(
        vo: String = "gpu-next",
        gpuApi: String = "vulkan",
        deband: DebandMode = DebandMode.GPU,
        pboDisabled: Boolean = false,
    ) = ResolvedRenderBackend(
        activeEngine = PlaybackEngineChoice.NATIVE,
        voBackend = vo,
        gpuApi = gpuApi,
        effectiveDecoder = RequestedDecoder.AUTO_POLICY,
        zeroCopyHwPlusAvailable = false,
        anime4kAllowed = true,
        debandEffective = deband,
        openglPboDisabled = pboDisabled,
        purpleScreenWarning = false,
        subtitlesAndOsdDisabled = false,
        vulkanSupported = true,
        reason = "test",
    )

    private fun options(
        config: PlayerRenderConfig = PlayerRenderConfig(),
        backend: ResolvedRenderBackend = backend(),
    ) = HdrToysConfigGenerator.buildMpvOptions(config, backend).toMap()

    @Test
    fun `the image settings are actually produced`() {
        val opts = options()
        assertThat(opts).containsKey("tone-mapping")
        assertThat(opts).containsKey("gamut-mapping-mode")
        assertThat(opts).containsKey("hdr-compute-peak")
        assertThat(opts).containsKey("vo")
        assertThat(opts).containsKey("hwdec")
    }

    @Test
    fun `no option carries an empty key or value`() {
        // Une option vide ferait echouer mpv en silence.
        val pairs = HdrToysConfigGenerator.buildMpvOptions(PlayerRenderConfig(), backend())
        assertThat(pairs.all { it.first.isNotBlank() && it.second.isNotBlank() }).isTrue()
    }

    @Test
    fun `filter commands are excluded`() {
        // vf-add est une commande de filtre, pas une option : la poser par
        // setOptionString echouerait.
        val keys = HdrToysConfigGenerator.buildMpvOptions(
            PlayerRenderConfig(useYuv420p = true),
            backend(deband = DebandMode.CPU),
        ).map { it.first }
        assertThat(keys).doesNotContain("vf-add")
        assertThat(keys).doesNotContain("include")
    }

    @Test
    fun `gpu deband carries all its parameters`() {
        val opts = options(backend = backend(deband = DebandMode.GPU))
        assertThat(opts["deband"]).isEqualTo("yes")
        assertThat(opts).containsKey("deband-iterations")
        assertThat(opts).containsKey("deband-threshold")
        assertThat(opts).containsKey("deband-range")
        assertThat(opts).containsKey("deband-grain")
    }

    @Test
    fun `deband off is stated explicitly`() {
        // Ne rien dire laisserait la valeur par defaut de mpv, pas « non ».
        assertThat(options(backend = backend(deband = DebandMode.NONE))["deband"]).isEqualTo("no")
    }

    @Test
    fun `mediacodec embed drops the gpu options`() {
        val opts = options(PlayerRenderConfig(mediacodecEmbed = true))
        assertThat(opts).doesNotContainKey("gpu-api")
        assertThat(opts).doesNotContainKey("vulkan-frame-import")
    }

    @Test
    fun `sharpening is only sent when asked for`() {
        assertThat(options(PlayerRenderConfig(mpvSharpen = 0f))).doesNotContainKey("sharpen")
        assertThat(options(PlayerRenderConfig(mpvSharpen = 0.5f))["sharpen"]).isNotNull()
    }

    @Test
    fun `the options stay aligned with the generated conf`() {
        // Garde-fou : si quelqu'un ajoute une option au conf sans la porter
        // ici, elle redeviendrait sans effet — le defaut qu'on corrige.
        val config = PlayerRenderConfig(targetPeak = 400, inverseToneMapping = true)
        val back = backend()
        val confKeys = HdrToysConfigGenerator.buildPlayerConf(config, back)
            .lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.substringBefore('=') }
            .filter { it !in setOf("vf-add", "include") }
            .toSet()
        val optionKeys = HdrToysConfigGenerator.buildMpvOptions(config, back).map { it.first }.toSet()
        assertThat(optionKeys).containsAtLeastElementsIn(confKeys)
    }
}
