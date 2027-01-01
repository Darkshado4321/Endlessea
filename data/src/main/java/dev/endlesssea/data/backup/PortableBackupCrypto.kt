package dev.endlesssea.data.backup

import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.data.db.LibraryEntity
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.data.db.TrackerLinkEntity
import dev.endlesssea.data.db.WatchHistoryEntity
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Exception dédiée indiquant qu'une sauvegarde JSON v2 chiffrée requiert un mot de passe. */
class BackupPasswordRequiredException : IllegalStateException(
    "Cette sauvegarde est chiffrée. Saisissez le mot de passe pour la déverrouiller.",
)

/**
 * Chiffrement portable (PBKDF2-HMAC-SHA256 + AES-256-GCM) pour les exports JSON v2.
 * Permet de restaurer sur n'importe quel autre téléphone avec le mot de passe choisi.
 */
object PortableBackupCrypto {
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"

    // Tranche 15 F : 600 000 itérations (recommandation OWASP pour
    // PBKDF2-HMAC-SHA256), en-tête authentifié en données associées
    // AES-GCM, mot de passe jamais trimé. Les anciennes enveloppes
    // (120k, trim, sans AAD) restent lisibles par repli explicite.
    private const val DEFAULT_ITERATIONS = 600_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val V3_MAGIC = "ENDLESSSEA-BACKUP-V3"

    fun isEncryptedEnvelope(rawJson: String): Boolean {
        val trimmed = rawJson.trim()
        if (trimmed.startsWith(V3_MAGIC)) return true
        if (!trimmed.startsWith("{")) return false
        val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return false
        return root.optBoolean("encrypted", false) && root.optString("encryptedPayload").isNotBlank()
    }

    private fun aad(
        format: String,
        version: Int,
        iterations: Int,
        saltB64: String,
        ivB64: String,
    ): ByteArray =
        "$format|$version|$KDF_ALGORITHM|$iterations|$saltB64|$ivB64"
            .toByteArray(Charsets.UTF_8)

    fun encryptJson(plainJson: String, password: String): String {
        require(password.isNotBlank()) { "Mot de passe de chiffrement vide" }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(rng::nextBytes)
        val iv = ByteArray(IV_BYTES).also(rng::nextBytes)
        val key = deriveAesKey(password, salt, DEFAULT_ITERATIONS)
        val enc = Base64.getEncoder()
        val saltB64 = enc.encodeToString(salt)
        val ivB64 = enc.encodeToString(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(
            aad(
                DataBackupRepository.FORMAT_TAG,
                DataBackupRepository.CURRENT_VERSION,
                DEFAULT_ITERATIONS,
                saltB64,
                ivB64,
            ),
        )
        val cipherBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        return JSONObject().apply {
            put("format", DataBackupRepository.FORMAT_TAG)
            put("version", DataBackupRepository.CURRENT_VERSION)
            put("encrypted", true)
            put("kdf", KDF_ALGORITHM)
            put("iterations", DEFAULT_ITERATIONS)
            put("exportedAtMs", System.currentTimeMillis())
            put("salt", saltB64)
            put("iv", ivB64)
            put("encryptedPayload", enc.encodeToString(cipherBytes))
        }.toString(2)
    }

    fun decryptJson(encryptedJson: String, password: String?): String {
        if (password.isNullOrBlank()) throw BackupPasswordRequiredException()
        val trimmed = encryptedJson.trim()
        if (trimmed.startsWith(V3_MAGIC)) return decryptV3(trimmed, password)

        val root = JSONObject(trimmed)
        val saltB64 = root.optString("salt")
        val ivB64 = root.optString("iv")
        val payloadB64 = root.optString("encryptedPayload")
        val iterations = root.optInt("iterations", DEFAULT_ITERATIONS)
            .coerceIn(10_000, 2_000_000)
        require(saltB64.isNotBlank() && ivB64.isNotBlank() && payloadB64.isNotBlank()) {
            "Enveloppe chiffrée incomplète"
        }
        val dec = Base64.getDecoder()
        val salt = dec.decode(saltB64)
        val iv = dec.decode(ivB64)
        val payload = dec.decode(payloadB64)
        val headerAad = aad(
            root.optString("format", DataBackupRepository.FORMAT_TAG),
            root.optInt("version", DataBackupRepository.CURRENT_VERSION),
            iterations,
            saltB64,
            ivB64,
        )
        // Ordre : format actuel (exact + AAD), puis replis legacy
        // (trim et/ou sans AAD) pour les sauvegardes déjà existantes.
        val attempts = listOf(
            password to headerAad,
            password.trim() to headerAad,
            password.trim() to null,
            password to null,
        ).distinct()
        for ((candidate, aadBytes) in attempts) {
            val plain = runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    deriveAesKey(candidate, salt, iterations),
                    GCMParameterSpec(TAG_BITS, iv),
                )
                if (aadBytes != null) cipher.updateAAD(aadBytes)
                cipher.doFinal(payload).toString(Charsets.UTF_8)
            }.getOrNull()
            if (plain != null) return plain
        }
        throw IllegalArgumentException(
            "Mot de passe incorrect ou sauvegarde chiffrée corrompue",
        )
    }

    /** Lecture de l'enveloppe texte v3 (voir BackupEnvelopeV3 côté app). */
    private fun decryptV3(raw: String, password: String): String {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        require(lines.size == 5 && lines[0] == V3_MAGIC) { "Enveloppe v3 illisible" }
        val iterations = lines[1].removePrefix("iterations=").toIntOrNull()
            ?: throw IllegalArgumentException("En-tête v3 illisible")
        require(iterations in 100_000..2_000_000) {
            "Paramètres de dérivation refusés"
        }
        val dec = Base64.getDecoder()
        fun field(line: String, prefix: String): ByteArray =
            runCatching { dec.decode(line.removePrefix(prefix)) }
                .getOrElse { throw IllegalArgumentException("En-tête v3 illisible", it) }
        val salt = field(lines[2], "salt=")
        val iv = field(lines[3], "iv=")
        require(salt.size in 16..64 && iv.size == IV_BYTES) { "En-tête v3 illisible" }
        val body = field(lines[4], "")
        val header = lines.take(4).joinToString("\n")
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                deriveAesKey(password, salt, iterations),
                GCMParameterSpec(TAG_BITS, iv),
            )
            cipher.updateAAD(header.toByteArray(Charsets.UTF_8))
            cipher.doFinal(body).toString(Charsets.UTF_8)
        }.getOrElse {
            throw IllegalArgumentException(
                "Phrase de passe incorrecte ou sauvegarde altérée", it,
            )
        }
    }

    private fun deriveAesKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }
}

