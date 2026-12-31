package dev.endlesssea.app

import dev.endlesssea.app.navigation.NavigationBranches
import dev.endlesssea.app.navigation.Screen
import dev.endlesssea.app.navigation.allTabScreens
import dev.endlesssea.app.tracking.AiringSlot
import dev.endlesssea.app.ui.explore.buildMonthGrid
import dev.endlesssea.app.ui.explore.filterSlotsForDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

class NavigationAndCalendarTest {

    @Test
    fun `month grid starts on Monday, ends on Sunday, and counts slots accurately`() {
        val utc = ZoneId.of("UTC")
        val targetDate = LocalDate.of(2026, 12, 10)
        val slot = AiringSlot(
            mediaId = "src:1",
            title = "Test Anime",
            posterUrl = null,
            episode = 4,
            airingAtEpochSec = ZonedDateTime.of(2026, 12, 10, 18, 0, 0, 0, utc).toEpochSecond(),
            fromLibrary = true,
            kind = "anime",
        )
        val grid = buildMonthGrid(
            month = YearMonth.of(2026, 12),
            slots = listOf(slot),
            today = LocalDate.of(2026, 12, 4),
            selected = targetDate,
            zone = utc,
        )
        assertTrue(grid.size % 7 == 0)
        assertEquals(java.time.DayOfWeek.MONDAY, grid.first().date.dayOfWeek)
        assertEquals(java.time.DayOfWeek.SUNDAY, grid.last().date.dayOfWeek)
        val cell = grid.first { it.date == targetDate }
        assertEquals(1, cell.count)
        assertTrue(cell.isSelected)
        assertEquals(listOf(slot), filterSlotsForDate(listOf(slot), targetDate, utc))
        assertTrue(filterSlotsForDate(listOf(slot), targetDate.plusDays(1), utc).isEmpty())
    }

    @Test
    fun `navigation screens expose standalone search plus main tabs`() {
        assertTrue(Screen.Home in allTabScreens)
        assertTrue(Screen.Explore in allTabScreens)
        assertTrue(Screen.Library in allTabScreens)
        assertTrue(Screen.Downloads in allTabScreens)
        assertTrue(Screen.Search in allTabScreens)
    }

    @Test
    fun `each tab owns an isolated navigation branch and resolves scoped destinations accurately`() {
        val branches = allTabScreens.map { NavigationBranches.branchRoute(it.route) }.toSet()
        val roots = allTabScreens.map { NavigationBranches.rootRoute(it.route) }.toSet()
        assertEquals(allTabScreens.size, branches.size)
        assertEquals(allTabScreens.size, roots.size)

        assertEquals("branch/explore", NavigationBranches.branchRoute("explore"))
        assertEquals("explore/root", NavigationBranches.rootRoute("explore"))
        assertEquals("library/details/123", NavigationBranches.scopedRoute("library", "details/123"))

        assertEquals("explore", NavigationBranches.tabForDestination("explore/root"))
        assertEquals("explore", NavigationBranches.tabForDestination("explore/details/{id}"))
        assertEquals("library", NavigationBranches.tabForDestination("library/details/{id}"))
        assertEquals("home", NavigationBranches.tabForDestination("branch/home"))
        assertEquals("library", NavigationBranches.tabForDestination("libraryLocal"))

        assertTrue(NavigationBranches.isRootDestination("home/root"))
        assertTrue(NavigationBranches.isRootDestination("library/root"))
        assertFalse(NavigationBranches.isRootDestination("explore/details/{id}"))

        assertTrue(NavigationBranches.isImmersiveDestination("explore/details/{id}"))
        assertTrue(NavigationBranches.isImmersiveDestination("library/localDetails/{folder}"))
        assertFalse(NavigationBranches.isImmersiveDestination("explore/root"))
    }
}
