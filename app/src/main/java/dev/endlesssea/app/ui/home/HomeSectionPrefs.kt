package dev.endlesssea.app.ui.home

import org.json.JSONArray
import org.json.JSONObject

/**
 * §accueil — préférences utilisateur par rangée d'accueil.
 *
 * Modèle repris de la référence (`HomeCatalogSettingsRepository`), qui sépare
 * nettement deux choses :
 *
 *  - la **définition** d'une rangée, recalculée à chaque démarrage à partir
 *    des extensions installées — elle n'est jamais persistée ;
 *  - la **préférence** de l'utilisateur sur cette rangée, persistée sous une
 *    clé stable.
 *
 * L'intérêt de cette séparation : désinstaller puis réinstaller une extension,
 * ou vider le cache des catalogues, ne perd ni l'ordre choisi, ni les rangées
 * masquées, ni les titres personnalisés. Une préférence dont la rangée a
 * disparu est simplement inerte, et reprend effet si la rangée revient.
 *
 * Couvre les cinq demandes du cahier des charges §1 : **choix** ([enabled]),
 * **ordre** ([order]), **ajout** (une nouvelle extension crée ses rangées),
 * **suppression** / **masquage** ([enabled]), auxquels s'ajoute le renommage
 * ([customTitle]).
 */
data class HomeSectionPref(
    /** Clé stable « <extension>:<catégorie> ». */
    val key: String,
    /** Titre choisi par l'utilisateur ; vide = titre d'origine. */
    val customTitle: String = "",
    /** Rangée visible sur l'accueil. */
    val enabled: Boolean = true,
    /** Rangée autorisée à alimenter le carrousel de tête. */
    val heroSource: Boolean = true,
    /** Rang d'affichage ; les rangées sans préférence passent après. */
    val order: Int = DEFAULT_ORDER,
) {
    companion object {
        /** Rang des rangées jamais réordonnées : après celles que l'on a classées. */
        const val DEFAULT_ORDER = Int.MAX_VALUE
    }
}

object HomeSectionPrefs {

    /** Clé d'une rangée. Stable : ne dépend que de l'extension et de la catégorie. */
    fun keyOf(sourcePkg: String, category: String): String = "$sourcePkg:$category"

    fun keyOf(row: HomeRowUi): String = keyOf(row.sourcePkg, row.category)

    /**
     * Applique les préférences à la liste des rangées construites par le modèle.
     *
     * Les rangées masquées disparaissent, les titres personnalisés remplacent
     * les titres d'origine, et l'ordre suit [HomeSectionPref.order] — à rang
     * égal, l'ordre d'arrivée est conservé, ce qui garde un résultat stable.
     */
    fun apply(rows: List<HomeRowUi>, prefs: Map<String, HomeSectionPref>): List<HomeRowUi> {
        if (prefs.isEmpty()) return rows
        return rows
            .mapNotNull { row ->
                val pref = prefs[keyOf(row)] ?: return@mapNotNull row
                if (!pref.enabled) return@mapNotNull null
                if (pref.customTitle.isBlank()) row else row.copy(title = pref.customTitle)
            }
            // `sortedBy` est stable : deux rangées de même rang conservent leur
            // ordre d'arrivée, donc l'accueil ne gigote pas d'un lancement à l'autre.
            .sortedBy { prefs[keyOf(it)]?.order ?: HomeSectionPref.DEFAULT_ORDER }
    }

    /** Rangées autorisées à alimenter le carrousel de tête. */
    fun heroSources(rows: List<HomeRowUi>, prefs: Map<String, HomeSectionPref>): List<HomeRowUi> =
        rows.filter { prefs[keyOf(it)]?.heroSource ?: true }

    /** Nombre maximal de sources distinctes alimentant la bannière de tête. */
    const val MAX_HERO_SOURCES = 2

