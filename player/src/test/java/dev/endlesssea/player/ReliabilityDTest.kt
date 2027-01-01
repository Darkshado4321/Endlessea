package dev.endlesssea.player

import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Chantier D fiabilité lecteurs : libmpv, gestes, PiP, lecteur externe.
 * Logique pure uniquement (aucun natif, aucun GPU, aucun appareil).
 */
class ReliabilityDTest {

    // ---- Gestes bornés ----

    @Test
    fun gestureConfigSanitizedClampsAbsurdValues() {
        val c = GestureConfig(
            doubleTapWindowMs = -5,
            skipSeconds = -10,
            maxPinchZoom = Float.NaN,
            longPressSpeed = 100f,
            verticalStepPerPx = -1f,
            seekDeadZonePx = Float.POSITIVE_INFINITY,
        ).sanitized
        assertEquals(100L, c.doubleTapWindowMs)
        assertEquals(1, c.skipSeconds)
        assertEquals(3f, c.maxPinchZoom)
        assertEquals(4f, c.longPressSpeed)
        assertEquals(0.0001f, c.verticalStepPerPx)
        assertEquals(24f, c.seekDeadZonePx)
        // Les valeurs historiques passent intactes.
        assertEquals(GestureConfig(), GestureConfig().sanitized)
    }

    @Test
    fun gestureZonesSurviveNaN() {
        val z = GestureZones(Float.NaN, Float.NaN)
        assertEquals(0.32f, z.sanitized.centerWidthFraction)
        assertEquals(0f, z.sanitized.edgeBandFraction)
        assertEquals(-1, GestureZones.DEFAULT.sideFor(0.05f))
        assertEquals(0, GestureZones.DEFAULT.sideFor(Float.NaN))
        assertFalse(GestureZones.preset("bords_proteges").inEdgeBand(Float.NaN))
    }

    @Test
    fun seekTapSequenceClampsWindowsAndSides() {
        // Fenêtre négative : bornée, le double tap redevient possible.
        val taps = SeekTapSequence(doubleTapMs = -1_000, burstMs = -1)
        assertFalse(taps.tap(0, 1))
        assertTrue(taps.tap(40, 1))
        // Côté invalide : séquence réinitialisée, pas de direction fantôme.
        assertFalse(taps.tap(80, 7))
        assertFalse(taps.tap(120, 1))
        // Burst borné : un tap très tardif ne cherche pas.
        val late = SeekTapSequence(doubleTapMs = 300, burstMs = 999_999)
        late.tap(0, 1)
        assertTrue(late.tap(100, 1))
        assertFalse(late.tap(100 + 3_001, 1))
    }

    @Test
    fun relativeSeekTargetCannotOverflow() {
        val pending = RelativeSeekTarget()
        assertEquals(
            24L * 60 * 60 * 1_000,
            pending.add(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE),
        )
        assertEquals(0L, RelativeSeekTarget().add(1_000, Long.MIN_VALUE, 0))
        assertEquals(50_000L, RelativeSeekTarget().add(40_000, 10_000, -1))
    }

    @Test
    fun volumeBrightnessIgnoresNonFiniteDeltas() {
        val controller = VolumeBrightnessGestureController(
            GestureConfig(seekDeadZonePx = 20f),
        )
        controller.startDrag(
            startX = Float.NaN,
            surfaceWidth = Float.NaN,
            surfaceHeight = 1_000f,
            currentPositionMs = Long.MAX_VALUE,
            durationMs = 120_000L,
            currentBrightness = Float.NaN,
            currentVolume = 99,
            maxVolume = 0,
        )
        val ignored = controller.onDrag(Float.NaN, Float.POSITIVE_INFINITY) { "${it / 1000}s" }
        assertEquals(PlayerDragMode.NONE, ignored.mode)
        // Après le delta empoisonné, le geste fonctionne encore et reste borné.
        val seek = controller.onDrag(500f, 0f) { "${it / 1000}s" }
        assertEquals(PlayerDragMode.SEEK, seek.mode)
        assertTrue(seek.seekTargetMs!! in 0..120_000L)
        assertTrue(seek.progressFraction!! in 0f..1f)
    }

