package dev.endlesssea.app.max13g

/**
 * §max13g — décisions vie privée pures : incognito, enfant, notifications,
 * délai de verrouillage. Aucune ne fait d'E/S ; l'appelant applique.
 *
 * Transpositions (idées, code non copié) : incognito global + incognito
 * automatique NSFW à trois états (la référence `AppSettings.isIncognitoModeEnabled`
 * / la référence `GetIncognitoState`), verrouillage différé après fermeture
 * (la référence `SecureActivityDelegate.lockAppAfter`), profil enfant à limite
 * d'âge + blocage de titres + sortie protégée (références, idées
 * publiques), auxquelles EndlessSea ajoute budget temps et plage horaire —
 * absents des deux services.
 */

/** Trois états, comme la référence : jamais / toujours / selon le contenu. */
enum class TriState { OFF, ON, AUTO }

data class IncognitoSettings(
    /** Incognito global du profil (opt-in, défaut éteint). */
    val global: Boolean = false,
    /** Incognito automatique pour le contenu adulte. */
    val forAdultContent: TriState = TriState.AUTO,
    /** En incognito : ne pas écrire l'historique de visionnage. */
    val skipHistory: Boolean = true,
    /** En incognito : ne pas écrire l'historique de recherche. */
    val skipSearchHistory: Boolean = true,
    /** En incognito : ne pas pousser la progression vers les trackers. */
    val skipTrackerSync: Boolean = true,
    /** En incognito : ne pas alimenter les recommandations locales. */
    val skipRecommendations: Boolean = true,
)

object IncognitoPolicy {
    fun isIncognito(settings: IncognitoSettings, adultContent: Boolean): Boolean =
        settings.global ||
            (adultContent && settings.forAdultContent == TriState.ON) ||
            (adultContent && settings.forAdultContent == TriState.AUTO && settings.global)

    /**
     * AUTO sans global : le contenu adulte n'écrit pas d'historique, mais la
     * session n'est pas « incognito » pour le reste. Distinction honnête
     * affichée dans l'UI plutôt qu'un interrupteur trompeur.
     */
    fun shouldRecordHistory(
        settings: IncognitoSettings,
        adultContent: Boolean,
        recordHistoryEnabled: Boolean,
    ): Boolean {
        if (!recordHistoryEnabled) return false
        if (settings.global && settings.skipHistory) return false
        if (adultContent && settings.forAdultContent != TriState.OFF && settings.skipHistory) {
            return false
        }
        return true
    }

    fun shouldRecordSearch(settings: IncognitoSettings): Boolean =
        !(settings.global && settings.skipSearchHistory)

    fun shouldSyncTracker(settings: IncognitoSettings, adultContent: Boolean): Boolean {
        if (!settings.skipTrackerSync) return true
        if (settings.global) return false
        return !(adultContent && settings.forAdultContent != TriState.OFF)
    }
}

/** Niveau de détail des notifications (titres = historique visible). */
enum class NotificationPrivacy { FULL, GENERIC, SILENT }

object NotificationPrivacyPolicy {
    /** Texte sûr selon le niveau ; GENERIC ne révèle aucun titre. */
    fun titleFor(level: NotificationPrivacy, realTitle: String, genericFr: String): String =
        when (level) {
            NotificationPrivacy.FULL -> realTitle
            NotificationPrivacy.GENERIC -> genericFr
            NotificationPrivacy.SILENT -> genericFr
        }

    fun shouldPost(level: NotificationPrivacy): Boolean =
        level != NotificationPrivacy.SILENT
}

/**
 * Délai de reverrouillage : immédiat, différé, ou jamais tant que le
 * processus vit. Le premier lancement exige toujours le code.
 */
enum class LockDelay(val millis: Long) {
    IMMEDIATE(0L),
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(5 * 60_000L),
    FIFTEEN_MINUTES(15 * 60_000L),
    PROCESS_ONLY(-1L),
}

object LockPolicy {
    fun requiresUnlock(
        delay: LockDelay,
        processRestarted: Boolean,
        lastClosedMs: Long?,
        nowMs: Long,
        alreadyUnlockedThisProcess: Boolean,
    ): Boolean {
        if (processRestarted || !alreadyUnlockedThisProcess) return true
        if (delay == LockDelay.PROCESS_ONLY) return false
        if (delay == LockDelay.IMMEDIATE) return true
        val closed = lastClosedMs ?: return true
        return nowMs - closed >= delay.millis
    }
}

/**
 * Limites d'un profil enfant. Défauts sûrs à la création ; chaque limite est
 * opt-in de l'adulte qui configure, jamais contournable depuis le profil.
 */
