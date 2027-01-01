package dev.endlesssea.app.refplus

import java.text.Normalizer

/**
 * §chantier F (référence la référence, code lu :
 * `lib/features/search/presentation/search_provider.dart` — recherche
 * agrégée toutes sources, sémaphore dimensionné selon l'appareil, sources
 * « direct/IPTV » reléguées en fin de file, relance des sources après
 * résolution d'un contrôle bot ; `lib/features/search/domain/
 * search_fold.dart` — pliage multilingue des titres et requêtes) —
 * **recherche universelle sectionnée**.
 *
 * Adapté aux extensions **natives** EndlessSea uniquement (aucun format
 * étranger) : plan de lancement (concurrence, ordre), pliage de texte pour
 * comparer titres et requête à égalité, sections par source, dédoublonnage
 * inter-sources du même titre, et ensemble à relancer quand un contrôle
 * bot vient d'être résolu. Pur : l'appelant exécute les recherches.
 */
object RechercheUniverselle {

    // §optimisation-vitesse : Regex pré-compilés une fois. [plier] est
    // appelé fréquemment pour la normalisation de recherche.
    private val reWhitespace = Regex("""\s+""")

    /**
     * Plie un texte pour la comparaison de recherche : minuscules, accents
     * retirés, apostrophes/tirets unifiés, chiffres pleine largeur ramenés,
     * caractères invisibles supprimés, ß→ss, œ→oe, æ→ae. Le même pliage
     * s'applique au titre et à la requête, donc « Grey's », « GREYS » et
     * « grey’s » se rencontrent.
     */
    fun plier(texte: String): String {
        val minuscules = texte.lowercase()
            .replace("ß", "ss").replace("œ", "oe").replace("æ", "ae")
            .replace("ø", "o").replace("đ", "d").replace("ł", "l").replace("ı", "i")
        val decompose = Normalizer.normalize(minuscules, Normalizer.Form.NFD)
        val sb = StringBuilder()
        for (c in decompose) {
            when {
                Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> Unit
                c in '０'..'９' -> sb.append('0' + (c - '０'))
                c in 'ａ'..'ｚ' -> sb.append('a' + (c - 'ａ'))
                c == '’' || c == '‘' || c == '`' || c == '´' -> sb.append('\'')
                c == '‐' || c == '‑' || c == '–' || c == '—' -> sb.append('-')
                c == '·' || c == '・' -> sb.append(' ')
                c == '​' || c == '‌' || c == '‍' || c == '­' || c == '﻿' -> Unit
                else -> sb.append(c)
            }
        }
        return sb.toString().replace(reWhitespace, " ").trim()
    }

    /** Score de pertinence simple d'un titre pour une requête pliée. */
    fun pertinence(titre: String, requetePliee: String): Int {
        if (requetePliee.isEmpty()) return 0
        val t = plier(titre)
        return when {
            t == requetePliee -> 100
            t.startsWith(requetePliee) -> 80
            t.split(' ').any { it.startsWith(requetePliee) } -> 60
            requetePliee in t -> 40
            requetePliee.split(' ').all { mot -> mot.isNotEmpty() && mot in t } -> 25
            else -> 0
        }
    }

    /** Une source native candidate à la recherche agrégée. */
    data class SourceRecherche(
        val id: String,
        val nom: String,
        /** Source « direct/IPTV » : lourde, reléguée en fin de file. */
        val direct: Boolean = false,
        /** Échecs récents : les sources en forme partent d'abord. */
        val echecsRecents: Int = 0,
        /** Hôte soumis à un contrôle bot non résolu : part en dernier. */
        val controleBotEnAttente: Boolean = false,
    )

    /**
     * Concurrence de recherche selon l'appareil : mobile borné (les WebView
     * de contrôle bot coûtent cher), desktop plus large.
     */
    fun concurrence(coeurs: Int, mobile: Boolean): Int =
        if (mobile) coeurs.coerceIn(4, 8) else 32

    /** Ordre de lancement : en forme d'abord, direct et bot-en-attente à la fin. */
    fun ordreLancement(sources: List<SourceRecherche>): List<SourceRecherche> =
        sources.sortedWith(
            compareBy<SourceRecherche> { it.direct }
                .thenBy { it.controleBotEnAttente }
                .thenBy { it.echecsRecents }
                .thenBy { it.nom.lowercase() },
        )

    /** Un résultat, avec sa source d'origine. */
    data class Resultat(
        val id: String,
        val titre: String,
        val sourceId: String,
        val annee: Int? = null,
    )

    /** Une section de résultats par source, triée par pertinence. */
    data class Section(val sourceId: String, val resultats: List<Resultat>)

    /**
     * Regroupe en sections par source (ordre de lancement), chaque section
     * triée par pertinence puis titre, plafonnée. Les résultats sans aucune
     * pertinence pour la requête sont écartés (bruit des sources).
     */
    fun sectionner(
        resultats: List<Resultat>,
        ordreSources: List<String>,
        requete: String,
        maxParSection: Int = 20,
    ): List<Section> {
        val requetePliee = plier(requete)
        val parSource = resultats
            .map { it to pertinence(it.titre, requetePliee) }
            .filter { it.second > 0 }
            .groupBy { it.first.sourceId }
        return ordreSources.mapNotNull { sourceId ->
            val items = parSource[sourceId] ?: return@mapNotNull null
            Section(
                sourceId,
                items.sortedWith(
                    compareByDescending<Pair<Resultat, Int>> { it.second }
                        .thenBy { plier(it.first.titre) },
                ).take(maxParSection.coerceAtLeast(0)).map { it.first },
            )
        }
    }

    /**
     * Même titre proposé par plusieurs sources : clé de dédoublonnage
     * (titre plié + année). L'UI peut fusionner en une carte multi-sources
     * au lieu de répéter l'affiche.
     */
    fun cleDoublon(resultat: Resultat): String =
        plier(resultat.titre) + "|" + (resultat.annee?.toString() ?: "?")

    fun groupesDoublons(resultats: List<Resultat>): Map<String, List<Resultat>> =
        resultats.groupBy { cleDoublon(it) }.filterValues { it.size > 1 }

    /**
     * Sources à relancer quand le contrôle bot d'un hôte vient d'être
     * résolu : celles qui avaient échoué/vide à cause de cet hôte, et
     * elles seules (pas de re-recherche globale).
     */
    fun aRelancerApresControle(
        echecsParSource: Map<String, String>, // sourceId -> hôte en cause
        hoteResolu: String,
    ): List<String> =
        echecsParSource.filterValues { it.equals(hoteResolu, ignoreCase = true) }.keys.sorted()
}
