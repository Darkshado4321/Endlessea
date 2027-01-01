package dev.endlesssea.core.abyss

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.InputStream
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Abyssplayer, en une seule implémentation partagée par le **lecteur** et le
 * **moteur de téléchargement**.
 *
 * Le serveur (anciennement Hydrax) ne sert pas de HLS : il donne des MP4 dont
 * **les 64 premiers Kio sont chiffrés**, le reste en clair, et sa page porte un
 * blob `datas` chiffré de la même façon (AES-256-CTR dans les deux cas).
 * Aucun lecteur ni gestionnaire de téléchargement ne peut donc ouvrir l'URL
 * nue : c'est un déchiffrement à la volée, pas une source cassée.
 *
 * Deux étages, mesures du 2026-12-29 (voir `work/milly/tools/abyss_decode.js`) :
 *
 *  1. la page : blob `datas` (base64) → JSON {slug, md5_id, user_id, media}
 *     clé = md5(hex) de "<user_id>:<slug>:<md5_id>", IV = 16 premiers octets,
 *     clair = {"mp4":{"sources":[{label,size,path,url,status}, …]}}
 *     URL du média = sources[].url + "/" + sources[].path ;
 *  2. le fichier : clé = md5(hex) du **nom du fichier**, même mode, même IV,
 *     et **seuls les 65 536 premiers octets** sont chiffrés. Au-delà c'est déjà
 *     en clair : déchiffrer plus loin détruit le fichier.
 *
 * En CTR, lire à la position P exige d'avancer le compteur de P/16 blocs puis
 * de jeter P%16 octets de flot — sans quoi la première avance du curseur rend
 * des octets faux.
 *
 * Rien ici ne dépend de Media3 : le lecteur Media3 et le moteur de
 * téléchargement reçoivent le même [Flux].
 */
object EsAbyss {

    const val SCHEMA = "esabyss"
    const val LIMITE_PAR_DEFAUT = 65536L
    private const val UA_PAR_DEFAUT = "EndlessSea/2.0"

    /** Vrai pour un lien `esabyss://…`. */
    fun estLien(url: String): Boolean = url.startsWith("$SCHEMA://", ignoreCase = true)

    /** Lien « voici le blob que le pack a déjà relevé ». */
    fun lienPage(blob: String, referer: String?): String =
        lien(JSONObject().put("k", "p").put("d", blob).apply { if (!referer.isNullOrBlank()) put("r", referer) })

    /** Lien « voici la page, relis-la ». */
    fun lienPageSeule(page: String, referer: String?): String =
        lien(JSONObject().put("k", "p").put("u", page).apply { if (!referer.isNullOrBlank()) put("r", referer) })

    /** Lien « voici directement le fichier du CDN ». */
    fun lienFichier(urlCdn: String, nomFichier: String, referer: String?, limite: Long = LIMITE_PAR_DEFAUT): String =
        lien(
            JSONObject().put("k", "m").put("u", urlCdn).put("n", nomFichier).put("l", limite)
                .apply { if (!referer.isNullOrBlank()) put("r", referer) },
        )

