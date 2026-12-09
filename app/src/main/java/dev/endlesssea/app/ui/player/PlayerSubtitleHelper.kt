package dev.endlesssea.app.ui.player

import android.content.Context
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.downloads.SubtitleDownloader
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.player.PlayerEngine
import okhttp3.OkHttpClient

/**
 * Helpers de recherche, téléchargement et traduction de sous-titres en ligne
 * extraits de [PlayerViewModel].
 */
internal object PlayerSubtitleHelper {

    suspend fun searchOnlineSubtitlesDetailed(
        prefs: AppPrefs,
        query: String,
        langs: String,
        season: Int?,
        episode: Int?,
    ): SubtitleSearchOutcome {
        val keys = OnlineSubtitleKeys(
            wyzieKey = prefs.extra.wyzieApiKey.value,
            includeAiSubtitles = prefs.extra.includeAiSubtitles.value,
            openSubtitlesApiKey = prefs.extra.openSubtitlesApiKey.value,
            subdlApiKey = prefs.extra.subdlApiKey.value,
            subsourceApiKey = prefs.extra.subsourceApiKey.value,
            betaSeriesApiKey = prefs.extra.betaSeriesApiKey.value,
            jimakuKey = prefs.jimakuKey.value,
        )
        return OnlineSubtitles.searchDetailed(
            query = query,
            langs = langs,
            keys = keys,
            season = season,
            episode = episode,
        )
    }

    suspend fun downloadOnlineSubtitle(
        context: Context,
        http: OkHttpClient,
        prefs: AppPrefs,
        engine: PlayerEngine,
        seriesTitle: String,
        sub: OnlineSubtitle,
        attachAfter: Boolean,
    ): String {
        val res = SubtitleDownloader.downloadOnlineSubtitle(
            context = context,
            http = http,
            storageRoot = prefs.storageRoot.value,
            seriesTitle = seriesTitle,
            sub = sub,
        )
        return res.fold(
            onSuccess = { saved ->
                if (attachAfter) engine.addExternalSubtitle(saved.cacheUri, "${sub.lang} · ${sub.source}")
                "Sous-titre enregistré : ${saved.fileName}"
            },
            onFailure = { err ->
                "Téléchargement impossible : ${err.message ?: "erreur réseau"}"
            },
        )
    }

    suspend fun downloadSubtitleTrack(
        context: Context,
        http: OkHttpClient,
        prefs: AppPrefs,
        seriesTitle: String,
        track: SubtitleTrack,
        headers: Map<String, String>,
    ): String {
        val res = SubtitleDownloader.downloadSubtitleTrack(
            context = context,
            http = http,
            storageRoot = prefs.storageRoot.value,
            seriesTitle = seriesTitle,
            episodeTitle = seriesTitle,
            track = track,
            headers = headers,
        )
        return res.fold(
            onSuccess = { saved -> "Sous-titre enregistré : ${saved.fileName}" },
            onFailure = { err -> "Téléchargement impossible : ${err.message ?: "erreur réseau"}" },
        )
    }

    suspend fun translateAndAttachSubtitle(
        context: Context,
        prefs: AppPrefs,
        engine: PlayerEngine,
        sourceUri: String,
        label: String,
        targetLangIso2: String,
    ): String {
        val provider = SubtitleTranslationProvider.of(prefs.extra.subTranslateProvider.value)
        val key = prefs.extra.subTranslateApiKey.value
        val result = SubtitleTranslator.translateToCache(
            context = context,
            sourceUri = sourceUri,
            targetLangIso2 = targetLangIso2,
            provider = provider,
            apiKey = key,
        )
        return result.fold(
            onSuccess = { translatedUri ->
                engine.addExternalSubtitle(translatedUri, "$label ($targetLangIso2)")
                "Sous-titre traduit chargé ($targetLangIso2)"
            },
            onFailure = { err ->
                "Traduction impossible : ${err.message ?: "erreur réseau"}"
            },
        )
    }
}
