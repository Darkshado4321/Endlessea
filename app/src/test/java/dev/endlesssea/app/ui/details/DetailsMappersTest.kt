package dev.endlesssea.app.ui.details

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DetailsMappersTest {
    @Test fun `external ids decoder accepts blank legacy value`() {
        val ids = mutableExternalIds("")
        ids.put("metadata_provider", "ANILIST")
        assertEquals("ANILIST", ids.getString("metadata_provider"))
    }

    @Test fun `external ids decoder accepts malformed legacy value`() {
        val ids = mutableExternalIds("not-json")
        assertFalse(ids.keys().hasNext())
    }

    @Test fun `external ids decoder preserves valid values`() {
        val ids = mutableExternalIds("{\"anilist\":123}")
        assertEquals(123, ids.getInt("anilist"))
    }
}
