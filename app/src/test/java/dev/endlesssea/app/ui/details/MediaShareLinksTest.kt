package dev.endlesssea.app.ui.details

import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaShareLinksTest {
    @Test fun linkKeepsCompositeExtensionIdAsOnePathSegment() {
        val mediaId = "catalog:https://source.test/anime/season 1?id=42"
        val link = mediaShareLink(mediaId)

        assertTrue(link.startsWith("endlesssea://media/"))
        val encodedSegment = link.substringAfter("endlesssea://media/")
        assertEquals(mediaId, URLDecoder.decode(encodedSegment, StandardCharsets.UTF_8.name()))
    }

    @Test fun encodedSlashesAreNotCutAtTheLastSegment() {
        val mediaId = "fr.endlesssea.ext.animoflix:https://animoflix.to/anime/chainsmoker-cat/"
        val link = mediaShareLink(mediaId)
        assertEquals(mediaId, mediaIdFromDeepLink(link))
    }

    @Test fun alreadyDecodedPathStillKeepsTheWholeId() {
        val raw = "endlesssea://media/fr.endlesssea.ext.animoflix:https://animoflix.to/anime/chainsmoker-cat/"
        assertEquals(
            "fr.endlesssea.ext.animoflix:https://animoflix.to/anime/chainsmoker-cat/",
            mediaIdFromDeepLink(raw),
        )
    }

    @Test fun unrelatedLinkIsIgnored() {
        assertNull(mediaIdFromDeepLink("https://animoflix.to/anime/chainsmoker-cat/"))
        assertNull(mediaIdFromDeepLink("endlesssea://media/"))
    }
}
