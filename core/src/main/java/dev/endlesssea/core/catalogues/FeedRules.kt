package dev.endlesssea.core.catalogues

/**
 * §chantier-I — règles utilisateur sur les nouveautés (notifications et
 * téléchargement automatique) + matrice de capacités des sources.
 * Logique pure NON branchée.
 *
 * Idées vérifiées dans le code :
 *  - la référence devenu la référence (GPL-3.0, `ArticleNotificationRuleBean`,
 *    `AutoDownloadRuleBean`) : règles nommées combinant motif texte +
 *    périmètre (flux/groupes), règle « gérée » par flux, et téléchargement
 *    automatique conditionné (Wi-Fi, batterie, charge) avec plafond et
 *    motif de filtrage. Transposé : règles sur les nouveaux épisodes des
 *    titres suivis, décision toujours explicable.
 *  - la référence (AGPL-3.0, manga/vidéo/novel — aucun format étranger repris) :
 *    sources typées par média et journal de débogage des extensions.
 *    Transposé sans le format : une matrice de capacités déclarée par
 *    chaque extension native EndlessSea (ce qu'elle sait faire), pour que
 *    l'interface n'affiche que des actions réellement possibles, et un
 *    journal borné et expurgé.
 *
 * Aucune source par défaut, aucun contenu embarqué, zéro télémétrie :
 * les règles ne portent que sur des titres/flux déjà choisis par
 * l'utilisateur, et rien ne part sur le réseau depuis ce fichier.
 */
object FeedRules {

    /** Un nouvel épisode (ou une nouveauté) vu par les règles. */
    data class Release(
        val mediaId: String,
        val title: String,
        val episodeLabel: String = "",
        val sourceId: String = "",
        val groupIds: Set<String> = emptySet(),
        val description: String = "",
    )

    /**
     * Règle nommée. Périmètre vide = partout. [pattern] est un motif simple
     * (sous-chaîne insensible à la casse, `*` = joker) — volontairement pas
     * une regex libre : une regex d'utilisateur peut être catastrophique
     * (ReDoS) et illisible ; le motif simple couvre les cas réels.
     */
    data class Rule(
        val name: String,
        val pattern: String = "",
        val mediaIds: Set<String> = emptySet(),
        val sourceIds: Set<String> = emptySet(),
        val groupIds: Set<String> = emptySet(),
        val enabled: Boolean = true,
        /** Règle créée automatiquement pour un titre suivi (non éditable en motif). */
        val managed: Boolean = false,
    ) {
        /** Une règle sans aucun critère ne doit jamais tout matcher. */
        val isValid: Boolean
            get() = enabled && name.isNotBlank() &&
                (pattern.isNotBlank() || mediaIds.isNotEmpty() ||
                    sourceIds.isNotEmpty() || groupIds.isNotEmpty()) &&
                (!managed || (mediaIds.size == 1 && pattern.isBlank()))
    }

    /** Correspondance motif simple : `*` joker, sinon sous-chaîne. */
    fun matchesPattern(pattern: String, text: String): Boolean {
        val needle = pattern.trim().lowercase()
        if (needle.isEmpty()) return true
        val haystack = text.lowercase()
        if ('*' !in needle) return needle in haystack
        // Joker : les morceaux doivent apparaître dans l'ordre.
        var from = 0
        for (part in needle.split('*')) {
            if (part.isEmpty()) continue
            val at = haystack.indexOf(part, from)
            if (at < 0) return false
            from = at + part.length
        }
        return true
    }

    fun matches(rule: Rule, release: Release): Boolean {
        if (!rule.isValid) return false
        if (rule.mediaIds.isNotEmpty() && release.mediaId !in rule.mediaIds) return false
        if (rule.sourceIds.isNotEmpty() && release.sourceId !in rule.sourceIds) return false
        if (rule.groupIds.isNotEmpty() && release.groupIds.intersect(rule.groupIds).isEmpty()) {
            return false
        }
        if (rule.pattern.isBlank()) return true
        val text = "${release.title} ${release.episodeLabel} ${release.description}"
        return matchesPattern(rule.pattern, text)
    }

    data class Evaluation(
        val release: Release,
        val matchedRules: List<String>,
    ) {
        val shouldNotify: Boolean get() = matchedRules.isNotEmpty()
    }

