package dev.endlesssea.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier L — recherche de sous-titres en ligne (logique pure). */
class OnlineSubLSearchTest {

    private fun sub(
        name: String,
        langCode: String,
        source: String = OnlineSubtitles.P_OS_REST,
        match: SubtitleMatch = SubtitleMatch.UNKNOWN,
        url: String = "https://example.test/$name.$langCode.srt",
        hearingImpaired: Boolean = false,
        ai: Boolean = false,
        downloads: Int? = null,
    ) = OnlineSubtitle(
        name = name,
        lang = OnlineSubtitles.displayLang(langCode, langCode),
        downloadUrl = url,
        format = "srt",
        source = source,
        isAiTranslated = ai,
        langCode = langCode,
        hearingImpaired = hearingImpaired,
        downloadCount = downloads,
        match = match,
    )

    @Test
    fun planExtractsFrenchSeasonEpisodeYearAndCleansRelease() {
        val plan = OnlineSubtitles.planQuery(
            query = "Mon Anime Saison 2 Épisode 3 VOSTFR 1080p WEB-DL (2024)",
            langs = "fre,eng,jpn",
            season = null,
            episode = null,
            year = null,
            altTitles = listOf("My Anime", "Watashi no Anime"),
        )
        assertEquals(2, plan.season)
        assertEquals(3, plan.episode)
        assertEquals(2024, plan.year)
        assertEquals(listOf("fr", "en", "ja"), plan.langsOrdered)
        assertTrue(plan.titles.first().contains("Mon Anime"))
        assertTrue(plan.titles.any { it == "My Anime" })
        assertTrue(plan.titles.none { it.contains("1080p") })
    }

    @Test
    fun planKeepsYearOnlyTitleAndAbsoluteEpisode() {
        val film = OnlineSubtitles.planQuery("1917", "fre", null, null, null, emptyList())
        assertEquals(listOf("1917"), film.titles)
        assertEquals(null, film.year)

        val absolute = OnlineSubtitles.planQuery(
            "Anime EP107", "fre,eng", null, null, null, emptyList(),
        )
        assertEquals(null, absolute.season)
        assertEquals(107, absolute.episode)
    }

    @Test
    fun playerTitleFormatSeasonColonEpisodeIsParsedAndStripped() {
        // Format réel du titre lecteur (buildEpisodeTitle) : « Série S1:E3 ».
        val plan = OnlineSubtitles.planQuery(
            "Mon Anime S1:E3", "fre,eng", null, null, null, emptyList(),
        )
        assertEquals(1, plan.season)
        assertEquals(3, plan.episode)
        assertEquals("Mon Anime", plan.titles.first())
    }

    @Test
    fun languageOrderIsRespectedNotHardcoded() {
        val plan = OnlineSubtitles.planQuery(
            "Serie", "eng,fre", 1, 3, null, emptyList(),
        )
        val ranked = OnlineSubtitles.rankSubtitles(
            listOf(
                sub("Serie S01E03", "fr", match = SubtitleMatch.EPISODE_EXACT),
                sub("Serie S01E03", "en", match = SubtitleMatch.EPISODE_EXACT),
            ),
            plan,
            includeAi = true,
        )
        assertEquals("en", ranked.first().langCode)
    }

    @Test
    fun exactEpisodeBeatsSeasonPackAndOtherEpisodeIsExcluded() {
        val plan = OnlineSubtitles.planQuery(
            "Serie", "fre,eng", 1, 3, null, emptyList(),
        )
        val ranked = OnlineSubtitles.rankSubtitles(
            listOf(
                sub("Serie S01 complete", "fr", match = SubtitleMatch.SEASON_PACK),
                sub("Serie S01E03", "en", match = SubtitleMatch.EPISODE_EXACT),
                sub("Serie S01E04", "fr", match = SubtitleMatch.OTHER_EPISODE),
            ),
            plan,
            includeAi = true,
        )
        assertEquals(2, ranked.size)
        assertEquals(SubtitleMatch.EPISODE_EXACT, ranked.first().match)
        assertEquals(SubtitleMatch.SEASON_PACK, ranked.last().match)
    }

    @Test
    fun hearingImpairedAndAiRankBelowPlainAndDownloadsBreakTies() {
        val plan = OnlineSubtitles.planQuery(
            "Serie", "fre,eng", 1, 3, null, emptyList(),
        )
        val ranked = OnlineSubtitles.rankSubtitles(
            listOf(
                sub(
                    "Serie S01E03 HI", "fr",
                    match = SubtitleMatch.EPISODE_EXACT, hearingImpaired = true,
                    downloads = 10_000,
                ),
                sub(
                    "Serie S01E03 plain", "fr",
                    match = SubtitleMatch.EPISODE_EXACT, downloads = 10,
                ),
                sub(
                    "Serie S01E03 ai", "fr",
                    match = SubtitleMatch.EPISODE_EXACT, ai = true,
                    downloads = 10_000,
                ),
            ),
            plan,
            includeAi = true,
        )
        assertEquals("Serie S01E03 plain", ranked.first().name)
        assertEquals("Serie S01E03 ai", ranked.last().name)

        val withoutAi = OnlineSubtitles.rankSubtitles(ranked, plan, includeAi = false)
        assertTrue(withoutAi.none { it.isAiTranslated })
    }