    @Test
    fun volumeBrightnessClampsBrightnessAndVolume() {
        val controller = VolumeBrightnessGestureController(
            GestureConfig(seekDeadZonePx = 20f, verticalStepPerPx = 100f),
        )
        controller.startDrag(100f, 1_000f, 1_000f, 0L, 60_000L, 0.5f, 7, 15)
        val up = controller.onDrag(0f, -10_000f) { "" }
        assertEquals(PlayerDragMode.BRIGHTNESS, up.mode)
        assertTrue(up.brightness!! in 0.01f..1f)
        controller.startDrag(900f, 1_000f, 1_000f, 0L, 60_000L, 0.5f, 7, 15)
        val vol = controller.onDrag(0f, 10_000f) { "" }
        assertEquals(PlayerDragMode.VOLUME, vol.mode)
        assertTrue(vol.volume!! in 0..15)
    }

    // ---- PiP ----

    @Test
    fun pipAspectRatioExactBoundsAndReduction() {
        assertEquals(16 to 9, computePipAspectRatio(1920, 1080))
        assertEquals(239 to 100, computePipAspectRatio(2390, 1000))
        assertEquals(100 to 239, computePipAspectRatio(1000, 2390))
        assertEquals(239 to 100, computePipAspectRatio(3840, 1080))
        assertEquals(100 to 239, computePipAspectRatio(400, 1600))
        assertEquals(16 to 9, computePipAspectRatio(0, -3))
        assertEquals(4 to 3, computePipAspectRatio(640, 480))
    }

    @Test
    fun pipEntryRequiresSupportAndNotFinishing() {
        assertTrue(shouldAutoEnterPip(true, true, false))
        assertFalse(shouldAutoEnterPip(true, true, false, pipSupported = false))
        assertFalse(shouldAutoEnterPip(true, true, false, isFinishing = true))
        assertTrue(shouldEnterPipForNavigation(true, false, 34, false))
        assertFalse(
            shouldEnterPipForNavigation(true, false, 34, false, pipSupported = false),
        )
    }

    // ---- Clavier : répétitions ----

    @Test
    fun keyboardRepeatOnlyForSeekAndVolume() {
        // Codes Android : SPACE=62, DPAD_LEFT=21, M=41, BACK=4.
        assertEquals(
            PlayerKeyAction.TOGGLE_PLAY_PAUSE,
            PlayerKeyboardRouter.resolve(62, repeatCount = 0),
        )
        assertEquals(null, PlayerKeyboardRouter.resolve(62, repeatCount = 3))
        assertEquals(
            PlayerKeyAction.SEEK_BACK_SHORT,
            PlayerKeyboardRouter.resolve(21, repeatCount = 3),
        )
        assertEquals(null, PlayerKeyboardRouter.resolve(41, repeatCount = 1))
        assertEquals(null, PlayerKeyboardRouter.resolve(4, repeatCount = 1))
        assertEquals(
            PlayerKeyAction.DISMISS_OR_BACK,
            PlayerKeyboardRouter.resolve(4, repeatCount = 0),
        )
    }

    // ---- Options mpv ----

    @Test
    fun mpvConfRejectsImplausibleValues() {
        val parsed = MpvUserConfig.parseMpvConf(
            """
            speed=99999
            volume=100000
            brightness=abc
            video-rotate=45
            deband=peut-etre
            tone-mapping=nimporte
            aid=../../etc
            sub-color=rouge
            sharpen=0.40
            speed=1.5
            speed=2.0
            """.trimIndent(),
        )
        // Seules les valeurs plausibles passent ; doublon = dernière valeur.
        assertEquals(listOf("sharpen" to "0.40", "speed" to "2.0"), parsed.options)
        assertEquals(8, parsed.rejected.size)
    }

