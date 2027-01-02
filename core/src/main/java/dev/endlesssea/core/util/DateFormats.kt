package dev.endlesssea.core.util

import java.text.SimpleDateFormat
import java.util.Locale

/**
 * §optimisation-vitesse : cache thread-safe de [SimpleDateFormat].
 *
 * [SimpleDateFormat] n'est pas thread-safe (son état interne est mutable),
 * donc on ne peut pas le partager entre fils. Mais en créer un nouveau à
 * chaque formatage coûte un lookup du fournisseur + une allocation —
 * un coût répété à chaque recomposition d'item de liste (téléchargements,
 * IPTV, dépôts…). Ce cache utilise un [ThreadLocal] par (pattern, locale),
 * donc chaque fil garde son instance réutilisable, sans verrou ni allocation
 * répétée.
 */
object DateFormats {

    private data class Key(val pattern: String, val locale: Locale)

    private val cache: ThreadLocal<MutableMap<Key, SimpleDateFormat>> =
        object : ThreadLocal<MutableMap<Key, SimpleDateFormat>>() {
            override fun initialValue(): MutableMap<Key, SimpleDateFormat> = mutableMapOf()
        }

    /** Formate [epochMs] avec le pattern/locale donnés, réutilisant l'instance du fil courant. */
    fun format(epochMs: Long, pattern: String, locale: Locale = Locale.getDefault()): String =
        get(pattern, locale).format(epochMs)

    /** Formate la date courante. */
    fun formatNow(pattern: String, locale: Locale = Locale.getDefault()): String =
        get(pattern, locale).format(java.util.Date())

    private fun get(pattern: String, locale: Locale): SimpleDateFormat {
        val map = cache.get()
        val key = Key(pattern, locale)
        return map[key] ?: SimpleDateFormat(pattern, locale).also { map[key] = it }
    }
}
