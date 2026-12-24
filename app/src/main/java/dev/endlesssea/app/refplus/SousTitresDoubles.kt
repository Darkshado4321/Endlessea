package dev.endlesssea.app.refplus

/**
 * §chantier F (références la référence, code lu :
 * `shared/src/commonMain/kotlin/SecondSubtitles.kt` — second sous-titre
 * dessiné par l'app sous celui du lecteur, premier relevé pour lui laisser
 * la place, taille relative 0,85 ; `SubtitleTiming.kt`) — **double
 * sous-titrage**.
 *
 * Deux personnes regardent ensemble, chacune sa langue ; ou on apprend une
 * langue (original en haut, traduction en bas). EndlessSea cherche déjà des
 * sous-titres en ligne ; ce module pur décide de la **paire** (principal +
 * secondaire), de leur disposition verticale sans recouvrement, et de
 * l'alignement temporel simple (décalage constant + dérive linéaire
 * estimée depuis deux points de synchronisation manuelle).
 */
object SousTitresDoubles {

    /** Une piste de sous-titres candidate. */
    data class Piste(
        val id: String,
        val langue: String,
        val libelle: String = "",
        /** Fichier externe (dessinable par l'app) vs piste embarquée. */
        val externe: Boolean = true,
        val force: Boolean = false,
        val malentendant: Boolean = false,
    )

    /** Paire choisie : principal (lecteur) + secondaire (dessiné par l'app). */
    data class Paire(val principal: Piste?, val secondaire: Piste?)

    /**
     * Choisit la paire selon les langues préférées, dans l'ordre.
     * Le secondaire doit être un fichier externe (une piste embarquée n'est
     * lisible que par le lecteur) et d'une autre langue que le principal.
     * Les pistes forcées/malentendant sont évitées sauf si rien d'autre.
     */
    fun choisirPaire(
        pistes: List<Piste>,
        languesPreferees: List<String>,
        secondaireActive: Boolean,
    ): Paire {
        fun rang(piste: Piste): Int {
            val i = languesPreferees.indexOfFirst { it.equals(piste.langue, ignoreCase = true) }
            return if (i < 0) Int.MAX_VALUE else i
        }
        fun score(piste: Piste): Int =
            rang(piste) * 10 + (if (piste.force) 3 else 0) + (if (piste.malentendant) 2 else 0)
        val triees = pistes.sortedWith(compareBy<Piste> { score(it) }.thenBy { it.libelle.lowercase() })
        val principal = triees.firstOrNull { rang(it) != Int.MAX_VALUE } ?: triees.firstOrNull()
        if (!secondaireActive || principal == null) return Paire(principal, null)
        val secondaire = triees.firstOrNull {
            it.id != principal.id && it.externe &&
                !it.langue.equals(principal.langue, ignoreCase = true) &&
                rang(it) != Int.MAX_VALUE
        }
        return Paire(principal, secondaire)
    }

    /**
     * Disposition verticale en fractions de la hauteur d'écran (0 = bas).
     * Sans secondaire : principal à sa place habituelle. Avec : principal
     * relevé d'une hauteur de ligne, secondaire en dessous, taille relative
     * réduite pour ne pas voler l'image.
     */
    data class Disposition(
        val principalBasFraction: Float,
        val secondaireBasFraction: Float?,
        val tailleRelativeSecondaire: Float,
    )

    fun disposition(secondairePresent: Boolean, margeBasse: Float = 0.04f, hauteurLigne: Float = 0.055f): Disposition =
        if (!secondairePresent) Disposition(margeBasse, null, 1f)
        else Disposition(
            principalBasFraction = margeBasse + hauteurLigne,
            secondaireBasFraction = margeBasse,
            tailleRelativeSecondaire = 0.85f,
        )

    // --- Alignement temporel ----------------------------------------------

    /**
     * Correction temporelle d'un sous-titre : décalage constant + dérive
     * (pente) estimée depuis deux points de synchronisation manuelle
     * (« cette réplique tombe à tel instant »). Une pente aberrante
     * (hors 0,9–1,1) est refusée : mieux vaut un simple décalage.
     */
    data class Alignement(val decalageMs: Long, val pente: Double = 1.0) {
        fun corriger(instantMs: Long): Long =
            kotlin.math.round(instantMs * pente).toLong() + decalageMs
    }

    /**
     * Construit un alignement depuis 1 ou 2 points (instant sous-titre →
     * instant réel). Deux points trop proches (< 60 s) ne donnent pas de
     * pente fiable : décalage moyen seulement.
     */
    fun aligner(points: List<Pair<Long, Long>>): Alignement {
        if (points.isEmpty()) return Alignement(0)
        if (points.size == 1) {
            val (sousTitre, reel) = points.first()
            return Alignement(reel - sousTitre)
        }
        val (s1, r1) = points.first()
        val (s2, r2) = points.last()
        if (kotlin.math.abs(s2 - s1) < 60_000) {
            val moyen = points.sumOf { it.second - it.first } / points.size
            return Alignement(moyen)
        }
        val pente = (r2 - r1).toDouble() / (s2 - s1).toDouble()
        if (pente !in 0.9..1.1) {
            val moyen = points.sumOf { it.second - it.first } / points.size
            return Alignement(moyen)
        }
        val decalage = (r1 - s1 * pente).toLong()
        return Alignement(decalage, pente)
    }
}
