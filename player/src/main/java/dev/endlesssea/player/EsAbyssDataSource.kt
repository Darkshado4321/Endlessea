package dev.endlesssea.player

import android.net.Uri
import android.util.Base64
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.InputStream
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * §abyss : rendre lisible un flux Abyssplayer.
 *
 * Abyssplayer (`player.abyssplayer.com`, anciennement Hydrax) ne sert pas de
 * HLS : il donne des MP4 dont **les 64 premiers Kio sont chiffrés**, le reste
 * en clair. Son propre lecteur les déchiffre dans un service worker ; sans
 * cela, tout lecteur voit des octets aléatoires à la place de la boîte `ftyp`
 * et abandonne. C'est ce qui a fait classer Abyss « non livrable » dans la
 * passe BO — la seule chose qui manquait était cet endroit-ci.
 *
 * Deux étages, tous deux en AES-256-CTR (format relevé et vérifié le
 * 2026-12-29, voir `work/milly/tools/abyss_decode.js`) :
 *
 *  1. la page du lecteur porte un blob `datas` (base64) :
 *       JSON {slug, md5_id, user_id, media:"<chiffré échappé>"}
 *       clé  = md5(hex) de "<user_id>:<slug>:<md5_id>", IV = 16 premiers octets
 *       clair : {"mp4":{"sources":[{label,res_id,size,codec,path,url}, …]}}
 *       URL du média = sources[].url + "/" + sources[].path
 *  2. le fichier lui-même :
 *       clé  = md5(hex) du **nom du fichier**, IV = 16 premiers octets,
 *       seuls les 64 premiers Kio sont chiffrés.
 *
 * L'extension ne rend donc pas une URL du CDN mais `esabyss://abyss/<charge>`,
 * où la charge dit soit « voici un blob datas » (`k = "p"`), soit « voici un
 * fichier » (`k = "m"`). Tout le reste — choix de la meilleure qualité, en-têtes
 * du CDN, requêtes par plage, déchiffrement de la tête — se passe ici.
 *
 * Le déchiffrement étant un flot, une lecture à la position P exige d'avancer
 * le compteur de P/16 blocs puis de jeter P%16 octets de flot : sans cela, le
 * moindre déplacement du curseur rendrait des octets faux.
 */
