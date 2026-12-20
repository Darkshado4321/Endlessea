package dev.endlesssea.app.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §personnalisation : import d'un thème JSON (modèle Dartotsu).
 */
class CustomJsonThemeTest {

    private val base = lightColorScheme(
        primary = Color(0xFF112233),
        secondary = Color(0xFF445566),
        background = Color(0xFF778899),
    )

    @Test
    fun `a partial theme keeps every other colour`() {
        val r = CustomJsonTheme.apply("""{"primary":"#FF0000"}""", base)
        assertThat(r.scheme.primary).isEqualTo(Color(0xFFFF0000))
        // Repli cle par cle : le reste du theme de depart est intact.
        assertThat(r.scheme.secondary).isEqualTo(base.secondary)
        assertThat(r.scheme.background).isEqualTo(base.background)
        assertThat(r.applied).containsExactly("primary")
        assertThat(r.rejected).isEmpty()
    }

    @Test
    fun `a six digit colour becomes opaque`() {
        // Sans le FF ajoute, #RRGGBB donnerait une couleur transparente.
        assertThat(CustomJsonTheme.parseColor("#204060")).isEqualTo(Color(0xFF204060))
        assertThat(CustomJsonTheme.parseColor("204060")).isEqualTo(Color(0xFF204060))
        assertThat(CustomJsonTheme.parseColor("0xFF204060")).isEqualTo(Color(0xFF204060))
        assertThat(CustomJsonTheme.parseColor("#80204060")).isEqualTo(Color(0x80204060))
        // Forme courte #RGB.
        assertThat(CustomJsonTheme.parseColor("#F00")).isEqualTo(Color(0xFFFF0000))
    }

    @Test
    fun `rubbish colours are refused`() {
        for (v in listOf("", "   ", "#12345", "#GGGGGG", "bleu", "#", "0x")) {
            assertThat(CustomJsonTheme.parseColor(v)).isNull()
        }
    }

    @Test
    fun `key naming conventions are all accepted`() {
        val r = CustomJsonTheme.apply(
            """{"on_primary":"#111111","On-Surface":"#222222","surfaceContainerHigh":"#333333"}""",
            base,
        )
        assertThat(r.scheme.onPrimary).isEqualTo(Color(0xFF111111))
        assertThat(r.scheme.onSurface).isEqualTo(Color(0xFF222222))
        assertThat(r.scheme.surfaceContainerHigh).isEqualTo(Color(0xFF333333))
        assertThat(r.appliedCount).isEqualTo(3)
    }

    @Test
    fun `one bad key does not cancel the whole import`() {
        val r = CustomJsonTheme.apply(
            """{"primary":"#FF0000","licorne":"#00FF00","secondary":"pas une couleur"}""",
            base,
        )
        assertThat(r.scheme.primary).isEqualTo(Color(0xFFFF0000))
        assertThat(r.applied).containsExactly("primary")
        assertThat(r.rejected.keys).containsExactly("licorne", "secondary")
        // La raison est conservee pour pouvoir l'afficher.
        assertThat(r.rejected["secondary"]).contains("illisible")
    }

    @Test
    fun `wrapped forms are accepted`() {
        for (wrapper in listOf("colors", "colorScheme", "scheme", "palette")) {
            val r = CustomJsonTheme.apply("""{"name":"Nuit","$wrapper":{"primary":"#0A0B0C"}}""", base)
            assertThat(r.scheme.primary).isEqualTo(Color(0xFF0A0B0C))
            assertThat(r.name).isEqualTo("Nuit")
        }
    }

    @Test
    fun `unusable files are reported clearly`() {
        for (bad in listOf("", "   ", "pas du json", "[1,2,3]", "{}", """{"licorne":"#FFF"}""")) {
            val e = runCatching { CustomJsonTheme.apply(bad, base) }.exceptionOrNull()
            assertThat(e).isInstanceOf(ThemeImportException::class.java)
            assertThat(e!!.message).isNotEmpty()
        }
    }

    @Test
    fun `an oversized file is refused rather than parsed`() {
        val huge = "{\"primary\":\"#FF0000\"," + "\"x\":\"y\",".repeat(20000) + "}"
        val e = runCatching { CustomJsonTheme.apply(huge, base) }.exceptionOrNull()
        assertThat(e).isInstanceOf(ThemeImportException::class.java)
        assertThat(e!!.message).contains("volumineux")
    }

    @Test
    fun `export then import gives back the same colours`() {
        val json = CustomJsonTheme.export(base, name = "Essai")
        val r = CustomJsonTheme.apply(json, lightColorScheme())
        assertThat(r.name).isEqualTo("Essai")
        assertThat(r.appliedCount).isEqualTo(CustomJsonTheme.supportedKeys.size)
        assertThat(r.scheme.primary).isEqualTo(base.primary)
        assertThat(r.scheme.secondary).isEqualTo(base.secondary)
        assertThat(r.scheme.background).isEqualTo(base.background)
        assertThat(r.rejected).isEmpty()
    }

    @Test
    fun `hexadecimal rendering keeps the alpha channel`() {
        assertThat(CustomJsonTheme.toHex(Color(0xFF204060))).isEqualTo("#FF204060")
        assertThat(CustomJsonTheme.toHex(Color(0x80204060))).isEqualTo("#80204060")
    }

    @Test
    fun `a numeric value is accepted`() {
        val r = CustomJsonTheme.apply("""{"primary":4294901760}""", base)
        assertThat(r.scheme.primary).isEqualTo(Color(0xFFFF0000))
    }
}
