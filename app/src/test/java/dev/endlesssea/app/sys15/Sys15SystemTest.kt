package dev.endlesssea.app.sys15

import dev.endlesssea.app.appwidget.WidgetPrefs
import dev.endlesssea.app.max13g.NotificationPrivacy
import dev.endlesssea.app.mediaserver.PersonalServerClient
import dev.endlesssea.app.tracking.TrackerCapabilities
import dev.endlesssea.extensions.api.model.ExtensionSetting
import dev.endlesssea.extensions.api.model.Quality
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** §tranche15-E — logique pure du système (écrits, non lancés ici). */
class Sys15SystemTest {

    @Test
    fun quietHoursWrapMidnight() {
        val s = NotificationPolicy.Settings(quietFromMinute = 22 * 60, quietUntilMinute = 7 * 60)
        assertTrue(NotificationPolicy.isQuiet(s, 23 * 60))
        assertTrue(NotificationPolicy.isQuiet(s, 6 * 60))
        assertFalse(NotificationPolicy.isQuiet(s, 12 * 60))
        assertFalse(NotificationPolicy.isQuiet(NotificationPolicy.Settings(), 23 * 60))
    }

    @Test
    fun leadAlertsAreBoundedAndOrdered() {
        val instants = NotificationPolicy.alertInstantsSec(
            airingAtSec = 10_000, leadMinutes = 30, nowSec = 0,
        )
        assertEquals(listOf(8_200L, 10_000L), instants)
        assertEquals(
            listOf(10_000L),
            NotificationPolicy.alertInstantsSec(10_000, leadMinutes = 0, nowSec = 0),
        )
        assertTrue(
            NotificationPolicy.alertInstantsSec(100, leadMinutes = 30, nowSec = 200)
                .isEmpty(),
        )
    }

    @Test
    fun genericPrivacyHidesTitle() {
        assertEquals(
            "EndlessSea",
            NotificationPolicy.safeTitle(NotificationPrivacy.GENERIC, "Titre secret"),
        )
        assertEquals(
            "Titre",
            NotificationPolicy.safeTitle(NotificationPrivacy.FULL, "Titre"),
        )
        assertFalse(NotificationPolicy.shouldPost(NotificationPrivacy.SILENT))
    }

    @Test
    fun widgetRowsFollowHeightAndSetting() {
        assertEquals(2, WidgetPrefs.rowsForHeight(90, maxRows = 6))
        assertEquals(4, WidgetPrefs.rowsForHeight(180, maxRows = 6))
        assertEquals(3, WidgetPrefs.rowsForHeight(400, maxRows = 3))
        assertEquals("", WidgetPrefs.staleLabel(1_000_000, 1_000_000 + 30 * 60_000))
        assertTrue(WidgetPrefs.staleLabel(0, 10_000_000).isEmpty())
    }

    @Test
    fun serverItemParsingAndResume() {
        val item = PersonalServerClient.parseItem(
            JSONObject(
                """{"Id":"abc","Name":"Film","Type":"Movie","ProductionYear":2024,
                   "RunTimeTicks":36000000000,
                   "UserData":{"PlaybackPositionTicks":6000000000,"Played":false},
                   "ImageTags":{"Primary":"x"},"Genres":["Drame"]}""",
            ),
            "http://192.168.1.10:8096",
        )!!
        assertEquals(3_600_000L, item.runtimeMs)
        assertEquals(600_000L, item.resumeMs)
        assertTrue(item.posterUrl!!.contains("/Items/abc/Images/Primary"))
        assertEquals("abc", PersonalServerClient.itemIdFromMediaId("server:abc"))
        assertNull(PersonalServerClient.itemIdFromMediaId("ext:abc"))
        assertEquals(Quality.Q1080, PersonalServerClient.qualityForHeight(1080))
    }

    @Test
    fun trackerCapabilitiesAreHonest() {
        assertTrue(TrackerCapabilities.of("ANILIST")!!.pushScore)
        assertFalse(TrackerCapabilities.of("TRAKT")!!.readProgress)
        assertTrue(TrackerCapabilities.of("TMDB")!!.metadataOnly)
        assertEquals(5_000L, TrackerCapabilities.retryAfterMs("5", fallbackMs = 600))
        assertEquals(60_000L, TrackerCapabilities.retryAfterMs("9999", fallbackMs = 600))
        assertEquals(600L, TrackerCapabilities.retryAfterMs(null, fallbackMs = 600))
    }

    @Test
    fun extensionSettingSanitize() {
        val slider = ExtensionSetting(
            key = "quality", title = "Qualité", type = ExtensionSetting.Type.SLIDER,
            defaultValue = "50",
        ).apply { minValue = 0f; maxValue = 100f; stepValue = 10f }
        assertEquals("60", slider.sanitizeValue("57"))
        assertEquals("100", slider.sanitizeValue("999"))
        assertEquals("50", slider.sanitizeValue("abc"))

        val multi = ExtensionSetting(
            key = "langs", title = "Langues", type = ExtensionSetting.Type.MULTI_LIST,
        ).apply { options = listOf("fr", "en", "ja") }
        assertEquals("fr,ja", multi.sanitizeValue("fr,xx,ja,fr"))
        assertEquals("", multi.sanitizeValue("xx"))

        val list = ExtensionSetting(
            key = "mode", title = "Mode", type = ExtensionSetting.Type.LIST,
            defaultValue = "auto",
        ).apply { options = listOf("auto", "direct") }
        assertEquals("auto", list.sanitizeValue("inconnu"))
    }
}
