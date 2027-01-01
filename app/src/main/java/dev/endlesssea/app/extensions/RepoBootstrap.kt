package dev.endlesssea.app.extensions

import dev.endlesssea.data.db.RepoDao
import dev.endlesssea.data.db.RepoEntity
import dev.endlesssea.app.di.AppPrefs

/**
 * The French extension index the project already publishes.
 *
 * Seeded **once**, on a fresh install only : [plan] receives the
 * `extension_repo_seeded` flag, which every bootstrap and every explicit
 * removal (`AppPrefs.forgetExtensionRepo`) sets. An emptied catalogue is
 * therefore a durable user choice and is never re-seeded (integration
 * tranches 5-6 ; before, clearing the list silently brought the
 * historical repository back at the next start, so no repository could
 * be removed for good).
 *
 * Migration : the flag already existed in 2.0.29 and was written by every
 * bootstrap/removal, so existing installs that emptied their list carry
 * `seeded = true` and are respected immediately. A restored old backup
 * without the flag and without repositories seeds once, then the flag
 * makes the choice durable.
 */
object RepoBootstrap {
    const val PLUGINS_FR =
        "https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/index.json"

    fun plan(saved: List<String>, inDatabase: List<String>, seeded: Boolean): List<String> {
        val known = (saved + inDatabase).map { it.trim() }.filter { it.startsWith("http") }.distinct()
        if (known.isEmpty() && !seeded) return listOf(PLUGINS_FR)
        return known
    }

    suspend fun ensure(dao: RepoDao, prefs: AppPrefs) {
        val existing = dao.all()
        val urls = plan(
            prefs.extensionRepos.value,
            existing.map { it.url },
            seeded = prefs.extensionRepoSeeded.value,
        )
        urls.filter { url -> existing.none { it.url == url } }.forEach { url ->
            dao.upsert(
                RepoEntity(
                    url = url,
                    name = if (url == PLUGINS_FR) "Endless Sea · Extensions FR" else url.substringAfterLast('/'),
                ),
            )
        }
        prefs.setExtensionRepos(urls)
        prefs.setExtensionRepoSeeded(true)
    }
}
