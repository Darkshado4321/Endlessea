package dev.endlesssea.extensions.api.manifest

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.MediaType
import dev.endlesssea.extensions.api.model.SearchItem
import dev.endlesssea.extensions.api.model.SearchResultKind
import org.junit.Test

class SearchResultKindTest {
    @Test
    fun `un resultat historique reste une fiche media`() {
        val item = SearchItem("1", "Titre", url = "https://example.org/1", type = MediaType.MOVIE)
        assertThat(item.resultKind).isEqualTo(SearchResultKind.MEDIA)
        assertThat(item.actionQuery).isNull()
    }

    @Test
    fun `une facette porte une requete opaque pour la meme extension`() {
        val item = SearchItem("tag-a", "Actrice A", url = "https://example.org/tag/a", type = MediaType.MOVIE).also {
            it.resultKind = SearchResultKind.PERFORMER
            it.actionQuery = "tag:a"
        }
        assertThat(item.resultKind).isEqualTo(SearchResultKind.PERFORMER)
        assertThat(item.actionQuery).isEqualTo("tag:a")
    }
}
