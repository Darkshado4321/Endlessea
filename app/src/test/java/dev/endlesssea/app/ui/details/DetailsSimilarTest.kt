package dev.endlesssea.app.ui.details

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §restes-t2 (ES-055) : relations/recommandations, ordre, similaires locaux. */
class DetailsSimilarTest {

    private val body = """
        {"data":{"Media":{
          "id": 1,
          "relations":{"edges":[
            {"relationType":"SEQUEL","node":{"id":2,"type":"ANIME","format":"TV",
              "seasonYear":2024,"averageScore":85,
              "coverImage":{"large":"https://example.invalid/s.jpg"},
              "title":{"romaji":"Suite Anime","english":"Sequel"}}},
            {"relationType":"PREQUEL","node":{"id":3,"type":"ANIME","format":"TV",
              "title":{"romaji":"Avant Anime"}}},
            {"relationType":"ADAPTATION","node":{"id":4,"type":"MANGA","format":"MANGA",
              "title":{"romaji":"Manga Source"}}},
            {"relationType":"SIDE_STORY","node":{"id":5,"type":"ANIME","format":"MOVIE",
              "title":{"romaji":"Film Lié"}}}
          ]},
          "recommendations":{"nodes":[
            {"mediaRecommendation":{"id":6,"type":"ANIME","format":"TV",
              "averageScore":90,"title":{"romaji":"Reco Anime"}}},
            {"mediaRecommendation":{"id":7,"type":"MANGA","format":"MANGA",
              "title":{"romaji":"Reco Manga"}}},
            {"mediaRecommendation":{"id":2,"type":"ANIME","format":"TV",
              "title":{"romaji":"Suite Anime"}}}
          ]}
        }}}
    """.trimIndent()

    @Test
    fun `parses relations and recommendations without manga`() {
        val related = DetailsSimilar.parseAniListRelated(body)
        assertThat(related.map { it.title }).containsExactly(
            "Avant Anime", "Suite Anime", "Film Lié", "Reco Anime",
        ).inOrder()
        val sequel = related.first { it.title == "Suite Anime" }
        assertThat(sequel.relation).isEqualTo("Suite")
        assertThat(sequel.year).isEqualTo(2024)
        assertThat(sequel.rating).isWithin(0.001).of(8.5)
        assertThat(DetailsSimilar.parseAniListRelated("pas du json")).isEmpty()
        assertThat(DetailsSimilar.parseAniListRelated("{}")).isEmpty()
    }

    @Test
    fun `watch order only from franchise relations`() {
        val related = DetailsSimilar.parseAniListRelated(body)
        val order = DetailsSimilar.watchOrder("Titre Courant", related)
        assertThat(order.map { it.second }).containsExactly(
            "Avant Anime", "Titre Courant", "Suite Anime", "Film Lié",
        ).inOrder()
        // Recommandations seules : aucun ordre inventé.
        val recoOnly = related.filter { it.relationType == "RECOMMENDATION" }
        assertThat(DetailsSimilar.watchOrder("Titre", recoOnly)).isEmpty()
    }

    @Test
    fun `local similar ranks shared genres and excludes self`() {
        val candidates = listOf(
            LocalSimilarCandidate("self", "Moi", genres = listOf("Action")),
            LocalSimilarCandidate(
                "a", "Alpha", rating = 7.0,
                genres = listOf("Action", "Drame"),
            ),
            LocalSimilarCandidate(
                "b", "Beta", rating = 9.0, genres = listOf("Action"),
            ),
            LocalSimilarCandidate("c", "Gamma", genres = listOf("Comédie")),
        )
        val similar = DetailsSimilar.localSimilar(
            "self", listOf("Action", "Drame"), candidates,
        )
        assertThat(similar.map { it.title })
            .containsExactly("Alpha", "Beta").inOrder()
        assertThat(similar.first().localMediaId).isEqualTo("a")
        assertThat(
            DetailsSimilar.localSimilar("self", emptyList(), candidates),
        ).isEmpty()
    }

    @Test
    fun `merge dedups by title and bounds`() {
        val related = DetailsSimilar.parseAniListRelated(body)
        val local = listOf(
            DetailsRelatedTitle("Reco Anime", "1 genre commun", "LOCAL"),
            DetailsRelatedTitle("Local Seul", "1 genre commun", "LOCAL"),
        )
        val merged = DetailsSimilar.merge(related, local)
        assertThat(merged.map { it.title }).contains("Local Seul")
        assertThat(merged.count { it.title == "Reco Anime" }).isEqualTo(1)
    }

    @Test
    fun `site relations have priority over AniList and local matches`() {
        val refs = listOf(
            dev.endlesssea.extensions.api.model.RelatedMediaRef(
                title = "Suite source", url = "https://site/catalogue/suite",
                relationType = "SEQUEL",
            ),
        )
        val source = DetailsSimilar.sourceRelated(refs, "source.pkg")
        val anilist = listOf(
            DetailsRelatedTitle("Suite source", "Suite", "SEQUEL", anilistId = 4),
            DetailsRelatedTitle("Complément AniList", "Recommandé", "RECOMMENDATION"),
        )
        val local = listOf(DetailsRelatedTitle("Local", "1 genre commun", "LOCAL"))

        val merged = DetailsSimilar.merge(source, anilist, local)

        assertThat(merged.map { it.title })
            .containsExactly("Suite source", "Complément AniList", "Local").inOrder()
        assertThat(merged.first().sourceMediaId)
            .isEqualTo("source.pkg:https://site/catalogue/suite")
    }
}
