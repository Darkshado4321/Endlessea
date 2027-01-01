package dev.endlesssea.app.ui.home

import dev.endlesssea.extensions.api.model.MediaType

/**
 * §accueil — nature d'une rangée : animé, film, série, musique…
 *
 * ## Le problème
 *
 * L'accueil empilait les rangées dans l'ordre où les extensions
 * répondaient. Une extension d'animés, une de films et une de musique
 * donnaient une pile indifférenciée où « Tendances » apparaissait trois
 * fois sans qu'on sache de quoi.
 *
 * ## Pourquoi ce n'est pas une liste de sections codées en dur
 *
 * La tentation serait d'écrire en dur « Animés », « Films », « Musique » et
 * d'y ranger les extensions connues. Ce serait faux dès la quatrième
 * extension : le catalogue est ouvert, n'importe qui peut en publier une
 * qui sert des documentaires ou du sport en direct. Une liste figée
 * les rangerait toutes dans « Autre », et il faudrait modifier
 * l'application pour chaque nouveau genre.
 *
 * La nature est donc **déduite de ce que l'extension renvoie réellement**:
 * d'abord le `MediaType` majoritaire des éléments de la rangée, qui est une
 * donnée et non une supposition ; en second recours seulement, le libellé,
 * pour les natures que l'énumération ne sait pas encore exprimer.
 *
 * Une extension qui se met à servir de la musique obtient sa section sans
 * qu'une ligne de code change.
 */
enum class HomeSectionKind(val id: String, val label: String, val order: Int) {
    ANIME("anime", "Animés", 0),
    SERIES("series", "Séries", 1),
    MOVIE("movie", "Films", 2),
    MUSIC("music", "Musique", 3),
    DOCUMENTARY("documentary", "Documentaires", 4),
    LIVE("live", "Direct", 5),
    OTHER("other", "Autres", 6);

