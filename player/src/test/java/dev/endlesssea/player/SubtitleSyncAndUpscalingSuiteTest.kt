package dev.endlesssea.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Comprehensive verification suite for multi-format subtitle synchronization
 * (SRT, WebVTT, ASS, SSA, LRC, TTML) and video upscaling/GLSL sanitization logic.
 */
class SubtitleSyncAndUpscalingSuiteTest {

    @Test
    fun detectFormatHandlesQueryStringsAndContentSniffing() {
        assertThat(SubtitleShift.detectFormat(uri = "https://cdn.example/sub.vtt?token=xyz"))
            .isEqualTo(SubtitleShiftFormat.VTT)
        assertThat(SubtitleShift.detectFormat(uri = "file:///tmp/track.ASS#default"))
            .isEqualTo(SubtitleShiftFormat.ASS)
        assertThat(SubtitleShift.detectFormat(uri = "file:///tmp/lyrics.lrc"))
            .isEqualTo(SubtitleShiftFormat.LRC)
        assertThat(SubtitleShift.detectFormat(uri = "file:///tmp/sub.dfxp"))
            .isEqualTo(SubtitleShiftFormat.TTML)

        assertThat(SubtitleShift.detectFormat(content = "\uFEFFWEBVTT\n\n00:01.000 --> 00:02.000"))
            .isEqualTo(SubtitleShiftFormat.VTT)
        assertThat(SubtitleShift.detectFormat(content = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body></body></tt>"))
            .isEqualTo(SubtitleShiftFormat.TTML)
        assertThat(SubtitleShift.detectFormat(content = "[Script Info]\n[V4+ Styles]\nDialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,Hi"))
            .isEqualTo(SubtitleShiftFormat.ASS)
        assertThat(SubtitleShift.detectFormat(content = "[00:12.34]First lyric line"))
            .isEqualTo(SubtitleShiftFormat.LRC)
    }

    @Test
    fun webVttSupportsShortTimestampsCueSettingsAndHourOverflow() {
        val raw = "\uFEFFWEBVTT\r\n\r\n00:02.500 --> 00:05.000 align:start position:10%\r\n00:02.500 mentioned in dialog\r\n"
        val advanced = SubtitleShift.shift(raw, -1_500L, SubtitleShiftFormat.VTT)
        assertThat(advanced).contains("00:01.000 --> 00:03.500 align:start position:10%")
        assertThat(advanced).contains("00:02.500 mentioned in dialog")

        val clamped = SubtitleShift.shift(raw, -5_000L, SubtitleShiftFormat.VTT)
        assertThat(clamped).contains("00:00.000 --> 00:00.000 align:start position:10%")

        val promotedToHours = SubtitleShift.shift("WEBVTT\n\n59:58.000 --> 59:59.500\nEnd", 5_000L, SubtitleShiftFormat.VTT)
        assertThat(promotedToHours).contains("01:00:03.000 --> 01:00:04.500")
    }

    @Test
    fun assAndSsaDialogueAndCustomFormatColumnsShiftAccurately() {
        val ass = """
            [Script Info]
            Title: Test
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.20,0:00:04.80,Default,,0,0,0,,Hello, world!
            Comment: 0,0:00:05.00,0:00:06.50,Default,,0,0,0,,Note
        """.trimIndent()

        val delayed = SubtitleShift.shift(ass, 1_350L, SubtitleShiftFormat.ASS)
        assertThat(delayed).contains("Dialogue: 0,0:00:02.55,0:00:06.15,Default,,0,0,0,,Hello, world!")
        assertThat(delayed).contains("Comment: 0,0:00:06.35,0:00:07.85,Default,,0,0,0,,Note")

        val customSsa = """
            [Events]
            Format: Marked, End, Start, Style, Text
            Dialogue: Marked=0,0:00:02.00,0:00:00.50,Default,Text
        """.trimIndent()
        val shiftedSsa = SubtitleShift.shift(customSsa, -1_000L, SubtitleShiftFormat.SSA)
        assertThat(shiftedSsa).contains("Dialogue: Marked=0,0:00:01.00,0:00:00.00,Default,Text")
    }

    @Test
    fun lrcShiftsMultiTaggedLyricsAndClampsNegativeOffset() {
        val lrc = "[00:01.50][00:10.250]Chorus line\n[00:00.40]Intro"
        val delayed = SubtitleShift.shift(lrc, 2_000L, SubtitleShiftFormat.LRC)
        assertThat(delayed).contains("[00:03.50][00:12.250]Chorus line")
        assertThat(delayed).contains("[00:02.40]Intro")

        val clamped = SubtitleShift.shift(lrc, -5_000L, SubtitleShiftFormat.LRC)
        assertThat(clamped).contains("[00:00.00][00:05.250]Chorus line")
        assertThat(clamped).contains("[00:00.00]Intro")
    }

    @Test
    fun ttmlShiftsClockAndOffsetExpressionsPreservingDur() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div>
                <p begin="00:00:02.500" end="00:00:05.000">Clock</p>
                <p begin="10s" end="12.5s" dur="2.5s">Seconds</p>
                <p begin="1500ms" end="3000ms">Millis</p>
              </div></body>
            </tt>
        """.trimIndent()

        val shifted = SubtitleShift.shift(ttml, 1_500L, SubtitleShiftFormat.TTML)
        assertThat(shifted).contains("""begin="00:00:04.000" end="00:00:06.500"""")
        assertThat(shifted).contains("""begin="11.5s" end="14s" dur="2.5s"""")
        assertThat(shifted).contains("""begin="3000ms" end="4500ms"""")

        val clamped = SubtitleShift.shift(ttml, -4_000L, SubtitleShiftFormat.TTML)
        assertThat(clamped).contains("""begin="00:00:00.000" end="00:00:01.000"""")
        assertThat(clamped).contains("""begin="0ms" end="0ms"""")
    }

    @Test
    fun manualSubtitleSyncClampsToPlusMinusFiveSeconds() {
        assertThat(clampManualSubtitleSyncMs(-9_000L)).isEqualTo(-5_000L)
        assertThat(clampManualSubtitleSyncMs(-2_400L)).isEqualTo(-2_400L)
        assertThat(clampManualSubtitleSyncMs(0L)).isEqualTo(0L)
        assertThat(clampManualSubtitleSyncMs(4_999L)).isEqualTo(4_999L)
        assertThat(clampManualSubtitleSyncMs(12_345L)).isEqualTo(5_000L)
    }

    @Test
    fun upscaledOutputSizeScalesProportionallyAndCapsUltrawideOrUnsupportedTargets() {
        // Native / unsupported target heights keep source size
        assertThat(upscaledOutputSize(854, 480, 0)).isEqualTo(VideoOutputSize(854, 480))
        assertThat(upscaledOutputSize(854, 480, 540)).isEqualTo(VideoOutputSize(854, 480))

        // Already >= target height never downscales
        assertThat(upscaledOutputSize(1920, 1080, 720)).isEqualTo(VideoOutputSize(1920, 1080))
        assertThat(upscaledOutputSize(1920, 1080, 1080)).isEqualTo(VideoOutputSize(1920, 1080))

        // 480p -> 1080p preserves aspect ratio (4:3 exact, 16:9 clamped at maxW=1920)
        assertThat(upscaledOutputSize(640, 480, 1080)).isEqualTo(VideoOutputSize(1440, 1080))
        assertThat(upscaledOutputSize(854, 480, 1080)).isEqualTo(VideoOutputSize(1920, 1079))

        // 720p -> 4K scales to 3840x2160
        assertThat(upscaledOutputSize(1280, 720, 2160)).isEqualTo(VideoOutputSize(3840, 2160))

        // 21:9 ultrawide 480p -> 1080p caps width at 1920 and proportionally bounds height
        val ultrawide = upscaledOutputSize(1280, 480, 1080)
        assertThat(ultrawide.width).isEqualTo(1920)
        assertThat(ultrawide.height).isEqualTo(720)
    }

    @Test
    fun liveVideoSettingsBoundsAndIdentityChecksWorkAsContract() {
        val defaultSettings = LiveVideoSettings()
        assertThat(defaultSettings.isIdentity()).isTrue()

        val upscaled = defaultSettings.copy(targetHeight = 1440)
        assertThat(upscaled.isIdentity()).isFalse()
        assertThat(upscaled.bounded().targetHeight).isEqualTo(1440)

        val clamped = LiveVideoSettings(
            brightness = 5f,
            contrast = -1f,
            targetHeight = 900,
            anime4kMode = 99,
            bloomStrength = 3f,
        ).bounded()
        assertThat(clamped.brightness).isEqualTo(1f)
        assertThat(clamped.contrast).isEqualTo(0f)
        assertThat(clamped.targetHeight).isEqualTo(0)
        assertThat(clamped.anime4kMode).isEqualTo(6)
        assertThat(clamped.bloomStrength).isEqualTo(1f)
    }

    @Test
    fun glslSanitizerRecursivelyPromotesNestedScalarsAndVectorConstructors() {
        val shader = """
            //!HOOK MAIN
            vec4 hook() {
                vec3 col = pow(max(vec3(0.5), 0), 2);
                float f = min(pow(px, 2), 1);
                return vec4(col * f, 1.0);
            }
        """.trimIndent()

        val sanitized = GlslSanitizer.sanitizeForAndroid(shader)
        assertThat(sanitized).startsWith("#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;")
        assertThat(sanitized).contains("#else\nprecision mediump float;\n#endif")
        assertThat(sanitized).contains("max(vec3(0.5), vec3(0.0))")
        assertThat(sanitized).contains("pow(max(vec3(0.5), vec3(0.0)), vec3(2.0))")
        assertThat(sanitized).contains("min(pow(px, 2.0), 1.0)")
    }
}