    @Test
    fun duplicatesAcrossProvidersAreMerged() {
        val plan = OnlineSubtitles.planQuery(
            "Serie", "fre,eng", 1, 3, null, emptyList(),
        )
        val ranked = OnlineSubtitles.rankSubtitles(
            listOf(
                sub(
                    "Serie.S01E03.WEB-DL", "fr",
                    source = OnlineSubtitles.P_SUBDL,
                    match = SubtitleMatch.EPISODE_EXACT,
                    url = "https://a.test/1.zip",
                ),
                sub(
                    "Serie S01E03 WEB-DL", "fr",
                    source = OnlineSubtitles.P_OS_V1,
                    match = SubtitleMatch.EPISODE_EXACT,
                    url = "https://b.test/2.srt",
                ),
            ),
            plan,
            includeAi = true,
        )
        assertEquals(1, ranked.size)
    }

    @Test
    fun classifyMatchHandlesRangesPacksAndAbsolute() {
        assertEquals(
            SubtitleMatch.SEASON_PACK,
            OnlineSubtitles.classifyMatch("Serie S01E01-E12 pack", 1, 3, null, null),
        )
        assertEquals(
            SubtitleMatch.OTHER_EPISODE,
            OnlineSubtitles.classifyMatch("Serie S01E01-E02", 1, 3, null, null),
        )
        assertEquals(
            SubtitleMatch.EPISODE_EXACT,
            OnlineSubtitles.classifyMatch("Anime - 107 [1080p]", null, 107, null, null),
        )
        assertEquals(
            SubtitleMatch.OTHER_EPISODE,
            OnlineSubtitles.classifyMatch("Serie S02E03", 1, 3, null, null),
        )
        assertEquals(
            SubtitleMatch.SEASON_PACK,
            OnlineSubtitles.classifyMatch("Serie Saison 1 intégrale", 1, 3, null, null),
        )
    }

    @Test
    fun languageCodesNormalizeFromProviderVocabularies() {
        assertEquals("fr", OnlineSubtitles.normalizeLangCode("fre"))
        assertEquals("fr", OnlineSubtitles.normalizeLangCode("VF"))
        assertEquals("en", OnlineSubtitles.normalizeLangCode("VO"))
        assertEquals("ja", OnlineSubtitles.normalizeLangCode("jpn"))
        assertEquals("pt", OnlineSubtitles.normalizeLangCode("pob"))
        assertEquals("fr", OnlineSubtitles.guessLangFromName("Anime.EP03.vostfr.ass"))
        assertEquals("en", OnlineSubtitles.guessLangFromName("Anime.EP03.eng.srt"))
    }

    @Test
    fun httpErrorsDistinguishQuotaKeyAndServer() {
        assertTrue(OnlineSubtitles.httpErrorMessage("X", 429).contains("quota"))
        assertTrue(OnlineSubtitles.httpErrorMessage("X", 401).contains("clé"))
        assertTrue(OnlineSubtitles.httpErrorMessage("X", 503).contains("panne"))
        assertTrue(OnlineSubtitles.httpErrorMessage("X", 404).contains("aucun"))
    }

    @Test
    fun previewLinesReadSrtAndAss() {
        val srt = """
            1
            00:00:42,000 --> 00:00:45,000
            <i>Bonjour le monde</i>

            2
            00:01:02,000 --> 00:01:04,000
            Deuxième réplique
        """.trimIndent()
        val lines = OnlineSubtitles.previewLines(srt)
        assertEquals(2, lines.size)
        assertTrue(lines.first().contains("Bonjour le monde"))
        assertTrue(lines.first().contains("42"))

        val ass = "[Script Info]\n[Events]\n" +
            "Dialogue: 0,0:00:42.00,0:00:45.00,Default,,0,0,0,,{\\pos(1,2)}Salut\\Ntoi"
        val assLines = OnlineSubtitles.previewLines(ass)
        assertEquals(1, assLines.size)
        assertTrue(assLines.first().contains("Salut toi"))
    }

    @Test
    fun episodeKeySeparatesEpisodes() {
        val a = OnlineSubtitleChoiceStore.episodeKey("m1", "e1", "Serie", 1, 3)
        val b = OnlineSubtitleChoiceStore.episodeKey("m1", "e2", "Serie", 1, 4)
        assertTrue(a != b)
    }
}
