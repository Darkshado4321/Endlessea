package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tranche 14-N : logique pure des écarts lecteur. */
class PlayerGap14NTest {

    // --- Décodeur ---------------------------------------------------------
    @Test
    fun `decoder mode maps legacy settings without changing them`() {
        assertEquals(DecoderMode.SOFTWARE, DecoderMode.fromLegacy(false, RequestedDecoder.AUTO_POLICY))
        assertEquals(DecoderMode.SOFTWARE, DecoderMode.fromLegacy(true, RequestedDecoder.SW))
        assertEquals(DecoderMode.HARDWARE, DecoderMode.fromLegacy(true, RequestedDecoder.HW_PLUS))
        assertEquals(DecoderMode.AUTO, DecoderMode.fromLegacy(true, RequestedDecoder.AUTO_COPY))
        assertEquals(RequestedDecoder.SW, DecoderMode.SOFTWARE.legacyRequested)
        assertFalse(DecoderMode.SOFTWARE.legacyTryHwDec)
    }

    @Test
    fun `decoder name classification is honest`() {
        assertEquals(DecoderKind.SOFTWARE, classifyDecoderName("c2.android.avc.decoder"))
        assertEquals(DecoderKind.SOFTWARE, classifyDecoderName("OMX.google.h264.decoder"))
        assertEquals(DecoderKind.HARDWARE, classifyDecoderName("c2.qti.avc.decoder"))
        assertEquals(DecoderKind.UNKNOWN, classifyDecoderName("mystery"))
        assertTrue(liveDecoderLabel("").contains("attente"))
    }

    @Test
    fun `candidate ordering respects mode and failed memory`() {
        val hw = DecoderCandidate("c2.qti.avc", hardwareAccelerated = true, softwareOnly = false)
        val sw = DecoderCandidate("c2.android.avc", hardwareAccelerated = false, softwareOnly = true)
        assertEquals(listOf(sw, hw), orderDecoderCandidates(listOf(hw, sw), DecoderMode.SOFTWARE, "video/avc"))
        assertEquals(listOf(hw, sw), orderDecoderCandidates(listOf(sw, hw), DecoderMode.HARDWARE, "video/avc"))
        val failures = DecoderFailureMemory().markFailed("video/avc", "c2.qti.avc")
        assertEquals(
            listOf(sw, hw),
            orderDecoderCandidates(listOf(hw, sw), DecoderMode.HARDWARE, "video/avc", failures),
        )
        // Échec sur un autre MIME : pas d'effet.
        assertEquals(
            listOf(hw, sw),
            orderDecoderCandidates(listOf(hw, sw), DecoderMode.HARDWARE, "video/hevc", failures),
        )
        assertEquals(failures, DecoderFailureMemory.decode(failures.encode()))
    }

    @Test
    fun `software switch confirmation only for heavy sources`() {
        assertTrue(decoderSwitchNeedsConfirmation(DecoderMode.SOFTWARE, 3840, 2160, false, 0))
        assertTrue(decoderSwitchNeedsConfirmation(DecoderMode.SOFTWARE, 1920, 1080, true, 0))
        assertFalse(decoderSwitchNeedsConfirmation(DecoderMode.SOFTWARE, 1280, 720, false, 2_000_000))
        assertFalse(decoderSwitchNeedsConfirmation(DecoderMode.HARDWARE, 3840, 2160, true, 40_000_000))
        assertNull(decoderTitleKey("https://example.invalid/x", null))
        assertEquals("media-1", decoderTitleKey("media-1", "ep-2"))
    }

    // --- Gestes fins --------------------------------------------------------
    @Test
    fun `sensitivities are bounded`() {
        val s = GestureSensitivities(seek = 99f, volume = Float.NaN, brightness = 0f).sanitized
        assertEquals(3f, s.seek)
        assertEquals(1f, s.volume)
        assertEquals(0.25f, s.brightness)
    }

