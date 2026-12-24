package dev.endlesssea.core.catalogues

/**
 * §chantier-I (catalogues références) — accueil mixte
 * anime/films/séries, logique pure NON branchée.
 *
 * Idée vérifiée dans le code d'la référence (fork la référence, Apache-2.0,
 * `HomeFeedScreenModel`) : un hero qui mélange les types de médias, une
 * rangée « parce que vous avez regardé », des sections par type plafonnées,
 * le croisement tendances ↔ bibliothèque locale et l'option « masquer les
 * terminés ». Trois défauts relevés dans ce code et corrigés ici :
 *  1. `shuffled` à chaque recomposition → l'accueil se réorganise tout
 *     seul ; ici la rotation est déterministe (graine = jour), stable
 *     dans la journée, différente le lendemain.
 *  2. Progression codée en dur (0,5 / 0,8) sur les cartes « reprendre » ;
 *     ici la progression réelle est transmise telle quelle, jamais inventée.
 *  3. Croisement par titre seul → homonymes confondus ; ici la clé
 *     canonique inclut l'année quand elle est connue des deux côtés.
 *
 * Aucun contenu ni source par défaut : le planificateur ne fait qu'ordonner
 * ce que l'appelant lui donne (bibliothèque, historique, tendances d'une
 * source déjà choisie par l'utilisateur). Zéro télémétrie, aucun réseau.
 */
object MixedHomeFeedPlanner {

    enum class Kind { ANIME, FILM, SERIE }

    /** Un titre candidat, réduit à ce dont l'accueil a besoin. */
    data class Item(
        val id: String,
        val title: String,
        val kind: Kind,
        val year: Int? = null,
        val genres: List<String> = emptyList(),
        val rating: Double? = null,
        /** Progression réelle 0..1 (historique), null si inconnue. */
        val progress: Float? = null,
        val inLibrary: Boolean = false,
        val completed: Boolean = false,
        val lastSeenAtMs: Long = 0L,
    )

    data class Config(
        val heroSize: Int = 7,
        val itemsPerSection: Int = 12,
        val hideCompleted: Boolean = false,
        /** Part maximale d'un même type dans le hero (0..1), si d'autres types existent. */
        val heroMaxSharePerKind: Double = 0.6,
        /** Graine de rotation : typiquement le numéro du jour. */
        val rotationSeed: Long = 0L,
    )

    data class BecauseYouWatched(
        val seedTitle: String,
        val sharedGenres: List<String>,
        val items: List<Item>,
    )

    data class Plan(
        val hero: List<Item>,
        val continueWatching: List<Item>,
        val becauseYouWatched: BecauseYouWatched?,
        val sections: Map<Kind, List<Item>>,
    )

    /**
     * Clé de croisement tendance ↔ bibliothèque. Titre normalisé (accents,
     * casse, ponctuation) + année si présente : deux remakes homonymes ne
     * fusionnent pas, un titre sans année des deux côtés fusionne encore.
     */
    fun canonicalKey(title: String, year: Int?): String {
        val base = title.lowercase()
            .map { ch -> ACCENTS[ch] ?: ch }
            .joinToString("")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        return if (year != null && year > 0) "$base|$year" else base
    }

    private val ACCENTS: Map<Char, Char> = buildMap {
        "àâäáãå".forEach { put(it, 'a') }
        "èêëé".forEach { put(it, 'e') }
        "ìîïí".forEach { put(it, 'i') }
        "òôöóõ".forEach { put(it, 'o') }
        "ùûüú".forEach { put(it, 'u') }
        "ç".forEach { put(it, 'c') }
        "ñ".forEach { put(it, 'n') }
        "ÿ".forEach { put(it, 'y') }
    }

    /**
     * Marque `inLibrary` sur les tendances présentes en bibliothèque et
     * remplace leur id par celui de la bibliothèque (l'ouverture doit aller
     * vers la fiche locale, pas créer un doublon).
     */
    fun crossReference(trending: List<Item>, library: List<Item>): List<Item> {
        if (library.isEmpty()) return trending
        val byKey = library.associateBy { canonicalKey(it.title, it.year) }
        val byTitleOnly = library.groupBy { canonicalKey(it.title, null) }
        return trending.map { item ->
            val match = byKey[canonicalKey(item.title, item.year)]
                ?: byTitleOnly[canonicalKey(item.title, null)]
                    ?.singleOrNull { it.year == null || item.year == null }
            if (match == null) item
            else item.copy(id = match.id, inLibrary = true, completed = match.completed)
        }
    }

    /** Rotation déterministe : même graine → même ordre, toujours. */
    fun <T> rotateDeterministic(items: List<T>, seed: Long): List<T> {
        if (items.size < 2) return items
        val offset = ((seed % items.size) + items.size).toInt() % items.size
        if (offset == 0) return items
        return items.drop(offset) + items.take(offset)
    }

