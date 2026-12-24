package dev.endlesssea.extensions.loader

import dev.endlesssea.core.diag.EsLog
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cache LRU borné des documents HTML analysés via Jsoup pour le moteur QuickJS.
 * Évite de ré-analyser intégralement un document HTML volumineux à chaque appel
 * `html.select`, `html.selectFirst`, `html.text` ou `html.attr` sur la même page.
 */
internal class ParsedHtmlCache(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val maxTotalChars: Int = DEFAULT_MAX_TOTAL_CHARS,
) {
    data class Key(
        val length: Int,
        val hash: Int,
        val rawHtml: String,
        val baseUrl: String,
    )

    private val lock = Any()
    private val byKey = object : LinkedHashMap<Key, Document>(maxEntries + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Document>?): Boolean =
            size > maxEntries
    }
    private val byHandle = object : LinkedHashMap<String, Document>(maxEntries + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Document>?): Boolean =
            size > maxEntries
    }
    private var nextHandle = 1L

    var parseCount: Long = 0L
        private set

    fun parse(rawHtml: String, baseUrl: String = ""): Document {
        val trimmedBase = baseUrl.trim()
        val key = Key(rawHtml.length, rawHtml.hashCode(), rawHtml, trimmedBase)
        synchronized(lock) {
            byKey[key]?.let { return it }
            if (trimmedBase.isEmpty()) {
                val match = byKey.entries.firstOrNull { (k, _) ->
                    k.length == key.length && k.hash == key.hash && k.rawHtml == rawHtml
                }?.value
                if (match != null) return match
            }
        }
        val doc = Jsoup.parse(rawHtml, trimmedBase)
        synchronized(lock) {
            parseCount++
            // §chantier-E : borne en taille totale, pas seulement en nombre
            // d'entrées — 8 pages de 16 Mio retenaient >100 Mio par moteur.
            // Une page plus grande que le plafond n'est pas mise en cache.
            if (rawHtml.length <= maxTotalChars) {
                byKey[key] = doc
                var total = byKey.keys.sumOf { it.length }
                val iterator = byKey.entries.iterator()
                while (total > maxTotalChars && byKey.size > 1 && iterator.hasNext()) {
                    val eldest = iterator.next()
                    total -= eldest.key.length
                    iterator.remove()
                }
            }
        }
        return doc
    }

    fun registerHandle(rawHtml: String, baseUrl: String = ""): String {
        val doc = parse(rawHtml, baseUrl)
        return synchronized(lock) {
            val id = "doc_${nextHandle++}"
            byHandle[id] = doc
            id
        }
    }

    fun getByHandle(handle: String): Document? = synchronized(lock) { byHandle[handle] }

    fun clear() {
        synchronized(lock) {
            byKey.clear()
            byHandle.clear()
        }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 8
        const val DEFAULT_MAX_TOTAL_CHARS = 4 * 1024 * 1024
    }
}

/**
 * Pont cryptographique robuste pour [JsProviderEngine] avec journalisation diagnostique
 * et prise en charge des clés/IV encodées en `b64:`, `hex:` ou UTF-8 brut.
 */
internal class JsCryptoBridge(
    private val extensionId: String,
    private val errorLogger: (tag: String, source: String, msg: String, detail: String) -> Unit =
        { tag, source, msg, detail -> EsLog.e(tag, source, msg, detail, recoverable = true) },
) {
    fun hashHex(algo: String, input: String): String =
        // Entrées bornées : le pont ne doit pas hacher/déchiffrer des Mio.
        if (input.length > MAX_CRYPTO_INPUT_CHARS) "" else hashHexBounded(algo, input)

    private fun hashHexBounded(algo: String, input: String): String =
        MessageDigest.getInstance(algo).digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun decodeBase64Flexible(input: String): ByteArray {
        require(input.length <= MAX_CRYPTO_INPUT_CHARS) { "entrée crypto trop volumineuse" }
        val clean = input.trim().replace('-', '+').replace('_', '/')
        val padded = when (clean.length % 4) {
            2 -> "$clean=="
            3 -> "$clean="
            else -> clean
        }
        return Base64.getDecoder().decode(padded)
    }

    fun encodeBase64(input: String): String =
        Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))

    fun decodeBase64ToString(input: String): String = runCatching {
        String(decodeBase64Flexible(input), Charsets.UTF_8)
    }.onFailure { err ->
        errorLogger("JsEngine", extensionId, "Échec décodage Base64", err.javaClass.simpleName)
    }.getOrDefault("")

    fun hmacSha256(key: String, data: String): String = runCatching {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyOrIvBytes(key), "HmacSHA256"))
        mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }.onFailure { err ->
        errorLogger("JsEngine", extensionId, "Échec HMAC-SHA256", "${err.javaClass.simpleName}: ${err.message}")
    }.getOrDefault("")

    fun decryptAesCbc(cipherB64: String, keyStr: String, ivStr: String): String = runCatching {
        val cipherBytes = decodeBase64Flexible(cipherB64)
        val keyBytes = keyOrIvBytes(keyStr)
        val ivBytes = if (ivStr.isBlank()) ByteArray(16) else keyOrIvBytes(ivStr)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.onFailure { err ->
        errorLogger("JsEngine", extensionId, "Échec déchiffrement AES-CBC", "${err.javaClass.simpleName}: ${err.message}")
    }.getOrDefault("")

    fun decryptAesGcm(cipherB64: String, keyStr: String, ivStr: String, tagBits: Int): String = runCatching {
        val cipherBytes = decodeBase64Flexible(cipherB64)
        val keyBytes = keyOrIvBytes(keyStr)
        val ivBytes = keyOrIvBytes(ivStr)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(tagBits.coerceIn(96, 128), ivBytes))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.onFailure { err ->
        errorLogger("JsEngine", extensionId, "Échec déchiffrement AES-GCM", "${err.javaClass.simpleName}: ${err.message}")
    }.getOrDefault("")

    companion object {
        const val MAX_CRYPTO_INPUT_CHARS: Int = 2 * 1024 * 1024
    }

    internal fun keyOrIvBytes(raw: String): ByteArray = when {
        raw.startsWith("b64:", ignoreCase = true) -> decodeBase64Flexible(raw.substring(4))
        raw.startsWith("hex:", ignoreCase = true) -> decodeHex(raw.substring(4))
        else -> raw.toByteArray(Charsets.UTF_8)
    }

    private fun decodeHex(hex: String): ByteArray {
        val clean = hex.trim().replace(" ", "")
        require(clean.length % 2 == 0) { "Longueur hexadécimale invalide (${clean.length})" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