/**
 * Réconciliation cross-source lors d'une fusion (`merge = true`) :
 * associe les titres importés depuis une autre extension ayant le même
 * `(titleKey normalisé, type, year)` pour éviter les doublons de fiches et
 * fusionner proprement la bibliothèque, l'historique et le tracking.
 */
object CrossSourceBackupMerger {

    data class MergePlan(
        val mediaIdMap: Map<String, String>,
        val mergedMedia: List<MediaEntity>,
        val mergedEpisodes: List<EpisodeEntity>,
        val mergedLibrary: List<LibraryEntity>,
        val mergedHistory: List<WatchHistoryEntity>,
        val mergedTrackerLinks: List<TrackerLinkEntity>,
    )

    fun normalizeTitleKey(raw: String): String = raw.lowercase()
        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    fun plan(
        existingMedia: List<MediaEntity>,
        existingLibrary: List<LibraryEntity>,
        existingHistory: List<WatchHistoryEntity>,
        existingLinks: List<TrackerLinkEntity>,
        incomingMedia: List<MediaEntity>,
        incomingEpisodes: List<EpisodeEntity>,
        incomingLibrary: List<LibraryEntity>,
        incomingHistory: List<WatchHistoryEntity>,
        incomingLinks: List<TrackerLinkEntity>,
    ): MergePlan {
        val existingById = existingMedia.associateBy { it.id }
        val existingBySemantic = linkedMapOf<Triple<String, String, Int?>, MediaEntity>()
        existingMedia.forEach { m ->
            val key = Triple(normalizeTitleKey(m.titleKey.ifBlank { m.title }), m.type.uppercase(), m.year)
            existingBySemantic.putIfAbsent(key, m)
        }

        val mediaIdMap = linkedMapOf<String, String>()
        val mediaToUpsert = linkedListOfMedia()
        incomingMedia.forEach { inc ->
            val exact = existingById[inc.id]
            if (exact != null) {
                mediaIdMap[inc.id] = exact.id
                mediaToUpsert += inc.copy(
                    customTitle = exact.customTitle ?: inc.customTitle,
                    customCoverUri = exact.customCoverUri ?: inc.customCoverUri,
                )
            } else {
                val semantic = Triple(normalizeTitleKey(inc.titleKey.ifBlank { inc.title }), inc.type.uppercase(), inc.year)
                val match = existingBySemantic[semantic] ?: existingMedia.firstOrNull {
                    it.type.equals(inc.type, ignoreCase = true) &&
                        normalizeTitleKey(it.titleKey.ifBlank { it.title }) == semantic.first &&
                        (it.year == null || inc.year == null || it.year == inc.year)
                }
                if (match != null) {
                    mediaIdMap[inc.id] = match.id
                    // Conserver la fiche locale sans créer de doublon ; enrichir synopsis/cover si absents
                    mediaToUpsert += match.copy(
                        synopsis = match.synopsis ?: inc.synopsis,
                        posterUrl = match.posterUrl ?: inc.posterUrl,
                        bannerUrl = match.bannerUrl ?: inc.bannerUrl,
                        customTitle = match.customTitle ?: inc.customTitle,
                        customCoverUri = match.customCoverUri ?: inc.customCoverUri,
                    )
                } else {
                    mediaIdMap[inc.id] = inc.id
                    mediaToUpsert += inc
                }
            }
        }

        val remappedEpisodes = incomingEpisodes.map { ep ->
            val mappedMediaId = mediaIdMap[ep.mediaId] ?: ep.mediaId
            if (mappedMediaId == ep.mediaId) ep else ep.copy(mediaId = mappedMediaId)
        }

        // §profils : la clé de fusion est (profil, média). Indexée sur le seul
        // mediaId, la fusion écraserait l'entrée d'un profil avec celle d'un autre
        // dès que deux profils ont le même titre en bibliothèque.
        val libByMedia = existingLibrary.associateBy { it.profileId to it.mediaId }
        val mergedLibrary = incomingLibrary.map { inc ->
            val targetMediaId = mediaIdMap[inc.mediaId] ?: inc.mediaId
            val cur = libByMedia[inc.profileId to targetMediaId]
            if (cur == null) {
                inc.copy(mediaId = targetMediaId)
            } else {
                cur.copy(
                    favorite = cur.favorite || inc.favorite,
                    status = pickRicherStatus(cur.status, inc.status),
                    customGenresJson = cur.customGenresJson ?: inc.customGenresJson,
                )
            }
        }

        // §profils : même raison que pour la bibliothèque — la progression se
        // fusionne par (profil, épisode), jamais par épisode seul.
        val histByEp = existingHistory.associateBy { it.profileId to it.episodeId }
        val mergedHistory = incomingHistory.map { inc ->
            val targetMediaId = mediaIdMap[inc.mediaId] ?: inc.mediaId
            val remapped = if (targetMediaId == inc.mediaId) inc else inc.copy(mediaId = targetMediaId)
            val cur = histByEp[remapped.profileId to remapped.episodeId]
            if (cur == null) {
                remapped
            } else {
                val pickIncoming = remapped.updatedAt > cur.updatedAt || (remapped.watched && !cur.watched)
                if (pickIncoming) remapped.copy(watched = remapped.watched || cur.watched)
                else cur.copy(watched = cur.watched || remapped.watched)
            }
        }

        // §fusion-trackers : la cle est bien `mediaId` seul, et c'est voulu.
        //
        // TrackerLinkEntity declare `@PrimaryKey val mediaId`: la table ne
        // peut contenir QU'UN lien par media. Indexer par (media, service)
        // ici produirait plusieurs candidats pour une meme cle primaire,
        // dont un seul survivrait a l'insertion — en donnant l'illusion
        // d'avoir conserve les deux.
        //
        // Le vrai defaut etait ailleurs : on melangeait deux services.
        // Quand le lien existant pointait vers AniList et l'entrant vers
        // MAL, `cur.copy(progress = max(...))` gardait le service et
        // l'identifiant distant d'AniList tout en y collant la progression
        // de MAL. Le resultat ne decrivait aucun des deux comptes, et la
        // prochaine synchronisation poussait vers AniList un nombre
        // d'episodes venu d'ailleurs.
        //
        // Entre deux services differents on ne fusionne donc plus : on
        // choisit en bloc le lien le plus recemment mis a jour. Un lien
        // coherent vaut mieux qu'un lien compose de deux moities.
        val linksByMedia = existingLinks.associateBy { it.mediaId }
        val mergedLinks = incomingLinks.map { inc ->
            val targetMediaId = mediaIdMap[inc.mediaId] ?: inc.mediaId
            val cur = linksByMedia[targetMediaId]
            when {
                cur == null -> inc.copy(mediaId = targetMediaId)
                !cur.service.equals(inc.service, ignoreCase = true) ->
                    if (inc.updatedAt > cur.updatedAt) inc.copy(mediaId = targetMediaId) else cur
                else -> {
                    val progress = maxOf(cur.progress, inc.progress)
                    val total = maxOf(cur.totalEpisodes, inc.totalEpisodes)
                    cur.copy(
                        progress = progress,
                        totalEpisodes = total,
                        status = if (total > 0 && progress >= total) "COMPLETED" else cur.status,
                        updatedAt = maxOf(cur.updatedAt, inc.updatedAt),
                    )
                }
            }
        }

        return MergePlan(
            mediaIdMap = mediaIdMap,
            mergedMedia = mediaToUpsert,
            mergedEpisodes = remappedEpisodes,
            mergedLibrary = mergedLibrary,
            mergedHistory = mergedHistory,
            mergedTrackerLinks = mergedLinks,
        )
    }

    private fun linkedListOfMedia(): MutableList<MediaEntity> = mutableListOf()

    private fun pickRicherStatus(current: String, incoming: String): String {
        fun rank(status: String): Int = when (status.uppercase()) {
            "COMPLETED" -> 6
            "REPEATING" -> 5
            "WATCHING" -> 4
            "PAUSED" -> 3
            "PLANNING" -> 2
            "DROPPED" -> 1
            else -> 0
        }
        return if (rank(incoming) > rank(current)) incoming else current
    }
}
