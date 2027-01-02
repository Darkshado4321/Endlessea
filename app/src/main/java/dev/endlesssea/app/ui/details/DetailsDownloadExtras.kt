package dev.endlesssea.app.ui.details

import android.content.Context
import dev.endlesssea.app.downloads.SubtitleDownloader
import dev.endlesssea.app.tracking.ThemeSong
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import okhttp3.OkHttpClient

/**
 * Petits protocoles de téléchargement annexes de la fiche (bandes d'ouverture,
 * sous-titres, épisode synthétique d'un extra) sortis de [DetailsViewModel] :
 * ils ne manipulent pas l'état Compose, seulement des valeurs.
 */
internal object DetailsDownloadExtras {

    /** Épisode artificiel servant à faire passer un extra dans le moteur de téléchargement. */
    fun extraEpisode(label: String, link: VideoLink): Episode = Episode(
        id = "extra:${link.url.hashCode()}",
        number = 0f,
        title = label,
        data = link.url,
    )

    /** Openings / endings réellement téléchargeables, avec leur étiquette lisible. */
    fun themeSongs(themes: List<ThemeSong>): List<Pair<String, String>> = themes
        .filter { it.videoUrl != null || it.qualities.isNotEmpty() }
        .mapNotNull { song ->
            val url = song.qualities.firstOrNull()?.url ?: song.videoUrl ?: return@mapNotNull null
            "${song.kind} ${song.sequence ?: ""} ${song.title}".trim() to url
        }

    /** Télécharge une piste de sous-titres et renvoie le message à afficher. */
    suspend fun downloadSubtitle(
        context: Context,
        http: OkHttpClient,
        storageRoot: String?,
        seriesTitle: String,
        episodeTitle: String,
        track: SubtitleTrack,
        headers: Map<String, String> = emptyMap(),
    ): String {
        val result = SubtitleDownloader.downloadSubtitleTrack(
            context = context,
            http = http,
            storageRoot = storageRoot,
            seriesTitle = seriesTitle,
            episodeTitle = episodeTitle,
            track = track,
            headers = headers,
        )
        return result.fold(
            onSuccess = { saved -> "Sous-titre enregistré : ${saved.fileName}" },
            onFailure = { err -> "Sous-titre impossible : ${err.message ?: "erreur"}" },
        )
    }
}
