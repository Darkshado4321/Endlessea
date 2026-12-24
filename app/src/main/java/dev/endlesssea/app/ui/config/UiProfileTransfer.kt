package dev.endlesssea.app.ui.config

import dev.endlesssea.app.ui.styles.StyleFamilies
import org.json.JSONObject

/**
 * §es-024 tranche 2 — import/export `.esui.json` du document
 * d'interface, logique **pure** (aucune ecriture ici).
 *
 * Format exporte (enveloppe + document) :
 * ```
 * {"format":"endless-sea-ui-profile","formatVersion":1,"app":"EndlessSea",
 *  "name":"…","document":{ … UiProfileDocument … }}
 * ```
 * Un document nu (sans enveloppe, tel que persiste par [UiConfigStore])
 * est aussi accepte a l'import.
 *
 * Garanties :
 *  - plafond 256 Kio verifie **avant** tout parsing ;
 *  - validation transactionnelle : [previewImport] ne produit un
 *    document candidat que si tout est structurellement sain ; sinon
 *    candidat `null` + erreurs, et l'appelant n'ecrit rien ;
 *  - apercu avant application : candidat + [ResolvedUiConfig] resolue,
 *    sans aucune ecriture ;
 *  - aucun secret ni URI locale exporte : voir [SENSITIVE_PARAM_KEYS],
 *    [EXPORTABLE_PRESERVED_KEYS] et le filtrage des valeurs `scheme://`.
 *    Le meme filtrage s'applique a l'import (un fichier recu ne peut pas
 *    deposer de secret ni d'URI dans le document) ;
 *  - variante inconnue -> repli par famille sur le defaut effectif,
 *    alias -> forme canonique, famille inconnue -> conservee dans le
 *    document (version future) mais listee ; tout est dans le rapport.
 */
object UiProfileTransfer {

    const val FORMAT = "endless-sea-ui-profile"
    const val FORMAT_VERSION = 1
    const val APP_NAME = "EndlessSea"
    const val FILE_EXTENSION = ".esui.json"
    const val MAX_BYTES = UiProfileDocument.MAX_SERIALIZED_BYTES

    /**
     * Seules charges `preserved` exportables/importables : reglages fins
     * de carte et preferences de rangees d'accueil, sans secret ni URI.
     * Toute autre cle preserved est retiree et listee dans le rapport.
     */
    val EXPORTABLE_PRESERVED_KEYS: Set<String> =
        setOf("card_spec_json", "home_section_prefs")

    /**
     * Cles de parametres jamais exportees ni importees (en plus du
     * filtrage par motifs ci-dessous) : image de fond locale en tete.
     */
    val SENSITIVE_PARAM_KEYS: Set<String> = setOf(
        "bg_image_uri", "bg_image_present",
    )

    /** Motifs de cles sensibles : secret, jeton, URI, identifiant prive. */
    private val SENSITIVE_KEY_MARKERS = listOf(
        "uri", "url", "token", "secret", "password", "passwd", "pin",
        "cookie", "auth", "api_key", "apikey", "private", "credential",
    )

    private val URI_VALUE = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*", RegexOption.DOT_MATCHES_ALL)

    fun isSensitiveParamKey(key: String): Boolean {
        val k = key.lowercase()
        return k in SENSITIVE_PARAM_KEYS || SENSITIVE_KEY_MARKERS.any { it in k }
    }

    fun isSensitiveValue(value: String): Boolean = URI_VALUE.matches(value.trim())

    /**
     * Document assaini pour export : preserved hors liste blanche retire,
     * parametres sensibles ou a valeur URI retires. Rend aussi la liste
     * des cles retirees (`preserved:<cle>`, `<famille>.<cle>`).
     */
    fun sanitizedForExport(document: UiProfileDocument): Pair<UiProfileDocument, List<String>> {
        val stripped = mutableListOf<String>()
        val preserved = document.preserved.filterKeys { key ->
            (key in EXPORTABLE_PRESERVED_KEYS).also { if (!it) stripped += "preserved:$key" }
        }
        val params = LinkedHashMap<String, Map<String, String>>()
        for ((familyId, values) in document.params) {
            val kept = values.filter { (k, v) ->
                val ok = !isSensitiveParamKey(k) && !isSensitiveValue(v)
                if (!ok) stripped += "$familyId.$k"
                ok
            }
            if (kept.isNotEmpty()) params[familyId] = kept
        }
        return document.copy(params = params, preserved = preserved) to stripped.sorted()
    }