    /** Évalue toutes les règles ; les noms matchés servent d'explication. */
    fun evaluate(rules: List<Rule>, releases: List<Release>): List<Evaluation> =
        releases.map { release ->
            Evaluation(release, rules.filter { matches(it, release) }.map { it.name })
        }

    // ── Téléchargement automatique conditionné  ─────

    data class AutoDownloadRule(
        val mediaId: String,
        val enabled: Boolean = true,
        val requireUnmetered: Boolean = true,
        val requireCharging: Boolean = false,
        val requireBatteryNotLow: Boolean = true,
        /** Plafond d'épisodes en attente pour ce titre (0 = illimité). */
        val maxPending: Int = 3,
        val pattern: String = "",
    )

    data class DeviceState(
        val unmeteredNetwork: Boolean,
        val charging: Boolean,
        val batteryLow: Boolean,
        val pendingForMedia: Int = 0,
    )

    sealed interface AutoDecision {
        data object Download : AutoDecision
        data class Wait(val reason: String) : AutoDecision
        data object Skip : AutoDecision
    }

    /** Décision explicable : chaque refus dit pourquoi, en français clair. */
    fun autoDownloadDecision(
        rule: AutoDownloadRule,
        release: Release,
        device: DeviceState,
    ): AutoDecision {
        if (!rule.enabled || rule.mediaId != release.mediaId) return AutoDecision.Skip
        if (rule.pattern.isNotBlank() &&
            !matchesPattern(rule.pattern, "${release.title} ${release.episodeLabel}")
        ) {
            return AutoDecision.Skip
        }
        if (rule.maxPending > 0 && device.pendingForMedia >= rule.maxPending) {
            return AutoDecision.Wait(
                "Plafond atteint (${rule.maxPending} épisodes en attente pour ce titre)",
            )
        }
        if (rule.requireUnmetered && !device.unmeteredNetwork) {
            return AutoDecision.Wait("En attente d'un réseau non limité (Wi-Fi)")
        }
        if (rule.requireCharging && !device.charging) {
            return AutoDecision.Wait("En attente de la charge")
        }
        if (rule.requireBatteryNotLow && device.batteryLow) {
            return AutoDecision.Wait("Batterie faible")
        }
        return AutoDecision.Download
    }

    // ── Matrice de capacités des extensions natives (idée de référence, sans format) ──

    enum class Capability {
        SEARCH, HOME_SECTIONS, DETAILS, EPISODES, STREAM_LINKS,
        DOWNLOADS, SUBTITLES, TRACKER_IDS, LIVE_TV,
    }

    data class SourceCapabilities(
        val sourceId: String,
        val capabilities: Set<Capability> = emptySet(),
        /** Types de médias servis : "anime", "film", "serie" (jamais manga). */
        val mediaKinds: Set<String> = emptySet(),
    ) {
        fun can(capability: Capability): Boolean = capability in capabilities

        /** Actions à afficher pour cette source, dans un ordre stable. */
        fun visibleActions(): List<Capability> =
            Capability.entries.filter { it in capabilities }
    }

    /**
     * Journal de débogage borné d'une extension : anneau de [capacity]
     * lignes, secrets expurgés (jetons, mots de passe, en-têtes d'auth).
     * Rien n'est envoyé : l'utilisateur le consulte et le partage s'il veut.
     */
    class BoundedSourceLog(private val capacity: Int = 200) {
        private val lines = ArrayDeque<String>()

        fun add(line: String) {
            if (capacity <= 0) return
            lines.addLast(redact(line).take(MAX_LINE_CHARS))
            while (lines.size > capacity) lines.removeFirst()
        }

        fun snapshot(): List<String> = lines.toList()
        fun clear() = lines.clear()

        companion object {
            const val MAX_LINE_CHARS = 500
            private val SECRET = Regex(
                "(?i)(authorization|cookie|token|password|passwd|api[_-]?key|secret)" +
                    "(\\s*[:=]\\s*)\\S+",
            )

            fun redact(line: String): String =
                SECRET.replace(line) { "${it.groupValues[1]}${it.groupValues[2]}•••" }
        }
    }
}
