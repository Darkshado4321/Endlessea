package dev.endlesssea.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class WorkersAndLinkRefreshTest {

    @Test
    fun `low battery worker helper pauses only below threshold while not charging`() {
        assertTrue(LowBatteryDownloadPauseWorker.isBatteryLow(levelPct = 12, isCharging = false, minBatteryPct = 15))
        assertFalse(LowBatteryDownloadPauseWorker.isBatteryLow(levelPct = 15, isCharging = false, minBatteryPct = 15))
        assertFalse(LowBatteryDownloadPauseWorker.isBatteryLow(levelPct = 8, isCharging = true, minBatteryPct = 15))
    }

    @Test
    fun `off-peak window detection handles overnight 23h to 7h range`() {
        assertTrue(OffPeakDownloadWorker.isHourInOffPeakWindow(23, 23, 7))
        assertTrue(OffPeakDownloadWorker.isHourInOffPeakWindow(2, 23, 7))
        assertTrue(OffPeakDownloadWorker.isHourInOffPeakWindow(6, 23, 7))
        assertFalse(OffPeakDownloadWorker.isHourInOffPeakWindow(7, 23, 7))
        assertFalse(OffPeakDownloadWorker.isHourInOffPeakWindow(14, 23, 7))
    }

    @Test
    fun `off-peak delay is zero inside window and exact hours until start outside window`() {
        val utc = ZoneId.of("UTC")
        val atNight = ZonedDateTime.of(2026, 12, 4, 1, 30, 0, 0, utc).toInstant().toEpochMilli()
        assertEquals(0L, OffPeakDownloadWorker.computeDelayMsUntilOffPeak(atNight, 23, 7, utc))

        val afternoon = ZonedDateTime.of(2026, 12, 4, 20, 0, 0, 0, utc).toInstant().toEpochMilli()
        val threeHoursMs = 3L * 60L * 60L * 1000L
        assertEquals(threeHoursMs, OffPeakDownloadWorker.computeDelayMsUntilOffPeak(afternoon, 23, 7, utc))
        assertEquals(afternoon + threeHoursMs, OffPeakDownloadWorker.nextTriggerEpochMs(afternoon, 23, 7, utc))
    }

    @Test
    fun `download constraint policy maps requiresCharging and unmetered network to WorkManager Constraints`() {
        val saver = DownloadConstraintPolicy.forProfile(
            profile = DownloadPowerProfile.BATTERY_SAVER,
            offPeakOnly = true,
            startHour = 1,
            endHour = 6,
        )
        val wm = saver.toWorkManagerConstraints(enforceBatteryAndCharging = true)
        assertEquals(androidx.work.NetworkType.UNMETERED, wm.requiredNetworkType)
        assertTrue(wm.requiresCharging())
        assertTrue(wm.requiresBatteryNotLow())
        assertTrue(wm.requiresStorageNotLow())

        val perf = DownloadConstraintPolicy.forProfile(DownloadPowerProfile.PERFORMANCE)
        val perfWm = perf.toWorkManagerConstraints(enforceBatteryAndCharging = true)
        assertEquals(androidx.work.NetworkType.CONNECTED, perfWm.requiredNetworkType)
        assertFalse(perfWm.requiresCharging())
        assertFalse(perfWm.requiresBatteryNotLow())
        assertTrue(perfWm.requiresStorageNotLow())
    }

    @Test
    fun `constrained resume and off-peak work requests attach configured constraints`() {
        val policy = DownloadConstraintPolicy(
            requiresUnmeteredNetwork = true,
            requiresCharging = true,
            requiresBatteryNotLow = true,
            requiresStorageNotLow = true,
            offPeakOnly = true,
            offPeakStartHour = 23,
            offPeakEndHour = 7,
        )
        val resumeReq = ConstrainedDownloadResumeWorker.buildRequest(policy)
        assertEquals(androidx.work.NetworkType.UNMETERED, resumeReq.workSpec.constraints.requiredNetworkType)
        assertTrue(resumeReq.workSpec.constraints.requiresCharging())
        assertTrue(resumeReq.workSpec.constraints.requiresBatteryNotLow())
        assertTrue(resumeReq.workSpec.constraints.requiresStorageNotLow())

        val offPeakReq = OffPeakDownloadWorker.buildRequest(policy)
        assertEquals(androidx.work.NetworkType.UNMETERED, offPeakReq.workSpec.constraints.requiredNetworkType)
        assertTrue(offPeakReq.workSpec.constraints.requiresCharging())
        assertTrue(offPeakReq.workSpec.constraints.requiresBatteryNotLow())
        assertTrue(offPeakReq.workSpec.constraints.requiresStorageNotLow())

        val guardReq = LowBatteryDownloadPauseWorker.buildPeriodicRequest(
            minBatteryPct = 20,
            requiresCharging = true,
            requiresUnmeteredNetwork = true,
        )
        assertFalse(guardReq.workSpec.constraints.requiresBatteryNotLow())
        assertFalse(guardReq.workSpec.constraints.requiresCharging())
        assertTrue(guardReq.workSpec.input.getBoolean(LowBatteryDownloadPauseWorker.KEY_REQUIRE_CHARGING, false))
        assertEquals(20, guardReq.workSpec.input.getInt(LowBatteryDownloadPauseWorker.KEY_MIN_BATTERY_PCT, 0))
    }

    @Test
    fun `shouldPauseForPowerState enforces charging requirement when enabled`() {
        assertTrue(
            LowBatteryDownloadPauseWorker.shouldPauseForPowerState(
                levelPct = 85,
                isCharging = false,
                minBatteryPct = 15,
                requiresCharging = true,
            ),
        )
        assertFalse(
            LowBatteryDownloadPauseWorker.shouldPauseForPowerState(
                levelPct = 85,
                isCharging = true,
                minBatteryPct = 15,
                requiresCharging = true,
            ),
        )
        assertTrue(
            LowBatteryDownloadPauseWorker.shouldPauseForPowerState(
                levelPct = 85,
                isCharging = false,
                minBatteryPct = 15,
                requiresCharging = false,
                isPowerSaveMode = true,
            ),
        )
        assertFalse(
            LowBatteryDownloadPauseWorker.shouldPauseForPowerState(
                levelPct = 85,
                isCharging = true,
                minBatteryPct = 15,
                requiresCharging = false,
                isPowerSaveMode = true,
            ),
        )
    }
}
