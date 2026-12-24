package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `shared/src/commonMain/kotlin/LookCode.kt` — un look en code court type
 * `K7QF-2A9M`, version en tête, somme de contrôle en queue, tout dans le
 * code, rien envoyé) — **code d'apparence transportable**.
 *
 * Complément de `inedit/InterfaceDna` (empreinte qui *identifie* un style
 * sans le transporter) et de l'export `.esui.json` (fichier complet) : ici
 * un code court dictable/copiable qui *transporte* les choix d'apparence
 * principaux et les restaure à l'import, avec contrôle d'intégrité pour
 * refuser un code tronqué plutôt qu'appliquer un look à moitié faux.
 * Seules des valeurs d'apparence énumérées entrent dans le code — jamais de
 * profil, d'historique ni de source, par construction (indices bornés).
 */
object CodeApparence {

    /** Alphabet sans caractères ambigus (pas de I, L, O, 0, 1). */
    private const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
    private const val VERSION = 1

    /**
     * Choix d'apparence transportés, chacun comme indice dans la liste
     * d'options du réglage correspondant (0 = défaut). Bornes larges mais
     * fixes : un indice hors borne est ramené à 0 à l'encodage et refusé
     * au décodage s'il dépasse le format.
     */
    data class Apparence(
        val theme: Int = 0,        // 0..7
        val palette: Int = 0,      // 0..31
        val accent: Int = 0,       // 0..31
        val fond: Int = 0,         // 0..7
        val navigation: Int = 0,   // 0..7
        val accueil: Int = 0,      // 0..7
        val cartes: Int = 0,       // 0..15
        val historique: Int = 0,   // 0..7
        val lecteur: Int = 0,      // 0..15
        val densite: Int = 0,      // 0..3
        val coins: Int = 0,        // 0..3
        val verre: Boolean = false,
        val animations: Boolean = true,
    )

    // Largeurs en bits, dans l'ordre des champs ci-dessus (hors booléens).
    private val LARGEURS = intArrayOf(3, 5, 5, 3, 3, 3, 4, 3, 4, 2, 2)
    private const val BITS_TOTAUX = 3 + 5 + 5 + 3 + 3 + 3 + 4 + 3 + 4 + 2 + 2 + 2 // +2 booléens = 39

    private fun champs(a: Apparence): IntArray = intArrayOf(
        a.theme, a.palette, a.accent, a.fond, a.navigation, a.accueil,
        a.cartes, a.historique, a.lecteur, a.densite, a.coins,
    )

    /** Encode en code `ES-XXXX-XXXX-X` (version + données + contrôle). */
    fun encoder(apparence: Apparence): String {
        var bits = 0L
        var position = 0
        val valeurs = champs(apparence)
        for (i in LARGEURS.indices) {
            val max = (1 shl LARGEURS[i]) - 1
            val v = valeurs[i].coerceIn(0, max).toLong()
            bits = bits or (v shl position)
            position += LARGEURS[i]
        }
        if (apparence.verre) bits = bits or (1L shl position)
        if (apparence.animations) bits = bits or (1L shl (position + 1))
        // Mélange léger pour éviter les codes presque tous identiques au défaut.
        val melange = bits xor 0x2B5E3C97L
        val corps = versBase32(melange, 8) // 8×5 = 40 bits ≥ 39
        val controle = ALPHABET[checksum(VERSION, corps) % ALPHABET.length]
        val version = ALPHABET[VERSION]
        return "ES-$version${corps.substring(0, 3)}-${corps.substring(3, 7)}-${corps.substring(7)}$controle"
    }

    /**
     * Décode un code (tolère minuscules, espaces, tirets absents, préfixe
     * `ES` absent). `null` si version inconnue ou contrôle incorrect :
     * on n'applique jamais un look douteux.
     */
    fun decoder(codeBrut: String): Apparence? {
        val nettoye = codeBrut.uppercase().filter { it in ALPHABET || it == 'E' || it == 'S' }
            .removePrefix("ES")
        // 1 version + 8 corps + 1 contrôle
        if (nettoye.length != 10) return null
        if (nettoye.any { it !in ALPHABET }) return null
        val version = ALPHABET.indexOf(nettoye[0])
        if (version != VERSION) return null
        val corps = nettoye.substring(1, 9)
        val controle = nettoye[9]
        if (ALPHABET[checksum(version, corps) % ALPHABET.length] != controle) return null
        val melange = depuisBase32(corps) ?: return null
        val bits = melange xor 0x2B5E3C97L
        if (bits ushr BITS_TOTAUX != 0L) return null
        var position = 0
        val valeurs = IntArray(LARGEURS.size)
        for (i in LARGEURS.indices) {
            val masque = (1L shl LARGEURS[i]) - 1
            valeurs[i] = ((bits ushr position) and masque).toInt()
            position += LARGEURS[i]
        }
        return Apparence(
            theme = valeurs[0], palette = valeurs[1], accent = valeurs[2],
            fond = valeurs[3], navigation = valeurs[4], accueil = valeurs[5],
            cartes = valeurs[6], historique = valeurs[7], lecteur = valeurs[8],
            densite = valeurs[9], coins = valeurs[10],
            verre = (bits ushr position) and 1L == 1L,
            animations = (bits ushr (position + 1)) and 1L == 1L,
        )
    }

    private fun checksum(version: Int, corps: String): Int {
        var somme = version * 31
        corps.forEachIndexed { i, c -> somme += (ALPHABET.indexOf(c) + 1) * (i + 3) }
        return somme
    }

    private fun versBase32(valeur: Long, longueur: Int): String {
        val sb = StringBuilder()
        var reste = valeur
        repeat(longueur) {
            sb.append(ALPHABET[(reste % 32).toInt()])
            reste /= 32
        }
        return sb.reverse().toString()
    }

    private fun depuisBase32(texte: String): Long? {
        var valeur = 0L
        for (c in texte) {
            val i = ALPHABET.indexOf(c)
            if (i < 0) return null
            valeur = valeur * 32 + i
        }
        return valeur
    }
}
