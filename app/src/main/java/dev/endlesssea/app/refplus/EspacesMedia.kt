package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `space/domain/SpaceModels.kt` — `SpaceContext`: types de contenu
 * autorisés, langues de sources, familles de sources, tri, activation ;
 * `space/domain/SpaceContentPolicy.kt` — quelles sources un espace accepte,
 * `null` = toutes ; espaces intégrés + personnalisés) — **espaces média**.
 *
 * Transposé au périmètre EndlessSea (anime, films, séries — **aucun
 * espace manga/novel**) : un espace est un périmètre de navigation
 * (« Anime VF », « Films en famille », « Séries VO ») qui filtre types,
 * langues et sources natives. L'espace « Tout » par défaut ne filtre rien :
 * aucun contenu n'est caché tant que l'utilisateur ne crée pas d'espace.
 * Session par espace : chaque espace se souvient de son dernier écran.
 */
object EspacesMedia {

    enum class TypeContenu { ANIME, FILM, SERIE, MUSIQUE, DIRECT, AUTRE }

    /**
     * Un espace. Ensembles vides = aucun filtre sur ce critère.
     * [sources]: identifiants d'extensions **natives** EndlessSea.
     */
    data class Espace(
        val id: String,
        val titre: String,
        val types: Set<TypeContenu> = emptySet(),
        val langues: Set<String> = emptySet(),
        val sources: Set<String> = emptySet(),
        val integre: Boolean = false,
        val ordre: Int = 0,
        val actif: Boolean = true,
        /** Masque le contenu adulte dans cet espace (espace famille). */
        val sansAdulte: Boolean = false,
    ) {
        val filtreQuelqueChose: Boolean
            get() = types.isNotEmpty() || langues.isNotEmpty() || sources.isNotEmpty() || sansAdulte
    }

    /** Espaces intégrés proposés (désactivables, jamais imposés). */
    val INTEGRES: List<Espace> = listOf(
        Espace("integre:tout", "Tout", integre = true, ordre = 0),
        Espace("integre:anime", "Anime", types = setOf(TypeContenu.ANIME), integre = true, ordre = 1),
        Espace("integre:films", "Films", types = setOf(TypeContenu.FILM), integre = true, ordre = 2),
        Espace("integre:series", "Séries", types = setOf(TypeContenu.SERIE), integre = true, ordre = 3),
    )

    /** Un élément de catalogue réduit à ce que le filtre demande. */
    data class Element(
        val id: String,
        val type: TypeContenu,
        val langue: String? = null,
        val sourceId: String? = null,
        val adulte: Boolean = false,
    )

    /** L'espace accepte-t-il cet élément ? */
    fun accepte(espace: Espace, element: Element): Boolean {
        if (!espace.actif) return false
        if (espace.sansAdulte && element.adulte) return false
        if (espace.types.isNotEmpty() && element.type !in espace.types) return false
        if (espace.langues.isNotEmpty()) {
            val langue = element.langue?.lowercase() ?: return false
            if (langue !in espace.langues.map { it.lowercase() }) return false
        }
        if (espace.sources.isNotEmpty() && element.sourceId !in espace.sources) return false
        return true
    }

    /**
     * Sources visibles dans l'espace, parmi [toutes]: `null` si l'espace ne
     * filtre pas les sources (tout afficher, comme chez la référence), sinon le
     * sous-ensemble accepté — possiblement vide, ce que l'UI doit expliquer
     * plutôt qu'afficher un écran blanc.
     */
    fun sourcesVisibles(espace: Espace, toutes: List<Element>): Set<String>? {
        if (!espace.filtreQuelqueChose) return null
        return toutes.filter { accepte(espace, it) }.mapNotNull { it.sourceId }.toSet()
    }

    /** Premier espace actif acceptant ce type (routage d'un lien profond). */
    fun espacePour(espaces: List<Espace>, type: TypeContenu): Espace? =
        espaces.filter { it.actif }.sortedBy { it.ordre }
            .firstOrNull { it.types.isEmpty() || type in it.types }

    /** Validation d'un espace personnalisé, messages affichables. */
    fun problemes(espace: Espace, existants: Collection<Espace>): List<String> {
        val out = mutableListOf<String>()
        if (espace.titre.isBlank()) out += "Le nom de l'espace est vide."
        if (existants.any { it.id != espace.id && it.titre.equals(espace.titre.trim(), ignoreCase = true) }) {
            out += "Un espace porte déjà ce nom."
        }
        if (!espace.integre && !espace.filtreQuelqueChose) {
            out += "Cet espace ne filtre rien : choisissez un type, une langue ou une source."
        }
        return out
    }

    /**
     * Session par espace : dernier écran de chaque espace, restauré au
     * retour dans l'espace (idée `SpaceSessionSnapshot` de la référence).
     * Sérialisation simple `espaceId=ecran` par ligne.
     */
    fun encoderSessions(sessions: Map<String, String>): String =
        sessions.entries.sortedBy { it.key }
            .joinToString("\n") { "${it.key}=${it.value.replace("\n", " ")}" }

    fun decoderSessions(brut: String?): Map<String, String> =
        brut.orEmpty().lineSequence().mapNotNull { ligne ->
            val i = ligne.indexOf('=')
            if (i <= 0) null else ligne.substring(0, i) to ligne.substring(i + 1)
        }.toMap()
}
