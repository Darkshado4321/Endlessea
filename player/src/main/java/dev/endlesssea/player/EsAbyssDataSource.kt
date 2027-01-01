package dev.endlesssea.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import dev.endlesssea.core.abyss.EsAbyss
import okhttp3.OkHttpClient

/**
 * §abyss : branche `esabyss://` de la chaîne Media3.
 *
 * Abyssplayer (`player.abyssplayer.com`, anciennement Hydrax) ne sert pas de
 * HLS : il donne des MP4 dont **les 64 premiers Kio sont chiffrés**, le reste en
 * clair, et sa page porte un blob `datas` chiffré de la même façon. Servir
 * l'URL nue donne un lecteur qui cale sur une tête illisible — c'est ce qui
 * faisait classer ces sources « non livrables ».
 *
 * Tout le déchiffrement vit désormais dans `dev.endlesssea.core.abyss.EsAbyss`,
 * partagé avec le moteur de téléchargement : une seule implémentation, donc un
 * fichier lu et un fichier enregistré strictement identiques. Cette classe ne
 * fait plus que l'adaptation Media3 (open/read/close, statistiques de transfert).
 */
@UnstableApi
class EsAbyssDataSource(
    private val upstreamFactory: DataSource.Factory,
    private val httpClient: OkHttpClient,
    private val userAgent: String,
) : BaseDataSource(true) {

    private var delegate: DataSource? = null
    private var flux: EsAbyss.Flux? = null
    private var currentUri: Uri? = null

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        currentUri = uri
        if (!EsAbyss.estLien(uri.toString())) {
            val suivant = upstreamFactory.createDataSource()
            delegate = suivant
            transferInitializing(dataSpec)
            val longueur = suivant.open(dataSpec)
            transferStarted(dataSpec)
            return longueur
        }
        delegate = null
        transferInitializing(dataSpec)
        val ouvert = EsAbyss.ouvrir(
            lien = uri.toString(),
            position = dataSpec.position.coerceAtLeast(0L),
            entetes = dataSpec.httpRequestHeaders,
            client = httpClient,
            userAgent = userAgent,
        )
        flux = ouvert
        var longueur = ouvert.longueur
        if (longueur >= 0L && dataSpec.length != C.LENGTH_UNSET.toLong()) {
            longueur = minOf(longueur, dataSpec.length)
        }
        transferStarted(dataSpec)
        return longueur
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        delegate?.let { return it.read(buffer, offset, length) }
        val ouvert = flux ?: return C.RESULT_END_OF_INPUT
        val lus = ouvert.entree.read(buffer, offset, length)
        if (lus <= 0) return C.RESULT_END_OF_INPUT
        bytesTransferred(lus)
        return lus
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        delegate?.let {
            runCatching { it.close() }
            delegate = null
            return
        }
        runCatching { flux?.close() }
        flux = null
        transferEnded()
    }

    companion object {
        const val SCHEMA = EsAbyss.SCHEMA
        const val LIMITE_PAR_DEFAUT = EsAbyss.LIMITE_PAR_DEFAUT

        fun estLienAbyss(url: String): Boolean = EsAbyss.estLien(url)

        fun lienPage(blob: String, referer: String?): String = EsAbyss.lienPage(blob, referer)

        fun lienFichier(urlCdn: String, nomFichier: String, referer: String?): String =
            EsAbyss.lienFichier(urlCdn, nomFichier, referer)

        /** Fabrique à insérer dans la chaîne du lecteur : Abyss d'un côté, le reste tel quel. */
        fun wrap(
            upstream: DataSource.Factory,
            httpClient: OkHttpClient,
            userAgent: String,
        ): DataSource.Factory = object : DataSource.Factory {
            override fun createDataSource(): DataSource =
                EsAbyssDataSource(upstream, httpClient, userAgent)
        }
    }
}
