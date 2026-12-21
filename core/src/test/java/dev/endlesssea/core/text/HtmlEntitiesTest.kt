package dev.endlesssea.core.text

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Décodeur d'entités HTML partagé.
 *
 * Ces tests existent surtout pour le **piège de l'ordre** : les quatre
 * copies manuelles qui vivaient dans `app` traitaient toutes `&amp;` en
 * premier et décodaient donc deux fois. Le décodeur unique lit en une
 * seule passe ; le test ci-dessous gèle ce comportement.
 */
class HtmlEntitiesTest {

    @Test
    fun `une entite echappee n est pas decodee deux fois`() {
        // Le cas qui échouait partout : avec une chaîne de replace,
        // « &amp;lt; » devenait « &lt; » puis « < ». Un texte qui voulait
        // afficher littéralement « &lt; » se transformait en balise.
        assertThat(HtmlEntities.decode("&amp;lt;")).isEqualTo("&lt;")
        assertThat(HtmlEntities.decode("Tom &amp; Jerry")).isEqualTo("Tom & Jerry")
    }

    @Test
    fun `les accents sont decodes`() {
        // Les copies manuelles ne connaissaient que trois ou quatre
        // entités : les accents restaient bruts à l'écran.
        assertThat(HtmlEntities.decode("Fr&eacute;re")).isEqualTo("Frére")
        assertThat(HtmlEntities.decode("&Ccedil;a va")).isEqualTo("Ça va")
    }

    @Test
    fun `les formes numeriques decimale et hexadecimale fonctionnent`() {
        assertThat(HtmlEntities.decode("L&#39;Attaque")).isEqualTo("L'Attaque")
        assertThat(HtmlEntities.decode("L&#x27;Attaque")).isEqualTo("L'Attaque")
        assertThat(HtmlEntities.decode("&#128512;")).isEqualTo("\uD83D\uDE00")
    }

    @Test
    fun `une entite inconnue est laissee intacte`() {
        // Tolérance volontaire : supprimer vaudrait perdre du texte.
        assertThat(HtmlEntities.decode("&pasuneentite;")).isEqualTo("&pasuneentite;")
        assertThat(HtmlEntities.decode("a & b")).isEqualTo("a & b")
    }

    @Test
    fun `les entrees vides et nulles passent sans bruit`() {
        assertThat(HtmlEntities.decode(null)).isNull()
        assertThat(HtmlEntities.decode("")).isEmpty()
        assertThat(HtmlEntities.decodeRequired("sans esperluette")).isEqualTo("sans esperluette")
    }

    @Test
    fun `l espace insecable est bien celui d un nbsp`() {
        // Les appelants qui compressent les blancs doivent savoir que
        // &nbsp; donne U+00A0, que « \\s{2,} » ne voit pas comme une espace
        // ordinaire dans toutes les configurations.
        assertThat(HtmlEntities.decode("a&nbsp;b")).isEqualTo("a\u00A0b")
    }

    @Test
    fun `un code hors plage ne fait pas tomber le decodage`() {
        assertThat(HtmlEntities.decode("&#99999999;")).isEqualTo("&#99999999;")
        assertThat(HtmlEntities.decode("&#0;")).isEqualTo("&#0;")
    }
}
