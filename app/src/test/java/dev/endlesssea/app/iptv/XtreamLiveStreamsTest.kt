package dev.endlesssea.app.iptv

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Lecture de la réponse `get_live_streams` d'un serveur Xtream.
 *
 * Le défaut corrigé était un **plantage sur les comptes valides** :
 * `JSONArray(trimmed)` s'exécutait même quand la réponse était un objet
 * `{…}`. Le cas « compte inactif » était bien traité au-dessus, mais tous
 * les autres objets — réponse de compte actif, enveloppe, message
 * d'erreur du serveur — tombaient dans une `JSONException` nue.
 */
class XtreamLiveStreamsTest {

    private val creds = XtreamCredentials("http://exemple.test:8080", "bob", "s3cret")

    private fun parse(raw: String, categories: Map<String, String> = emptyMap()) =
        XtreamCodesClient.parseLiveStreamsJson("http://exemple.test:8080", creds, raw, categories)

    @Test
    fun `un tableau de chaines reste analyse normalement`() {
        val out = parse(
            """[{"stream_id":12,"name":"TF1","category_id":"3","stream_icon":"http://x/l.png"}]""",
            mapOf("3" to "Généralistes"),
        )
        assertThat(out).hasSize(1)
        assertThat(out.single().name).isEqualTo("TF1")
        assertThat(out.single().group).isEqualTo("Généralistes")
        assertThat(out.single().url).contains("/12")
    }

    @Test
    fun `un objet de compte actif ne fait plus planter mais explique`() {
        // Exactement le cas qui levait une JSONException : rien d'anormal
        // dans la réponse, juste un objet là où on attendait un tableau.
        val e = runCatching {
            parse("""{"user_info":{"status":"Active","username":"bob"}}""")
        }.exceptionOrNull()

        assertThat(e).isNotNull()
        assertThat(e).isNotInstanceOf(org.json.JSONException::class.java)
        assertThat(e!!.message).contains("liste de chaines")
    }

    @Test
    fun `un compte inactif garde son message dedie`() {
        val e = runCatching {
            parse("""{"user_info":{"status":"Expired","username":"bob"}}""")
        }.exceptionOrNull()

        assertThat(e!!.message).contains("Expired")
    }

    @Test
    fun `une liste enveloppee dans un objet est acceptee`() {
        val out = parse("""{"available_channels":[{"stream_id":7,"name":"M6"}]}""")
        assertThat(out.single().name).isEqualTo("M6")
    }

    @Test
    fun `une reponse qui n est ni liste ni objet donne un message clair`() {
        val e = runCatching { parse("<html>503</html>") }.exceptionOrNull()
        assertThat(e).isNotNull()
        assertThat(e).isNotInstanceOf(org.json.JSONException::class.java)
        assertThat(e!!.message).contains("illisible")
    }

    @Test
    fun `une entree sans identifiant de flux est ignoree sans tout perdre`() {
        val out = parse("""[{"name":"sans id"},{"stream_id":4,"name":"Arte"}]""")
        assertThat(out.map { it.name }).containsExactly("Arte")
    }
}
