package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `data/model/controls/TapZones.kt` — grille tactile 3×3, bandes latérales
 * et horizontales réglables 0,15–0,45 de l'écran, préréglages prêts à
 * l'emploi ; lecteur/lecteur vidéo grand écran : contrôles en une rangée,
 * menus en coin qui ne couvrent jamais l'image) — **zones tactiles du
 * lecteur et rangée grand écran**.
 *
 * Transposé au lecteur vidéo : grille 3×3 d'actions configurables
 * (reculer/avancer, luminosité, volume, contrôles…), préréglages, et
 * décision « une rangée » pour tablette/TV/paysage large. Pur : l'appelant
 * branche les gestes et les actions existantes du lecteur.
 */
object ZonesTactiles {

    /** Actions assignables à une zone. */
    enum class Action {
        AUCUNE, CONTROLES, RECULER, AVANCER, LECTURE_PAUSE,
        LUMINOSITE, VOLUME, EPISODE_SUIVANT, EPISODE_PRECEDENT, PLEIN_ECRAN,
    }

    /** Position dans la grille 3×3 (ligne 0 = haut, colonne 0 = gauche). */
    data class Zone(val ligne: Int, val colonne: Int)

    /**
     * Géométrie : largeur des bandes latérales et hauteur des bandes
     * haut/bas, en fractions d'écran bornées 0,15–0,45.
     */
    data class Geometrie(val bandeX: Float = 0.3f, val bandeY: Float = 0.3f) {
        fun bornee(): Geometrie = Geometrie(
            bandeX.coerceIn(0.15f, 0.45f),
            bandeY.coerceIn(0.15f, 0.45f),
        )
    }

    /** Zone touchée pour un point en fractions d'écran (0..1, origine haut-gauche). */
    fun zonePour(x: Float, y: Float, geometrie: Geometrie = Geometrie()): Zone {
        val g = geometrie.bornee()
        val colonne = when {
            x < g.bandeX -> 0
            x > 1f - g.bandeX -> 2
            else -> 1
        }
        val ligne = when {
            y < g.bandeY -> 0
            y > 1f - g.bandeY -> 2
            else -> 1
        }
        return Zone(ligne, colonne)
    }

    /** Préréglages de grille, un toucher pour un arrangement sain. */
    enum class Prereglage(val libelle: String) {
        STANDARD("Standard"),
        BORDS("Bords seulement"),
        MINIMAL("Minimal"),
    }

    /** Grille d'actions d'un préréglage (9 zones, ligne par ligne). */
    fun grille(prereglage: Prereglage): Map<Zone, Action> = when (prereglage) {
        Prereglage.STANDARD -> mapOf(
            Zone(0, 0) to Action.LUMINOSITE, Zone(0, 1) to Action.CONTROLES, Zone(0, 2) to Action.VOLUME,
            Zone(1, 0) to Action.RECULER, Zone(1, 1) to Action.LECTURE_PAUSE, Zone(1, 2) to Action.AVANCER,
            Zone(2, 0) to Action.EPISODE_PRECEDENT, Zone(2, 1) to Action.CONTROLES, Zone(2, 2) to Action.EPISODE_SUIVANT,
        )
        Prereglage.BORDS -> mapOf(
            Zone(0, 0) to Action.RECULER, Zone(0, 1) to Action.AUCUNE, Zone(0, 2) to Action.AVANCER,
            Zone(1, 0) to Action.RECULER, Zone(1, 1) to Action.CONTROLES, Zone(1, 2) to Action.AVANCER,
            Zone(2, 0) to Action.RECULER, Zone(2, 1) to Action.AUCUNE, Zone(2, 2) to Action.AVANCER,
        )
        Prereglage.MINIMAL -> mapOf(
            Zone(1, 1) to Action.CONTROLES,
        )
    }

    /** Action pour un toucher, selon grille + géométrie choisies. */
    fun actionPour(
        x: Float,
        y: Float,
        grille: Map<Zone, Action>,
        geometrie: Geometrie = Geometrie(),
    ): Action = grille[zonePour(x, y, geometrie)] ?: Action.AUCUNE

    // --- Grand écran : contrôles en une rangée ------------------------------

    /**
     * Sur écran large (tablette, TV, paysage), les contrôles tiennent en une
     * rangée et les menus s'ouvrent en coin sans couvrir l'image.
     * [largeurDp] largeur disponible ; seuil 840 dp (classe « expanded »).
     */
    fun uneRangee(largeurDp: Int, paysage: Boolean): Boolean =
        largeurDp >= 840 || (paysage && largeurDp >= 720)

    /** Coin d'ouverture des menus selon la rangée : bas-droite en une rangée. */
    enum class CoinMenu { BAS_CENTRE, BAS_DROITE }

    fun coinMenu(largeurDp: Int, paysage: Boolean): CoinMenu =
        if (uneRangee(largeurDp, paysage)) CoinMenu.BAS_DROITE else CoinMenu.BAS_CENTRE

    /**
     * Ordre de focus télécommande (D-pad) le long de la rangée unique :
     * lecture au centre, navigation symétrique, menus à droite.
     * L'appelant mappe ces identifiants sur ses boutons existants.
     */
    val ORDRE_FOCUS_TV: List<String> = listOf(
        "episode_precedent", "reculer", "lecture_pause", "avancer",
        "episode_suivant", "sous_titres", "audio", "qualite", "parametres",
    )

    /** Voisin de focus à gauche/droite, borné (pas de boucle surprise). */
    fun voisinFocus(actuel: String, delta: Int): String {
        val index = ORDRE_FOCUS_TV.indexOf(actuel)
        if (index < 0) return ORDRE_FOCUS_TV.first()
        return ORDRE_FOCUS_TV[(index + delta).coerceIn(0, ORDRE_FOCUS_TV.lastIndex)]
    }
}