    @Test
    fun `seek cancel zone and controller end drag`() {
        assertTrue(SeekCancelLogic.isInCancelZone(-300f, 1000f))
        assertFalse(SeekCancelLogic.isInCancelZone(-100f, 1000f))
        val controller = VolumeBrightnessGestureController(GestureConfig())
        controller.startDrag(100f, 1000f, 1000f, 60_000L, 600_000L, 0.5f, 7, 15)
        // Le mouvement horizontal choisit d'abord le mode seek ; la remontée
        // verticale suivante arme ensuite la zone d'annulation.
        assertEquals(PlayerDragMode.SEEK, controller.onDrag(200f, 0f, { "$it" }).mode)
        val update = controller.onDrag(0f, -300f, { "$it" })
        assertEquals(PlayerDragMode.SEEK, update.mode)
        assertTrue(update.seekCancelArmed)
        assertNull(controller.endDrag())
    }

    @Test
    fun `seek sensitivity scales the target`() {
        val controller = VolumeBrightnessGestureController(
            GestureConfig(sensitivities = GestureSensitivities(seek = 2f)),
        )
        controller.startDrag(100f, 1000f, 1000f, 0L, 600_000L, 0.5f, 7, 15)
        val update = controller.onDrag(100f, 0f, { "$it" })
        // 100/1000 * 180 s * 2 = 36 s.
        assertEquals(36_000L, update.seekTargetMs)
    }

    @Test
    fun `long press slide adjusts and locks speed`() {
        val controller = LongPressSpeedController(baseSpeed = 1f, initialSpeed = 2f)
        assertEquals(2.25f, controller.onSlide(-56f, 0.5f))
        assertEquals(2f, controller.onSlide(56f, 0.5f))
        controller.onSlide(0f, 0.02f)
        assertTrue(controller.locked)
        assertEquals(2f, controller.releaseSpeed())
        assertTrue(controller.label().contains("verrouillée"))
    }

    @Test
    fun `chapter double tap targets`() {
        val starts = listOf(0L, 60_000L, 120_000L)
        assertEquals(120_000L, chapterDoubleTapTarget(starts, 61_000L, 1))
        assertEquals(60_000L, chapterDoubleTapTarget(starts, 90_000L, -1))
        assertEquals(0L, chapterDoubleTapTarget(starts, 61_000L, -1))
        assertNull(chapterDoubleTapTarget(starts, 121_000L, 1))
        assertNull(chapterDoubleTapTarget(emptyList(), 0L, 1))
    }

    @Test
    fun `four finger tracker fires once per gesture`() {
        val tracker = FourFingerTracker()
        assertFalse(tracker.onPointerCount(2))
        assertTrue(tracker.onPointerCount(4))
        assertFalse(tracker.onPointerCount(4))
        assertFalse(tracker.onPointerCount(0))
        assertTrue(tracker.onPointerCount(5))
    }

    // --- Skip-silence -------------------------------------------------------
    @Test
    fun `skip silence arms only in cue gaps`() {
        val config = SkipSilenceConfig(mode = SkipSilenceMode.CUE_GAPS, minGapMs = 2_500L)
        val cues = listOf(CueWindow(0L, 2_000L), CueWindow(10_000L, 12_000L))
        assertTrue(skipSilenceArmed(config, 6_000L, cues, false, true))
        assertFalse(skipSilenceArmed(config, 1_000L, cues, false, true))
        assertFalse(skipSilenceArmed(config, 9_800L, cues, false, true))
        assertFalse(skipSilenceArmed(config, 6_000L, emptyList(), false, true))
        assertFalse(skipSilenceArmed(config, 6_000L, cues, true, true))
        assertFalse(skipSilenceArmed(SkipSilenceConfig(), 6_000L, cues, false, true))
        assertTrue(
            skipSilenceArmed(
                SkipSilenceConfig(mode = SkipSilenceMode.ALWAYS), 0L, emptyList(), false, true,
            ),
        )
        assertTrue(looksHearingImpaired("Français SDH", "fr"))
        assertFalse(looksHearingImpaired("Français", "fr"))
    }

