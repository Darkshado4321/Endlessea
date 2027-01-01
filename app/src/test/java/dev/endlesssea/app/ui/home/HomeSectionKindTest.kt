package dev.endlesssea.app.ui.home

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.MediaType
import org.junit.Test

class HomeSectionKindTest {

    @Test
    fun `une rangee majoritairement animee est classee animes`() {
        val types = listOf(MediaType.ANIME, MediaType.ANIME, MediaType.OVA, MediaType.MOVIE)
        assertThat(HomeSectionKind.classify(types, "Tendances")).isEqualTo(HomeSectionKind.ANIME)
    }

    @Test
    fun `OVA et ONA comptent comme des animes`() {
        assertThat(HomeSectionKind.classify(listOf(MediaType.OVA, MediaType.ONA)))
            .isEqualTo(HomeSectionKind.ANIME)
    }

    @Test
    fun `une rangee de films est classee films`() {
        assertThat(HomeSectionKind.classify(List(5) { MediaType.MOVIE }))
            .isEqualTo(HomeSectionKind.MOVIE)
    }

    @Test
    fun `une extension de musique est reconnue malgre un type OTHER`() {
        // C'est le cas qui motive tout ce fichier : aucune valeur de
        // MediaType ne dit « musique », donc sans le libellé la rangée
        // tomberait dans « Autres ».
        val types = List(10) { MediaType.OTHER }
        assertThat(HomeSectionKind.classify(types, "Albums populaires"))
            .isEqualTo(HomeSectionKind.MUSIC)
        assertThat(HomeSectionKind.classify(types, "Nouveautés musique"))
            .isEqualTo(HomeSectionKind.MUSIC)
    }

    @Test
    fun `la musique l emporte sur le type majoritaire`() {
        // Une extension de bandes originales peut étiqueter ses pistes en
        // ANIME. La rangée reste de la musique.
        val types = List(8) { MediaType.ANIME }
        assertThat(HomeSectionKind.classify(types, "Bandes originales OST"))
            .isEqualTo(HomeSectionKind.MUSIC)
    }

    @Test
    fun `les accents ne changent pas le classement`() {
        val t = List(3) { MediaType.OTHER }
        assertThat(HomeSectionKind.classify(t, "Séries populaires"))
            .isEqualTo(HomeSectionKind.SERIES)
        assertThat(HomeSectionKind.classify(t, "Series populaires"))
            .isEqualTo(HomeSectionKind.SERIES)
        assertThat(HomeSectionKind.classify(t, "Cinéma"))
            .isEqualTo(HomeSectionKind.MOVIE)
    }

    @Test
    fun `le direct et les documentaires sont reconnus, la lecture ne l est plus`() {
        val t = List(3) { MediaType.OTHER }
        // Périmètre anime/films/séries, sans lecture : ces libellés ne
        // créent plus de catégorie dédiée et retombent dans « Autres »
        // quand aucun type vidéo majoritaire ne tranche.
        assertThat(HomeSectionKind.classify(t, "Manga du moment")).isEqualTo(HomeSectionKind.OTHER)
        assertThat(HomeSectionKind.classify(t, "Webtoon")).isEqualTo(HomeSectionKind.OTHER)
        assertThat(HomeSectionKind.classify(t, "Manhwa")).isEqualTo(HomeSectionKind.OTHER)
        assertThat(HomeSectionKind.classify(t, "Chaînes TV")).isEqualTo(HomeSectionKind.LIVE)
        assertThat(HomeSectionKind.classify(t, "Sport en direct")).isEqualTo(HomeSectionKind.LIVE)
        assertThat(HomeSectionKind.classify(t, "Documentaires")).isEqualTo(HomeSectionKind.DOCUMENTARY)
    }

    @Test
    fun `un mot ne declenche pas depuis l interieur d un autre mot`() {
        val t = List(3) { MediaType.OTHER }
        // « delivered » contient « live », « tvshow » contient « tv ».
        assertThat(HomeSectionKind.classify(t, "Delivered")).isNotEqualTo(HomeSectionKind.LIVE)
        assertThat(HomeSectionKind.classify(t, "Tvshow")).isNotEqualTo(HomeSectionKind.LIVE)
    }

    @Test
    fun `une rangee sans majorite franche n est pas classee de force`() {
        // Autant de films que de séries : aucune des deux ne décrit la
        // rangée, et un libellé neutre ne tranche pas non plus.
        val types = listOf(MediaType.MOVIE, MediaType.MOVIE, MediaType.SERIES, MediaType.SERIES)
        assertThat(HomeSectionKind.classify(types, "Populaire")).isEqualTo(HomeSectionKind.OTHER)
    }

    @Test
    fun `le type OTHER ne noie pas une majorite reelle`() {
        // Huit éléments non renseignés et trois films : les films gagnent,
        // car l'absence d'information ne vaut pas une information.
        val types = List(8) { MediaType.OTHER } + List(3) { MediaType.MOVIE }
        assertThat(HomeSectionKind.classify(types, "Catalogue")).isEqualTo(HomeSectionKind.MOVIE)
    }

    @Test
    fun `le nom de l extension sert de dernier recours`() {
        val types = List(4) { MediaType.OTHER }
        assertThat(HomeSectionKind.classify(types, "Populaire", "AnimeWorld"))
            .isEqualTo(HomeSectionKind.ANIME)
    }

    @Test
    fun `une rangee sans aucun indice reste dans Autres`() {
        assertThat(HomeSectionKind.classify(emptyList(), "", "")).isEqualTo(HomeSectionKind.OTHER)
        assertThat(HomeSectionKind.classify(List(4) { MediaType.OTHER }, "Populaire", "Zyx"))
            .isEqualTo(HomeSectionKind.OTHER)
    }

    @Test
    fun `les identifiants sont stables et l ordre est total`() {
        // Les identifiants partent en préférences : les changer invaliderait
        // les réglages déjà enregistrés sur les appareils.
        assertThat(HomeSectionKind.entries.map { it.id }).containsExactly(
            "anime", "series", "movie", "music", "documentary", "live", "other",
        ).inOrder()
        assertThat(HomeSectionKind.entries.map { it.order }).isInOrder()
        assertThat(HomeSectionKind.of("music")).isEqualTo(HomeSectionKind.MUSIC)
        // Ancienne catégorie de lecture déjà enregistrée : ignorée sans crash.
        assertThat(HomeSectionKind.of("reading")).isEqualTo(HomeSectionKind.OTHER)
        assertThat(HomeSectionKind.of("inconnu")).isEqualTo(HomeSectionKind.OTHER)
        assertThat(HomeSectionKind.of(null)).isEqualTo(HomeSectionKind.OTHER)
    }
}