@UnstableApi
class EsAbyssDataSource(
    private val upstreamFactory: DataSource.Factory,
    private val httpClient: OkHttpClient,
    private val userAgent: String,
) : BaseDataSource(true) {

    private var delegate: DataSource? = null
    private var response: okhttp3.Response? = null
    private var stream: InputStream? = null
    private var cipher: Cipher? = null
    private var limite = LIMITE_PAR_DEFAUT
    private var position = 0L
    private var currentUri: Uri? = null
    private var bytesLus = 0L

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        currentUri = uri
        if (!uri.scheme.equals(SCHEMA, ignoreCase = true)) {
            val suivant = upstreamFactory.createDataSource()
            delegate = suivant
            transferInitializing(dataSpec)
            val longueur = suivant.open(dataSpec)
            transferStarted(dataSpec)
            return longueur
        }
        delegate = null
        transferInitializing(dataSpec)

        val charge = JSONObject(lireCharge(uri))
        val referer = charge.optString("r").ifBlank { null }
        val cible: String
        val nomFichier: String
        if (charge.optString("k") == "p") {
            // Étage 1 : la page du lecteur, son blob, son dictionnaire de médias.
            // L'extension fournit le blob qu'elle a déjà lu ; s'il manque, on
            // relit la page ici (même requête, mêmes en-têtes).
            var blob = charge.optString("d")
            if (blob.isBlank()) {
                val page = charge.optString("u")
                if (page.isBlank()) throw java.io.IOException("lien Abyss sans page ni blob")
                blob = blobDePage(page, referer) ?: throw java.io.IOException("Abyss : blob datas introuvable")
            }
            val media = decodeMedia(blob)
            val meilleur = meilleureSource(media) ?: throw java.io.IOException("Abyss : aucune source lisible")
            cible = meilleur.first
            nomFichier = meilleur.second
            limite = LIMITE_PAR_DEFAUT
        } else {
            cible = charge.optString("u")
            nomFichier = charge.optString("n")
            limite = charge.optLong("l", LIMITE_PAR_DEFAUT)
        }
        if (cible.isBlank() || nomFichier.isBlank()) throw java.io.IOException("lien Abyss incomplet")

        position = dataSpec.position.coerceAtLeast(0L)
        bytesLus = 0L

        val requete = Request.Builder()
            .url(cible)
            .header("User-Agent", userAgent)
            .header("Range", "bytes=$position-")
            .apply { referer?.let { header("Referer", it) } }
            .apply {
                for ((cle, valeur) in dataSpec.httpRequestHeaders) {
                    if (cle.equals("Range", ignoreCase = true)) continue
                    if (cle.equals("User-Agent", ignoreCase = true)) continue
                    header(cle, valeur)
                }
            }
            .build()
        val reponse = httpClient.newCall(requete).execute()
        if (!reponse.isSuccessful) {
            val code = reponse.code
            reponse.close()
            throw java.io.IOException("Abyss : HTTP $code sur $cible")
        }
        response = reponse
        val corps = reponse.body ?: run {
            reponse.close()
            throw java.io.IOException("Abyss : réponse sans corps")
        }
        stream = corps.byteStream()

        // Un serveur qui ignore `Range` renvoie le fichier depuis le début : on
        // saute alors les octets déjà demandés au lieu de rejouer l'ouverture.
        if (reponse.code == 200 && position > 0L) {
            var reste = position
            val saut = ByteArray(64 * 1024)
            while (reste > 0L) {
                val n = stream!!.read(saut, 0, minOf(reste, saut.size.toLong()).toInt())
                if (n <= 0) break
                reste -= n
            }
        }

        cipher = runCatching { cipherDeFlot(position, nomFichier) }.getOrNull()
        var longueur = corps.contentLength().let { if (it >= 0L) it else C.LENGTH_UNSET.toLong() }
        if (longueur != C.LENGTH_UNSET.toLong() && dataSpec.length != C.LENGTH_UNSET.toLong()) {
            longueur = minOf(longueur, dataSpec.length)
        }
        transferStarted(dataSpec)
        return longueur
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        delegate?.let { return it.read(buffer, offset, length) }
        val entree = stream ?: return C.RESULT_END_OF_INPUT
        val lus = entree.read(buffer, offset, length)
        if (lus <= 0) return C.RESULT_END_OF_INPUT
        bytesTransferred(lus)
        val debut = position + bytesLus
        bytesLus += lus
        // Seuls les `limite` premiers octets du fichier sont chiffrés ; au-delà,
        // les octets servis sont déjà en clair et ne doivent pas être touchés.
        val aDechiffrer = when {
            debut >= limite -> 0
            debut + lus <= limite -> lus
            else -> (limite - debut).toInt()
        }
        val flot = cipher
        if (aDechiffrer > 0 && flot != null) {
            // `Cipher.update` en place n'est pas garanti : on déchiffre une copie.
            val chiffre = buffer.copyOfRange(offset, offset + aDechiffrer)
            val clair = runCatching { flot.update(chiffre) }.getOrNull()
            if (clair != null && clair.size == aDechiffrer) {
                System.arraycopy(clair, 0, buffer, offset, aDechiffrer)
            }
        }
        return lus
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        delegate?.let {
            runCatching { it.close() }
            delegate = null
            return
        }
        runCatching { stream?.close() }
        runCatching { response?.close() }
        stream = null
        response = null
        cipher = null
        transferEnded()
    }

    // --- étage 1 : le blob `datas` ---------------------------------------

    /** Relit la page du lecteur et en tire le blob `datas` (repli du cas « page seule »). */
    private fun blobDePage(page: String, referer: String?): String? {
        val requete = Request.Builder()
            .url(page)
            .header("User-Agent", userAgent)
            .apply { referer?.let { header("Referer", it) } }
            .build()
        val texte = runCatching {
            httpClient.newCall(requete).execute().use { reponse ->
                if (!reponse.isSuccessful) return null
                reponse.body?.string() ?: ""
            }
        }.getOrNull() ?: return null
        val m = Regex("(?:const|var|let)\\s+datas\\s*=\\s*\"([^\"]+)\"").find(texte) ?: return null
        return m.groupValues[1]
    }

    /** Rend la liste des médias depuis le blob `datas` d'une page Abyss. */
    private fun decodeMedia(blob: String): JSONObject? {
        val octets = runCatching { Base64.decode(blob, Base64.DEFAULT) }.getOrNull() ?: return null
        val texte = String(octets, Charsets.ISO_8859_1)
        val marqueur = texte.indexOf("\"media\":\"")
        if (marqueur < 0) return null
        val entete = texte.substring(0, marqueur)
        val slug = Regex("\"slug\":\"([^\"]+)\"").find(entete)?.groupValues?.get(1) ?: return null
        val md5Id = Regex("\"md5_id\":(\\d+)").find(entete)?.groupValues?.get(1) ?: return null
        val userId = Regex("\"user_id\":(\\d+)").find(entete)?.groupValues?.get(1) ?: return null

        var fin = texte.lastIndexOf("\"}")
        if (fin < 0) fin = texte.lastIndexOf('"')
        if (fin <= marqueur + 9) return null
        val valeur = texte.substring(marqueur + 9, fin)

        val cle = md5Hex("$userId:$slug:$md5Id").toByteArray(Charsets.US_ASCII)
        val chiffre = desechappeOctets(valeur)
        val clair = runCatching { flotCtr(chiffre, cle, 0L) }.getOrNull() ?: return null
        val clairTexte = String(clair, Charsets.ISO_8859_1)

        var objet: JSONObject? = null
        var finJson = clairTexte.lastIndexOf('}')
        while (finJson > 0 && objet == null) {
            objet = runCatching { JSONObject(clairTexte.substring(0, finJson + 1)) }.getOrNull()
            if (objet == null) finJson = clairTexte.lastIndexOf('}', finJson - 1)
        }
        return objet
    }

    /** La meilleure qualité disponible : le plus grand label numérique. */
    private fun meilleureSource(media: JSONObject?): Pair<String, String>? {
        val sources = media?.optJSONObject("mp4")?.optJSONArray("sources") ?: return null
        var meilleur: JSONObject? = null
        var meilleureHauteur = -1
        for (i in 0 until sources.length()) {
            val s = sources.optJSONObject(i) ?: continue
            if (!s.optBoolean("status", true)) continue
            val hauteur = Regex("(\\d{3,4})").find(s.optString("label"))?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (hauteur > meilleureHauteur) {
                meilleureHauteur = hauteur
                meilleur = s
            }
        }
        val s = meilleur ?: return null
        val base = s.optString("url").trimEnd('/')
        val chemin = s.optString("path").trimStart('/')
        if (base.isBlank() || chemin.isBlank()) return null
        val nom = chemin.substringAfterLast('/')
        return (base + "/" + chemin) to nom
    }

    private fun lireCharge(uri: Uri): String {
        val brut = uri.lastPathSegment ?: uri.schemeSpecificPart ?: ""
        val octets = runCatching {
            Base64.decode(brut, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }.getOrElse { throw java.io.IOException("charge Abyss illisible", it) }
        return String(octets, Charsets.UTF_8)
    }

    // --- outils de chiffrement -------------------------------------------

    private fun cipherDeFlot(position: Long, nomFichier: String): Cipher {
        val cle = md5Hex(nomFichier).toByteArray(Charsets.US_ASCII)
        return cipherAvecDecalage(cle, position)
    }

    private fun cipherAvecDecalage(cle: ByteArray, position: Long): Cipher {
        val iv = cle.copyOf(16)
        val compteur = compteurPlus(iv, position / 16)
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(cle, "AES"), IvParameterSpec(compteur))
        val decalage = (position % 16).toInt()
        if (decalage > 0) cipher.update(ByteArray(decalage))
        return cipher
    }

    private fun flotCtr(donnees: ByteArray, cle: ByteArray, position: Long): ByteArray =
        cipherAvecDecalage(cle, position).doFinal(donnees)

    companion object {
        const val SCHEMA = "esabyss"
        const val LIMITE_PAR_DEFAUT = 65536L

        /** Ajoute un entier 128 bits (big-endian) à l'IV, comme un compteur CTR. */
        private fun compteurPlus(iv: ByteArray, blocs: Long): ByteArray {
            val out = iv.copyOf()
            var reste = blocs
            var i = out.size - 1
            while (i >= 0 && reste > 0L) {
                val somme = (out[i].toLong() and 0xFF) + (reste and 0xFF)
                out[i] = (somme and 0xFF).toByte()
                reste = (reste shr 8) + (somme shr 8)
                i -= 1
            }
            return out
        }

        /** Rend les octets d'une chaîne JSON échappée (`\u00XX` = un octet, `\"` = un octet). */
        private fun desechappeOctets(valeur: String): ByteArray {
            val out = java.io.ByteArrayOutputStream(valeur.length)
            var i = 0
            while (i < valeur.length) {
                val c = valeur[i]
                if (c != '\\') { out.write(valeur.codePointAt(i) and 0xFF); i += 1; continue }
                val n = if (i + 1 < valeur.length) valeur[i + 1] else ' '
                when (n) {
                    'u' -> {
                        val hex = valeur.substring(i + 2, minOf(i + 6, valeur.length))
                        out.write(hex.toIntOrNull(16)?.and(0xFF) ?: 0)
                        i += 6
                    }
                    'n' -> { out.write(10); i += 2 }
                    'r' -> { out.write(13); i += 2 }
                    't' -> { out.write(9); i += 2 }
                    'b' -> { out.write(8); i += 2 }
                    'f' -> { out.write(12); i += 2 }
                    '"', '\\', '/' -> { out.write(n.code); i += 2 }
                    else -> { out.write('\\'.code); i += 1 }
                }
            }
            return out.toByteArray()
        }

        fun md5Hex(texte: String): String =
            MessageDigest.getInstance("MD5")
                .digest(texte.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 0xFF) }

        /** Lien « voici un blob datas » : le pack ne fait que relever le blob. */
        fun lienPage(blob: String, referer: String): String =
            lien(JSONObject().put("k", "p").put("d", blob).put("r", referer))

        /** Lien « voici un fichier » : utile si une extension a déjà l'URL finale. */
        fun lienFichier(urlCdn: String, nomFichier: String, referer: String?): String =
            lien(
                JSONObject().put("k", "m").put("u", urlCdn).put("n", nomFichier)
                    .put("l", LIMITE_PAR_DEFAUT)
                    .apply { if (!referer.isNullOrBlank()) put("r", referer) },
            )

        private fun lien(json: JSONObject): String {
            val charge = Base64.encodeToString(
                json.toString().toByteArray(Charsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
            )
            return "$SCHEMA://abyss/$charge"
        }

        fun estLienAbyss(url: String): Boolean = url.startsWith("$SCHEMA://", ignoreCase = true)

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