    /**
     * Hero mixte : entrelace les types (round-robin pondéré par la note)
     * avec plafond par type, pour qu'un catalogue 100 % anime ne chasse pas
     * films et séries quand ils existent. Repli bibliothèque si aucune
     * tendance (jamais d'accueil vide tant qu'il y a une bibliothèque).
     */
    fun hero(trending: List<Item>, library: List<Item>, config: Config): List<Item> {
        val pool = crossReference(trending, library)
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
            .ifEmpty { library.filter { it.id.isNotBlank() }.distinctBy { it.id } }
        if (pool.isEmpty() || config.heroSize <= 0) return emptyList()

        val byKind = pool.groupBy { it.kind }
            .mapValues { (_, items) ->
                rotateDeterministic(
                    items.sortedByDescending { it.rating ?: 0.0 },
                    config.rotationSeed,
                ).toMutableList()
            }
        val kindsPresent = byKind.keys.size
        val cap = if (kindsPresent <= 1) config.heroSize
        else maxOf(1, (config.heroSize * config.heroMaxSharePerKind.coerceIn(0.1, 1.0)).toInt())

        val out = ArrayList<Item>(config.heroSize)
        val usedPerKind = mutableMapOf<Kind, Int>()
        // Round-robin entre types présents, dans un ordre stable.
        var progressed = true
        while (out.size < config.heroSize && progressed) {
            progressed = false
            for (kind in Kind.entries) {
                if (out.size >= config.heroSize) break
                val queue = byKind[kind] ?: continue
                if (queue.isEmpty()) continue
                if ((usedPerKind[kind] ?: 0) >= cap && kindsPresent > 1) continue
                out += queue.removeAt(0)
                usedPerKind[kind] = (usedPerKind[kind] ?: 0) + 1
                progressed = true
            }
        }
        // Plafond atteint partout mais hero incomplet : compléter sans plafond
        // plutôt que rendre un hero court.
        if (out.size < config.heroSize) {
            val rest = byKind.values.flatten()
                .sortedByDescending { it.rating ?: 0.0 }
            for (item in rest) {
                if (out.size >= config.heroSize) break
                out += item
            }
        }
        return out
    }

    /**
     * « Parce que vous avez regardé X » explicable : graine = dernier titre
     * vu, candidats partageant au moins un genre, triés par nombre de genres
     * partagés puis note. Les genres partagés sont rendus pour l'affichage
     * (« parce que vous aimez : Action, Drame »), pas cachés.
     */
    fun becauseYouWatched(
        history: List<Item>,
        candidates: List<Item>,
        config: Config,
    ): BecauseYouWatched? {
        val seed = history.maxByOrNull { it.lastSeenAtMs } ?: return null
        val seedGenres = seed.genres.map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }.toSet()
        if (seedGenres.isEmpty()) return null
        val scored = candidates
            .filter { it.id.isNotBlank() && it.id != seed.id }
            .filter { !config.hideCompleted || !it.completed }
            .distinctBy { it.id }
            .map { item ->
                val shared = item.genres.map { it.trim().lowercase() }
                    .filter { it in seedGenres }.distinct()
                Triple(item, shared, shared.size * 10.0 + (item.rating ?: 0.0).coerceIn(0.0, 10.0) * 0.1)
            }
            .filter { it.second.isNotEmpty() }
            .sortedByDescending { it.third }
        if (scored.isEmpty()) return null
        return BecauseYouWatched(
            seedTitle = seed.title,
            sharedGenres = scored.flatMap { it.second }.distinct(),
            items = scored.take(config.itemsPerSection.coerceAtLeast(0)).map { it.first },
        )
    }

    /** Plan complet de l'accueil mixte. Fonctions pures, aucun effet de bord. */
    fun plan(
        trending: List<Item>,
        library: List<Item>,
        history: List<Item>,
        config: Config = Config(),
    ): Plan {
        val crossed = crossReference(trending, library)
        val sections = Kind.entries.associateWith { kind ->
            crossed.filter { it.kind == kind }
                .filter { !config.hideCompleted || !it.completed }
                .distinctBy { it.id }
                .sortedByDescending { it.rating ?: 0.0 }
                .take(config.itemsPerSection.coerceAtLeast(0))
        }.filterValues { it.isNotEmpty() }
        val continueWatching = history
            .filter { it.id.isNotBlank() && !it.completed }
            .distinctBy { it.id }
            .sortedByDescending { it.lastSeenAtMs }
            .take(20)
        return Plan(
            hero = hero(trending, library, config),
            continueWatching = continueWatching,
            becauseYouWatched = becauseYouWatched(
                history,
                crossed + library,
                config,
            ),
            sections = sections,
        )
    }
}
