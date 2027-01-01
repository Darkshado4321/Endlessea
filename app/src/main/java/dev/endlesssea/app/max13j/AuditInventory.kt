package dev.endlesssea.app.max13j

/**
 * §max13j — audit transversal : logique pure, réutilisable par les autres
 * chantiers pour classer un inventaire sans relire tout le code à la main.
 * Aucun réseau, aucune télémétrie, aucune donnée lue ici : on ne classe que
 * des compteurs/références fournis par l'appelant (script ou écran local).
 */
object AuditInventory {

    // §optimisation-vitesse : Regex pré-compilés une fois (redaction de
    // lignes sensibles dans l'inventaire d'audit).
    private val reSecretLine = Regex("""(?i)(token|api[_-]?key|password|secret|cookie|authorization)(\s*[:=]\s*)\S+""")

    enum class SettingVerdict {
        /** Réglage exposé en UI et lu par un consommateur hors réglages. */
        UI_AND_CONSUMED,
        /** Exposé en UI, aucun consommateur trouvé : fantôme suspect. */
        UI_ONLY_GHOST_SUSPECT,
        /** Lu par le code, pas d'entrée dans l'écran Réglages (peut vivre ailleurs). */
        CONSUMED_NO_SETTINGS_UI,
        /** Ni UI ni consommateur : stockage seul, à documenter ou retirer de l'UI. */
        STORAGE_ONLY,
    }

    /**
     * [uiRefs] = références dans l'écran Réglages, [consumerRefs] = références
     * hors Réglages et hors fichiers de définition des préférences.
     * Un réglage « UI seulement » n'est pas prouvé fantôme (consommation via
     * ViewModel/DI possible) : c'est un suspect à vérifier, jamais à supprimer
     * automatiquement — les données de l'utilisatrice sont préservées.
     */
    fun classifySetting(uiRefs: Int, consumerRefs: Int): SettingVerdict = when {
        uiRefs > 0 && consumerRefs > 0 -> SettingVerdict.UI_AND_CONSUMED
        uiRefs > 0 -> SettingVerdict.UI_ONLY_GHOST_SUSPECT
        consumerRefs > 0 -> SettingVerdict.CONSUMED_NO_SETTINGS_UI
        else -> SettingVerdict.STORAGE_ONLY
    }

    data class SettingRow(val key: String, val uiRefs: Int, val consumerRefs: Int) {
        val verdict: SettingVerdict get() = classifySetting(uiRefs, consumerRefs)
    }

    fun settingSummary(rows: List<SettingRow>): Map<SettingVerdict, Int> =
        SettingVerdict.entries.associateWith { v -> rows.count { it.verdict == v } }

    // ---- Navigation -------------------------------------------------------

    /** Normalise une route : retire la branche d'onglet et les arguments. */
    fun routeLeaf(route: String, knownTabs: Set<String>): String {
        val clean = route.trim().trim('/')
        val parts = clean.split('/').filter { it.isNotEmpty() }
        val withoutBranch = when {
            parts.size >= 2 && parts[0] == "branch" && parts[1] in knownTabs -> parts.drop(2)
            parts.isNotEmpty() && parts[0] in knownTabs -> parts.drop(1)
            else -> parts
        }
        return withoutBranch.firstOrNull { !it.startsWith("{") } ?: ""
    }

    /** Routes déclarées en double (même motif exact), triées. */
    fun duplicateRoutes(routes: List<String>): List<String> =
        routes.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.sorted()

    /** Destinations atteignables par navigate mais jamais déclarées. */
    fun undeclaredTargets(declared: Set<String>, navigated: Set<String>): List<String> =
        (navigated - declared).sorted()

    // ---- États d'écran ----------------------------------------------------

    data class ScreenStates(
        val screen: String,
        val hasLoading: Boolean,
        val hasEmpty: Boolean,
        val hasError: Boolean,
        val hasRetry: Boolean,
    ) {
        /** Manques, dans l'ordre d'importance pour l'utilisatrice. */
        val gaps: List<String> get() = buildList {
            if (!hasError) add("erreur")
            if (!hasEmpty) add("vide")
            if (!hasLoading) add("chargement")
            if (hasError && !hasRetry) add("réessayer")
        }
        val complete: Boolean get() = gaps.isEmpty()
    }

    // ---- i18n -------------------------------------------------------------

    data class Parity(val missing: List<String>, val extra: List<String>) {
        val exact: Boolean get() = missing.isEmpty() && extra.isEmpty()
    }

