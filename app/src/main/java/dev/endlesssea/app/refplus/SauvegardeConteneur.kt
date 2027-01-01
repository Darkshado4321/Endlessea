package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `data/backup/BackupContainer.kt` — en-tête magique, version, sel/nonce,
 * compression Aucune/Rapide/Petite, mot de passe optionnel, détection
 * « faut-il un mot de passe ? » sans déchiffrer ;
 * `data/backup/BackupCrypto.kt` — chiffrement par morceaux d'1 Mio,
 * PBKDF2 210 000 itérations, nonce par morceau ;
 * `data/backup/AutoBackups.kt` — nom de fichier triable par date ;
 * `data/backup/RescueCopy.kt` — copies de secours du mode sans échec,
 * élaguées aux plus récentes) — **conteneur de sauvegarde, planification**.
 *
 * Ici uniquement le format d'en-tête et les décisions pures (reconnaître un
 * fichier, savoir s'il demande un mot de passe, nommer, élaguer). Le
 * chiffrement lui-même reste à l'appelant avec les primitives Android
 * (AES-GCM + PBKDF2) — aucun algorithme maison, aucune clé stockée.
 * Complète `data/AppBackupCoordinator` sans toucher aux sauvegardes
 * existantes : un fichier sans en-tête reste lu comme avant.
 */
object SauvegardeConteneur {

    /** Magie d'en-tête propre à EndlessSea. */
    val MAGIE: ByteArray = "ENDLESSSEA".encodeToByteArray()
    const val VERSION = 1
    const val TAILLE_SEL = 16
    const val TAILLE_NONCE = 12

    /** Taille de morceau chiffré : jamais toute la sauvegarde en mémoire. */
    const val TAILLE_MORCEAU = 1 shl 20

    /** Itérations PBKDF2 recommandées pour la clé de mot de passe. */
    const val ITERATIONS_PBKDF2 = 210_000

    enum class Compression(val code: Int, val niveau: Int) {
        AUCUNE(0, 0),
        RAPIDE(1, 1),
        PETITE(2, 9),
    }

    /** Comment une sauvegarde est emballée. */
    data class Emballage(
        val compression: Compression = Compression.RAPIDE,
        val motDePasse: Boolean = false,
    )

    /**
     * En-tête : magie + version(1) + drapeaux(1 : bit0 mot de passe,
     * bits1-2 compression) + sel(16, si mot de passe) + nonce(12, si mot
     * de passe). Sans mot de passe ni compression, on n'écrit pas
     * d'en-tête : le fichier reste le JSON lisible actuel.
     */
    fun entete(emballage: Emballage, sel: ByteArray = ByteArray(0), nonce: ByteArray = ByteArray(0)): ByteArray {
        if (!emballage.motDePasse && emballage.compression == Compression.AUCUNE) return ByteArray(0)
        val drapeaux = (if (emballage.motDePasse) 1 else 0) or (emballage.compression.code shl 1)
        val out = ArrayList<Byte>()
        MAGIE.forEach { out += it }
        out += VERSION.toByte()
        out += drapeaux.toByte()
        if (emballage.motDePasse) {
            require(sel.size == TAILLE_SEL) { "sel de $TAILLE_SEL octets requis" }
            require(nonce.size == TAILLE_NONCE) { "nonce de $TAILLE_NONCE octets requis" }
            sel.forEach { out += it }
            nonce.forEach { out += it }
        }
        return out.toByteArray()
    }

    /** Ce fichier est-il une sauvegarde emballée EndlessSea ? */
    fun estEmballee(debut: ByteArray): Boolean =
        debut.size >= MAGIE.size && debut.copyOf(MAGIE.size).contentEquals(MAGIE)

    /**
     * Faut-il un mot de passe pour ce fichier ? `null` si ce n'est pas une
     * sauvegarde emballée (ancien format lisible, ou autre fichier) —
     * l'UI ne demande alors rien et laisse le lecteur existant trancher.
     */
    fun demandeMotDePasse(debut: ByteArray): Boolean? {
        if (!estEmballee(debut) || debut.size < MAGIE.size + 2) return null
        val drapeaux = debut[MAGIE.size + 1].toInt()
        return drapeaux and 1 == 1
    }

    /** Emballage lu depuis l'en-tête, `null` si non emballée/version inconnue. */
    fun lireEmballage(debut: ByteArray): Emballage? {
        if (!estEmballee(debut) || debut.size < MAGIE.size + 2) return null
        if (debut[MAGIE.size].toInt() != VERSION) return null
        val drapeaux = debut[MAGIE.size + 1].toInt()
        val compression = Compression.entries.firstOrNull { it.code == (drapeaux ushr 1 and 0b11) }
            ?: return null
        return Emballage(compression = compression, motDePasse = drapeaux and 1 == 1)
    }

    /**
     * Nonce du morceau [index]: nonce du fichier avec l'index mélangé dans
     * les derniers octets — aucun morceau ne partage un nonce.
     */
    fun nonceMorceau(nonceFichier: ByteArray, index: Long): ByteArray {
        val nonce = nonceFichier.copyOf()
        var reste = index
        var i = nonce.lastIndex
        while (reste > 0 && i >= 0) {
            nonce[i] = (nonce[i].toInt() xor (reste and 0xFF).toInt()).toByte()
            reste = reste ushr 8
            i--
        }
        return nonce
    }

    /** Nombre de morceaux pour [tailleOctets] de données claires. */
    fun nombreMorceaux(tailleOctets: Long): Long =
        if (tailleOctets <= 0) 0 else (tailleOctets + TAILLE_MORCEAU - 1) / TAILLE_MORCEAU

    /**
     * Nom de fichier triable par date, à la seconde :
     * `endlesssea_backup_2026-12-23_213005.esbackup`. L'appelant fournit les
     * composantes locales (pas d'horloge ici, testable).
     */
    fun nomFichier(annee: Int, mois: Int, jour: Int, heure: Int, minute: Int, seconde: Int): String =
        "endlesssea_backup_%04d-%02d-%02d_%02d%02d%02d.esbackup"
            .format(annee, mois, jour, heure, minute, seconde)

    /**
     * Élagage des copies de secours : garder les [garder] plus récentes
     * (les noms trient par date), rendre celles à supprimer.
     */
    fun copiesASupprimer(noms: List<String>, garder: Int = 3): List<String> =
        noms.sorted().dropLast(garder.coerceAtLeast(0))
}
