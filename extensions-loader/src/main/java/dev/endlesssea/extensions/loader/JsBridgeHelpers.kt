package dev.endlesssea.extensions.loader

import dev.endlesssea.core.diag.EsLog
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.interfaces.ECPrivateKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import java.security.spec.PKCS8EncodedKeySpec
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
            byKey[key] = doc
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
        MessageDigest.getInstance(algo).digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun decodeBase64Flexible(input: String): ByteArray {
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

    fun encodeBase64Url(input: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(input.toByteArray(Charsets.UTF_8))

    fun encryptAesCbc(plain: String, keyStr: String, ivStr: String): String = runCatching {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        val iv = if (ivStr.isBlank()) ByteArray(16) else keyOrIvBytes(ivStr)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyOrIvBytes(keyStr), "AES"), IvParameterSpec(iv))
        Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }.onFailure { err ->
        errorLogger("JsEngine", extensionId, "Échec chiffrement AES-CBC", "${err.javaClass.simpleName}: ${err.message}")
    }.getOrDefault("")

    /** Generates an ephemeral P-256 pair as URL-safe PKCS#8/SPKI values. */
    fun generateP256KeyPair(): String = runCatching {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        val privateKey = pair.private.encoded.base64Url()
        val publicKey = pair.public.encoded.base64Url()
        "{\"privateKey\":\"$privateKey\",\"publicKey\":\"$publicKey\"}"
    }.onFailure { err ->
        errorLogger("JsEngine", extensionId, "Échec génération ECDSA", "${err.javaClass.simpleName}: ${err.message}")
    }.getOrDefault("")

    fun ecdsaSignP256(privateKey: String, payload: String, format: String = "raw"): String = runCatching {
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(parseP256PrivateKey(privateKey))
        signer.update(payload.toByteArray(Charsets.UTF_8))
        val der = signer.sign()
        (if (format.equals("der", true)) der else derToRawSignature(der)).base64Url()
    }.onFailure { err ->
        errorLogger("JsEngine", extensionId, "Échec signature ECDSA", "${err.javaClass.simpleName}: ${err.message}")
    }.getOrDefault("")

    fun ecdsaPublicKeyP256(privateKey: String): String = runCatching {
        val private = parseP256PrivateKey(privateKey) as ECPrivateKey
        val publicPoint = scalarMultiply(private.params.generator, private.s, private.params)
        KeyFactory.getInstance("EC")
            .generatePublic(ECPublicKeySpec(publicPoint, private.params))
            .encoded
            .base64Url()
    }.onFailure { err ->
        errorLogger("JsEngine", extensionId, "Échec clé publique ECDSA", "${err.javaClass.simpleName}: ${err.message}")
    }.getOrDefault("")

    private fun parseP256PrivateKey(value: String): java.security.PrivateKey {
        val encoded = when {
            value.startsWith("pkcs8:", true) -> decodeBase64Flexible(value.substring(6))
            value.startsWith("b64:", true) -> decodeBase64Flexible(value.substring(4))
            value.startsWith("hex:", true) -> decodeHex(value.substring(4))
            else -> decodeBase64Flexible(value)
        }
        val factory = KeyFactory.getInstance("EC")
        return if (encoded.size == 32) {
            factory.generatePrivate(ECPrivateKeySpec(BigInteger(1, encoded), p256Parameters()))
        } else {
            factory.generatePrivate(PKCS8EncodedKeySpec(encoded))
        }.also { key ->
            val params = (key as? ECPrivateKey)?.params ?: error("Clé EC invalide")
            require(params.order.bitLength() == 256) { "La clé doit utiliser P-256" }
        }
    }

    private fun p256Parameters(): ECParameterSpec =
        AlgorithmParameters.getInstance("EC").run {
            init(ECGenParameterSpec("secp256r1"))
            getParameterSpec(ECParameterSpec::class.java)
        }

    /** Double-and-add over the prime-field curve supplied by the JCA provider. */
    private fun scalarMultiply(base: ECPoint, scalar: BigInteger, params: ECParameterSpec): ECPoint {
        val prime = (params.curve.field as? ECFieldFp)?.p ?: error("Courbe binaire non prise en charge")
        val a = params.curve.a.mod(prime)
        var result: ECPoint? = null
        var addend: ECPoint? = base
        var k = scalar.mod(params.order)
        while (k.signum() > 0) {
            if (k.testBit(0)) result = addPoints(result, addend, a, prime)
            addend = addPoints(addend, addend, a, prime)
            k = k.shiftRight(1)
        }
        return result ?: error("Scalaire EC invalide")
    }

    private fun addPoints(left: ECPoint?, right: ECPoint?, a: BigInteger, prime: BigInteger): ECPoint? {
        if (left == null) return right
        if (right == null) return left
        val x1 = left.affineX.mod(prime)
        val y1 = left.affineY.mod(prime)
        val x2 = right.affineX.mod(prime)
        val y2 = right.affineY.mod(prime)
        if (x1 == x2 && y1.add(y2).mod(prime) == BigInteger.ZERO) return null
        val slope = if (x1 == x2 && y1 == y2) {
            if (y1 == BigInteger.ZERO) return null
            x1.multiply(x1).multiply(BigInteger.valueOf(3)).add(a)
                .multiply(y1.shiftLeft(1).modInverse(prime)).mod(prime)
        } else {
            y2.subtract(y1).mod(prime)
                .multiply(x2.subtract(x1).mod(prime).modInverse(prime)).mod(prime)
        }
        val x3 = slope.multiply(slope).subtract(x1).subtract(x2).mod(prime)
        val y3 = slope.multiply(x1.subtract(x3)).subtract(y1).mod(prime)
        return ECPoint(x3, y3)
    }

    private fun derToRawSignature(der: ByteArray): ByteArray {
        var offset = 0
        require(der.getOrNull(offset++) == 0x30.toByte()) { "Signature DER invalide" }
        val sequenceLength = readDerLength(der, offset)
        offset += sequenceLength.second
        require(sequenceLength.first == der.size - offset) { "Longueur DER invalide" }
        require(der.getOrNull(offset++) == 0x02.toByte()) { "Entier R manquant" }
        val rLength = readDerLength(der, offset)
        offset += rLength.second
        val r = der.copyOfRange(offset, offset + rLength.first)
        offset += rLength.first
        require(der.getOrNull(offset++) == 0x02.toByte()) { "Entier S manquant" }
        val sLength = readDerLength(der, offset)
        offset += sLength.second
        val s = der.copyOfRange(offset, offset + sLength.first)
        require(offset + sLength.first == der.size) { "Données DER restantes" }
        return unsigned32(r) + unsigned32(s)
    }

    private fun readDerLength(input: ByteArray, offset: Int): Pair<Int, Int> {
        val first = input.getOrNull(offset)?.toInt()?.and(0xFF) ?: error("Longueur DER absente")
        if (first and 0x80 == 0) return first to 1
        val count = first and 0x7F
        require(count in 1..2 && offset + count < input.size) { "Longueur DER non prise en charge" }
        var value = 0
        repeat(count) { index -> value = (value shl 8) or (input[offset + 1 + index].toInt() and 0xFF) }
        return value to (count + 1)
    }

    private fun unsigned32(value: ByteArray): ByteArray {
        val positive = value.dropWhile { it == 0.toByte() }.toByteArray()
        require(positive.size <= 32) { "Entier ECDSA trop long" }
        return ByteArray(32 - positive.size) + positive
    }

    private fun ByteArray.base64Url(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(this)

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
