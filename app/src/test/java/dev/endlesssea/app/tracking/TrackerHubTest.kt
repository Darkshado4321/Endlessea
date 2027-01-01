package dev.endlesssea.app.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class TrackerHubTest {
    @Test fun libraryScheduleKeepsOnlyAnnouncedEpisodes() {
        val body = """
            {"data":{"Page":{"mediaList":[
              {"media":{"id":7,"title":{"userPreferred":"Vague"},"coverImage":{"large":"https://cdn.example/a.jpg"},"nextAiringEpisode":{"airingAt":1700000000,"episode":12}}},
              {"media":{"id":8,"title":{"userPreferred":"Fini"},"nextAiringEpisode":null}}
            ]}}}
        """.trimIndent()
        val slots = parseAniListLibrarySchedule(body)
        assertEquals(1, slots.size)
        assertEquals("7", slots[0].mediaId)
        assertEquals(12, slots[0].episode)
        assertTrue(slots[0].fromLibrary)
    }

    @Test fun weekScheduleAndLibraryMarksShareTheSameShow() {
        val week = parseAniListWeekSchedule(
            """{"data":{"Page":{"pageInfo":{"hasNextPage":false},"airingSchedules":[
              {"airingAt":1700003600,"episode":4,"media":{"id":3,"title":{"userPreferred":"Lundi"},"coverImage":{"large":"https://cdn.example/b.jpg"}}}
            ]}}}""",
        )
        val marked = markLibrarySlots(week, emptySet(), setOf("Lundi"))
        assertTrue(marked.single().fromLibrary)
        val days = groupSchedule(marked, nowSec = 1699910000, zone = ZoneOffset.UTC)
        assertEquals("Demain", days.single().label)
        assertEquals("23:13", formatAiringHour(marked.single().airingAtEpochSec, ZoneOffset.UTC))
    }

    @Test fun newsParsersKeepHttpsArticlesOnly() {
        val rss = """
            <rss><channel>
              <item><title><![CDATA[Sortie &amp; suite]]></title><link>https://www.animenewsnetwork.com/news/1</link><description><![CDATA[<img src="https://cdn.example/news.jpg"><p>Un résumé</p>]]></description><pubDate>Mon, 01 Oct 2026</pubDate></item>
              <item><title>Mauvais</title><link>http://insecure.example/x</link><description>non</description></item>
            </channel></rss>
        """.trimIndent()
        val articles = parseAnnRss(rss)
        assertEquals(1, articles.size)
        assertEquals("Sortie & suite", articles[0].title)
        assertTrue(articles[0].summary.contains("Un résumé"))
        assertEquals("https://cdn.example/news.jpg", articles[0].imageUrl)
        val jikan = parseJikanNews("""{"data":[{"title":"Chapitre","url":"https://myanimelist.net/news/9","excerpt":"Court","date":"2026-10-01"}]}""")
        assertEquals("Chapitre", jikan.single().title)
    }

    @Test fun mediaExtrasAndThemes() {
        val extras = parseAniListMediaExtras(
            """{"data":{"Media":{"id":21,"idMal":1,"trailer":{"id":"dQw4w9Wgxcq","site":"youtube"},"nextAiringEpisode":{"airingAt":1700000000,"episode":5}}}}""",
        )
        assertEquals("https://www.youtube.com/watch?v=dQw4w9Wgxcq", extras.trailerUrl)
        assertEquals(5, extras.nextEpisode)
        assertEquals(1, extras.malId)
        val themes = parseAnimeThemes(
            """{"anime":[{"animethemes":[
              {"type":"OP","sequence":1,"song":{"title":"Tank!"},"animethemeentries":[{"videos":[{"link":"https://v.animethemes.moe/a.webm"}]}]},
              {"type":"ED","sequence":2,"song":{"title":"The Real Folk Blues"},"animethemeentries":[{"videos":[{"link":"https://v.animethemes.moe/b.mp4"}]}]},
              {"type":"OP","sequence":3,"song":{"title":"Sans fichier"},"animethemeentries":[]}
            ]}]}""",
        )
        assertEquals(listOf("OP", "ED", "OP"), themes.map { it.kind })
        assertEquals("Tank!", themes[0].title)
        assertEquals(null, themes[2].videoUrl)
        assertEquals("https://v.animethemes.moe/a.webm", themes[0].videoUrl)
    }

    @Test fun publicCalendarParsesSeriesAndFilms() {
        val series = parseTvMazeSchedule(
            """[{"name":"Pilot","season":1,"number":2,"airstamp":"2026-10-11T20:00:00Z","show":{"id":9,"name":"Harbor"}}]""",
        )
        assertEquals("series", series.single().kind)
        assertEquals("Harbor", series.single().title)
        assertEquals(2, series.single().episode)
        val films = parseAniListMovies(
            """{"data":{"Page":{"media":[{"id":4,"title":{"userPreferred":"Lumen"},"format":"MOVIE","startDate":{"year":2026,"month":10,"day":12}}]}}}""",
            nowSec = LocalDate.of(2026, 10, 12).atStartOfDay(ZoneId.systemDefault()).toEpochSecond(),
        )
        assertEquals("film", films.single().kind)
        assertEquals("Lumen", films.single().title)
    }
}
