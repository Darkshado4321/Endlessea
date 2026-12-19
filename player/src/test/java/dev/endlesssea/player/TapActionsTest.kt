package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TapActionsTest {

    @Test
    fun unknownIdentifiersFallBackToTheDefault() {
        assertEquals(TapAction.SEEK, TapAction.of(null, TapAction.SEEK))
        assertEquals(TapAction.PLAY_PAUSE, TapAction.of("inconnu", TapAction.PLAY_PAUSE))
        assertEquals(HoldAction.SPEED, HoldAction.of(null, HoldAction.SPEED))
    }

    @Test
    fun storedIdentifiersRoundTrip() {
        TapAction.entries.forEach { assertEquals(it, TapAction.of(it.id, TapAction.NONE)) }
        HoldAction.entries.forEach { assertEquals(it, HoldAction.of(it.id, HoldAction.NONE)) }
    }

    @Test
    fun labelsAndIdentifiersAreDistinct() {
        assertEquals(TapAction.entries.size, TapAction.entries.map { it.id }.toSet().size)
        assertEquals(TapAction.entries.size, TapAction.entries.map { it.label }.toSet().size)
        assertEquals(HoldAction.entries.size, HoldAction.entries.map { it.label }.toSet().size)
        assertTrue(TapAction.entries.none { it.label.isBlank() })
    }

    @Test
    fun defaultConfigKeepsHistoricBehaviour() {
        val c = GestureConfig()
        assertEquals(TapAction.SEEK, c.doubleTapLeft)
        assertEquals(TapAction.PLAY_PAUSE, c.doubleTapCenter)
        assertEquals(TapAction.SEEK, c.doubleTapRight)
        assertEquals(HoldAction.SPEED, c.holdAction)
    }
}