    // --- Sous-titres atelier --------------------------------------------------
    @Test
    fun `subtitle speed transform and lookup are inverse`() {
        assertEquals(95_238L, transformSubtitleTimeMs(100_000L, 0L, 1.05f))
        assertEquals(100_000L, subtitleLookupPositionMs(95_238L, 0L, 1.05f))
        assertEquals(1f, sanitizeSubtitleSpeed(Float.NaN))
        assertEquals(MAX_SUBTITLE_SPEED, sanitizeSubtitleSpeed(9f))
    }

    @Test
    fun `subtitle drag and pinch are bounded`() {
        assertEquals(0.3f, subtitleBottomAfterDrag(0.1f, -200f, 1000f), 0.001f)
        assertEquals(0.5f, subtitleBottomAfterDrag(0.1f, -900f, 1000f), 0.001f)
        assertEquals(2.2f, subtitleScaleAfterPinch(2f, 2f), 0.001f)
        assertEquals(1f, subtitleScaleAfterPinch(1f, Float.NaN), 0.001f)
    }

    @Test
    fun `forced encoding decodes and auto falls back honestly`() {
        val bytes = "caf\u00E9".toByteArray(java.nio.charset.Charset.forName("windows-1252"))
        val forced = decodeSubtitleBytes(bytes, SubtitleEncodingChoice.WINDOWS_1252)
        assertEquals("café", forced.text)
        assertTrue(forced.forced)
        val auto = decodeSubtitleBytes("bonjour".toByteArray(Charsets.UTF_8), SubtitleEncodingChoice.AUTO)
        assertEquals("bonjour", auto.text)
        assertFalse(auto.forced)
    }

    @Test
    fun `subtitle shift applies speed to srt`() {
        val srt = "1\n00:01:40,000 --> 00:01:42,000\nBonjour\n"
        val shifted = SubtitleShift.shift(srt, 0L, SubtitleShiftFormat.SRT, speed = 1.25f)
        assertTrue(shifted.contains("00:01:20,000"))
    }

    // --- Pistes, hash, cadence ------------------------------------------------
    @Test
    fun `track names are clear in french`() {
        assertEquals(
            "Japonais · 5.1 · DTS",
            audioTrackDisplayName(
                TrackNameInput(language = "jpn", channelCount = 6, codec = "audio/vnd.dts"), 0,
            ),
        )
        assertEquals(
            "Français (forcé)",
            subtitleTrackDisplayName(TrackNameInput(language = "fre", forced = true), 0),
        )
        assertEquals(listOf("Français · 1", "Anglais", "Français · 2"),
            dedupeTrackNames(listOf("Français", "Anglais", "Français")))
        assertNull(cleanTrackLabel("https://example.invalid/sub.srt"))
    }

    @Test
    fun `local file hash matches the public algorithm shape`() {
        val head = ByteArray(LocalFileHash.CHUNK_BYTES)
        val tail = ByteArray(LocalFileHash.CHUNK_BYTES)
        // Taille seule quand tête/queue sont nulles.
        assertEquals("00000000000f4240", LocalFileHash.compute(1_000_000L, head, tail))
        head[0] = 1
        assertEquals("00000000000f4241", LocalFileHash.compute(1_000_000L, head, tail))
        assertNull(LocalFileHash.compute(100L, head, tail))
        assertTrue(LocalFileHash.isLocalFileUri("file:///tmp/x.mkv"))
        assertFalse(LocalFileHash.isLocalFileUri("https://example.invalid/x.mkv"))
    }

    @Test
    fun `refresh mode chooses exact multiple`() {
        val modes = listOf(
            SupportedDisplayMode(1, 60f),
            SupportedDisplayMode(2, 120f),
            SupportedDisplayMode(3, 90f),
        )
        val choice = chooseDisplayMode(24f, modes)
        assertNotNull(choice)
        assertEquals(120f, choice!!.refreshHz)
        assertEquals(5, choice.multiple)
        assertTrue(refreshMatchesContent(23.976f, 119.88f))
        assertFalse(refreshMatchesContent(24f, 60f))
        assertNull(chooseDisplayMode(0f, modes))
    }

