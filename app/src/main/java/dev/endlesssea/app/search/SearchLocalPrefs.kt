package dev.endlesssea.app.search

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton

/**
 * §es-230 (tranche 3) — préférences locales propres à la recherche
 * (fichier dédié, `AppPrefs` intact) : mots-clés bloqués de l'utilisateur.
 * Aucune valeur par défaut, rien ne quitte l'appareil.
 */
@Singleton
class SearchLocalPrefs @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _blockedKeywords = MutableStateFlow(loadKeywords())
    val blockedKeywords: StateFlow<List<String>> = _blockedKeywords

    /** Ajoute un mot-clé nettoyé ; faux si rejeté (doublon, trop court, plein). */
    fun addBlockedKeyword(raw: String): Boolean {
        val clean = KeywordBlacklist.sanitize(raw, _blockedKeywords.value) ?: return false
        persist(_blockedKeywords.value + clean)
        return true
    }

    fun removeBlockedKeyword(keyword: String) {
        persist(_blockedKeywords.value.filterNot { it == keyword })
    }

    fun clearBlockedKeywords() = persist(emptyList())

    private fun persist(keywords: List<String>) {
        _blockedKeywords.value = keywords
        runCatching {
            val arr = JSONArray()
            keywords.forEach { arr.put(it) }
            prefs.edit().putString(KEY_BLOCKED_KEYWORDS, arr.toString()).apply()
        }
    }

    private fun loadKeywords(): List<String> = runCatching {
        val raw = prefs.getString(KEY_BLOCKED_KEYWORDS, null) ?: return@runCatching emptyList()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { add(it) }
            }
        }.distinct().take(KeywordBlacklist.MAX_KEYWORDS)
    }.getOrDefault(emptyList())

    private companion object {
        const val PREFS_NAME = "es_search_local"
        const val KEY_BLOCKED_KEYWORDS = "blocked_keywords_json"
    }
}
