package dev.endlesssea.app.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * ES-170 : parité FR/EN des chaînes Android standard.
 *
 * Toute clé ajoutée en français (`values/strings.xml`, source) doit avoir
 * sa traduction anglaise (`values-en/strings.xml`) dans le même changement,
 * avec les mêmes spécificateurs de format — sinon un écran système
 * (widget, notification, diagnostic) retomberait en français en locale EN.
 */
class StringsParityTest {

    private fun stringsFile(qualifier: String): File {
        // Répertoire de travail des tests unitaires = module :app, avec
        // repli sur la racine du projet selon le lanceur.
        val candidates = listOf(
            File("src/main/res/$qualifier/strings.xml"),
            File("app/src/main/res/$qualifier/strings.xml"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("strings.xml introuvable pour $qualifier (cwd=${File(".").absolutePath})")
    }

    private fun parse(qualifier: String): Map<String, String> {
        val xml = stringsFile(qualifier).readText()
        val regex = Regex("""<string\s+name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        val entries = regex.findAll(xml).map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertEquals(
            "clés en double dans $qualifier",
            entries.size, entries.map { it.first }.distinct().size,
        )
        return entries.toMap()
    }

    @Test
    fun `english strings cover every french key and nothing else`() {
        val fr = parse("values")
        val en = parse("values-en")
        assertTrue("clés FR sans EN : ${fr.keys - en.keys}", (fr.keys - en.keys).isEmpty())
        assertTrue("clés EN sans FR : ${en.keys - fr.keys}", (en.keys - fr.keys).isEmpty())
    }

    @Test
    fun `format specifiers match between french and english`() {
        val fr = parse("values")
        val en = parse("values-en")
        val specifier = Regex("""%(?:\d+\$)?[sdf]""")
        fr.forEach { (key, value) ->
            val frSpecs = specifier.findAll(value).map { it.value }.sorted().toList()
            val enSpecs = specifier.findAll(en[key].orEmpty()).map { it.value }.sorted().toList()
            assertEquals("spécificateurs divergents pour $key", frSpecs, enSpecs)
        }
    }

    @Test
    fun `no blank translations`() {
        parse("values").forEach { (key, value) -> assertTrue("FR vide : $key", value.isNotBlank()) }
        parse("values-en").forEach { (key, value) -> assertTrue("EN vide : $key", value.isNotBlank()) }
    }
}