    // --- Diagnostic -------------------------------------------------------------
    @Test
    fun `diagnostic explains buffering and blur with actions`() {
        val findings = diagnosePlayback(
            DiagnosticInput(
                width = 640, height = 360, bitrateBps = 800_000,
                bufferedAheadMs = 500L, playbackStateBuffering = true,
                decoderName = "c2.android.avc.decoder",
            ),
        )
        assertEquals(DiagnosticSeverity.PROBLEM, findings.first().severity)
        assertTrue(findings.any { it.action == DiagnosticAction.CAP_BITRATE })
        assertTrue(findings.any { it.title.contains("basse définition") })
    }

    @Test
    fun `diagnostic healthy playback says so`() {
        val findings = diagnosePlayback(
            DiagnosticInput(
                width = 1920, height = 1080, bitrateBps = 8_000_000,
                bufferedAheadMs = 30_000L, decoderName = "c2.qti.avc.decoder",
                frameRate = 24f, displayRefreshHz = 120f,
            ),
        )
        assertEquals(1, findings.size)
        assertTrue(findings.first().title.contains("saine"))
    }

    // --- Snapshot, capture, contextes, EQ --------------------------------------
    @Test
    fun `queue snapshot round trips without urls`() {
        val snapshot = QueueSnapshot(
            items = listOf(
                QueueSnapshotItem("media-1", "ep-1", "Épisode\t1", 1, 1f),
                QueueSnapshotItem("https://example.invalid/x", null, "Rejeté"),
                QueueSnapshotItem("media-1", "ep-2", "Épisode 2", 1, 2f),
            ),
            index = 0,
            positionMs = 42_000L,
            speed = 1.25f,
        )
        val decoded = QueueSnapshot.decode(snapshot.encode())
        assertNotNull(decoded)
        assertEquals(2, decoded!!.items.size)
        assertEquals(42_000L, decoded.positionMs)
        assertEquals(1.25f, decoded.speed)
        assertFalse(snapshot.encode().contains("https://"))
        assertNull(QueueSnapshot.decode("garbage"))
    }

    @Test
    fun `capture name and note are bounded and clean`() {
        val name = captureFileName(
            DEFAULT_CAPTURE_TEMPLATE, "Mon/Anime: Épisode 1", 754_000L, "png", 123L,
        )
        assertTrue(name.endsWith(".png"))
        assertFalse(name.contains("/"))
        assertTrue(name.contains("12-34"))
        val note = captureNote("Titre", 61_000L, "Ouverture", "Bonjour", true)
        assertTrue(note.contains("01:01"))
        assertTrue(note.contains("Bonjour"))
        assertEquals("Bonjour", captureSubtitleText("<i>Bonjour</i>"))
    }

    @Test
    fun `context profiles preview every touched setting`() {
        PlayerContext.entries.forEach { context ->
            val settings = contextProfileSettings(context)
            assertTrue(context.label, settings.previewLines().isNotEmpty())
        }
        assertEquals(110, contextProfileSettings(PlayerContext.CHILD).boostCapPercent)
        assertEquals(0.85f, contextProfileSettings(PlayerContext.LEARNING).speed)
    }

    @Test
    fun `eq user presets round trip and boost cap applies`() {
        val preset = EqUserPreset("Voix du soir", listOf(1f, 2f, 3f))
        val encoded = EqUserPresetStore.encode(listOf(preset))
        val decoded = EqUserPresetStore.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals("Voix du soir", decoded.first().name)
        assertEquals(7, decoded.first().bandsDb.size)
        assertEquals(130, cappedBoostPercent(200, 130))
        assertEquals(100, cappedBoostPercent(50, 130))
    }

    @Test
    fun `pip auto triggers are separate and speed cycles`() {
        assertTrue(
            shouldAutoEnterPipFor(
                PipAutoTrigger.HOME, pipEnabled = true, autoOnHome = true,
                autoOnBack = false, isPlaying = true, hasError = false,
            ),
        )
        assertFalse(
            shouldAutoEnterPipFor(
                PipAutoTrigger.BACK_NAVIGATION, pipEnabled = true, autoOnHome = true,
                autoOnBack = false, isPlaying = true, hasError = false,
            ),
        )
        assertEquals(1.25f, nextPipSpeed(1f))
        assertEquals(1f, nextPipSpeed(2f))
    }
}
