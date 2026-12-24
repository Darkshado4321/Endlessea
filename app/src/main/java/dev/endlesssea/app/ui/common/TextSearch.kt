package dev.endlesssea.app.ui.common

import java.text.Normalizer

/**
 * §chantier-K (idée de référence : filtrage local de bibliothèque/historique,
 * `library_view_provider.dart` / `continue_history_screen.dart`) —
 * recherche locale tolérante, en logique pure.
 *
 * Avant : `title.contains(query, ignoreCase = true)` seulement. Un titre
 * accentué (« L'Attaque des Titans », « Pokémon ») restait introuvable
 * sans taper l'accent exact, et une requête à plusieurs mots devait
 * apparaître telle quelle, dans l'ordre, dans le seul titre.
 *
 * Ici : accents et casse ignorés, ponctuation traitée comme séparateur,
 * chaque mot de la requête doit apparaître dans l'un des champs fournis
 * (titre, sous-titre, genres, source, année…), dans n'importe quel ordre.
 * Aucune donnée nouvelle n'est cherchée : seuls les champs déjà affichés
 * ou déjà connus localement sont interrogés, rien ne part sur le réseau.
 */
object TextSearch {

    /** Forme comparable : minuscules, sans accents, mots séparés par une espace. */
    fun fold(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val expanded = raw
            .replace("œ", "oe").replace("Œ", "oe")
            .replace("æ", "ae").replace("Æ", "ae")
            .replace("ß", "ss")
        val decomposed = Normalizer.normalize(expanded, Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        var lastWasSpace = true
        for (ch in decomposed) {
            when {
                Character.getType(ch) == Character.NON_SPACING_MARK.toInt() -> Unit
                ch.isLetterOrDigit() -> {
                    sb.append(ch.lowercaseChar())
                    lastWasSpace = false
                }
                else -> if (!lastWasSpace) {
                    sb.append(' ')
                    lastWasSpace = true
                }
            }
        }
        return sb.toString().trim()
    }

    fun tokens(query: String?): List<String> =
        fold(query).split(' ').filter { it.isNotEmpty() }

    /**
     * Vrai si chaque mot de [query] apparaît dans au moins un des [fields].
     * Requête vide = tout correspond (comportement historique conservé).
     * Une requête en un seul mot collé (« onepiece ») correspond aussi au
     * titre en plusieurs mots (« One Piece »), et inversement.
     */
    fun matches(query: String?, vararg fields: String?): Boolean {
        val wanted = tokens(query)
        if (wanted.isEmpty()) return true
        val haystacks = fields.map { fold(it) }.filter { it.isNotEmpty() }
        if (haystacks.isEmpty()) return false
        val joined = haystacks.joinToString(" ")
        if (wanted.all { it in joined }) return true
        val compactQuery = wanted.joinToString("")
        val compactHaystack = joined.replace(" ", "")
        return compactQuery.length >= 3 && compactQuery in compactHaystack
    }
}