    fun parity(base: Set<String>, translated: Set<String>): Parity =
        Parity((base - translated).sorted(), (translated - base).sorted())

    /**
     * Couverture du dictionnaire t("…") : part des phrases distinctes ayant
     * une traduction. Les phrases interpolées ($…) ne peuvent pas matcher un
     * dictionnaire par phrase exacte : elles sont comptées à part.
     */
    data class PhraseCoverage(val distinct: Int, val translated: Int, val interpolated: Int) {
        val missing: Int get() = distinct - translated - interpolated
        val percentTranslated: Int
            get() = if (distinct == 0) 100 else (translated * 100) / distinct
    }

    fun phraseCoverage(phrases: Set<String>, dictionaryKeys: Set<String>): PhraseCoverage {
        val interpolated = phrases.count { '$' in it }
        val translated = phrases.count { it in dictionaryKeys }
        return PhraseCoverage(phrases.size, translated, interpolated)
    }

    // ---- Accessibilité / performance (compteurs statiques) ----------------

    /** Cible tactile conforme Material : au moins 48 dp. */
    fun touchTargetOk(sizeDp: Int): Boolean = sizeDp >= 48

    data class Ratio(val numerator: Int, val denominator: Int) {
        val percent: Int get() = if (denominator == 0) 100 else (numerator * 100) / denominator
    }

    /** Part des collectes conscientes du cycle de vie (à maximiser). */
    fun lifecycleCollectionRatio(plainCollectAsState: Int, lifecycle: Int): Ratio =
        Ratio(lifecycle, plainCollectAsState + lifecycle)

    /** Part des items de liste paresseuse avec clé stable (à maximiser). */
    fun lazyKeyRatio(itemsWithKey: Int, itemsTotal: Int): Ratio =
        Ratio(itemsWithKey, itemsTotal)

    // ---- Sécurité / vie privée ---------------------------------------------

    private val secretHints = listOf(
        "token", "api_key", "apikey", "password", "secret", "cookie",
        "refresh", "authorization", "pin", "hash",
    )

    /** Nom de clé sensible : à exclure des sauvegardes en clair et des logs. */
    fun isSecretLikeKey(key: String): Boolean {
        val k = key.lowercase()
        return secretHints.any { it in k }
    }

    /** Hôte en clair autorisé seulement s'il est nommé dans l'allowlist. */
    fun cleartextAllowed(host: String, allowlist: Set<String>): Boolean {
        val h = host.lowercase().substringBefore(':')
        return allowlist.any { allowed ->
            val a = allowed.lowercase()
            h == a || h.endsWith(".$a")
        }
    }

    /** Masque les valeurs sensibles d'une ligne de log/diagnostic. */
    fun redact(line: String): String =
        line.replace(reSecretLine) {
            it.groupValues[1] + it.groupValues[2] + "<masqué>"
        }

    // ---- Room / migrations --------------------------------------------------

    data class RoomAudit(
        val databaseVersion: Int,
        val schemaVersionsPresent: List<Int>,
        val migrationSteps: List<Pair<Int, Int>>,
    ) {
        /** Versions de schéma exportées manquantes entre 1 et la version actuelle. */
        val missingSchemas: List<Int>
            get() = (1..databaseVersion).filter { it !in schemaVersionsPresent }
        /** Maillons de migration absents pour aller de 1 à la version actuelle. */
        val missingMigrationSteps: List<Pair<Int, Int>>
            get() = (1 until databaseVersion)
                .map { it to it + 1 }
                .filter { it !in migrationSteps }
        val chainComplete: Boolean get() = missingMigrationSteps.isEmpty()
    }

    // ---- Code mort (candidats, jamais une preuve) ---------------------------

    enum class DeadCodeRisk { ENTRY_POINT_OR_DI, CANDIDATE, LIKELY_DEAD }

    /**
     * Une déclaration dont le nom n'apparaît qu'une fois est un candidat,
     * sauf point d'entrée (Activity, extension chargée par réflexion/DI,
     * benchmark) où l'absence de référence textuelle est normale.
     */
    fun deadCodeRisk(nameOccurrences: Int, isEntryPoint: Boolean): DeadCodeRisk = when {
        isEntryPoint -> DeadCodeRisk.ENTRY_POINT_OR_DI
        nameOccurrences <= 1 -> DeadCodeRisk.LIKELY_DEAD
        nameOccurrences == 2 -> DeadCodeRisk.CANDIDATE
        else -> DeadCodeRisk.CANDIDATE
    }
}
