package dev.endlesssea.app.ui.explore

import dev.endlesssea.app.tracking.AiringSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class AgendaWeekFilterTest {

    @Test
    fun `buildWeekDays always starts on Monday with 7 days and counts total and library slots`() {
        val utc = ZoneId.of("UTC")
        val wednesday = LocalDate.of(2026, 12, 9)
        val friday = LocalDate.of(2026, 12, 11)
        val slots = listOf(
            AiringSlot(
                mediaId = "a:1",
                title = "Anime Un",
                posterUrl = null,
                episode = 1,
                airingAtEpochSec = ZonedDateTime.of(2026, 12, 9, 12, 0, 0, 0, utc).toEpochSecond(),
                fromLibrary = true,
                kind = "anime",
            ),
            AiringSlot(
                mediaId = "a:2",
                title = "Anime Deux",
                posterUrl = null,
                episode = 2,
                airingAtEpochSec = ZonedDateTime.of(2026, 12, 9, 18, 0, 0, 0, utc).toEpochSecond(),
                fromLibrary = false,
                kind = "anime",
            ),
            AiringSlot(
                mediaId = "s:1",
                title = "Serie Vendredi",
                posterUrl = null,
                episode = 5,
                airingAtEpochSec = ZonedDateTime.of(2026, 12, 11, 20, 0, 0, 0, utc).toEpochSecond(),
                fromLibrary = false,
                kind = "series",
            ),
        )

        val cells = buildWeekDays(
            anchorDate = friday,
            slots = slots,
            today = wednesday,
            selected = friday,
            zone = utc,
        )

        assertEquals(7, cells.size)
        assertEquals(DayOfWeek.MONDAY, cells.first().date.dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, cells.last().date.dayOfWeek)

        val wedCell = cells.first { it.date == wednesday }
        assertTrue(wedCell.isToday)
        assertFalse(wedCell.isSelected)
        assertEquals(2, wedCell.count)
        assertEquals(1, wedCell.libraryCount)

        val friCell = cells.first { it.date == friday }
        assertTrue(friCell.isSelected)
        assertEquals(1, friCell.count)
        assertEquals(0, friCell.libraryCount)

        assertEquals(2, filterSlotsForDate(slots, wednesday, utc).size)
        assertEquals(1, filterSlotsForDate(slots, friday, utc).size)
    }
}
