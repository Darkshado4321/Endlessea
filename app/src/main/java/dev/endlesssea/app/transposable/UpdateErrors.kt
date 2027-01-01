package dev.endlesssea.app.transposable

/**
 * §chantier-G — écran des erreurs de mise à jour (logique pure, non branchée).
 *
 * Idée transposée de la référence (« Update Error » : erreurs regroupées par
 * type, sélection multiple et par plage, migration des titres en erreur
 * vers une autre source) et de la référence (fichier d'erreurs exportable).
 * Ici : classification des messages, regroupement, actions conseillées,
 * mise en sourdine temporaire (snooze) et sélection par plage.
 *
 * Hook parent : persister les [UpdateError] (nouvelle table ou fichier
 * JSON dans les prefs), alimenter un écran depuis [UpdateErrors.group],
 * brancher « Migrer » sur [MassMigrationPlanner] et « Réessayer » sur
 * [SmartLibraryUpdate.plan] restreint aux titres choisis.
 */

enum class UpdateErrorKind {
    NETWORK,          // timeout, DNS, connexion
    RATE_LIMITED,     // 429 / trop de requêtes
    SOURCE_GONE,      // 404, titre retiré
    SOURCE_BLOCKED,   // 403, captcha, Cloudflare
    PARSE,            // réponse illisible / format changé
    AUTH_REQUIRED,    // 401, connexion requise
    UNKNOWN,
}

data class UpdateError(
    val mediaId: String,
    val title: String,
    val sourceId: String,
    val message: String,
    val occurredAtMs: Long,
    val attempts: Int = 1,
    val snoozedUntilMs: Long? = null,
) {
    val kind: UpdateErrorKind get() = UpdateErrors.classify(message)
    fun isSnoozed(nowMs: Long): Boolean = snoozedUntilMs != null && snoozedUntilMs > nowMs
}

enum class UpdateErrorAction { RETRY, MIGRATE, SNOOZE, OPEN_SOURCE_SETTINGS, IGNORE }

data class UpdateErrorGroup(
    val kind: UpdateErrorKind,
    val label: String,
    val advice: String,
    val errors: List<UpdateError>,
    val suggestedActions: List<UpdateErrorAction>,
) {
    val count: Int get() = errors.size
    val sourceIds: Set<String> get() = errors.map { it.sourceId }.toSet()
}

object UpdateErrors {

    /** Classification prudente d'un message d'erreur brut. */
    fun classify(message: String): UpdateErrorKind {
        val m = message.lowercase()
        return when {
            listOf("429", "rate limit", "too many requests", "trop de requêtes")
                .any { it in m } -> UpdateErrorKind.RATE_LIMITED
            listOf("captcha", "cloudflare", "403", "forbidden", "blocked", "bloqué")
                .any { it in m } -> UpdateErrorKind.SOURCE_BLOCKED
            listOf("401", "unauthorized", "login", "connexion requise", "auth")
                .any { it in m } -> UpdateErrorKind.AUTH_REQUIRED
            listOf("404", "not found", "gone", "410", "introuvable", "retiré")
                .any { it in m } -> UpdateErrorKind.SOURCE_GONE
            listOf("timeout", "timed out", "dns", "unable to resolve", "connection",
                "network", "réseau", "socket", "ssl", "handshake")
                .any { it in m } -> UpdateErrorKind.NETWORK
            listOf("parse", "json", "unexpected", "malformed", "illisible", "format")
                .any { it in m } -> UpdateErrorKind.PARSE
            else -> UpdateErrorKind.UNKNOWN
        }
    }

    fun label(kind: UpdateErrorKind): String = when (kind) {
        UpdateErrorKind.NETWORK -> "Problème réseau"
        UpdateErrorKind.RATE_LIMITED -> "Source surchargée (limite de requêtes)"
        UpdateErrorKind.SOURCE_GONE -> "Titre introuvable sur la source"
        UpdateErrorKind.SOURCE_BLOCKED -> "Accès bloqué par la source"
        UpdateErrorKind.PARSE -> "Réponse de la source illisible"
        UpdateErrorKind.AUTH_REQUIRED -> "Connexion requise"
        UpdateErrorKind.UNKNOWN -> "Erreur inconnue"
    }

