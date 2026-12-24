package dev.endlesssea.app.ui.config

import org.json.JSONObject

/**
 * §es-020 — document d'interface versionne, tel qu'il est persiste.
 *
 * C'est la forme **éparse** (sparse) du modele composable : on ne stocke
 * que les choix et parametres qui comptent, famille par famille
 * (`surface`, `navbar`, `card`, `player`… voir
 * [dev.endlesssea.app.ui.styles.StyleFamilies]). La resolution en config
 * complete et immuable est le travail de [UiConfigResolver], fonction
 * pure testee unitairement.
 *
 * Invariants :
 *  - aucun identifiant de variante n'est suppose valide ici : un document
 *    importe d'une version future peut nommer des variantes inconnues, la
 *    resolution retombe alors par famille sur le defaut effectif, jamais
 *    sur un ecran vide ;
 *  - [preserved] transporte verbatim des charges legacy opaques
 *    (`card_spec_json`, `home_section_prefs`) pour qu'aucun reglage
 *    2.0.29 ne soit perdu a la migration ni au rollback ;
 *  - jamais de secret, jamais d'URI SAF : l'image de fond personnalisee
 *    n'est representee que par un booleen de presence dans les parametres
 *    de la famille `background`, l'URI reste dans les preferences legacy.
 *
 * @param basePresetId preset d'origine, pour detecter l'ecart
 *   (« personnalise ») sans perdre le reste du bundle. `null` = origine
 *   inconnue (document issu de la migration, par exemple).
 */
data class UiProfileDocument(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val id: String = "user:current",
    val name: String = "",
    val basePresetId: String? = null,
    /** famille -> identifiant de variante choisi. */
    val choices: Map<String, String> = emptyMap(),
    /** famille -> (parametre -> valeur textuelle bornee a la resolution). */
    val params: Map<String, Map<String, String>> = emptyMap(),
    /** charges legacy opaques preservees telles quelles (rollback). */
    val preserved: Map<String, String> = emptyMap(),
) {
    fun withChoice(familyId: String, variantId: String): UiProfileDocument =
        copy(choices = choices + (familyId to variantId))

    fun withParam(familyId: String, key: String, value: String): UiProfileDocument =
        copy(params = params + (familyId to (params[familyId].orEmpty() + (key to value))))

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        /** Taille maximale d'un document serialise (import compris). */
        const val MAX_SERIALIZED_BYTES = 256 * 1024
    }
}

/**
 * Serialisation JSON du document. Deterministe (cles triees) pour que
 * l'aller-retour export/import soit stable et testable. Les champs
 * inconnus sont ignores a la lecture ; un document illisible, trop gros
 * ou d'une version future rend `null` — l'appelant garde alors l'etat
 * courant, aucun changement partiel.
 */
object UiProfileDocumentCodec {

    fun encode(document: UiProfileDocument): String {
        val root = JSONObject()
        root.put("schemaVersion", document.schemaVersion)
        root.put("id", document.id)
        root.put("name", document.name)
        document.basePresetId?.let { root.put("basePresetId", it) }
        root.put("choices", JSONObject().apply {
            document.choices.toSortedMap().forEach { (k, v) -> put(k, v) }
        })
        root.put("params", JSONObject().apply {
            document.params.toSortedMap().forEach { (family, values) ->
                put(family, JSONObject().apply {
                    values.toSortedMap().forEach { (k, v) -> put(k, v) }
                })
            }
        })
        root.put("preserved", JSONObject().apply {
            document.preserved.toSortedMap().forEach { (k, v) -> put(k, v) }
        })
        return root.toString()
    }

    fun decode(raw: String?): UiProfileDocument? {
        if (raw.isNullOrBlank()) return null
        if (raw.toByteArray(Charsets.UTF_8).size > UiProfileDocument.MAX_SERIALIZED_BYTES) return null
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val version = root.optInt("schemaVersion", -1)
        if (version < 1 || version > UiProfileDocument.CURRENT_SCHEMA_VERSION) return null
        fun stringMap(obj: JSONObject?): Map<String, String> {
            if (obj == null) return emptyMap()
            val out = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.opt(k)
                if (v is String) out[k] = v
            }
            return out
        }
        val params = LinkedHashMap<String, Map<String, String>>()
        root.optJSONObject("params")?.let { families ->
            val keys = families.keys()
            while (keys.hasNext()) {
                val family = keys.next()
                params[family] = stringMap(families.optJSONObject(family))
            }
        }
        return UiProfileDocument(
            schemaVersion = version,
            id = root.optString("id", "user:current").ifBlank { "user:current" },
            name = root.optString("name", ""),
            basePresetId = root.optString("basePresetId", "").ifBlank { null },
            choices = stringMap(root.optJSONObject("choices")),
            params = params,
            preserved = stringMap(root.optJSONObject("preserved")),
        )
    }
}
