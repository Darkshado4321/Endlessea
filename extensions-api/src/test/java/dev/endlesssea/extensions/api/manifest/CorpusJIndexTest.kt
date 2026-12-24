package dev.endlesssea.extensions.api.manifest

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §corpus-J — index de dépôt partiellement invalide, fixtures synthétiques.
 * Motifs du corpus réel : kind JS, sourceUrl par entrée, version d'index,
 * aucune capacité déclarée, empreintes SHA-256, paquets .js HTTPS.
 */
class CorpusJIndexTest {

    private fun entry(
        id: String = "org.example.un",
        extra: String = "",
        apkUrl: String = "https://repo.example.org/un.js",
        sha: String = "a".repeat(64),
        types: String = "\"ANIME\"",
        version: Int = 1,
    ) = """
        {
          "id": "$id", "name": "Exemple", "version": $version,
          "versionName": "0.1.0", "apiVersion": 1, "minAppVersion": 1,
          "kind": "JS", "apkUrl": "$apkUrl", "sha256": "$sha", "size": 70000,
          "languages": ["en"], "types": [$types],
          "description": {"fr": "Démo", "en": "Demo"},
          "author": {"name": "Auteur", "url": "https://example.org"},
          "nsfw": false, "sourceUrl": "https://source.example.org"
          $extra
        }
    """.trimIndent()

    private fun index(vararg entries: String) = """
        {
          "name": "Dépôt synthétique",
          "description": "Fixture",
          "url": "https://repo.example.org/index.json",
          "version": 76,
          "extensions": [${entries.joinToString(",")}]
        }
    """.trimIndent()

    @Test
    fun `les champs du corpus reel sont lus, pas jetes`() {
        val result = ManifestParser.parseRepoIndexTolerant(index(entry()))
        assertThat(result.rejected).isEmpty()
        assertThat(result.index.version).isEqualTo(76)
        val e = result.index.extensions.single()
        assertThat(e.kind).isEqualTo("JS")
        assertThat(e.sourceUrl).isEqualTo("https://source.example.org")
        // Aucune capacité déclarée ≠ tout supporté.
        assertThat(e.capabilities).isNull()
    }

    @Test
    fun `une entree cassee ne fait pas disparaitre tout le depot`() {
        val broken = """{"id": "org.example.casse", "name": 42}"""
        val result = ManifestParser.parseRepoIndexTolerant(
            index(entry(), broken, entry(id = "org.example.deux")),
        )
        assertThat(result.index.extensions.map { it.id })
            .containsExactly("org.example.un", "org.example.deux")
        assertThat(result.rejected).hasSize(1)
        assertThat(result.rejected.single().position).isEqualTo(1)
    }

    @Test
    fun `http, empreinte invalide, id de traversee et manga sont ecartes`() {
        val result = ManifestParser.parseRepoIndexTolerant(
            index(
                entry(id = "org.example.http", apkUrl = "http://repo.example.org/x.js"),
                entry(id = "org.example.sha", sha = "pas-une-empreinte"),
                entry(id = "../../etc/passwd"),
                entry(id = "org.example.manga", types = "\"MANGA\""),
                entry(id = "org.example.ok"),
            ),
        )
        assertThat(result.index.extensions.map { it.id })
            .containsExactly("org.example.ok")
        assertThat(result.rejected).hasSize(4)
    }

    @Test
    fun `doublon d'id - la version la plus haute gagne`() {
        val result = ManifestParser.parseRepoIndexTolerant(
            index(entry(version = 1), entry(version = 3), entry(version = 2)),
        )
        assertThat(result.index.extensions.single().version).isEqualTo(3)
        assertThat(result.duplicatesDropped).isEqualTo(2)
    }

    @Test
    fun `capacites declarees dans l'index sont conservees`() {
        val result = ManifestParser.parseRepoIndexTolerant(
            index(entry(extra = """, "capabilities": {"search": true, "subtitles": false}""")),
        )
        val caps = result.index.extensions.single().capabilities
        assertThat(caps).isNotNull()
        assertThat(caps!!.subtitles).isFalse()
        assertThat(caps.downloads).isTrue()
    }

    @Test
    fun `ExtensionIds refuse la traversee de chemin`() {
        assertThat(ExtensionIds.isValid("dev.endlesssea.ext.exemple")).isTrue()
        assertThat(ExtensionIds.isValid("../../x")).isFalse()
        assertThat(ExtensionIds.isValid("a..b")).isFalse()
        assertThat(ExtensionIds.isValid("")).isFalse()
        assertThat(ExtensionIds.isValid("avec espace")).isFalse()
    }
}
