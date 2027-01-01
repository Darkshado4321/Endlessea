package dev.endlesssea.core.abyss

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Garde-fous du déchiffrement Abyss.
 *
 * Le point fragile n'est pas AES mais le **décalage du compteur** : en CTR,
 * lire à la position P exige d'avancer de P/16 blocs puis de jeter P%16 octets
 * de flot. Se tromper là donne un fichier qui « marche au début puis saute »
 * — exactement le genre de défaut qu'on ne voit pas à la première seconde de
 * lecture. Ces tests tournent hors réseau, sans Android.
 */
class EsAbyssTest {

    private val cle = "0123456789abcdef0123456789abcdef".toByteArray(Charsets.US_ASCII)

    private fun clairDeTest(taille: Int) = ByteArray(taille) { i -> ((i * 37 + 11) and 0xFF).toByte() }

    @Test
    fun `md5 de la cle de page Abyss`() {
        // Valeur réelle mesurée sur player.abyssplayer.com/hnDtmYuKhP.
        assertThat(EsAbyss.md5Hex("231153:hnDtmYuKhP:33264368"))
            .isEqualTo("230c91073911a4903d3492a07c139dd6")
    }

    @Test
    fun `une tranche non alignee redonne exactement les memes octets`() {
        // Assez long pour couvrir les positions testées (jusqu'à 65 535).
        val clair = clairDeTest(70_000)
        // CTR : le déchiffrement applique le même flot que le chiffrement.
        val chiffre = EsAbyss.flotCtr(clair, cle, 0L)
        for (position in longArrayOf(1L, 15L, 16L, 17L, 1234L, 12345L, 65535L)) {
            val n = 64
            val tranche = chiffre.copyOfRange(position.toInt(), position.toInt() + n)
            val rendu = EsAbyss.flotCtr(tranche, cle, position)
            assertThat(rendu).isEqualTo(clair.copyOfRange(position.toInt(), position.toInt() + n))
        }
    }

    @Test
    fun `sans decalage le resultat serait faux - controle negatif`() {
        val clair = clairDeTest(20_000)
        val chiffre = EsAbyss.flotCtr(clair, cle, 0L)
        val position = 12345
        val tranche = chiffre.copyOfRange(position, position + 64)
        val correct = EsAbyss.flotCtr(tranche, cle, position.toLong())
        val naif = EsAbyss.flotCtr(tranche, cle, 0L)
        assertThat(correct).isNotEqualTo(naif)
        assertThat(correct).isEqualTo(clair.copyOfRange(position, position + 64))
    }

    @Test
    fun `le compteur passe la retenue sur plusieurs octets`() {
        // 1 Mio = 65 536 blocs : le compteur doit se propager au-delà de l'octet bas.
        val clair = clairDeTest(128)
        val base = EsAbyss.flotCtr(clair, cle, 0L)
        val loin = EsAbyss.flotCtr(clair, cle, 1_048_576L)
        assertThat(loin).isNotEqualTo(base)
        // Et l'aller-retour reste juste à cette distance.
        val chiffreLoin = EsAbyss.flotCtr(clair, cle, 1_048_576L)
        assertThat(EsAbyss.flotCtr(chiffreLoin, cle, 1_048_576L)).isEqualTo(clair)
    }

    @Test
    fun `des echappements JSON redeviennent des octets`() {
        val rendu = EsAbyss.desechappeOctets("a\\u00e9b\\\"c\\\\d\\/e")
        assertThat(rendu).isEqualTo(
            byteArrayOf(
                'a'.code.toByte(),
                0xE9.toByte(),
                'b'.code.toByte(),
                '"'.code.toByte(),
                'c'.code.toByte(),
                '\\'.code.toByte(),
                'd'.code.toByte(),
                '/'.code.toByte(),
                'e'.code.toByte(),
            ),
        )
    }

    @Test
    fun `un lien esabyss est reconnu sans toucher au reseau`() {
        assertThat(EsAbyss.estLien("esabyss://abyss/eyJrIjoicCJ9")).isTrue()
        assertThat(EsAbyss.estLien("ESABYSS://abyss/x")).isTrue()
        assertThat(EsAbyss.estLien("https://player.abyssplayer.com/hnDtmYuKhP")).isFalse()
    }
}
