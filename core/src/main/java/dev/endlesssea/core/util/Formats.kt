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
    fun percent(value: Double, decimals: Int): String =
        nombreAvecDecimales(value, decimals) + " %"

    /** Variante à 1 décimale (la plus courante dans l'app). */
    fun percent1(value: Double): String = percent(value, 1)

    /** Variante sans décimale. */
    fun percent0(value: Double): String = percent(value, 0)

    /** Formatte une taille Ko en chaîne (1 décimale si nécessaire). */
    fun kilobytes(kb: Double): String {
        val v = kb.toInt().coerceAtLeast(1)
        return v.toString() + " Ko"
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
    fun megabytes(mb: Double): String = nombreAvecDecimales(mb, 1) + " Mo"

    /** Formatte `value` avec [decimals] décimales + un suffixe (ex. `12.3 Mo`). */
    fun decimal(value: Double, decimals: Int, suffix: String): String =
        nombreAvecDecimales(value, decimals) + suffix

    /**
     * Nombre à [decimals] décimales, **point** décimal quelle que soit la
     * locale. La version d'origine appelait `toString` avec une locale, ce qui
     * n'existe pas en Kotlin (`toString()` n'accepte aucun argument) : le
     * module `:core` ne compilait plus. Écrit à la main pour ne pas construire
     * de `Formatter` (c'était tout l'objet de cette classe). Arrondi identique
     * à `Math.round`, demi vers le haut.
     */
    private fun nombreAvecDecimales(value: Double, decimals: Int): String {
        if (!value.isFinite()) return value.toString()
        val d = decimals.coerceAtLeast(0)
        if (d == 0) return Math.round(value).toString()
        var factor = 1L
        repeat(d) { factor *= 10L }
        val arrondi = Math.round(value * factor)
        val negatif = arrondi < 0
        val abs = Math.abs(arrondi)
        val entiere = abs / factor
        val reste = (abs % factor).toString().padStart(d, '0')
        return (if (negatif) "-" else "") + entiere.toString() + "." + reste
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
            val raw = v.toString(16)
            for (i in 0 until minLen - raw.length) sb.append('0')
            return sb.append(raw).toString()
        }
        var hex = v.toString(16)
        while (hex.length < minLen) { hex = "0" + hex }
        return hex
    }

    // --- Variantes Float -------------------------------------------------
    // L'UI manipule des Float (fréquence d'images, vitesse, secondes de
    // générique). Sans ces surcharges, chaque appel devait écrire
    // `.toDouble()` et un oubli cassait la compilation du module appelant.

    fun percent(value: Float, decimals: Int): String = percent(value.toDouble(), decimals)
    fun percent1(value: Float): String = percent(value.toDouble(), 1)
    fun percent0(value: Float): String = percent(value.toDouble(), 0)
    fun kilobytes(kb: Float): String = kilobytes(kb.toDouble())
    fun megabytes(mb: Float): String = megabytes(mb.toDouble())
    fun decimal(value: Float, decimals: Int, suffix: String): String = decimal(value.toDouble(), decimals, suffix)
    fun decimal1(value: Float, suffix: String): String = decimal1(value.toDouble(), suffix)
    fun speed(value: Float): String = speed(value.toDouble())
    fun seconds(value: Float): String = seconds(value.toDouble())
}
