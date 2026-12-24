package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu : `common/modules/sections.js`,
 * `common/modules/util.js` — `customSections`, `common/routes/settings/
 * components/HomeSections.svelte`) — **sections d'accueil construites par
 * l'utilisateur**.
 *
 * Chez la référence, une section personnalisée est un tuple
 * `[titre, genres, tags, genres exclus, tags exclus]` (défauts livrés :
 * « Romance », « Isekai Comedy »), réordonnable avec les sections intégrées,
 * chacune avec son tri et ses formats. EndlessSea a des rangées par nature
 * (`ui/home/HomeSectionKind`) et des préférences de sections, mais pas de
 * section définie par une requête de genres/tags de l'utilisateur.
 *
 * Transposition : définition pure + appariement local sur les métadonnées
 * déjà connues (genres/tags des candidats), sérialisation compacte en une
 * ligne pour les préférences existantes, validation (titre, doublons,
 * contradictions genre inclus/exclu). Aucun contenu par défaut n'est imposé :
 * la liste de départ est vide, l'utilisateur crée ses sections. Aucun code
 * copié, seule la forme de la donnée est reprise.
 */
object SectionsPersonnalisees {

    /** Tris proposés pour une section (miroir des tris usuels des catalogues). */
    enum class Tri { TENDANCE, POPULARITE, NOTE, RECENT, ALPHABETIQUE }

    /**
     * Une section d'accueil définie par l'utilisateur.
     * Les listes sont normalisées à la construction via [normaliser].
     */
    data class Section(
        val titre: String,
        val genres: List<String> = emptyList(),
        val tags: List<String> = emptyList(),
        val genresExclus: List<String> = emptyList(),
        val tagsExclus: List<String> = emptyList(),
        /** Requête libre optionnelle (titre contient, insensible à la casse). */
        val requete: String = "",
        val tri: Tri = Tri.TENDANCE,
        val active: Boolean = true,
    )

    /** Un candidat réduit à ses métadonnées d'appariement. */
    data class Candidat(
        val id: String,
        val titre: String,
        val genres: List<String> = emptyList(),
        val tags: List<String> = emptyList(),
        val note: Double? = null,
        val popularite: Int = 0,
        val horodatageMs: Long = 0,
    )

    private fun norm(s: String): String = s.trim().lowercase()

    /** Nettoie une section : trim, minuscules de comparaison, dédoublonnage. */
    fun normaliser(section: Section): Section = section.copy(
        titre = section.titre.trim(),
        genres = section.genres.map(::norm).filter { it.isNotEmpty() }.distinct(),
        tags = section.tags.map(::norm).filter { it.isNotEmpty() }.distinct(),
        genresExclus = section.genresExclus.map(::norm).filter { it.isNotEmpty() }.distinct(),
        tagsExclus = section.tagsExclus.map(::norm).filter { it.isNotEmpty() }.distinct(),
        requete = section.requete.trim(),
    )

    /** Problèmes d'une section, en français affichable ; vide = valide. */
    fun problemes(sectionBrute: Section, titresExistants: Collection<String> = emptyList()): List<String> {
        val s = normaliser(sectionBrute)
        val out = mutableListOf<String>()
        if (s.titre.isEmpty()) out += "Le titre est vide."
        if (s.titre.length > 60) out += "Le titre est trop long (60 caractères max)."
        if (titresExistants.any { norm(it) == norm(s.titre) }) out += "Une section porte déjà ce titre."
        if (s.genres.isEmpty() && s.tags.isEmpty() && s.requete.isEmpty()) {
            out += "Choisissez au moins un genre, un tag ou une recherche."
        }
        val contradiction = s.genres.intersect(s.genresExclus.toSet()) +
            s.tags.intersect(s.tagsExclus.toSet())
        if (contradiction.isNotEmpty()) {
            out += "Inclus et exclu à la fois : ${contradiction.sorted().joinToString(", ")}."
        }
        return out
    }

