package dev.endlesssea.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartDownloadPolicyTest {

    @Test
    fun checkAdmission_blocksWhenWifiOnlyAndNotOnWifi() {
        val res = SmartDownloadPolicy.checkAdmission(
            config = SmartDownloadConfig(wifiOnly = true),
            isOnWifi = false,
            availableBytes = 10_000_000_000L,
            estimatedSizeBytes = 500_000_000L,
            currentHourOfDay = 2,
        )
        assertEquals(DownloadAdmission.BlockedNoWifi, res)
    }

    @Test
    fun checkAdmission_warnsOnLowStorage() {
        val res = SmartDownloadPolicy.checkAdmission(
            config = SmartDownloadConfig(wifiOnly = false, minFreeStorageBytes = 1_000_000_000L),
            isOnWifi = true,
            availableBytes = 1_200_000_000L,
            estimatedSizeBytes = 500_000_000L,
            currentHourOfDay = 12,
        )
        assertTrue(res is DownloadAdmission.LowStorage)
    }

    @Test
    fun checkAdmission_honorsOvernightScheduleWindow() {
        val cfg = SmartDownloadConfig(wifiOnly = false, scheduleStartHour = 23, scheduleEndHour = 6)
        assertEquals(
            DownloadAdmission.Allowed,
            SmartDownloadPolicy.checkAdmission(cfg, true, 10_000_000_000L, 100L, currentHourOfDay = 1),
        )
        assertEquals(
            DownloadAdmission.OutsideScheduleWindow,
            SmartDownloadPolicy.checkAdmission(cfg, true, 10_000_000_000L, 100L, currentHourOfDay = 14),
        )
    }
}
