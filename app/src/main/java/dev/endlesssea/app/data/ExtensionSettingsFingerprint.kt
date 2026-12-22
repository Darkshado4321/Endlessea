package dev.endlesssea.app.data

import java.security.MessageDigest

/** Empreinte stable des réglages qui peuvent modifier catalogue, domaine ou langue d'une extension. */
object ExtensionSettingsFingerprint {
    fun of(values: Map<String, String>): String {
        if (values.isEmpty()) return "default"
        val digest = MessageDigest.getInstance("SHA-256")
        values.toSortedMap().forEach { (key, value) ->
            updatePart(digest, key)
            updatePart(digest, value)
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

    /** Préfixer par la taille évite les ambiguïtés comme {a=bc} et {ab=c}. */
    private fun updatePart(digest: MessageDigest, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        digest.update(bytes.size.toString().toByteArray(Charsets.US_ASCII))
        digest.update(0.toByte())
        digest.update(bytes)
        digest.update(0.toByte())
    }
}
