package dev.endlesssea.extensions.loader

import androidx.test.core.app.ApplicationProvider
import dev.endlesssea.core.net.HttpClients
import dev.endlesssea.extensions.loader.captcha.CaptchaActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CreatorDiagnosticsAndCaptchaTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun inspectPackageDetailed_surfacesExplicitErrorsForBrokenJsAndJsonManifests() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val loader = ExtensionLoader(ctx, HttpClients.baseBuilder().build())

        val noManifestJs = tmp.newFile("broken_source.js").apply {
            writeText("function getMainPage() { return []; }")
        }
        val (pkg1, err1) = loader.inspectPackageDetailed(noManifestJs)
        assertNull(pkg1)
        assertNotNull(err1)
        assertTrue(err1!!.contains("manifest", ignoreCase = true))

        val brokenJson = tmp.newFile("malformed.json").apply {
            writeText("{ \"manifest\": { \"id\": ")
        }
        val (pkg2, err2) = loader.inspectPackageDetailed(brokenJson)
        assertNull(pkg2)
        assertNotNull(err2)
        assertTrue(err2!!.contains("JSON", ignoreCase = true))

        val validJs = tmp.newFile("custom_source.js").apply {
            writeText(
                """
                const manifest = { id: "dev.creator.custom", name: "Creator Custom", version: 1, apiVersion: 1, types: ["ANIME"], languages: ["fr"] };
                async function getMainPage(req) { return { items: [], hasNext: false }; }
                """.trimIndent(),
            )
        }
        val (pkg3, err3) = loader.inspectPackageDetailed(validJs)
        assertNotNull(pkg3)
        assertNull(err3)
    }

    @Test
    fun captchaDomInspection_detectsBlankPagesAndTurnstileMarkersWithoutFalseSolved() {
        val nullRes = CaptchaActivity.parseDomInspection(null)
        assertTrue(nullRes.isBlankPage)
        assertTrue(nullRes.hasChallenge)

        val quotedEmpty = CaptchaActivity.parseDomInspection("\"\"")
        assertTrue(quotedEmpty.isBlankPage)

        val emptyBodyJson = CaptchaActivity.parseDomInspection("""{"challenge":false,"text":"","empty":true}""")
        assertTrue(emptyBodyJson.isBlankPage)
        assertFalse(emptyBodyJson.hasChallenge)

        val activeChallenge = CaptchaActivity.parseDomInspection("""{"challenge":true,"text":"Just a moment... Verify you are human","empty":false}""")
        assertFalse(activeChallenge.isBlankPage)
        assertTrue(activeChallenge.hasChallenge)

        val solved = CaptchaActivity.parseDomInspection("""{"challenge":false,"text":"Endless Sea Catalog Episode 1","empty":false}""")
        assertFalse(solved.isBlankPage)
        assertFalse(solved.hasChallenge)
    }
}
