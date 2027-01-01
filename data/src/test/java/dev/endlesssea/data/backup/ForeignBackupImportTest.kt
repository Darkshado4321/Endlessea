package dev.endlesssea.data.backup

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

/** §p6-backup : formats tiers lisibles, manga ignoré compté, doublons. */
class ForeignBackupImportTest {

    @Test
    fun malXmlImportsAnimeAndCountsManga() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <myanimelist>
              <anime>
                <series_title><![CDATA[Frieren &amp; Co]]></series_title>
                <series_type>TV</series_type>
                <series_episodes>28</series_episodes>
                <my_watched_episodes>12</my_watched_episodes>
                <my_status>Watching</my_status>
                <my_score>9</my_score>
              </anime>
              <anime>
                <series_title>Film Test</series_title>
                <series_type>Movie</series_type>
                <series_episodes>1</series_episodes>
                <my_watched_episodes>1</my_watched_episodes>
                <my_status>Completed</my_status>
              </anime>
              <manga>
                <manga_title>Lecture Ignorée</manga_title>
                <my_read_chapters>40</my_read_chapters>
              </manga>
            </myanimelist>
        """.trimIndent()
        val preview = ForeignBackupImport.parse(xml)
        assertThat(preview.format).isEqualTo(ForeignBackupImport.SourceFormat.MAL_XML)
        assertThat(preview.mangaIgnored).isEqualTo(1)
        assertThat(preview.entries).hasSize(2)
        assertThat(preview.entries[0].title).isEqualTo("Frieren & Co")
        assertThat(preview.entries[0].progress).isEqualTo(12)
        assertThat(preview.entries[1].type).isEqualTo("FILMS")
        assertThat(preview.entries[1].status).isEqualTo("COMPLETED")
    }

    @Test
    fun anilistJsonFiltersReadingEntries() {
        val json = """
            {"data":{"MediaListCollection":{"lists":[{"entries":[
              {"status":"CURRENT","progress":5,"score":8,
               "media":{"type":"ANIME","format":"TV","episodes":12,
                        "title":{"userPreferred":"Anime Test"}}},
              {"status":"CURRENT","progress":30,
               "media":{"type":"MANGA","format":"MANGA",
                        "title":{"userPreferred":"Lecture Test"}}}
            ]}]}}}
        """.trimIndent()
        val preview = ForeignBackupImport.parse(json)
        assertThat(preview.format).isEqualTo(ForeignBackupImport.SourceFormat.ANILIST_JSON)
        assertThat(preview.mangaIgnored).isEqualTo(1)
        assertThat(preview.entries.single().title).isEqualTo("Anime Test")
        assertThat(preview.entries.single().status).isEqualTo("WATCHING")
    }

    @Test
    fun favoritesJsonCountsReadingObjectsAsIgnored() {
        val json = """
            {"categories":[],"favourites":[
              {"manga":{"title":"Lecture Un","coverUrl":"https://example.invalid/a.jpg"}},
              {"manga":{"title":"Lecture Deux"}}
            ],"history":[
              {"manga":{"title":"Lecture Trois"}}
            ]}
        """.trimIndent()
        val preview = ForeignBackupImport.parse(json)
        assertThat(preview.format).isEqualTo(ForeignBackupImport.SourceFormat.FAVORITES_JSON)
        assertThat(preview.entries).isEmpty()
        assertThat(preview.mangaIgnored).isEqualTo(3)
    }

    @Test
    fun genericJsonAndCsvDeduplicateWithMaxProgress() {
        val json = """
            [
              {"title":"Doublon","type":"ANIME","progress":3,"status":"WATCHING"},
              {"title":"doublon","type":"ANIME","progress":7,"status":"COMPLETED"},
              {"title":"Lecture","type":"MANGA","progress":10}
            ]
        """.trimIndent()
        val preview = ForeignBackupImport.parse(json)
        assertThat(preview.mangaIgnored).isEqualTo(1)
        assertThat(preview.internalDuplicates).isEqualTo(1)
        assertThat(preview.entries.single().progress).isEqualTo(7)
        assertThat(preview.entries.single().status).isEqualTo("COMPLETED")

        val csv = "title,progress,status,type\n" +
            "\"Titre, avec virgule\",4,WATCHING,ANIME\n" +
            "Lecture CSV,9,WATCHING,WEBTOON\n"
        val csvPreview = ForeignBackupImport.parse(csv)
        assertThat(csvPreview.format).isEqualTo(ForeignBackupImport.SourceFormat.GENERIC_CSV)
        assertThat(csvPreview.entries.single().title).isEqualTo("Titre, avec virgule")
        assertThat(csvPreview.mangaIgnored).isEqualTo(1)
    }

    @Test
    fun binaryAndEndlessSeaBackupAreRefusedWithExplanation() {
        val binary = String(charArrayOf(0x1F.toChar(), 0x8B.toChar(), 0x08.toChar()))
        assertThrows(IllegalArgumentException::class.java) {
            ForeignBackupImport.parse(binary)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ForeignBackupImport.parse(
                """{"format":"endless_sea_backup","version":3,"media":[]}""",
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            ForeignBackupImport.parse("""{"inconnu":true}""")
        }
    }

    @Test
    fun mergerPlanSplitsCreateAndMerge() {
        val entries = listOf(
            ForeignBackupImport.Entry("Déjà Là", "ANIME", progress = 5),
            ForeignBackupImport.Entry("Nouveau", "ANIME", progress = 1),
        )
        val plan = ForeignImportMerger.plan(
            entries,
            setOf(ForeignBackupImport.titleKey("deja la")),
        )
        // La clé normalisée retire la ponctuation mais pas les accents :
        // « Déjà Là » ne correspond donc pas à « deja la ».
        assertThat(plan.toCreate).hasSize(2)
        val plan2 = ForeignImportMerger.plan(
            entries,
            setOf(ForeignBackupImport.titleKey("Déjà Là")),
        )
        assertThat(plan2.toMerge.map { it.title }).containsExactly("Déjà Là")
        assertThat(plan2.toCreate.map { it.title }).containsExactly("Nouveau")
    }
}