data class ChildLimits(
    /** Âge maximal affiché (classification) ; null = pas de limite d'âge. */
    val maxAgeRating: Int? = 12,
    /** Titres bloqués nommément, quelle que soit leur classification. */
    val blockedMediaIds: Set<String> = emptySet(),
    /** Budget quotidien en minutes ; null = illimité. */
    val dailyBudgetMinutes: Int? = null,
    /** Plage autorisée [début, fin) en minutes depuis minuit ; null = toujours. */
    val allowedFromMinute: Int? = null,
    val allowedUntilMinute: Int? = null,
    /** Sortir du profil enfant exige le code d'un profil adulte / de l'app. */
    val exitRequiresAdultCode: Boolean = true,
    /** Réglages, extensions et téléchargements inaccessibles. */
    val settingsLocked: Boolean = true,
    val extensionsLocked: Boolean = true,
    val downloadsLocked: Boolean = true,
    /** Recherche libre désactivée (catalogue filtré seulement). */
    val freeSearchLocked: Boolean = false,
    /** Lecture automatique de l'épisode suivant coupée par défaut. */
    val autoplayNext: Boolean = false,
    /** Contenu non classifié masqué (la référence le propose ; ici défaut sûr). */
    val hideUnrated: Boolean = true,
) {
    fun sanitize(): ChildLimits = copy(
        maxAgeRating = maxAgeRating?.coerceIn(0, 18),
        dailyBudgetMinutes = dailyBudgetMinutes?.coerceIn(5, 24 * 60),
        allowedFromMinute = allowedFromMinute?.coerceIn(0, 1439),
        allowedUntilMinute = allowedUntilMinute?.coerceIn(1, 1440),
        blockedMediaIds = blockedMediaIds.filter { it.isNotBlank() }.take(500).toSet(),
    )
}

enum class ChildBlockReason {
    NONE, AGE_RATING, BLOCKED_TITLE, UNRATED, DAILY_BUDGET, OUTSIDE_HOURS,
    SETTINGS_LOCKED, EXTENSIONS_LOCKED, DOWNLOADS_LOCKED, SEARCH_LOCKED,
}

object ChildPolicy {
    /** Classification inconnue = null. NSFW est toujours refusé à un enfant. */
    fun mediaDecision(
        limits: ChildLimits,
        ageRating: Int?,
        adultContent: Boolean,
        mediaId: String,
    ): ChildBlockReason = when {
        adultContent -> ChildBlockReason.AGE_RATING
        mediaId in limits.blockedMediaIds -> ChildBlockReason.BLOCKED_TITLE
        ageRating == null && limits.hideUnrated && limits.maxAgeRating != null ->
            ChildBlockReason.UNRATED
        ageRating != null && limits.maxAgeRating != null &&
            ageRating > limits.maxAgeRating -> ChildBlockReason.AGE_RATING
        else -> ChildBlockReason.NONE
    }

    fun timeDecision(
        limits: ChildLimits,
        minuteOfDay: Int,
        watchedTodayMinutes: Int,
    ): ChildBlockReason {
        val budget = limits.dailyBudgetMinutes
        if (budget != null && watchedTodayMinutes >= budget) {
            return ChildBlockReason.DAILY_BUDGET
        }
        val from = limits.allowedFromMinute
        val until = limits.allowedUntilMinute
        if (from != null && until != null) {
            val inside = if (from <= until) {
                minuteOfDay in from until until
            } else {
                // Plage traversant minuit (ex. 18 h → 1 h).
                minuteOfDay >= from || minuteOfDay < until
            }
            if (!inside) return ChildBlockReason.OUTSIDE_HOURS
        }
        return ChildBlockReason.NONE
    }

    fun surfaceDecision(limits: ChildLimits, surface: String): ChildBlockReason =
        when (surface.lowercase()) {
            "settings" -> if (limits.settingsLocked) {
                ChildBlockReason.SETTINGS_LOCKED
            } else ChildBlockReason.NONE
            "extensions" -> if (limits.extensionsLocked) {
                ChildBlockReason.EXTENSIONS_LOCKED
            } else ChildBlockReason.NONE
            "downloads" -> if (limits.downloadsLocked) {
                ChildBlockReason.DOWNLOADS_LOCKED
            } else ChildBlockReason.NONE
            "search" -> if (limits.freeSearchLocked) {
                ChildBlockReason.SEARCH_LOCKED
            } else ChildBlockReason.NONE
            else -> ChildBlockReason.NONE
        }

    /**
     * Quitter le profil enfant vers un profil adulte sans code : refusé si
     * [ChildLimits.exitRequiresAdultCode] et que la cible n'a pas son propre
     * code (sinon le code de la cible suffit — pas de double saisie).
     */
    fun exitDecision(
        limits: ChildLimits,
        targetHasPin: Boolean,
        adultCodeVerified: Boolean,
    ): Boolean =
        !limits.exitRequiresAdultCode || targetHasPin || adultCodeVerified
}