    /**
     * Le candidat entre-t-il dans la section ?
     * Genres/tags inclus : **tous** requis (c'est ce qui rend « Isekai
     * Comedy » précis) ; exclus : aucun toléré ; requête : sous-chaîne du titre.
     */
    fun correspond(sectionBrute: Section, candidat: Candidat): Boolean {
        val s = normaliser(sectionBrute)
        if (!s.active) return false
        val genres = candidat.genres.map(::norm).toSet()
        val tags = candidat.tags.map(::norm).toSet()
        if (!genres.containsAll(s.genres)) return false
        if (!tags.containsAll(s.tags)) return false
        if (genres.any { it in s.genresExclus }) return false
        if (tags.any { it in s.tagsExclus }) return false
        if (s.requete.isNotEmpty() && !candidat.titre.contains(s.requete, ignoreCase = true)) return false
        return true
    }

    /** Filtre + trie les candidats d'une section, plafonnés à [max]. */
    fun remplir(section: Section, candidats: List<Candidat>, max: Int = 30): List<Candidat> {
        val retenus = candidats.filter { correspond(section, it) }.distinctBy { it.id }
        val tries = when (section.tri) {
            Tri.TENDANCE, Tri.POPULARITE -> retenus.sortedByDescending { it.popularite }
            Tri.NOTE -> retenus.sortedWith(compareByDescending<Candidat> { it.note ?: -1.0 }.thenByDescending { it.popularite })
            Tri.RECENT -> retenus.sortedByDescending { it.horodatageMs }
            Tri.ALPHABETIQUE -> retenus.sortedBy { it.titre.lowercase() }
        }
        return tries.take(max.coerceAtLeast(0))
    }

    // --- Sérialisation une ligne (préférences) -----------------------------
    // Format : titre|genres|tags|genresExclus|tagsExclus|requete|tri|active
    // listes jointes par ','; '|' et ',' sont échappés en %7C / %2C, '%' en %25.

    private fun echapper(s: String): String =
        s.replace("%", "%25").replace("|", "%7C").replace(",", "%2C").replace("\n", "%0A")

    private fun desechapper(s: String): String =
        s.replace("%0A", "\n").replace("%2C", ",").replace("%7C", "|").replace("%25", "%")

    fun encoder(sectionBrute: Section): String {
        val s = normaliser(sectionBrute)
        fun liste(l: List<String>) = l.joinToString(",") { echapper(it) }
        return listOf(
            echapper(s.titre), liste(s.genres), liste(s.tags),
            liste(s.genresExclus), liste(s.tagsExclus), echapper(s.requete),
            s.tri.name, if (s.active) "1" else "0",
        ).joinToString("|")
    }

    /** Décode une ligne ; `null` si illisible (préférence ancienne/corrompue). */
    fun decoder(ligne: String): Section? {
        val champs = ligne.split("|")
        if (champs.size != 8) return null
        fun liste(brut: String): List<String> =
            if (brut.isEmpty()) emptyList() else brut.split(",").map { desechapper(it) }
        val tri = Tri.entries.firstOrNull { it.name == champs[6] } ?: return null
        val section = Section(
            titre = desechapper(champs[0]),
            genres = liste(champs[1]),
            tags = liste(champs[2]),
            genresExclus = liste(champs[3]),
            tagsExclus = liste(champs[4]),
            requete = desechapper(champs[5]),
            tri = tri,
            active = champs[7] != "0",
        )
        return normaliser(section).takeIf { it.titre.isNotEmpty() }
    }

    fun encoderToutes(sections: List<Section>): String =
        sections.joinToString("\n") { encoder(it) }

    /** Décode toutes les lignes valides, ignore les autres sans planter. */
    fun decoderToutes(brut: String?): List<Section> =
        brut.orEmpty().lineSequence().mapNotNull { decoder(it.trim()) }
            .distinctBy { norm(it.titre) }.toList()

    /**
     * Réordonne : déplace la section [titre] de [delta] positions (±1 pour
     * les flèches haut/bas des réglages), borné aux extrémités.
     */
    fun deplacer(sections: List<Section>, titre: String, delta: Int): List<Section> {
        val index = sections.indexOfFirst { norm(it.titre) == norm(titre) }
        if (index < 0 || delta == 0) return sections
        val cible = (index + delta).coerceIn(0, sections.lastIndex)
        if (cible == index) return sections
        val copie = sections.toMutableList()
        copie.add(cible, copie.removeAt(index))
        return copie
    }
}
