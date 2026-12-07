package dev.endlesssea.core.analytics

import java.io.IOException

/**
 * Classifies extension install/load errors into PII-free categories
 * without preserving URLs, file paths, tokens, or stack traces.
 */
object ExtensionErrorClassifier {

    fun classify(rawReason: String?, throwable: Throwable? = null): ExtensionErrorCategory {
        val msg = rawReason.orEmpty().lowercase()
        val exName = throwable?.javaClass?.simpleName.orEmpty().lowercase()

        if (msg.isBlank() && throwable == null) return ExtensionErrorCategory.UNKNOWN

        return when {
            msg.contains("checksum") || msg.contains("sha256") || msg.contains("empreinte") ->
                ExtensionErrorCategory.CHECKSUM_MISMATCH
            msg.contains("signer") || msg.contains("cert") || msg.contains("signature") ->
                ExtensionErrorCategory.SIGNATURE_OR_CERT
            msg.contains("apiversion") || msg.contains("incompatible") ->
                ExtensionErrorCategory.API_VERSION_INCOMPATIBLE
            msg.contains("invalid") || msg.contains("invalide") || msg.contains("manifest") ||
                msg.contains("json") || msg.contains("zip") || msg.contains("illisible") ->
                ExtensionErrorCategory.INVALID_PACKAGE_OR_MANIFEST
            msg.contains("http") || msg.contains("téléchargement") || msg.contains("telechargement") ||
                msg.contains("timeout") || msg.contains("dns") || msg.contains("network") ||
                msg.contains("réseau") || msg.contains("reseau") ||
                exName.contains("unknownhost") || exName.contains("socket") || exName.contains("ssl") ->
                ExtensionErrorCategory.NETWORK_OR_HTTP
            msg.contains("copie") || msg.contains("copy") || msg.contains("space") ||
                msg.contains("espace") || msg.contains("disk") || throwable is IOException ->
                ExtensionErrorCategory.IO_OR_STORAGE
            msg.contains("load failed") || msg.contains("chargement") ||
                exName.contains("classnotfound") || exName.contains("noclassdef") ||
                exName.contains("linkage") || exName.contains("verify") ->
                ExtensionErrorCategory.CLASS_LOAD_FAILURE
            else -> ExtensionErrorCategory.UNKNOWN
        }
    }

    /**
     * Strips URLs, file paths, and special characters so only a safe identifier token remains.
     */
    fun sanitizeExtensionKey(raw: String?): String {
        val cleaned = raw.orEmpty().trim()
        if (cleaned.isBlank()) return "unknown"
        if (cleaned.contains("://") || cleaned.contains('/') || cleaned.contains('\\')) {
            val tail = cleaned.substringAfterLast('/').substringAfterLast('\\')
                .substringBefore('?').substringBefore('#')
                .removeSuffix(".esx").removeSuffix(".json")
                .trim()
            return tail.replace(Regex("[^A-Za-z0-9._-]"), "_").take(64).ifBlank { "unknown" }
        }
        return cleaned.replace(Regex("[^A-Za-z0-9._-]"), "_").take(64).ifBlank { "unknown" }
    }
}