    fun advice(kind: UpdateErrorKind): String = when (kind) {
        UpdateErrorKind.NETWORK -> "Vérifiez la connexion, puis réessayez."
        UpdateErrorKind.RATE_LIMITED ->
            "La source demande de ralentir : réessayez plus tard, les délais entre requêtes aident."
        UpdateErrorKind.SOURCE_GONE ->
            "Le titre a peut-être été retiré : migrez-le vers une autre source."
        UpdateErrorKind.SOURCE_BLOCKED ->
            "Un captcha ou un blocage est probable : ouvrez la source une fois dans l'app, ou migrez."
        UpdateErrorKind.PARSE ->
            "Le format de la source a peut-être changé : une mise à jour de l'extension peut corriger."
        UpdateErrorKind.AUTH_REQUIRED ->
            "Reconnectez-vous dans les réglages de la source."
        UpdateErrorKind.UNKNOWN -> "Réessayez ; si cela persiste, migrez le titre."
    }

    fun suggestedActions(kind: UpdateErrorKind): List<UpdateErrorAction> = when (kind) {
        UpdateErrorKind.NETWORK, UpdateErrorKind.RATE_LIMITED ->
            listOf(UpdateErrorAction.RETRY, UpdateErrorAction.SNOOZE, UpdateErrorAction.IGNORE)
        UpdateErrorKind.SOURCE_GONE, UpdateErrorKind.PARSE ->
            listOf(UpdateErrorAction.MIGRATE, UpdateErrorAction.RETRY, UpdateErrorAction.IGNORE)
        UpdateErrorKind.SOURCE_BLOCKED ->
            listOf(UpdateErrorAction.OPEN_SOURCE_SETTINGS, UpdateErrorAction.MIGRATE, UpdateErrorAction.SNOOZE)
        UpdateErrorKind.AUTH_REQUIRED ->
            listOf(UpdateErrorAction.OPEN_SOURCE_SETTINGS, UpdateErrorAction.RETRY)
        UpdateErrorKind.UNKNOWN ->
            listOf(UpdateErrorAction.RETRY, UpdateErrorAction.MIGRATE, UpdateErrorAction.IGNORE)
    }

    /**
     * Déduplique (un titre = sa dernière erreur, tentatives cumulées),
     * écarte les erreurs en sourdine sauf demande contraire, puis regroupe
     * par type, groupes les plus gros d'abord.
     */
    fun group(
        errors: List<UpdateError>,
        nowMs: Long,
        includeSnoozed: Boolean = false,
    ): List<UpdateErrorGroup> {
        val deduped = errors
            .groupBy { it.mediaId }
            .map { (_, same) ->
                val latest = same.maxByOrNull { it.occurredAtMs }!!
                latest.copy(attempts = same.sumOf { it.attempts })
            }
            .filter { includeSnoozed || !it.isSnoozed(nowMs) }
        return deduped
            .groupBy { it.kind }
            .map { (kind, list) ->
                UpdateErrorGroup(
                    kind = kind,
                    label = label(kind),
                    advice = advice(kind),
                    errors = list.sortedWith(
                        compareByDescending<UpdateError> { it.attempts }
                            .thenBy { it.title.lowercase() },
                    ),
                    suggestedActions = suggestedActions(kind),
                )
            }
            .sortedWith(compareByDescending<UpdateErrorGroup> { it.count }.thenBy { it.label })
    }

    /** Met en sourdine pour [days] jours (défaut 7) sans perdre l'erreur. */
    fun snooze(error: UpdateError, nowMs: Long, days: Int = 7): UpdateError =
        error.copy(snoozedUntilMs = nowMs + days.coerceAtLeast(1) * 86_400_000L)

    /**
     * Sélection par plage : entre deux indices inclus,
     * dans l'ordre affiché, quel que soit le sens du geste.
     */
    fun rangeSelection(idsInDisplayOrder: List<String>, fromIndex: Int, toIndex: Int): Set<String> {
        if (idsInDisplayOrder.isEmpty()) return emptySet()
        val a = fromIndex.coerceIn(0, idsInDisplayOrder.lastIndex)
        val b = toIndex.coerceIn(0, idsInDisplayOrder.lastIndex)
        return idsInDisplayOrder.subList(minOf(a, b), maxOf(a, b) + 1).toSet()
    }

    /** Rapport texte exportable, sans donnée sensible (titres + types). */
    fun exportReport(errors: List<UpdateError>, nowMs: Long): String {
        val groups = group(errors, nowMs, includeSnoozed = true)
        return buildString {
            appendLine("Erreurs de mise à jour EndlessSea")
            groups.forEach { g ->
                appendLine()
                appendLine("${g.label} (${g.count})")
                g.errors.forEach { e ->
                    appendLine("- ${e.title} [${e.sourceId}] x${e.attempts} : ${e.message.take(160)}")
                }
            }
        }.trimEnd()
    }
}
