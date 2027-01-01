package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tranche 3 P4 : seuil vu, zones, still-watching, retour externe, mpv.conf. */
class PlayerTranche3Test {

    @Test
    fun watchedThresholdDefaultsToHistorical90() {
        // Durée assez longue pour ne pas déclencher aussi la fenêtre « 15 s ».
        assertFalse(PlayerWatchedThreshold.isWatched(890_000, 1_000_000, ended = false))
        assertTrue(PlayerWatchedThreshold.isWatched(900_000, 1_000_000, ended = false))
        // Fenêtre historique « à 15 s de la fin ».
        assertTrue(PlayerWatchedThreshold.isWatched(1_185_000, 1_200_000, ended = false))
        assertTrue(PlayerWatchedThreshold.isWatched(0, 0, ended = true))
        assertFalse(PlayerWatchedThreshold.isWatched(0, 100_000, ended = false))
    }

    @Test
    fun watchedThreshold100MeansRealEndOnly() {
        assertFalse(
            PlayerWatchedThreshold.isWatched(1_190_000, 1_200_000, false, 100),
        )
        assertTrue(
            PlayerWatchedThreshold.isWatched(1_200_000, 1_200_000, false, 100),
        )
        assertEquals(50, PlayerWatchedThreshold.sanitize(10))
        assertEquals(100, PlayerWatchedThreshold.sanitize(500))
        assertTrue(PlayerWatchedThreshold.isWatched(60_000, 100_000, false, 50))
    }

    @Test
    fun gestureZonesDefaultMatchesHistoricalThirds() {
        val z = GestureZones.DEFAULT
        assertEquals(-1, z.sideFor(0.10f))
        assertEquals(0, z.sideFor(0.50f))
        assertEquals(1, z.sideFor(0.90f))
        assertFalse(z.inEdgeBand(0.01f))
        val wide = GestureZones.preset("centre_large")
        assertEquals(0, wide.sideFor(0.30f))
        assertTrue(wide.inEdgeBand(0.02f))
        assertEquals(GestureZones.DEFAULT, GestureZones.preset("inconnu"))
        // Bornes.
        assertEquals(0.60f, GestureZones(2f, 0f).sanitized.centerWidthFraction)
    }

    @Test
    fun stillWatchingGate() {
        assertFalse(StillWatching.shouldPrompt(10, 0))
        assertFalse(StillWatching.shouldPrompt(2, 3))
        assertTrue(StillWatching.shouldPrompt(3, 3))
        assertEquals(30, StillWatching.remainingSec(1_000, 1_000))
        assertEquals(0, StillWatching.remainingSec(1_000, 60_000))
    }

    @Test
    fun externalReturnReportedWinsAndIsBounded() {
        val outcome = ExternalPlaybackReturn.interpret(
            extras = mapOf("position" to 900_000L, "duration" to 1_200_000L),
            startPositionMs = 100_000,
            knownDurationMs = 1_200_000,
            elapsedMs = 60_000,
        )
        assertTrue(outcome is ExternalPlaybackReturn.Outcome.Reported)
        assertEquals(900_000L, (outcome as ExternalPlaybackReturn.Outcome.Reported).positionMs)
        val capped = ExternalPlaybackReturn.interpret(
            extras = mapOf("position" to 9_999_999L),
            startPositionMs = 0,
            knownDurationMs = 1_200_000,
            elapsedMs = 60_000,
        )
        assertEquals(
            1_200_000L,
            (capped as ExternalPlaybackReturn.Outcome.Reported).positionMs,
        )
    }

    @Test
    fun externalReturnEstimatesHonestlyOrKeepsStart() {
        val estimated = ExternalPlaybackReturn.interpret(
            extras = emptyMap(),
            startPositionMs = 100_000,
            knownDurationMs = 1_200_000,
            elapsedMs = 300_000,
        )
        assertTrue(estimated is ExternalPlaybackReturn.Outcome.Estimated)
        assertEquals(400_000L, (estimated as ExternalPlaybackReturn.Outcome.Estimated).positionMs)
        // Retour quasi immédiat : pas d'estimation.
        val unknown = ExternalPlaybackReturn.interpret(
            extras = emptyMap(),
            startPositionMs = 100_000,
            knownDurationMs = 1_200_000,
            elapsedMs = 1_000,
        )
        assertTrue(unknown is ExternalPlaybackReturn.Outcome.Unknown)
        // Sans durée connue : pas d'estimation non plafonnée.
        val noDuration = ExternalPlaybackReturn.interpret(
            extras = emptyMap(),
            startPositionMs = 100_000,
            knownDurationMs = 0,
            elapsedMs = 300_000,
        )
        assertTrue(noDuration is ExternalPlaybackReturn.Outcome.Unknown)
        // Position absurde ignorée.
        val absurd = ExternalPlaybackReturn.interpret(
            extras = mapOf("position" to 999_999_999_999L),
            startPositionMs = 100_000,
            knownDurationMs = 0,
            elapsedMs = 0,
        )
        assertTrue(absurd is ExternalPlaybackReturn.Outcome.Unknown)
    }

    @Test
    fun mpvConfAllowlistAndRejections() {
        val parsed = MpvUserConfig.parseMpvConf(
            """
            # commentaire
            deband=yes
            sharpen=0.40
            script=/tmp/evil.lua
            include=autre.conf
            input-ipc-server=/tmp/sock
            vf=lavfi=[...]
            sub-delay=-0.5
            """.trimIndent(),
        )
        assertEquals(
            listOf("deband" to "yes", "sharpen" to "0.40", "sub-delay" to "-0.5"),
            parsed.options,
        )
        assertEquals(4, parsed.rejected.size)
        assertFalse(parsed.isClean)
    }

    @Test
    fun inputConfAllowlistAndBounds() {
        val parsed = MpvUserConfig.parseInputConf(
            """
            RIGHT seek 10
            LEFT seek -10
            x run /bin/sh
            q quit
            """.trimIndent(),
        )
        assertEquals(3, parsed.bindings.size)
        assertEquals(1, parsed.rejected.size)
        val tooBig = MpvUserConfig.parseMpvConf("deband=yes\n".repeat(5_000))
        assertTrue(tooBig.options.isEmpty())
        assertTrue(tooBig.rejected.isNotEmpty())
    }

    @Test
    fun cueParserShared() {
        val cues = SubtitleCueParser.parse(
            """
            1
            00:00:01,000 --> 00:00:03,500
            <i>Bonjour</i> tout le monde

            2
            00:01:00.000 --> 00:01:02.000
            Deuxième réplique
            """.trimIndent(),
        )
        assertEquals(2, cues.size)
        assertEquals(1_000L, cues[0].startMs)
        assertEquals("Bonjour tout le monde", cues[0].text)
        assertEquals(60_000L, cues[1].startMs)
    }
}
