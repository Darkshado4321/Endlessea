package dev.endlesssea.app.max13e

import java.text.Normalizer

/**
 * Chantier 13-E — rendre les Paramètres trouvables sans les gonfler.
 *
 * Trois aides pures, toutes locales (zéro télémétrie) :
 *  - synonymes de recherche (« nuit » → sombre, « son » → audio…) ;
 *  - suggestion orthographique quand rien ne correspond (« vouliez-vous
 *    dire… ») au lieu d'une impasse ;
 *  - catégories récentes (reprendre où l'on était) + tâches guidées
 *    (« Je veux… ») pour le mode Simple.
 */
object SettingsSynonyms {

    // §optimisation-vitesse : Regex pré-compilés une fois. [normalize]/[expand]
    // sont appelés à chaque frappe dans la recherche de l'aide.
    private val reMarks = Regex("""\p{M}+""")
    private val reWhitespace = Regex("""\s+""")

    /** Mot tapé (normalisé) → mots du vocabulaire des réglages. */
    val map: Map<String, List<String>> = mapOf(
        "nuit" to listOf("sombre", "amoled"),
        "noir" to listOf("sombre", "amoled"),
        "son" to listOf("audio"),
        "voix" to listOf("audio", "langue"),
        "texte" to listOf("sous-titres", "police"),
        "ecriture" to listOf("police", "typographie"),
        "taille" to listOf("echelle", "densite", "carte"),
        "gros" to listOf("echelle", "zoom"),
        "petit" to listOf("echelle", "densite"),
        "enfant" to listOf("profil", "verrouillage", "pin"),
        "code" to listOf("pin", "verrouillage"),
        "motdepasse" to listOf("pin", "verrouillage", "secret"),
        "espace" to listOf("stockage", "dossier", "telechargements"),
        "memoire" to listOf("stockage", "cache"),
        "internet" to listOf("reseau", "wifi", "proxy", "dns"),
        "lent" to listOf("performance", "animations", "flou"),
        "batterie" to listOf("economie", "amoled", "animations"),
        "yeux" to listOf("contraste", "sombre", "luminosite"),
        "lire" to listOf("lisibilite", "contraste", "police"),
        "verre" to listOf("glass", "liquide", "flou"),
        "transparent" to listOf("verre", "glass", "translucide"),
        "flou" to listOf("blur", "verre", "halo"),
        "reflet" to listOf("liquide", "glass", "halo"),
        "neon" to listOf("halo", "glow", "bloom"),
        "aurora" to listOf("fond", "degrade", "halo"),
        "sauvegarder" to listOf("sauvegarde", "exporter"),
        "restaurer" to listOf("sauvegarde", "importer"),
        "source" to listOf("extensions", "depot"),
        "plugin" to listOf("extensions"),
        "addon" to listOf("extensions"),
    )

    fun normalize(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(reMarks, "")
            .lowercase()
            .replace("-", "")

    /** Requête augmentée des synonymes de chaque mot (dédoublonnée). */
    fun expand(query: String): List<String> {
        val tokens = normalize(query).trim().split(reWhitespace).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        tokens.forEach { token ->
            out += token
            map[token]?.forEach { out += normalize(it) }
        }
        return out.toList()
    }
}

object SettingsFuzzy {
    /** Distance de Levenshtein bornée (sort tôt au-delà de [max]). */
    fun distance(a: String, b: String, max: Int = 2): Int {
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                rowMin = minOf(rowMin, cur[j])
            }
            if (rowMin > max) return max + 1
            prev = cur
        }
        return prev[b.length]
    }

    /**
     * Meilleure suggestion pour un mot sans résultat, parmi [vocabulary]
     * (titres/mots-clés normalisés). Null si rien d'assez proche : mieux
     * vaut pas de suggestion qu'une suggestion fausse.
     */
    fun suggest(word: String, vocabulary: Collection<String>): String? {
        val w = SettingsSynonyms.normalize(word).trim()
        if (w.length < 4) return null
        val limit = if (w.length >= 7) 2 else 1
        return vocabulary.asSequence()
            .map { SettingsSynonyms.normalize(it) }
            .filter { it.length >= 4 && it != w }
            .map { it to distance(w, it, limit) }
            .filter { it.second <= limit }
            .minWithOrNull(compareBy({ it.second }, { kotlin.math.abs(it.first.length - w.length) }, { it.first }))
            ?.first
    }
}

/** Catégories récemment ouvertes, persistées localement en une chaîne bornée. */
object RecentSettings {
    const val MAX = 4
    private const val SEP = ","

    fun decode(raw: String?): List<String> =
        raw.orEmpty().split(SEP).map { it.trim() }.filter { it.isNotEmpty() }
            .distinct().take(MAX)

    /** [id] passe en tête, doublons retirés, liste bornée. */
    fun push(raw: String?, id: String): String =
        (listOf(id.trim()) + decode(raw)).filter { it.isNotEmpty() }
            .distinct().take(MAX).joinToString(SEP)
}

/** Tâche guidée du mode Simple : un but, pas un nom de réglage. */
data class GuidedTask(
    val id: String,
    val label: String,
    val doorId: String,
    val subPart: String,
    val rowTag: String? = null,
)

object GuidedTasks {
    val all: List<GuidedTask> = listOf(
        GuidedTask("task_subs", "Changer les sous-titres", "playback", "langues"),
        GuidedTask("task_look", "Changer l'apparence (verre, couleurs)", "look", "look"),
        GuidedTask("task_materials", "Essayer un matériau (liquide, néon…)", "look", "look", "materials_studio_card"),
        GuidedTask("task_downloads", "Télécharger pour regarder hors ligne", "downloads", "downloads"),
        GuidedTask("task_sources", "Ajouter ou gérer mes sources", "sources", "sources"),
        GuidedTask("task_backup", "Sauvegarder mes données", "data", "data", "settings_export_backup_row"),
        GuidedTask("task_readable", "Rendre le texte plus lisible", "look", "look", "materials_studio_card"),
    )
}