    @Test
    fun mpvConfAcceptsTernaryAndEnumValues() {
        val parsed = MpvUserConfig.parseMpvConf(
            """
            keep-open=always
            cache=auto
            hr-seek=default
            scale=ewa_lanczossharp
            sub-ass-override=force
            aid=auto
            sub-color=#FFCC00
            """.trimIndent(),
        )
        assertTrue(parsed.isClean)
        assertEquals(7, parsed.options.size)
    }

    @Test
    fun inputConfCannotTouchArbitraryProperties() {
        val parsed = MpvUserConfig.parseInputConf(
            """
            RIGHT seek 10
            x set vf lavfi=eq
            y cycle vo
            z set volume 50
            w show-text ${'$'}{path}
            v screenshot /tmp/evil.png
            u seek 99999999
            """.trimIndent(),
        )
        assertEquals(
            listOf("RIGHT" to "seek 10", "z" to "set volume 50"),
            parsed.bindings,
        )
        assertEquals(5, parsed.rejected.size)
    }

    @Test
    fun sanitizeOptionsRefiltersBridgeInput() {
        val clean = MpvUserConfig.sanitizeOptions(
            listOf(
                "script" to "/tmp/evil.lua",
                "speed" to "99999",
                "deband" to "yes",
                "DEBAND" to "no",
                "volume" to "80",
            ),
        )
        assertEquals(listOf("deband" to "no", "volume" to "80"), clean)
    }

    @Test
    fun appOptionsSanitizedForBridge() {
        val clean = LibMpvPlayerBridge.sanitizeAppOptions(
            listOf(
                "vo" to "gpu-next",
                "vo" to "nimporte",
                "script" to "/tmp/evil.lua",
                "hwdec" to "mediacodec-copy",
                "deband" to "yes",
                "sharpen" to "99",
                "tone-mapping" to "bt.2390",
                "include" to "autre.conf",
            ),
        )
        assertEquals(
            listOf(
                "vo" to "gpu-next",
                "hwdec" to "mediacodec-copy",
                "deband" to "yes",
                "tone-mapping" to "bt.2390",
            ),
            clean,
        )
    }

    @Test
    fun shaderPathsFilteredBeforeMpvChain() {
        val paths = LibMpvPlayerBridge.sanitizeShaderPaths(
            listOf(
                "/data/shaders/a.glsl",
                "/data/shaders/absent.glsl",
                "/data/sha:ders/b.glsl",
                "/data/shaders/c.txt",
                "/data/shaders/a.glsl",
            ),
        ) { it != "/data/shaders/absent.glsl" }
        assertEquals(listOf("/data/shaders/a.glsl"), paths)
        assertEquals(600_000L, LibMpvPlayerBridge.clampDelayMs(Long.MAX_VALUE))
        assertEquals("no", LibMpvPlayerBridge.assOverrideOrDefault("nimporte"))
        assertEquals("force", LibMpvPlayerBridge.assOverrideOrDefault(" FORCE "))
        assertTrue(LibMpvPlayerBridge.isSuccessCode(0))
        assertFalse(LibMpvPlayerBridge.isSuccessCode(-1))
    }

    @Test
    fun mpvStatusInitFailedAnnouncesMedia3Fallback() {
        MpvRuntimeStatus.resetForTests()
        MpvRuntimeStatus.markNativesPresent(true)
        MpvRuntimeStatus.markInitFailed()
        assertFalse(MpvRuntimeStatus.isActive)
        assertEquals(MpvRuntimeStatus.Reason.INIT_FAILED, MpvRuntimeStatus.reason)
        assertTrue(MpvRuntimeStatus.fallbackNotice().contains("Media3"))
        MpvRuntimeStatus.markInitialized(true)
        assertTrue(MpvRuntimeStatus.isActive)
        assertEquals("", MpvRuntimeStatus.fallbackNotice())
        MpvRuntimeStatus.resetForTests()
    }

    // ---- Lecteur externe ----

