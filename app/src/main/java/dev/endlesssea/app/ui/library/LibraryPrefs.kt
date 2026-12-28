package dev.endlesssea.app.ui.library

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * §p6-bibliotheque — préférences dédiées de la bibliothèque (tranche 4).
 *
 * Magasin séparé (`es_library_p6`) plutôt que `AppPrefs`: le périmètre du
 * chantier bibliothèque ne touche pas au magasin global, et ces réglages
 * sont cloisonnés par profil (clé préfixée par l'id du profil). Ils sont
 * inclus dans la sauvegarde via des clés préfixées `es_p6_` injectées par
 * `AppBackupCoordinator` (voir [exportEntries]/[importEntries]) : aucune
 * valeur secrète ici (tris, vues, verrous de catégories sans code).
 *
 * Tri et vue sont persistés **par catégorie/onglet et par profil**: le
 * choix fait dans « Favoris » ne réécrit pas celui de « Tout ». À défaut de
 * choix local, le document UI (params `library`) puis les défauts
 * historiques font foi — aucun changement visuel sans action de
 * l'utilisateur.
 */
class LibraryPrefs(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun key(profileId: String, name: String) = "$profileId|$name"

    // ---------------------------------------------------------- titres masqués

    fun hiddenIds(profileId: String): Set<String> =
        prefs.getStringSet(key(profileId, "hidden_ids"), emptySet()).orEmpty()

    fun setHidden(profileId: String, mediaId: String, hidden: Boolean) {
        val ids = hiddenIds(profileId).toMutableSet()
        if (hidden) ids += mediaId else ids -= mediaId
        prefs.edit().putStringSet(key(profileId, "hidden_ids"), ids).apply()
    }

    // ---------------------------------------------------------- tri / vue

    fun sortFor(profileId: String, categoryKey: String): LibraryLayout.Sort? =
        LibraryLayout.parseSortByCategory(prefs.getString(key(profileId, "sorts"), null))[categoryKey]

    fun setSort(profileId: String, categoryKey: String, sort: LibraryLayout.Sort) {
        val current = LibraryLayout.parseSortByCategory(
            prefs.getString(key(profileId, "sorts"), null),
        ).toMutableMap()
        current[categoryKey] = sort
        prefs.edit()
            .putString(key(profileId, "sorts"), LibraryLayout.encodeSortByCategory(current))
            .apply()
    }

    fun sortDescending(profileId: String, categoryKey: String): Boolean? =
        prefs.getString(key(profileId, "sort_desc"), null)
            ?.split(';')
            ?.firstOrNull { it.substringBefore('=') == categoryKey }
            ?.substringAfter('=', "")
            ?.toBooleanStrictOrNull()

    fun setSortDescending(profileId: String, categoryKey: String, descending: Boolean?) {
        val entries = prefs.getString(key(profileId, "sort_desc"), null)
            ?.split(';')?.filter { it.isNotBlank() && it.substringBefore('=') != categoryKey }
            .orEmpty().toMutableList()
        if (descending != null) entries += "$categoryKey=$descending"
        prefs.edit().putString(key(profileId, "sort_desc"), entries.joinToString(";")).apply()
    }

    fun viewFor(profileId: String, categoryKey: String): String? =
        LibraryLayout.parseViewByCategory(prefs.getString(key(profileId, "views"), null))[categoryKey]

    fun setView(profileId: String, categoryKey: String, variant: String?) {
        val current = LibraryLayout.parseViewByCategory(
            prefs.getString(key(profileId, "views"), null),
        ).toMutableMap()
        if (variant == null || variant !in LibraryLayout.ALL) current.remove(categoryKey)
        else current[categoryKey] = variant
        prefs.edit()
            .putString(key(profileId, "views"), LibraryLayout.encodeViewByCategory(current))
            .apply()
    }

    fun grouping(profileId: String): LibraryLayout.Grouping =
        LibraryLayout.parseGrouping(prefs.getString(key(profileId, "grouping"), null))

    fun setGrouping(profileId: String, grouping: LibraryLayout.Grouping) {
        prefs.edit().putString(
            key(profileId, "grouping"),
            when (grouping) {
                LibraryLayout.Grouping.SOURCE -> "source"
                LibraryLayout.Grouping.SMART -> "smart"
                LibraryLayout.Grouping.CATEGORIES -> "categories"
            },
        ).apply()
    }

    /** Graine du tri aléatoire déterministe ; « Mélanger » l'incrémente. */
    fun randomSeed(profileId: String): Long =
        prefs.getLong(key(profileId, "random_seed"), DEFAULT_SEED)

    fun reshuffle(profileId: String): Long {
        val next = randomSeed(profileId) * 31L + 17L
        prefs.edit().putLong(key(profileId, "random_seed"), next).apply()
        return next
    }

    // ------------------------------------------- verrou de catégorie (ES-221)

    fun categoryLocks(profileId: String): List<CategoryLock> =
        CategoryLock.decode(prefs.getString(key(profileId, "category_locks"), null))

    fun setCategoryLock(profileId: String, lock: CategoryLock?) {
        val current = categoryLocks(profileId)
            .filterNot { it.category == lock?.category }
            .toMutableList()
        if (lock != null) current += lock
        prefs.edit()
            .putString(key(profileId, "category_locks"), CategoryLock.encode(current))
            .apply()
    }

    fun removeCategoryLock(profileId: String, category: String) {
        val current = categoryLocks(profileId).filterNot { it.category == category }
        prefs.edit()
            .putString(key(profileId, "category_locks"), CategoryLock.encode(current))
            .apply()
    }

    /** Suppression de profil : aucune préférence orpheline. */
    fun clearProfile(profileId: String) {
        val edit = prefs.edit()
        prefs.all.keys.filter { it.startsWith("$profileId|") }.forEach { edit.remove(it) }
        edit.apply()
    }

    // ------------------------------------------------------------- backup

    /** Entrées exportables (préfixées par le coordinateur de sauvegarde). */
    fun exportEntries(): Map<String, String> =
        prefs.all.entries.mapNotNull { (k, v) ->
            when (v) {
                is String -> k to v
                is Long -> k to "long:$v"
                else -> null
            }
        }.toMap()

    /**
     * Réimporte les entrées exportées. En fusion, les entrées locales
     * absentes du fichier sont conservées ; une clé présente dans le
     * fichier gagne (c'est le choix explicite de restaurer). Aucune clé
     * inconnue de forme invalide n'est écrite.
     */
    fun importEntries(entries: Map<String, String>, merge: Boolean) {
        val edit = prefs.edit()
        if (!merge) edit.clear()
        entries.forEach { (k, v) ->
            if ('|' !in k || k.length > 200) return@forEach
            if (v.startsWith("long:")) {
                v.removePrefix("long:").toLongOrNull()?.let { edit.putLong(k, it) }
            } else if (v.length <= 20_000) {
                edit.putString(k, v)
            }
        }
        edit.apply()
    }

    companion object {
        const val FILE = "es_library_p6"
        const val DEFAULT_SEED = 42L
    }
}

/**
 * §es-221 — verrou d'une catégorie de bibliothèque, éventuellement limité
 * à une plage horaire (heures locales, [startHour] inclus, [endHour]
 * exclu ; plage qui traverse minuit acceptée ; start == end = toujours
 * verrouillé). Le déverrouillage exige le code PIN du profil actif : sans
 * PIN défini sur le profil, le verrou est inerte et l'interface le dit —
 * on ne simule pas une protection qui n'existe pas.
 */
data class CategoryLock(
    val category: String,
    val startHour: Int = 0,
    val endHour: Int = 0,
) {
    fun isActiveAt(hour: Int): Boolean = isLockActive(startHour, endHour, hour)

    companion object {
        /** Logique pure de la plage horaire. */
        fun isLockActive(startHour: Int, endHour: Int, hour: Int): Boolean {
            val start = startHour.coerceIn(0, 23)
            val end = endHour.coerceIn(0, 23)
            val h = hour.coerceIn(0, 23)
            return when {
                start == end -> true // toujours
                start < end -> h in start until end
                else -> h >= start || h < end // traverse minuit
            }
        }

        fun encode(locks: List<CategoryLock>): String {
            val array = JSONArray()
            locks.forEach { lock ->
                array.put(
                    JSONObject()
                        .put("category", lock.category)
                        .put("start", lock.startHour)
                        .put("end", lock.endHour),
                )
            }
            return array.toString()
        }

        fun decode(raw: String?): List<CategoryLock> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { i ->
                    val o = array.optJSONObject(i) ?: return@mapNotNull null
                    val category = o.optString("category").takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    CategoryLock(
                        category = category,
                        startHour = o.optInt("start", 0).coerceIn(0, 23),
                        endHour = o.optInt("end", 0).coerceIn(0, 23),
                    )
                }.distinctBy { it.category }
            }.getOrDefault(emptyList())
        }
    }
}
