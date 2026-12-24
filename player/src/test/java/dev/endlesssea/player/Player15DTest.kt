package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tranche 15-D — logique pure, écrite sans compilation (consigne). */
class Player15DTest {

    @Test
    fun sbvConvertsAndCleans() {
        val out = LegacySubtitleFormats.convert(
            "film.sbv",
            "0:00:01.000,0:00:03.500\nBonjour <i>tout</i> le monde\n\n" +
                "0:00:04.000,0:00:05.000\nDeuxième &amp; fin\n",
        )
        assertNotNull(out)
        assertEquals(LegacySubtitleFormat.SBV, out!!.format)
        assertEquals(2, out.cues.size)
        assertEquals("Bonjour tout le monde", out.cues[0].text)
        assertTrue(out.srt.contains("00:00:01,000 --> 00:00:03,500"))
    }

    @Test
    fun samiUsesNextSyncAsEndAndDropsBlank() {
        val out = LegacySubtitleFormats.convert(
            "film.smi",
            "<SAMI><BODY>" +
                "<SYNC Start=1000><P Class=FRCC>Salut<br>à tous" +
                "<SYNC Start=3000><P Class=FRCC>&nbsp;" +
                "<SYNC Start=5000><P Class=FRCC>Fin" +
                "</BODY></SAMI>",
        )
        assertNotNull(out)
        assertEquals(2, out!!.cues.size)
        assertEquals(3_000L, out.cues[0].endMs)
        assertEquals("Salut\nà tous", out.cues[0].text)
    }

    @Test
    fun microDvdFramesUseFpsAndSayAssumption() {
        val out = LegacySubtitleFormats.convert(
            "film.sub",
            "{25}{75}Une seconde|deux lignes\n{100}{125}Suite\n",
            fps = null,
        )
        assertNotNull(out)
        assertEquals(25f, out!!.assumedFps)
        assertEquals(1_000L, out.cues[0].startMs)
        assertEquals("Une seconde\ndeux lignes", out.cues[0].text)
        val timed = LegacySubtitleFormats.convert(
            "film.sub", "{00:00:02}{00:00:04}Temps\n",
        )
        assertNull(timed!!.assumedFps)
        assertEquals(2_000L, timed.cues[0].startMs)
    }

    @Test
    fun mpl2AndSubViewerConvert() {
        val mpl = LegacySubtitleFormats.convert("film.mpl", "[10][35]Bonjour|suite\n")
        assertEquals(1_000L, mpl!!.cues[0].startMs)
        assertEquals(3_500L, mpl.cues[0].endMs)
        val sub = LegacySubtitleFormats.convert(
            "film.sub",
            "[INFORMATION]\n[TITLE]Test\n[END INFORMATION]\n" +
                "00:00:01.00,00:00:03.50\nBonjour[br]suite\n",
        )
        assertEquals(LegacySubtitleFormat.SUBVIEWER, sub!!.format)
        assertEquals("Bonjour\nsuite", sub.cues[0].text)
    }

    @Test
    fun lrcOffsetMultipleStampsAndWordStamps() {
        val out = LegacySubtitleFormats.convert(
            "chanson.lrc",
            "[offset:500]\n[00:10.00][00:20.00]Refrain <00:10.50>chanté\n" +
                "[00:30.00]Fin\n",
        )
        assertNotNull(out)
        assertEquals(3, out!!.cues.size)
        assertEquals(9_500L, out.cues[0].startMs)
        assertEquals("Refrain chanté", out.cues[0].text)
    }

    @Test
    fun repairTrimsOverlapsExtendsAndDedupes() {
        val (cues, report) = LegacySubtitleFormats.repair(
            listOf(
                TimedCue(2_000L, 2_100L, "Court"),
                TimedCue(0L, 3_000L, "Long"),
                TimedCue(5_000L, 6_000L, "  "),
                TimedCue(5_000L, 6_000L, "Double"),
                TimedCue(5_000L, 6_000L, "Double"),
            ),
        )
        assertEquals(3, cues.size)
        assertEquals(2_000L, cues[0].endMs)
        assertTrue(report.changed)
        assertEquals(1, report.overlapsTrimmed)
        assertTrue(report.summaryFr().contains("réparation"))
    }

    @Test
    fun srtAndUnknownAreNotLegacy() {
        assertNull(
            LegacySubtitleFormats.convert(
                "film.srt", "1\n00:00:01,000 --> 00:00:02,000\nBonjour\n",
            ),
        )
        assertFalse(LegacySubtitleFormat.isLegacyExtension("film.srt"))
        assertTrue(LegacySubtitleFormat.isLegacyExtension("film.lrc?x=1"))
        assertTrue("sbv" in LegacySubtitleFormat.LOCAL_PICKER_EXTENSIONS)
    }

    @Test
    fun queueShuffleHasNoRepeatAndRepeatAllWraps() {
        val order = PlaybackQueuePolicy.shuffledOrder(8, 3, seed = 42L)
        assertEquals(8, order.distinct().size)
        assertEquals(3, order.first())
        val last = PlaybackQueuePolicy.QueueState(
            size = 3, currentIndex = 2,
            repeatMode = PlaybackQueuePolicy.RepeatMode.ALL,
        )
        assertEquals(
            PlaybackQueuePolicy.NextAction.Play(0),
            PlaybackQueuePolicy.onTrackEnded(last),
        )
        assertEquals(
            PlaybackQueuePolicy.NextAction.Stop,
            PlaybackQueuePolicy.next(last.copy(
                repeatMode = PlaybackQueuePolicy.RepeatMode.OFF,
            )),
        )
    }

    @Test
    fun trackPolicyPrefersLanguageAndAvoidsCommentary() {
        val audio = TrackSelectionPolicy.chooseAudio(
            listOf(
                TrackSelectionPolicy.Track("en", "eng", isDefault = true, channels = 6),
                TrackSelectionPolicy.Track("fr", "fre", channels = 2),
                TrackSelectionPolicy.Track("fr-com", "fr", isCommentary = true),
            ),
            listOf("fr", "en"),
        )
        assertEquals("fr", audio?.id)
        val subs = TrackSelectionPolicy.chooseSubtitles(
            listOf(
                TrackSelectionPolicy.Track("fr-forced", "fr", isForced = true),
                TrackSelectionPolicy.Track("fr-full", "fr"),
            ),
            listOf("fr"),
            TrackSelectionPolicy.SubtitleMode.ALWAYS,
            audioLanguage = "ja",
        )
        assertEquals("fr-full", subs?.id)
    }

    @Test
    fun contentProfileDetection() {
        val memory = PlayerProfileMemory()
        assertEquals(
            MediaContentProfile.ANIME,
            memory.detectContentProfile("anime", null),
        )
        assertEquals(
            MediaContentProfile.DEFAULT,
            memory.detectContentProfile(null, "Quelque chose"),
        )
    }

    @Test
    fun liveLabelAndStreamMime() {
        assertEquals("Direct", PlayerStats(isLive = true, behindLiveMs = 1_000L).liveLabel)
        assertEquals(
            "Direct −12 s",
            PlayerStats(isLive = true, behindLiveMs = 12_000L).liveLabel,
        )
        assertEquals("", PlayerStats().liveLabel)
        assertEquals(
            androidx.media3.common.MimeTypes.APPLICATION_RTSP,
            inferStreamMimeType(
                "rtsp://example.invalid/live",
                dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
            ),
        )
        assertEquals(
            androidx.media3.common.MimeTypes.APPLICATION_SS,
            inferStreamMimeType(
                "https://example.invalid/film.ism/manifest",
                dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
            ),
        )
    }
}