    @Test
    fun externalReturnIgnoresDurationInSeconds() {
        // Durée rapportée en secondes (1200) contre durée connue en ms :
        // la position ne doit pas être plafonnée à 1,2 s.
        val outcome = ExternalPlaybackReturn.interpret(
            extras = mapOf("position" to 900_000L, "duration" to 1_200L),
            startPositionMs = 100_000,
            knownDurationMs = 1_200_000,
            elapsedMs = 60_000,
        )
        assertTrue(outcome is ExternalPlaybackReturn.Outcome.Reported)
        assertEquals(900_000L, (outcome as ExternalPlaybackReturn.Outcome.Reported).positionMs)
        assertEquals(1_200_000L, outcome.durationMs)
    }

    @Test
    fun externalReturnCannotOverflowOrExceedDuration() {
        val estimated = ExternalPlaybackReturn.interpret(
            extras = emptyMap(),
            startPositionMs = Long.MAX_VALUE,
            knownDurationMs = Long.MAX_VALUE,
            elapsedMs = 60_000,
        )
        assertTrue(estimated.positionMs() in 0..ExternalPlaybackReturn.MAX_PLAUSIBLE_MS)
        val unknown = ExternalPlaybackReturn.interpret(
            extras = emptyMap(),
            startPositionMs = 9_999_999,
            knownDurationMs = 1_200_000,
            elapsedMs = 1_000,
        )
        assertEquals(1_200_000L, unknown.positionMs())
    }

    private fun ExternalPlaybackReturn.Outcome.positionMs(): Long = when (this) {
        is ExternalPlaybackReturn.Outcome.Reported -> positionMs
        is ExternalPlaybackReturn.Outcome.Estimated -> positionMs
        is ExternalPlaybackReturn.Outcome.Unknown -> positionMs
    }

    @Test
    fun externalLaunchTransmitsSanitizedHeadersAndAnnouncesLimits() {
        val spec = ExternalPlayerLaunch.spec(
            url = "https://cdn.example/video.m3u8?token=abc",
            streamType = StreamType.HLS,
            headers = mapOf(
                "Referer" to "https://example.test/",
                "User-Agent" to "EndlessSea",
                "Host" to "evil.example",
                "X-Bad" to "a\r\nInjected: 1",
            ),
            subtitles = listOf(
                SubtitleTrack("file:///local/fr.srt", "fr", "Français local", SubtitleFormat.SRT),
                SubtitleTrack("https://cdn.example/en.srt", "en", "English", SubtitleFormat.SRT),
            ),
        )
        assertTrue(spec.launchable)
        assertEquals("application/vnd.apple.mpegurl", spec.mimeType)
        // User-Agent d'abord, Host et injection écartés.
        assertEquals(
            listOf("User-Agent", "EndlessSea", "Referer", "https://example.test/"),
            spec.headersArray,
        )
        assertTrue(spec.httpHeaderFields!!.startsWith("User-Agent: EndlessSea"))
        // Nom aligné sur l'URL transmise, pas sur le premier sous-titre.
        assertEquals(listOf("https://cdn.example/en.srt"), spec.subtitleUrls)
        assertEquals(listOf("English"), spec.subtitleNames)
        // En-têtes et sous-titre perdu annoncés, sans valeur d'en-tête.
        assertTrue(spec.warnings.any { it.contains("en-têtes") })
        assertTrue(spec.warnings.any { it.contains("sous-titre") })
        assertTrue(spec.warnings.none { it.contains("EndlessSea") && it.contains("User-Agent:") })
    }

    @Test
    fun externalLaunchRejectsUnsupportedSchemeAndDedupeHeaders() {
        val spec = ExternalPlayerLaunch.spec(
            url = "magnet:?xt=urn:btih:abc",
            streamType = StreamType.TORRENT,
            headers = mapOf("referer" to "a", "Referer" to "b"),
            subtitles = emptyList(),
        )
        assertFalse(spec.launchable)
        assertTrue(spec.warnings.any { it.contains("magnet") })
        assertEquals(listOf("Referer", "b"), spec.headersArray)
        assertEquals(
            "video/x-matroska",
            ExternalPlayerLaunch.mimeType("https://x.test/film.mkv?sig=1", StreamType.DIRECT_FILE),
        )
    }
}