    /**
     * Ouvre un flux Abyss à la position demandée, tête déjà déchiffrée.
     *
     * @param position octet de départ dans le fichier final (reprise).
     * @param entetes en-têtes supplémentaires à envoyer au CDN.
     */
    fun ouvrir(
        lien: String,
        position: Long = 0L,
        entetes: Map<String, String> = emptyMap(),
        client: OkHttpClient = OkHttpClient(),
        userAgent: String = UA_PAR_DEFAUT,
    ): Flux {
        val charge = lireCharge(lien)
        // Référent : celui de la charge (posé par le pack) sinon celui du lien.
        val referer = charge.optString("r").takeIf { it.isNotBlank() }
            ?: entetes.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }
                ?.value?.takeIf { it.isNotBlank() }
        val (urlFichier, nom, longueurAnnoncee) = cible(charge, client, userAgent, referer)
        require(urlFichier.startsWith("http://", true) || urlFichier.startsWith("https://", true)) {
            "cible Abyss inattendue : $urlFichier"
        }
        val requete = Request.Builder()
            .url(urlFichier)
            .header("User-Agent", userAgent)
            .header("Range", "bytes=${position.coerceAtLeast(0L)}-")
            .apply { referer?.let { header("Referer", it) } }
            .apply {
                for ((cle, valeur) in entetes) {
                    if (cle.equals("Range", true) || cle.equals("User-Agent", true)) continue
                    if (cle.equals("Referer", true)) continue
                    header(cle, valeur)
                }
            }
            .build()
        val reponse = client.newCall(requete).execute()
        if (!reponse.isSuccessful) {
            val code = reponse.code
            reponse.close()
            throw java.io.IOException("Abyss : HTTP $code sur $urlFichier")
        }
        val corps = reponse.body ?: run {
            reponse.close()
            throw java.io.IOException("Abyss : réponse sans corps")
        }
        var entree: InputStream = corps.byteStream()
        // Un serveur qui ignore `Range` renvoie tout depuis zéro : on saute.
        if (reponse.code == 200 && position > 0L) {
            var reste = position
            val saut = ByteArray(64 * 1024)
            while (reste > 0L) {
                val n = entree.read(saut, 0, minOf(reste, saut.size.toLong()).toInt())
                if (n <= 0) break
                reste -= n
            }
        }
        val limite = charge.optLong("l", LIMITE_PAR_DEFAUT).takeIf { it > 0 } ?: LIMITE_PAR_DEFAUT
        val cle = md5Hex(nom).toByteArray(Charsets.US_ASCII)
        entree = FluxDechiffre(entree, cle, position.coerceAtLeast(0L), limite)
        val contenu = corps.contentLength()
        val longueur = when {
            contenu > 0 -> contenu
            longueurAnnoncee > 0 -> (longueurAnnoncee - position).coerceAtLeast(0L)
            else -> -1L
        }
        return Flux(entree, longueur, nom, urlFichier, reponse)
    }

    /** Flux ouvert : le fichier est déjà lisible tel quel (tête déchiffrée). */
    class Flux(
        val entree: InputStream,
        val longueur: Long,
        val nomFichier: String,
        val urlSource: String,
        private val reponse: okhttp3.Response?,
    ) : java.io.Closeable {
        fun lire(tampon: ByteArray): Int = entree.read(tampon)
        override fun close() {
            runCatching { entree.close() }
            runCatching { reponse?.close() }
        }
    }

    // --- étage 1 -----------------------------------------------------------

    private fun cible(
        charge: JSONObject,
        client: OkHttpClient,
        userAgent: String,
        referer: String?,
    ): Triple<String, String, Long> {
        if (charge.optString("k") != "p") {
            val url = charge.optString("u")
            val nom = charge.optString("n").ifBlank { url.substringAfterLast('/').substringBefore('?') }
            require(url.isNotBlank() && nom.isNotBlank()) { "lien Abyss incomplet" }
            return Triple(url, nom, charge.optLong("s", -1L))
        }
        var blob = charge.optString("d")
        if (blob.isBlank()) {
            val page = charge.optString("u")
            require(page.isNotBlank()) { "lien Abyss sans page ni blob" }
            blob = blobDePage(page, client, userAgent, referer)
                ?: throw java.io.IOException("Abyss : blob datas introuvable sur $page")
        }
        val media = decodeMedia(blob) ?: throw java.io.IOException("Abyss : blob datas illisible")
        return meilleureSource(media) ?: throw java.io.IOException("Abyss : aucune source dans le blob")
    }

    /** Relit la page du lecteur et en tire le blob `datas`. */
    fun blobDePage(page: String, client: OkHttpClient, userAgent: String, referer: String?): String? {
        val requete = Request.Builder()
            .url(page)
            .header("User-Agent", userAgent)
            .apply { referer?.let { header("Referer", it) } }
            .build()
        val texte = runCatching {
            client.newCall(requete).execute().use { reponse ->
                if (!reponse.isSuccessful) return null
                reponse.body?.string() ?: ""
            }
        }.getOrNull() ?: return null
        return Regex("(?:const|var|let)\\s+datas\\s*=\\s*\"([^\"]+)\"").find(texte)?.groupValues?.get(1)
    }

    /** Rend le dictionnaire des médias depuis le blob `datas`. */
    fun decodeMedia(blob: String): JSONObject? {
        val octets = runCatching {
            android.util.Base64.decode(blob.trim(), android.util.Base64.DEFAULT)
        }.getOrNull() ?: return null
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
        val clair = runCatching { flotCtr(desechappeOctets(valeur), cle, 0L) }.getOrNull() ?: return null
        val clairTexte = String(clair, Charsets.ISO_8859_1)
        var objet: JSONObject? = null
        var finJson = clairTexte.lastIndexOf('}')
        while (finJson > 0 && objet == null) {
            objet = runCatching { JSONObject(clairTexte.substring(0, finJson + 1)) }.getOrNull()
            if (objet == null) finJson = clairTexte.lastIndexOf('}', finJson - 1)
        }
        return objet
    }

    /** Meilleure qualité : plus grand label numérique, `status` faux écarté. */
    fun meilleureSource(media: JSONObject): Triple<String, String, Long>? {
        val sources = media.optJSONObject("mp4")?.optJSONArray("sources") ?: return null
        var meilleur: JSONObject? = null
        var hauteur = -1
        for (i in 0 until sources.length()) {
            val s = sources.optJSONObject(i) ?: continue
            if (!s.optBoolean("status", true)) continue
            val h = Regex("(\\d{3,4})").find(s.optString("label"))?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (h > hauteur) {
                hauteur = h
                meilleur = s
            }
        }
        val s = meilleur ?: return null
        val base = s.optString("url").trimEnd('/')
        val chemin = s.optString("path").trimStart('/')
        if (base.isBlank() || chemin.isBlank()) return null
        return Triple(base + "/" + chemin, chemin.substringAfterLast('/'), s.optLong("size", -1L))
    }

    private fun lireCharge(lien: String): JSONObject {
        val brut = lien.substringAfter("$SCHEMA://", "").substringAfter('/', "")
        if (brut.isBlank()) throw java.io.IOException("charge Abyss absente")
        val json = runCatching {
            val octets = android.util.Base64.decode(
                brut,
                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
            )
            String(octets, Charsets.UTF_8)
        }.getOrElse { throw java.io.IOException("charge Abyss illisible", it) }
        return runCatching { JSONObject(json) }.getOrElse { throw java.io.IOException("charge Abyss invalide", it) }
    }

    private fun lien(json: JSONObject): String {
        val octets = json.toString().toByteArray(Charsets.UTF_8)
        val charge = android.util.Base64.encodeToString(
            octets,
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
        )
        return "$SCHEMA://abyss/$charge"
    }

    // --- outils de chiffrement --------------------------------------------

    fun md5Hex(texte: String): String =
        MessageDigest.getInstance("MD5")
            .digest(texte.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    fun cipherAvecDecalage(cle: ByteArray, position: Long): Cipher {
        val iv = cle.copyOf(16)
        val compteur = compteurPlus(iv, position / 16)
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(cle, "AES"), IvParameterSpec(compteur))
        val decalage = (position % 16).toInt()
        if (decalage > 0) cipher.update(ByteArray(decalage))
        return cipher
    }

    fun flotCtr(donnees: ByteArray, cle: ByteArray, position: Long): ByteArray =
        cipherAvecDecalage(cle, position).doFinal(donnees)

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
    fun desechappeOctets(valeur: String): ByteArray {
        val out = java.io.ByteArrayOutputStream(valeur.length)
        var i = 0
        while (i < valeur.length) {
            val c = valeur[i]
            if (c != '\\') {
                out.write(valeur.codePointAt(i) and 0xFF)
                i += 1
                continue
            }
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

    /**
     * Flux qui déchiffre les `limite` premiers octets d'un fichier Abyss en
     * suivant la position absolue. Au-delà, les octets traversent intacts.
     */
    private class FluxDechiffre(
        private val source: InputStream,
        cle: ByteArray,
        position: Long,
        private val limite: Long,
    ) : InputStream() {

        private val cipher: Cipher? = if (position < limite) cipherAvecDecalage(cle, position) else null
        private var resteAChiffrer: Long = (limite - position).coerceAtLeast(0L)

        override fun read(): Int {
            val un = ByteArray(1)
            val n = read(un, 0, 1)
            return if (n <= 0) -1 else un[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            val n = source.read(b, off, len)
            if (n <= 0) return n
            val flot = cipher ?: return n
            val aDechiffrer = minOf(n.toLong(), resteAChiffrer).toInt()
            if (aDechiffrer > 0) {
                val chiffre = b.copyOfRange(off, off + aDechiffrer)
                val clair = runCatching { flot.update(chiffre) }.getOrNull()
                if (clair != null && clair.size == aDechiffrer) {
                    System.arraycopy(clair, 0, b, off, aDechiffrer)
                }
                resteAChiffrer -= aDechiffrer
            }
            return n
        }

        override fun close() = source.close()

        override fun available(): Int = source.available()
    }
}
