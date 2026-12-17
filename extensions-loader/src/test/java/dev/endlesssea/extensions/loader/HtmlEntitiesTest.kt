package dev.endlesssea.extensions.loader

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HtmlEntitiesTest {

    @Test
    fun `apostrophe numerique decodee`() {
        assertThat(HtmlEntities.decode("L&#39;Attaque des Titans"))
            .isEqualTo("L'Attaque des Titans")
    }

    @Test
    fun `apostrophe hexadecimale decodee`() {
        assertThat(HtmlEntities.decode("L&#x27;Arcane")).isEqualTo("L'Arcane")
    }

    @Test
    fun `entites nommees courantes decodees`() {
        assertThat(HtmlEntities.decode("Tom &amp; Jerry &mdash; Fr&eacute;re &rsquo;21"))
            .isEqualTo("Tom & Jerry — Frére ’21")
    }

    @Test
    fun `entite inconnue laissee intacte plutot que supprimee`() {
        assertThat(HtmlEntities.decode("100 &zzzz; ok")).isEqualTo("100 &zzzz; ok")
    }

    @Test
    fun `texte sans esperluette renvoye tel quel`() {
        val raw = "One Piece"
        assertThat(HtmlEntities.decode(raw)).isSameInstanceAs(raw)
    }

    @Test
    fun `null et vide traverses sans bruit`() {
        assertThat(HtmlEntities.decode(null)).isNull()
        assertThat(HtmlEntities.decode("")).isEmpty()
    }
}
