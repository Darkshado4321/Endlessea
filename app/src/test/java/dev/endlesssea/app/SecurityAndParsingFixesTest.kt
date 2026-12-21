package dev.endlesssea.app

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.iptv.extinfName
import dev.endlesssea.app.torrent.hasResumableData
import dev.endlesssea.app.torrent.isInsideDirectory
import dev.endlesssea.app.tracking.sameTrackerHost
import java.io.File
import java.io.RandomAccessFile
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Correctifs de sécurité et d'analyse, chacun avec le cas qui échouait.
 *
 * Tous ces défauts étaient **silencieux** : un jeton parti au mauvais
 * domaine, un nom de chaîne tronqué, un dossier accepté hors cible. Aucun
 * ne produit de message d'erreur. C'est pour cela qu'ils méritent chacun un
 * test nommé d'après le cas réel.
 */
class SecurityAndParsingFixesTest {

    @get:Rule val temp = TemporaryFolder()

    // ------------------------------------------------ jeton de suivi

    private val malApi = "https://api.myanimelist.net/v2"

    @Test
    fun `la page suivante du meme hote est acceptee`() {
        assertThat(sameTrackerHost("https://api.myanimelist.net/v2/anime?offset=100", malApi)).isTrue()
        assertThat(sameTrackerHost("https://API.MyAnimeList.NET/v2/x", malApi)).isTrue()
    }

    @Test
    fun `une page suivante vers un autre domaine est refusee`() {
        // Le contrôle précédent se contentait de « commence par https:// » :
        // cette URL le satisfaisait et recevait le jeton Bearer.
        assertThat(sameTrackerHost("https://attaquant.example/vol", malApi)).isFalse()
    }

    @Test
    fun `un sous-domaine suffixe ne passe pas pour l hote officiel`() {
        // Une comparaison par suffixe, réflexe courant, laisserait passer
        // ceci : la chaîne se termine bien par le domaine attendu.
        assertThat(sameTrackerHost("https://api.myanimelist.net.attaquant.example/x", malApi)).isFalse()
        assertThat(sameTrackerHost("https://evil-api.myanimelist.net.co/x", malApi)).isFalse()
    }

    @Test
    fun `l astuce de l arobase ne trompe pas le controle`() {
        // Tout avant l'arobase est un identifiant, pas un hôte :
        // cette URL vise evil.example.
        assertThat(sameTrackerHost("https://api.myanimelist.net@evil.example/x", malApi)).isFalse()
    }

    @Test
    fun `le schema non chiffre est refuse`() {
        // Un jeton Bearer en clair sur le réseau, c'est le même problème
        // sous une autre forme.
        assertThat(sameTrackerHost("http://api.myanimelist.net/v2/x", malApi)).isFalse()
    }

    @Test
    fun `une page suivante vide ou absente est refusee`() {
        assertThat(sameTrackerHost(null, malApi)).isFalse()
        assertThat(sameTrackerHost("", malApi)).isFalse()
        assertThat(sameTrackerHost("   ", malApi)).isFalse()
        assertThat(sameTrackerHost("pas une url", malApi)).isFalse()
    }

    @Test
    fun `un port explicite sur le bon hote reste accepte`() {
        assertThat(sameTrackerHost("https://api.myanimelist.net:443/v2/x", malApi)).isTrue()
    }

    // ------------------------------------------------ noms de chaînes IPTV

    @Test
    fun `un nom de chaine contenant une virgule n est plus tronque`() {
        // Le cas qui échouait : substringAfterLast rendait « HD ».
        assertThat(extinfName("""#EXTINF:-1 tvg-id="fr24",France 24, HD"""))
            .isEqualTo("France 24, HD")
        assertThat(extinfName("""#EXTINF:-1 group-title="Sport",RMC Sport 1, FR"""))
            .isEqualTo("RMC Sport 1, FR")
    }

    @Test
    fun `une virgule dans un attribut ne sert pas de separateur`() {
        // group-title="Films, VF" contient une virgule entre guillemets :
        // la couper là donnerait « VF",Canal+ ».
        assertThat(extinfName("""#EXTINF:-1 group-title="Films, VF",Canal+"""))
            .isEqualTo("Canal+")
    }

    @Test
    fun `un nom simple reste inchange`() {
        assertThat(extinfName("#EXTINF:-1,TF1")).isEqualTo("TF1")
        assertThat(extinfName("""#EXTINF:-1 tvg-logo="http://x/l.png",M6""")).isEqualTo("M6")
    }

    @Test
    fun `une ligne sans virgule ni nom retombe sur un libelle par defaut`() {
        assertThat(extinfName("#EXTINF:-1")).isEqualTo("Chaîne")
        assertThat(extinfName("#EXTINF:-1,   ")).isEqualTo("Chaîne")
    }

    // ------------------------------------------------ confinement torrent

    @Test
    fun `un dossier au nom prefixe n est plus accepte`() {
        // Le défaut : startsWith sans séparateur. « /torrents/ab » laissait
        // passer « /torrents/abcd/x », qui est ailleurs. Un torrent choisit
        // ses noms de fichiers, donc peut provoquer ce cas exprès.
        val root = temp.newFolder("torrents")
        val dir = File(root, "ab").apply { mkdirs() }
        val voisin = File(root, "abcd").apply { mkdirs() }
        val piege = File(voisin, "x.mkv")

        assertThat(piege.canonicalPath.startsWith(dir.canonicalPath)).isTrue() // l'ancien test
        assertThat(isInsideDirectory(dir, piege)).isFalse() // le nouveau
    }

    @Test
    fun `un fichier reellement dans le dossier est accepte`() {
        val dir = temp.newFolder("t")
        assertThat(isInsideDirectory(dir, File(dir, "a.mkv"))).isTrue()
        assertThat(isInsideDirectory(dir, File(File(dir, "saison1"), "a.mkv"))).isTrue()
        assertThat(isInsideDirectory(dir, dir)).isTrue()
    }

    @Test
    fun `une remontee par points n est pas acceptee`() {
        val root = temp.newFolder("r")
        val dir = File(root, "dedans").apply { mkdirs() }
        assertThat(isInsideDirectory(dir, File(dir, "../dehors.mkv"))).isFalse()
    }

    // ------------------------------------------------ reprise torrent

    @Test
    fun `un dossier preallouee mais vide n est pas considere comme reprenable`() {
        // openFiles prélloue les fichiers à leur taille finale : leur seule
        // présence ne prouve rien. Conserver un dossier pleine taille sans
        // un octet utile serait une fuite d'espace disque.
        val dir = temp.newFolder("vide")
        RandomAccessFile(File(dir, "film.mkv"), "rw").use { it.setLength(8L * 1024 * 1024) }
        assertThat(hasResumableData(dir)).isFalse()
    }

    @Test
    fun `un dossier contenant des octets utiles est reprenable`() {
        val dir = temp.newFolder("partiel")
        RandomAccessFile(File(dir, "film.mkv"), "rw").use { raf ->
            raf.setLength(8L * 1024 * 1024)
            raf.seek(0)
            raf.write(ByteArray(4096) { 0x42 })
        }
        assertThat(hasResumableData(dir)).isTrue()
    }

    @Test
    fun `un dossier absent ou sans fichier n est pas reprenable`() {
        assertThat(hasResumableData(File(temp.root, "jamais_cree"))).isFalse()
        assertThat(hasResumableData(temp.newFolder("rien"))).isFalse()
    }
}
