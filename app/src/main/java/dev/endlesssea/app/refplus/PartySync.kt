package dev.endlesssea.app.refplus

import kotlin.math.abs

/**
 * §chantier F (référence la référence, code lu :
 * `shared/src/commonMain/kotlin/Party.kt` — code de salle de 6 caractères
 * sans ambiguïté, lien d'invitation, réactions/phrases rapides, chat borné ;
 * la salle dit quoi jouer et où on en est, chaque appareil joue depuis sa
 * propre source et suit) — **visionnage synchronisé, logique pure**.
 *
 * Aucun serveur n'est imposé ici (zéro télémétrie, aucun contenu par
 * défaut) : ce module ne contient que le format du code d'invitation et la
 * correction de dérive entre l'hôte et un invité, à brancher sur le
 * transport que le parent choisira (ou pas). Chaque participant lit depuis
 * ses propres extensions natives : rien n'est redistribué.
 */
object PartySync {

    // §optimisation-vitesse : Regex pré-compilés une fois (nettoyage de message).
    private val reWhitespace = Regex("""\s+""")

    /** Alphabet du code : ni I, O, 0, 1 (confusions à la dictée/saisie TV). */
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LONGUEUR_CODE = 6
    const val CHAT_MAX = 120

    /** Réactions rapides proposées (une touche, télécommande comprise). */
    val REACTIONS = listOf("❤️", "😂", "😮", "😢", "👏", "🔥", "👍", "👀")

    /** Phrases rapides, pour ne pas taper au clavier TV. */
    val PHRASES = listOf(
        "Haha", "Wow !", "Pause, s'il vous plaît", "Je reviens",
        "Me revoilà", "Excellent", "Nooon", "J'adore",
    )

    /**
     * Extrait un code de salle depuis ce que l'utilisateur colle : code nu,
     * code espacé/tireté, ou lien contenant `/party/CODE`, `#CODE`,
     * `?code=CODE`. `null` si rien de valide.
     */
    fun extraireCode(brut: String?): String? {
        var texte = brut?.trim().orEmpty()
        if (texte.isEmpty()) return null
        listOf("/party/", "#", "code=").forEach { marqueur ->
            val i = texte.lowercase().lastIndexOf(marqueur)
            if (i >= 0) texte = texte.substring(i + marqueur.length)
        }
        texte = texte.substringBefore('?').substringBefore('&').trimEnd('/')
        val code = texte.uppercase().filter { it != ' ' && it != '-' }
        return code.takeIf { it.length == LONGUEUR_CODE && it.all { c -> c in ALPHABET } }
    }

    /** Code affichable par groupes : `K7Q F2A`. */
    fun codeLisible(code: String): String =
        if (code.length == LONGUEUR_CODE) code.take(3) + " " + code.drop(3) else code

    /** Génère un code depuis une source d'aléa fournie (testable, sans état). */
    fun genererCode(alea: (Int) -> Int): String =
        (0 until LONGUEUR_CODE).map { ALPHABET[alea(ALPHABET.length).mod(ALPHABET.length)] }
            .joinToString("")

    /** Message de chat borné et nettoyé ; `null` si vide après nettoyage. */
    fun nettoyerMessage(brut: String): String? =
        brut.replace(reWhitespace, " ").trim().take(CHAT_MAX).takeIf { it.isNotEmpty() }

    // --- Correction de dérive ----------------------------------------------

    /** État de lecture de l'hôte, horodaté à l'émission. */
    data class EtatHote(
        val positionMs: Long,
        val enLecture: Boolean,
        val emisMs: Long,
        val vitesse: Double = 1.0,
    )

    /** Position attendue chez l'invité à [maintenantMs] (latence incluse). */
    fun positionAttendue(hote: EtatHote, maintenantMs: Long): Long {
        if (!hote.enLecture) return hote.positionMs
        val ecoule = (maintenantMs - hote.emisMs).coerceAtLeast(0)
        return hote.positionMs + (ecoule * hote.vitesse).toLong()
    }

    /** Correction à appliquer chez l'invité. */
    sealed interface Correction {
        /** Rien à faire : dérive inaudible. */
        data object Aucune : Correction
        /** Ajuster la vitesse temporairement (dérive douce, sans saut). */
        data class Vitesse(val facteur: Double) : Correction
        /** Sauter directement à la position de l'hôte (gros écart). */
        data class Saut(val positionMs: Long) : Correction
        /** Suivre pause/reprise de l'hôte. */
        data class Lecture(val enLecture: Boolean, val positionMs: Long) : Correction
    }

    const val DERIVE_TOLEREE_MS = 400L
    const val DERIVE_SAUT_MS = 3_000L

    /**
     * Décide de la correction : pause/reprise d'abord ; dérive < 400 ms
     * ignorée ; 400 ms–3 s corrigée en douceur par la vitesse (±10 % max,
     * proportionnel) ; au-delà, saut franc.
     */
    fun correction(
        hote: EtatHote,
        positionInviteMs: Long,
        inviteEnLecture: Boolean,
        maintenantMs: Long,
    ): Correction {
        val attendue = positionAttendue(hote, maintenantMs)
        if (hote.enLecture != inviteEnLecture) {
            return Correction.Lecture(hote.enLecture, attendue)
        }
        if (!hote.enLecture) {
            return if (abs(positionInviteMs - attendue) > DERIVE_TOLEREE_MS) {
                Correction.Saut(attendue)
            } else Correction.Aucune
        }
        val derive = attendue - positionInviteMs // >0 : invité en retard
        return when {
            abs(derive) <= DERIVE_TOLEREE_MS -> Correction.Aucune
            abs(derive) >= DERIVE_SAUT_MS -> Correction.Saut(attendue)
            else -> {
                val ajustement = (derive.toDouble() / DERIVE_SAUT_MS) * 0.10
                Correction.Vitesse((hote.vitesse + ajustement).coerceIn(0.85, 1.20))
            }
        }
    }
}