    /** Serialise l'enveloppe `.esui.json` (deterministe, sans horodatage). */
    fun export(document: UiProfileDocument, name: String? = null): String {
        val (clean, _) = sanitizedForExport(document)
        val exportName = name?.trim()?.ifBlank { null } ?: clean.name
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("formatVersion", FORMAT_VERSION)
        root.put("app", APP_NAME)
        root.put("name", exportName)
        root.put(
            "document",
            JSONObject(UiProfileDocumentCodec.encode(clean.copy(name = exportName))),
        )
        return root.toString()
    }

    /**
     * Valide un texte importe et produit l'apercu (candidat + config
     * resolue + rapport), **sans rien ecrire**. Erreur dure (trop gros,
     * JSON illisible, format/version inconnus, document invalide) :
     * candidat `null`, erreurs listees, aucun changement a appliquer.
     */
    fun previewImport(raw: String?): UiImportPreview {
        val errors = mutableListOf<String>()
        if (raw.isNullOrBlank()) {
            return UiImportPreview(null, null, UiImportReport(errors = listOf("fichier vide")))
        }
        val bytes = raw.toByteArray(Charsets.UTF_8).size
        if (bytes > MAX_BYTES) {
            return UiImportPreview(
                null, null,
                UiImportReport(errors = listOf("fichier trop gros : $bytes octets > $MAX_BYTES")),
            )
        }
        val root = runCatching { JSONObject(raw) }.getOrNull()
            ?: return UiImportPreview(
                null, null,
                UiImportReport(errors = listOf("JSON illisible")),
            )

        val ignored = mutableListOf<String>()
        var envelopeName: String? = null
        val documentJson: JSONObject = if (root.has("document") || root.has("format")) {
            val format = root.optString("format", "")
            if (format != FORMAT) {
                errors += "format inconnu : « $format »"
            }
            val version = root.optInt("formatVersion", -1)
            if (version < 1 || version > FORMAT_VERSION) {
                errors += "version de format non prise en charge : $version"
            }
            envelopeName = root.optString("name", "").ifBlank { null }
            root.keys().forEach { key ->
                if (key !in setOf("format", "formatVersion", "app", "name", "document")) {
                    ignored += key
                }
            }
            root.optJSONObject("document") ?: run {
                errors += "document absent"
                JSONObject()
            }
        } else {
            // Document nu (forme persistee) accepte tel quel.
            root
        }
        if (errors.isNotEmpty()) {
            return UiImportPreview(null, null, UiImportReport(errors = errors, ignoredKeys = ignored))
        }

        val schemaVersion = documentJson.optInt("schemaVersion", -1)
        if (schemaVersion < 1 || schemaVersion > UiProfileDocument.CURRENT_SCHEMA_VERSION) {
            return UiImportPreview(
                null, null,
                UiImportReport(
                    errors = listOf("version de schema non prise en charge : $schemaVersion"),
                    ignoredKeys = ignored,
                ),
            )
        }
        documentJson.keys().forEach { key ->
            if (key !in setOf("schemaVersion", "id", "name", "basePresetId", "choices", "params", "preserved")) {
                ignored += "document.$key"
            }
        }
        // Types stricts sur les sections connues : une section du mauvais
        // type est une erreur, pas un silence (transactionnel).
        for (section in listOf("choices", "params", "preserved")) {
            if (documentJson.has(section) && documentJson.optJSONObject(section) == null) {
                errors += "section « $section » invalide"
            }
        }
        if (errors.isNotEmpty()) {
            return UiImportPreview(null, null, UiImportReport(errors = errors, ignoredKeys = ignored))
        }

        val applied = LinkedHashMap<String, String>()
        val fallbacks = mutableListOf<UiImportFallback>()
        val aliases = mutableListOf<UiImportAlias>()
        val unknownFamilies = mutableListOf<String>()
        val choices = LinkedHashMap<String, String>()
        val rawChoices = documentJson.optJSONObject("choices")
        rawChoices?.keys()?.forEach { familyId ->
            val variant = rawChoices.opt(familyId)
            if (variant !is String) {
                ignored += "choices.$familyId"
                return@forEach
            }
            val family = StyleFamilies.byId(familyId)
            if (family == null) {
                // Conservee pour une version future, ignoree a la resolution.
                unknownFamilies += familyId
                choices[familyId] = variant
                return@forEach
            }
            val aliasTarget = family.aliasTarget(variant)
            when {
                family.isKnown(variant) -> {
                    choices[familyId] = variant.trim()
                    applied[familyId] = variant.trim()
                }
                aliasTarget != null -> {
                    choices[familyId] = aliasTarget
                    applied[familyId] = aliasTarget
                    aliases += UiImportAlias(familyId, variant.trim(), aliasTarget)
                }
                else -> {
                    val fallback = UiConfigResolver.effectiveDefault(family)
                    choices[familyId] = fallback
                    applied[familyId] = fallback
                    fallbacks += UiImportFallback(familyId, variant.trim(), fallback)
                }
            }
        }

        val stripped = mutableListOf<String>()
        val params = LinkedHashMap<String, Map<String, String>>()
        val rawParams = documentJson.optJSONObject("params")
        rawParams?.keys()?.forEach { familyId ->
            val values = rawParams.optJSONObject(familyId)
            if (values == null) {
                ignored += "params.$familyId"
                return@forEach
            }
            if (StyleFamilies.byId(familyId) == null && familyId != "theme") {
                unknownFamilies += familyId
            }
            val kept = LinkedHashMap<String, String>()
            values.keys().forEach { key ->
                val value = values.opt(key)
                when {
                    value !is String -> ignored += "params.$familyId.$key"
                    isSensitiveParamKey(key) || isSensitiveValue(value) ->
                        stripped += "$familyId.$key"
                    else -> kept[key] = value
                }
            }
            if (kept.isNotEmpty()) params[familyId] = kept
        }

        val preserved = LinkedHashMap<String, String>()
        val rawPreserved = documentJson.optJSONObject("preserved")
        rawPreserved?.keys()?.forEach { key ->
            val value = rawPreserved.opt(key)
            when {
                value !is String -> ignored += "preserved.$key"
                key !in EXPORTABLE_PRESERVED_KEYS -> stripped += "preserved:$key"
                else -> preserved[key] = value
            }
        }

        val basePresetId = documentJson.optString("basePresetId", "").ifBlank { null }
        val candidate = UiProfileDocument(
            schemaVersion = schemaVersion,
            id = documentJson.optString("id", "user:current").ifBlank { "user:current" },
            name = envelopeName ?: documentJson.optString("name", ""),
            basePresetId = basePresetId,
            choices = choices,
            params = params,
            preserved = preserved,
        )
        val report = UiImportReport(
            appliedChoices = applied,
            fallbacks = fallbacks,
            aliasesResolved = aliases,
            unknownFamilies = unknownFamilies.distinct().sorted(),
            unknownPresetId = basePresetId?.takeIf { UiPresets.byId(it) == null },
            ignoredKeys = ignored.sorted(),
            strippedSensitiveKeys = stripped.sorted(),
        )
        return UiImportPreview(
            candidate = candidate,
            resolved = UiConfigResolver.resolve(candidate),
            report = report,
        )
    }
}