    /**
     * Rangées qui alimentent réellement la bannière « à la une » (ES-031).
     *
     * Ordre et masquage de l'utilisateur appliqués d'abord ([apply]), puis
     * seules les rangées `heroSource` sont retenues, et au plus
     * [MAX_HERO_SOURCES] sources distinctes — les premières dans l'ordre
     * choisi. Sans ce plafond, la bannière mélangeait toutes les sources
     * et le réglage par rangée n'avait aucun effet observable. Plusieurs
     * catégories d'une même source comptent pour une source.
     */
    fun heroRows(
        rows: List<HomeRowUi>,
        prefs: Map<String, HomeSectionPref>,
        maxSources: Int = MAX_HERO_SOURCES,
    ): List<HomeRowUi> {
        val cap = maxSources.coerceAtLeast(0)
        if (cap == 0) return emptyList()
        val sources = LinkedHashSet<String>()
        return heroSources(apply(rows, prefs), prefs).filter { row ->
            when {
                row.sourcePkg in sources -> true
                sources.size < cap -> {
                    sources += row.sourcePkg
                    true
                }
                else -> false
            }
        }
    }

    /**
     * Active/désactive une rangée comme source de bannière, en préservant
     * ses autres préférences (titre, ordre, visibilité).
     */
    fun withHeroSource(
        prefs: Map<String, HomeSectionPref>,
        key: String,
        enabled: Boolean,
    ): Map<String, HomeSectionPref> {
        val current = prefs[key] ?: HomeSectionPref(key = key)
        return prefs + (key to current.copy(heroSource = enabled))
    }

    /** Titre personnalisé borné ; vide = retour au titre d'origine. */
    fun sanitizeTitle(title: String): String = title.trim().take(MAX_CUSTOM_TITLE)

    const val MAX_CUSTOM_TITLE = 80

    /**
     * Réordonne : déplace la rangée [key] à la position [targetIndex] dans la
     * liste visible, et renumérote tout le monde de 0 à n-1.
     *
     * On renumérote entièrement plutôt que d'insérer un rang intermédiaire :
     * cela évite les collisions et garde des rangs lisibles.
     */
    fun reorder(
        visibleKeys: List<String>,
        prefs: Map<String, HomeSectionPref>,
        key: String,
        targetIndex: Int,
    ): Map<String, HomeSectionPref> {
        val from = visibleKeys.indexOf(key)
        if (from < 0) return prefs
        val reordered = visibleKeys.toMutableList().apply {
            removeAt(from)
            add(targetIndex.coerceIn(0, size), key)
        }
        val updated = prefs.toMutableMap()
        reordered.forEachIndexed { index, k ->
            val current = updated[k] ?: HomeSectionPref(key = k)
            updated[k] = current.copy(order = index)
        }
        return updated
    }

    // --- Sérialisation -----------------------------------------------------
    //
    // JSON plutôt qu'une clé SharedPreferences par champ : une rangée ajoute
    // cinq valeurs, et le nombre de rangées dépend des extensions installées.

    fun toJson(prefs: Map<String, HomeSectionPref>): String {
        val array = JSONArray()
        prefs.values.sortedBy { it.order }.forEach { pref ->
            array.put(
                JSONObject()
                    .put("key", pref.key)
                    .put("customTitle", pref.customTitle)
                    .put("enabled", pref.enabled)
                    .put("heroSource", pref.heroSource)
                    .put("order", pref.order),
            )
        }
        return array.toString()
    }

    /**
     * Relit les préférences. Une entrée illisible est ignorée sans faire
     * échouer les autres : un réglage corrompu ne doit pas vider l'accueil.
     */
    fun fromJson(raw: String?): Map<String, HomeSectionPref> {
        if (raw.isNullOrBlank()) return emptyMap()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyMap()
        val result = LinkedHashMap<String, HomeSectionPref>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val key = obj.optString("key").takeIf { it.isNotBlank() } ?: continue
            result[key] = HomeSectionPref(
                key = key,
                customTitle = obj.optString("customTitle", ""),
                enabled = obj.optBoolean("enabled", true),
                heroSource = obj.optBoolean("heroSource", true),
                order = obj.optInt("order", HomeSectionPref.DEFAULT_ORDER),
            )
        }
        return result
    }
}
