package dev.endlesssea.app.crossapp

import dev.endlesssea.core.util.Formats

/**
 * §chantier K — préférences par série, comme par podcast.
 * Vérifié dans la référence `model/feed/FeedPreferences.java`: vitesse
 * de lecture par flux (avec sentinelle « utiliser le global »),
 * téléchargement auto par flux, suppression auto après écoute, action
 * à l'arrivée de nouveaux épisodes, étiquettes.
 *
 * Transposé : chaque série/film peut mémoriser vitesse, langue audio,
 * langue et décalage de sous-titres, saut de générique, téléchargement
 * auto du prochain épisode, suppression du téléchargement après
 * visionnage, et quoi faire quand un nouvel épisode arrive.
 * Tout réglage « null » = suivre le réglage global, et l'écran doit le
 * dire (« Global : 1,25× ») plutôt que d'afficher une valeur fantôme —
 * réponse directe au signalement de Lea sur les réglages sans effet.
 * Logique pure, non branchée.
 */

enum class NewEpisodeAction(val labelFr: String) {
    USE_GLOBAL("Suivre le réglage global"),
    INBOX("Mettre dans les nouveautés"),
    QUEUE("Ajouter à la file d'attente"),
    DOWNLOAD("Télécharger automatiquement"),
    NOTIFY_ONLY("Notifier seulement"),
    NOTHING("Ne rien faire"),
}

enum class AutoDeleteWatched(val labelFr: String) {
    USE_GLOBAL("Suivre le réglage global"),
    ALWAYS("Toujours après visionnage"),
    NEVER("Jamais"),
}

data class TitlePreferences(
    val titleId: String,
    /** Null = global. Bornée 0,5×..3×. */
    val playbackSpeed: Float? = null,
    val audioLanguage: String? = null,
    val subtitleLanguage: String? = null,
    val subtitlesOff: Boolean? = null,
    val subtitleOffsetMs: Long? = null,
    /** Saut auto générique/récap propre à cette série ; null = global. */
    val autoSkipIntro: Boolean? = null,
    val autoSkipRecap: Boolean? = null,
    /** Télécharger le prochain épisode non vu ; null = global. */
    val autoDownloadNext: Boolean? = null,
    val autoDeleteWatched: AutoDeleteWatched = AutoDeleteWatched.USE_GLOBAL,
    val newEpisodeAction: NewEpisodeAction = NewEpisodeAction.USE_GLOBAL,
    val tags: Set<String> = emptySet(),
    /** Note privée libre (voir aussi TitleNotes). */
    val note: String? = null,
) {
    fun validated(): TitlePreferences = copy(
        playbackSpeed = playbackSpeed?.coerceIn(0.5f, 3f),
        subtitleOffsetMs = subtitleOffsetMs?.coerceIn(-30_000L, 30_000L),
        tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
    )

    /** Vrai si tout suit le global : on peut alors supprimer l'entrée. */
    fun isAllGlobal(): Boolean =
        playbackSpeed == null && audioLanguage == null && subtitleLanguage == null &&
            subtitlesOff == null && subtitleOffsetMs == null && autoSkipIntro == null &&
            autoSkipRecap == null && autoDownloadNext == null &&
            autoDeleteWatched == AutoDeleteWatched.USE_GLOBAL &&
            newEpisodeAction == NewEpisodeAction.USE_GLOBAL &&
            tags.isEmpty() && note.isNullOrBlank()
}

/** Réglages globaux correspondants, fournis par l'appelant. */
data class GlobalPlaybackDefaults(
    val playbackSpeed: Float = 1f,
    val audioLanguage: String? = null,
    val subtitleLanguage: String? = null,
    val subtitlesOff: Boolean = false,
    val subtitleOffsetMs: Long = 0L,
    val autoSkipIntro: Boolean = false,
    val autoSkipRecap: Boolean = false,
    val autoDownloadNext: Boolean = false,
    val autoDeleteWatched: Boolean = false,
    val newEpisodeAction: NewEpisodeAction = NewEpisodeAction.INBOX,
)

/** Valeurs effectives + provenance, pour afficher honnêtement l'origine. */
data class EffectiveTitleSettings(
    val playbackSpeed: Float,
    val audioLanguage: String?,
    val subtitleLanguage: String?,
    val subtitlesOff: Boolean,
    val subtitleOffsetMs: Long,
    val autoSkipIntro: Boolean,
    val autoSkipRecap: Boolean,
    val autoDownloadNext: Boolean,
    val autoDeleteWatched: Boolean,
    val newEpisodeAction: NewEpisodeAction,
    /** Noms des réglages surchargés pour ce titre. */
    val overridden: Set<String>,
) {
    fun speedLabelFr(): String {
        val speed = Formats.speed(playbackSpeed)
            .replace(",00×", "×").replace("0×", "×")
        return if ("vitesse" in overridden) speed else "$speed (global)"
    }
}

object TitlePreferencesResolver {
    fun resolve(
        prefs: TitlePreferences?,
        global: GlobalPlaybackDefaults,
    ): EffectiveTitleSettings {
        val p = prefs?.validated()
        val overridden = mutableSetOf<String>()
        fun <T> pick(name: String, own: T?, fallback: T): T {
            if (own != null) overridden += name
            return own ?: fallback
        }
        val autoDelete = when (p?.autoDeleteWatched) {
            AutoDeleteWatched.ALWAYS -> true.also { overridden += "suppression auto" }
            AutoDeleteWatched.NEVER -> false.also { overridden += "suppression auto" }
            else -> global.autoDeleteWatched
        }
        val newEpisode = if (p != null &&
            p.newEpisodeAction != NewEpisodeAction.USE_GLOBAL
        ) {
            overridden += "nouveaux épisodes"
            p.newEpisodeAction
        } else global.newEpisodeAction
        return EffectiveTitleSettings(
            playbackSpeed = pick("vitesse", p?.playbackSpeed, global.playbackSpeed),
            audioLanguage = pick("langue audio", p?.audioLanguage, global.audioLanguage),
            subtitleLanguage = pick(
                "langue des sous-titres", p?.subtitleLanguage, global.subtitleLanguage,
            ),
            subtitlesOff = pick("sous-titres coupés", p?.subtitlesOff, global.subtitlesOff),
            subtitleOffsetMs = pick(
                "décalage des sous-titres", p?.subtitleOffsetMs, global.subtitleOffsetMs,
            ),
            autoSkipIntro = pick("saut du générique", p?.autoSkipIntro, global.autoSkipIntro),
            autoSkipRecap = pick("saut du récap", p?.autoSkipRecap, global.autoSkipRecap),
            autoDownloadNext = pick(
                "téléchargement auto", p?.autoDownloadNext, global.autoDownloadNext,
            ),
            autoDeleteWatched = autoDelete,
            newEpisodeAction = newEpisode,
            overridden = overridden,
        )
    }

    /** « Réinitialiser ce titre » : retour complet au global. */
    fun reset(titleId: String): TitlePreferences = TitlePreferences(titleId)
}