/** Apercu d'import : candidat et config resolue, rien n'est encore ecrit. */
data class UiImportPreview(
    val candidate: UiProfileDocument?,
    val resolved: ResolvedUiConfig?,
    val report: UiImportReport,
) {
    val isApplicable: Boolean get() = candidate != null && report.errors.isEmpty()
}

/** Rapport structure d'import/export, affichable tel quel. */
data class UiImportReport(
    /** famille -> variante effectivement appliquee (apres repli/alias). */
    val appliedChoices: Map<String, String> = emptyMap(),
    /** variantes inconnues retombees sur le defaut de leur famille. */
    val fallbacks: List<UiImportFallback> = emptyList(),
    /** anciens identifiants resolus vers leur forme canonique. */
    val aliasesResolved: List<UiImportAlias> = emptyList(),
    /** familles inconnues conservees dans le document, sans effet. */
    val unknownFamilies: List<String> = emptyList(),
    /** preset de base inconnu (conserve, aucun ecart calcule). */
    val unknownPresetId: String? = null,
    /** cles ignorees (inconnues ou du mauvais type). */
    val ignoredKeys: List<String> = emptyList(),
    /** cles sensibles retirees (secret/URI), jamais importees/exportees. */
    val strippedSensitiveKeys: List<String> = emptyList(),
    /** erreurs dures : candidat absent, aucun changement. */
    val errors: List<String> = emptyList(),
)

data class UiImportFallback(
    val familyId: String,
    val requestedVariant: String,
    val appliedVariant: String,
)

data class UiImportAlias(
    val familyId: String,
    val fromVariant: String,
    val toVariant: String,
)
