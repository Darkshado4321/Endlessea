package dev.endlesssea.core.util

import java.util.Locale

/**
 * §optimisation-vitesse : formateurs numériques légers.
 *
 * [String.format] construit un `Formatter` (lookup + allocation + parsing du
 * motif) à chaque appel — un coût répété dans les composables UI qui se
 * recomposent (statistiques d'extensions, tailles, taux de réussite…). Ces
 * fonctions produisent le même résultat (arrondi, séparateur décimal
 * indépendant de la locale pour des chiffres) sans `Formatter`.
 */
object Formats {

    /**
     * Formatte un taux (0..100) en pourcentage, ex. `42 %` (décimales=0) ou
     * `42.5 %` (décimales=1). Même arrondi que `"%.0f %%"` / `"%.1f %%"`.
     * Pour [decimals] == 0, on produit une chaîne entière (pas de « .0 »).
     */
    fun percent(value: Double, decimals: Int): String {
        return if (decimals <= 0) Math.round(value).toString() + " %"
        else {
            val factor = Math.pow(10.0, decimals.toDouble())
            (Math.round(value * factor) / factor).toString(Locale.US) + " %"
        }
    }

    /** Variante à 1 décimale (la plus courante dans l'app). */
    fun percent1(value: Double): String = percent(value, 1)

    /** Variante sans décimale. */
    fun percent0(value: Double): String = percent(value, 0)

    /** Formatte une taille Ko en chaîne (1 décimale si nécessaire). */
    fun kilobytes(kb: Double): String {
        val v = kb.toInt().coerceAtLeast(1)
        return v.toString(Locale.US) + " Ko"
    }

    /**
     * Formatte une taille en bytes en Ko/Mo/Go (chaîne complète), ex.
     * `12 Ko`, `12.3 Mo`, `1.2 Go`. Remplace `String.format(Locale.ROOT, …)`.
     */
    fun bytes(bytes: Long): String {
        if (bytes <= 0L) return "0 Ko"
        val kb = bytes / 1024.0
        return when {
            bytes >= 1L shl 30 -> megabytes(kb / 1024.0).replace(" Mo", " Go")
            bytes >= 1L shl 20 -> megabytes(kb / 1024.0)
            else -> kilobytes(kb)
        }
    }

    /** Formatte une taille en Mo (1 décimale), ex. `12.3 Mo`. */
    fun megabytes(mb: Double): String {
        val rounded = Math.round(mb * 10.0) / 10.0
        return rounded.toString(Locale.US) + " Mo"
    }

    /** Formatte `value` avec [decimals] décimales + un suffixe (ex. `12.3 Mo`). */
    fun decimal(value: Double, decimals: Int, suffix: String): String {
        return if (decimals <= 0) Math.round(value).toString() + suffix
        else {
            val factor = Math.pow(10.0, decimals.toDouble())
            (Math.round(value * factor) / factor).toString(Locale.US) + suffix
        }
    }

    /** Variante à 1 décimale + suffixe. */
    fun decimal1(value: Double, suffix: String): String = decimal(value, 1, suffix)

    /** Vitesse de lecture, ex. `1.50×`. */
    fun speed(value: Double): String = decimal(value, 2, "×")

    /** Durée en secondes à 3 décimales, ex. `12.345`. */
    fun seconds(value: Double): String = decimal(value, 3, "")

    /** Byte en hex à 2 chiffres, ex. `0A`. Remplace `String.format("%02X", …)`. */
    fun hexByte(b: Int): String {
        val v = b and 0xFF
        return if (v < 16) "0" + Integer.toHexString(v).uppercase(Locale.US)
        else Integer.toHexString(v).uppercase(Locale.US)
    }

    /**
     * Table de bytes en hex minuscule (comme `"%02x"`), sans `Formatter`.
     * Remplace `bytes.joinToString("") { "%02x".format(it) }` qui construisait
     * un `Formatter` PAR byte (ex. 32 Formatter par empreinte SHA-256).
     */
    fun toHexLower(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v < 16) sb.append('0')
            sb.append(Integer.toHexString(v))
        }
        return sb.toString()
    }

    /** Long en hex minuscule sur [minLen] chiffres (comme `"%0Nx"`), sans `Formatter`. */
    fun toHexLong(value: Long, minLen: Int): String {
        var v = value
        val sb = StringBuilder(minLen)
        // valeurs négatives : toHexString ne gère pas les signes comme %x
        if (v < 0L) {
            val raw = Long.toString(v, 16)
            for (i in 0 until minLen - raw.length) sb.append('0')
            return sb.append(raw).toString()
        }
        var hex = Long.toString(v, 16)
        while (hex.length < minLen) { hex = "0" + hex }
        return hex
    }
}