    companion object {
        /**
         * Id inconnu ou retiré (ex. l'ancienne catégorie de lecture,
         * hors périmètre anime/films/séries) : retombe sur [OTHER] au
         * lieu de planter, pour les préférences déjà enregistrées.
         */
        fun of(id: String?): HomeSectionKind =
            entries.firstOrNull { it.id == id } ?: OTHER

        /**
         * Natures reconnaissables au libellé seul, quand le `MediaType` ne
         * sait pas les dire. L'ordre compte : la première correspondance
         * gagne, donc les termes les plus précis d'abord.
         *
         * Les accents sont absents des motifs à dessein — la comparaison se
         * fait sur un texte déjà dépouillé, car les catalogues écrivent
         * aussi bien « Séries » que « Series ».
         */
        private val LABEL_HINTS: List<Pair<HomeSectionKind, List<String>>> = listOf(
            MUSIC to listOf("musique", "music", "album", "chanson", "song", "audio", "ost", "soundtrack", "concert", "clip", "mp3"),
            DOCUMENTARY to listOf("documentaire", "documentary", "docu", "reportage"),
            LIVE to listOf("direct", "live", "chaine", "channel", "tv", "iptv", "stream", "sport", "match"),
            ANIME to listOf("anime", "animes", "animation", "ova", "ona"),
            MOVIE to listOf("film", "movie", "cinema", "long metrage"),
            SERIES to listOf("serie", "series", "show", "drama", "episode", "saison", "season"),
        )

        /**
         * Normalise un libellé avant comparaison.
         *
         * Deux traitements, chacun pour un piège rencontré :
         *
         *  - les accents disparaissent, car les catalogues écrivent aussi
         *    bien « Séries » que « Series » ;
         *  - une majuscule qui suit une minuscule devient une frontière de
         *    mot, car les extensions s'appellent « AnimeWorld » ou
         *    « MovieHub ». Sans cela, la recherche par mot entier — qui est
         *    nécessaire par ailleurs — ne trouverait jamais « anime » dans
         *    « AnimeWorld ».
         */
        internal fun fold(text: String): String {
            val spaced = StringBuilder(text.length + 8)
            for ((i, c) in text.withIndex()) {
                if (i > 0 && c.isUpperCase() && text[i - 1].isLowerCase()) spaced.append(' ')
                spaced.append(c)
            }
            val sb = StringBuilder(spaced.length)
            for (c in spaced.toString().lowercase()) {
                sb.append(
                    when (c) {
                        'à', 'â', 'ä', 'á', 'ã', 'å' -> 'a'
                        'é', 'è', 'ê', 'ë' -> 'e'
                        'î', 'ï', 'í', 'ì' -> 'i'
                        'ô', 'ö', 'ó', 'ò', 'õ' -> 'o'
                        'û', 'ü', 'ú', 'ù' -> 'u'
                        'ç' -> 'c'
                        'ñ' -> 'n'
                        else -> c
                    },
                )
            }
            return sb.toString()
        }

        /**
         * Déduit la nature d'une rangée.
         *
         * @param types `MediaType` des éléments effectivement renvoyés.
         * @param categoryLabel titre de la catégorie annoncé par l'extension.
         * @param sourceName nom de l'extension, utilisé en dernier recours.
         */
        fun classify(
            types: List<MediaType>,
            categoryLabel: String = "",
            sourceName: String = "",
        ): HomeSectionKind {
            // 1. Le libellé de la catégorie d'abord pour les natures que
            //    l'énumération ne couvre pas. Un catalogue de musique ne
            //    peut rien renvoyer d'autre que OTHER : si on tranchait sur
            //    le type en premier, toute la musique finirait dans
            //    « Autres », et c'est précisément ce qu'il faut éviter.
            labelKind(categoryLabel)?.let { if (it.beyondMediaType) return it }

            // 2. Le type majoritaire : c'est une donnée, pas une devinette.
            val decided = dominantKind(types)
            if (decided != null) return decided

            // 3. Reste le libellé pour les natures que le type sait dire,
            //    puis le nom de l'extension.
            labelKind(categoryLabel)?.let { return it }
            labelKind(sourceName)?.let { return it }
            return OTHER
        }

        /** Natures qu'aucun `MediaType` ne peut exprimer aujourd'hui. */
        private val HomeSectionKind.beyondMediaType: Boolean
            get() = this == MUSIC || this == LIVE || this == DOCUMENTARY

        private fun labelKind(text: String): HomeSectionKind? {
            if (text.isBlank()) return null
            val folded = fold(text)
            for ((kind, words) in LABEL_HINTS) {
                if (words.any { word -> containsWord(folded, word) }) return kind
            }
            return null
        }

        /**
         * Cherche un mot entier, au singulier ou au pluriel.
         *
         * Le mot entier est indispensable : sans cela « tv » déclencherait
         * sur « tvshow », et « live » sur
         * « delivered ». Une correspondance sur sous-chaîne classe de
         * travers, et en silence.
         *
         * Le pluriel l'est tout autant : les catalogues annoncent
         * « Albums populaires » et « Documentaires », jamais le singulier.
         * Exiger la forme exacte ferait retomber ces rangées dans
         * « Autres » — le défaut même que ce classement doit corriger.
         */
        private fun containsWord(haystack: String, word: String): Boolean {
            var from = 0
            while (true) {
                val i = haystack.indexOf(word, from)
                if (i < 0) return false
                val before = if (i == 0) ' ' else haystack[i - 1]
                var end = i + word.length
                // Un « s » final est accepté comme faisant partie du mot.
                if (end < haystack.length && haystack[end] == 's') end++
                val after = if (end >= haystack.length) ' ' else haystack[end]
                if (!before.isLetterOrDigit() && !after.isLetterOrDigit()) return true
                from = i + 1
            }
        }

        /**
         * Nature majoritaire des éléments.
         *
         * `OTHER` est ignoré dans le décompte : beaucoup d'extensions ne
         * renseignent pas le type et laissent la valeur par défaut. Le
         * compter reviendrait à laisser l'absence d'information l'emporter
         * sur l'information.
         */
        private fun dominantKind(types: List<MediaType>): HomeSectionKind? {
            val counts = mutableMapOf<HomeSectionKind, Int>()
            for (t in types) {
                val k = when (t) {
                    MediaType.ANIME, MediaType.OVA, MediaType.ONA -> ANIME
                    MediaType.MOVIE -> MOVIE
                    MediaType.SERIES -> SERIES
                    MediaType.SPECIAL, MediaType.OTHER -> null
                }
                if (k != null) counts[k] = (counts[k] ?: 0) + 1
            }
            val total = counts.values.sum()
            if (total == 0) return null
            val best = counts.maxByOrNull { it.value } ?: return null
            // Une majorité franche est exigée. Un catalogue mêlant films et
            // séries à parts égales n'est ni l'un ni l'autre : le ranger
            // d'office du côté du vainqueur à une voix près tromperait.
            return if (best.value * 2 > total) best.key else null
        }
    }
}
