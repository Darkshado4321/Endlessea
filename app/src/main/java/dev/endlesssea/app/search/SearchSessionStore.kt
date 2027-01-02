package dev.endlesssea.app.search

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * §recherche-persistence — session de recherche qui survive à la navigation.
 *
 * Le [dev.endlesssea.app.ui.search.SearchViewModel] est lié à l'entrée de
 * pile de navigation : quand l'utilisateur ouvre une fiche puis revient
 * (ou bascule d'onglet), l'état de recherche (query saisi + source
 * sélectionnée) ne doit pas disparaître. Ce magasin singleton, persistant
 * en [SharedPreferences], est la source de vérité qui restaure l'état
 * même si le ViewModel est recréé.
 *
 * Priorité de restauration (dans [dev.endlesssea.app.ui.search.SearchScreen]) :
 *  1. valeur explicite passée par la navigation (route args) ;
 *  2. à défaut, la dernière valeur saisie par l'utilisateur (ici).
 * Aucune valeur n'est envoyée hors de l'appareil.
 */
@Singleton
class SearchSessionStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _lastQuery = MutableStateFlow(loadQuery())
    /** Dernier query saisi par l'utilisateur (pèse sur la restauration). */
    val lastQuery: StateFlow<String> = _lastQuery

    /** Ensemble des sources sélectionnées (vide = aucune restriction). */
    private val _lastSources = MutableStateFlow(loadSources())
    val lastSources: StateFlow<Set<String>> = _lastSources

    /** Dernière source unique, ou [ALL] si plusieurs/aucune. */
    val lastSource: StateFlow<String> = _lastSources.map { it.singleOrNull() ?: ALL }

    /** Enregistre le query saisi ; persiste même s'il est vide (nettoyage). */
    fun saveQuery(query: String) {
        _lastQuery.value = query
        runCatching {
            prefs.edit().putString(KEY_QUERY, query).apply()
        }
    }

    /** Enregistre l'ensemble des sources sélectionnées (vide = aucune). */
    fun saveSources(sources: Set<String>) {
        val value = sources.toSortedSet()
        _lastSources.value = value
        runCatching {
            prefs.edit().putString(KEY_SOURCES, value.joinToString(",")).apply()
        }
    }

    /** Oublie toute session (recherche + sources). */
    fun clear() {
        _lastQuery.value = ""
        _lastSources.value = emptySet()
        runCatching {
            prefs.edit().remove(KEY_QUERY).remove(KEY_SOURCES).apply()
        }
    }

    private fun loadQuery(): String = runCatching {
        prefs.getString(KEY_QUERY, "") ?: ""
    }.getOrDefault("")

    private fun loadSources(): Set<String> = runCatching {
        prefs.getString(KEY_SOURCES, "")?.split(",")
            ?.mapNotNull { it.trim().takeIf { s -> s.isNotEmpty() } }
            ?.toSet() ?: emptySet()
    }.getOrDefault(emptySet())

    private companion object {
        const val PREFS_NAME = "es_search_session"
        const val KEY_QUERY = "last_query"
        const val KEY_SOURCES = "last_sources"
        const val ALL = "ALL"
    }
}
