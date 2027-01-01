package dev.endlesssea.core.text

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayTextTest {
    @Test fun stripsMarkupCommentsAndDecodesEntities() {
        assertEquals(
            "Une histoire\nen deux lignes & demie.",
            DisplayText.plain("<i>Une histoire</i><br><!-- note IA -->en deux lignes &amp; demie."),
        )
    }

    @Test fun dropsScriptAndStyleBodies() {
        assertEquals("Texte utile", DisplayText.plain("<style>.x{}</style> Texte utile<script>alert(1)</script>"))
    }

    @Test fun handlesNullAndRepeatedWhitespace() {
        assertEquals("", DisplayText.plain(null))
        assertEquals("a b\n\nc", DisplayText.plain("  a   b <br><br><br> c  "))
    }
}
