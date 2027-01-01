package dev.endlesssea.extensions.api.manifest

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** assets/extension.json inside an.esx package (docs/en/04 §3). Unknown fields are ignored. */
@Serializable
data class ExtensionManifest(
    val id: String,
    val name: String,
    val version: Int,
    val versionName: String,
    val apiVersion: Int,
    val description: Map<String, String> = emptyMap(), // {"fr": "…", "en": "…"}
    val author: Author = Author(),
    val languages: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val iconUrl: String? = null,
    val entryClass: String? = null,        // required for compiled plugins
    val permissions: List<String> = emptyList(),
    /** Hôtes secondaires explicitement autorisés (API, CDN, WebSocket). */
    val networkHosts: List<String> = emptyList(),
    val capabilities: Capabilities = Capabilities(),
    val sourceUrl: String? = null,
    val nsfw: Boolean = false,
    /** §tranche14-O : captures déclarées (HTTPS), affichées dans le store. */
    val screenshots: List<String> = emptyList(),
    /** §tranche15-E : nouveautés de cette version, déclarées par l'auteur. */
    val changelog: String = "",
) {
    @Serializable
    data class Author(val name: String = "", val url: String? = null)

    @Serializable
    data class Capabilities(
        val search: Boolean = true,
        val servers: Boolean = true,
        val subtitles: Boolean = true,
        val downloads: Boolean = true,
        val auth: Boolean = false,
    )
}

/** One entry of a repository index.json (docs/en/04 §4). */
@Serializable
data class RepoExtensionEntry(
    val id: String,
    val name: String,
    val version: Int,
    val versionName: String,
    val apiVersion: Int,
    val author: ExtensionManifest.Author = ExtensionManifest.Author(),
    val description: Map<String, String> = emptyMap(),
    val languages: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val permissions: List<String> = emptyList(),
    val networkHosts: List<String> = emptyList(),
    val minAppVersion: Int = 1,
    val size: Long = 0,
    val iconUrl: String? = null,
    val apkUrl: String,                    // *.js, *.esx OR declarative *.json bundle
    val sha256: String,
    @SerialName("kind") val kind: String = "COMPILED", // COMPILED | DECLARATIVE | JS
    val nsfw: Boolean = false,
    /**
     * §corpus-J : adresse du site servi, déclarée par les dépôts réels dans
     * l'index (197/197 entrées du corpus audité) mais jusqu'ici jetée par le
     * parseur : l'écran Extensions retombait sur l'URL du dépôt, fausse pour
     * reconnaître l'origine d'une source avant installation.
     */
    val sourceUrl: String? = null,
    /**
     * Capacités déclarées dans l'index, ou `null` quand le dépôt n'en déclare
     * aucune (cas de tout le corpus audité). `null` ≠ « tout est supporté » :
     * l'UI ne doit pas promettre sous-titres/téléchargements sur cette base.
     */
    val capabilities: ExtensionManifest.Capabilities? = null,
    /** §tranche14-O : captures déclarées par le dépôt (HTTPS uniquement). */
    val screenshots: List<String> = emptyList(),
    /** §tranche15-E : nouveautés déclarées par le dépôt (bornées à la lecture). */
    val changelog: String = "",
)

@Serializable
data class RepositoryIndex(
    val name: String,
    val description: String = "",
    val url: String,
    /** §4 — icône du dépôt (optionnel ; champ ignoré par les vieux clients). */
    val iconUrl: String? = null,
    /** Version de publication de l'index (le corpus réel la publie : 76). 0 = non déclarée. */
    val version: Int = 0,
    /** Canal éditorial : STABLE, BETA, EXPERIMENTAL ou COMMUNITY. */
    val channel: String = "COMMUNITY",
    /** Date ISO déclarée de la dernière validation fonctionnelle du canal. */
    val verifiedAt: String? = null,
    val extensions: List<RepoExtensionEntry> = emptyList(),
)

/**
 * §corpus-J — identifiant d'extension sûr pour un chemin de fichier.
 *
 * L'id devient un nom de dossier (`extensions/<id>/<version>/`) : sans cette
 * validation, un manifeste `../../x` écrivait hors du dossier des extensions.
 * Le corpus réel n'utilise que `[a-z0-9.]`, on reste un peu plus large.
 */
object ExtensionIds {
    private val pattern = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$")

    fun isValid(id: String): Boolean =
        pattern.matches(id) && ".." !in id && !id.endsWith('.')
}

/** Shared, lenient parser used by the app and by tests. */
object ManifestParser {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    fun parseManifest(raw: String): ExtensionManifest = json.decodeFromString(raw)
    fun parseRepoIndex(raw: String): RepositoryIndex = json.decodeFromString(raw)

    /** Une entrée d'index écartée, avec la raison — jamais son nom (peut être adulte). */
    data class RejectedEntry(val position: Int, val reason: String)

    data class RepoIndexResult(
        val index: RepositoryIndex,
        /** Échantillon borné des rejets (raisons affichables). */
        val rejected: List<RejectedEntry> = emptyList(),
        val duplicatesDropped: Int = 0,
        /** Nombre total d'entrées écartées, échantillon ou non. */
        val rejectedTotal: Int = rejected.size,
    )

    /**
     * §corpus-J — lecture tolérante d'un index de dépôt.
     *
     * Avant : une seule entrée malformée (champ manquant, type inattendu)
     * faisait échouer la désérialisation de TOUT l'index — un dépôt de
     * 197 extensions disparaissait pour une ligne cassée, sans dire laquelle.
     * Ici chaque entrée est validée seule : les valides sont conservées, les
     * autres sont comptées avec une raison affichable. L'enveloppe (nom/url)
     * reste stricte : sans elle, ce n'est pas un index.
     *
     * Bornes : au plus [MAX_INDEX_ENTRIES] entrées lues, champs texte
     * plafonnés, `apkUrl` HTTPS obligatoire (l'empreinte SHA-256 ne protège
     * rien si l'index lui-même peut être réécrit en clair), empreinte
     * hexadécimale de 64 caractères, types limités au contrat EndlessSea
     * (anime/films/séries — pas de manga), doublons d'id résolus en gardant
     * la version la plus haute.
     */
    fun parseRepoIndexTolerant(raw: String): RepoIndexResult {
        val root = json.parseToJsonElement(raw).jsonObject
        // §chantier-E : lecture défensive de l'enveloppe. Avant, un champ
        // d'enveloppe du mauvais type (objet au lieu de chaîne) levait une
        // exception brute, un nom vide passait, et `extensions` non-tableau
        // devenait silencieusement un dépôt vide.
        fun textField(key: String): String? =
            (root[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
        val name = textField("name")?.trim()?.take(MAX_TEXT)?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Index sans nom de dépôt lisible")
        val url = textField("url")?.trim()?.take(MAX_URL)?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Index sans adresse de dépôt lisible")
        if (!isHttpsOrLocalhost(url)) {
            throw IllegalArgumentException("Adresse de dépôt non HTTPS refusée")
        }
        val rawEntries = root["extensions"] as? JsonArray
            ?: throw IllegalArgumentException("Index sans liste d'extensions lisible")
        val rejected = mutableListOf<RejectedEntry>()
        var rejectedTotal = 0
        fun reject(position: Int, reason: String) {
            rejectedTotal++
            // Échantillon borné : un index hostile de 100 000 lignes cassées
            // ne doit pas matérialiser 100 000 raisons en mémoire.
            if (rejected.size < MAX_REJECTED_SAMPLES) {
                rejected += RejectedEntry(position, reason)
            }
        }
        val byId = linkedMapOf<String, RepoExtensionEntry>()
        var duplicates = 0
        rawEntries.forEachIndexed { position, element ->
            if (position >= MAX_INDEX_ENTRIES) {
                reject(position, "index trop grand (plafond $MAX_INDEX_ENTRIES entrées)")
                return@forEachIndexed
            }
            val entry = runCatching {
                json.decodeFromJsonElement(RepoExtensionEntry.serializer(), element)
            }.getOrElse {
                reject(position, "entrée illisible (${it.javaClass.simpleName})")
                return@forEachIndexed
            }
            val problem = validateEntry(entry)
            if (problem != null) {
                reject(position, problem)
                return@forEachIndexed
            }
            val clean = entry.copy(
                name = entry.name.trim().take(MAX_TEXT),
                versionName = entry.versionName.take(32),
                kind = entry.kind.uppercase(),
                sha256 = entry.sha256.lowercase(),
                languages = entry.languages
                    .map { it.lowercase().trim() }
                    .filter { LANGUAGE_TAG.matches(it) }
                    .distinct().take(16),
                types = entry.types.map { it.uppercase() }.distinct(),
                // Permissions inconnues écartées, jamais promises à l'écran.
                permissions = entry.permissions
                    .map { it.uppercase() }
                    .filter { it in KNOWN_PERMISSIONS }
                    .distinct(),
                networkHosts = entry.networkHosts
                    .map { it.lowercase().trim().removePrefix("*.") }
                    .filter { HOST_NAME.matches(it) }
                    .distinct().take(16),
                author = entry.author.copy(
                    name = entry.author.name.take(MAX_TEXT),
                    url = entry.author.url?.takeIf { isHttpsOrLocalhost(it) }?.take(MAX_URL),
                ),
                // URL optionnelles non HTTPS : retirées, pas de rejet global.
                iconUrl = entry.iconUrl?.takeIf { isHttpsOrLocalhost(it) }?.take(MAX_URL),
                sourceUrl = entry.sourceUrl?.takeIf { isHttpsOrLocalhost(it) }?.take(MAX_URL),
                description = entry.description.entries.take(8)
                    .associate { (k, v) -> k.take(12) to v.take(MAX_TEXT * 4) },
                screenshots = entry.screenshots
                    .filter { isHttpsOrLocalhost(it) }
                    .map { it.take(MAX_URL) }
                    .distinct().take(8),
                changelog = entry.changelog.trim().take(2000),
            )
            val previous = byId[clean.id]
            if (previous == null) {
                byId[clean.id] = clean
            } else {
                duplicates++
                if (clean.version > previous.version) byId[clean.id] = clean
            }
        }
        return RepoIndexResult(
            index = RepositoryIndex(
                name = name,
                description = textField("description")?.take(MAX_TEXT * 4).orEmpty(),
                url = url,
                iconUrl = textField("iconUrl")?.takeIf { isHttpsOrLocalhost(it) }?.take(MAX_URL),
                version = (root["version"] as? kotlinx.serialization.json.JsonPrimitive)
                    ?.intOrNull?.coerceAtLeast(0) ?: 0,
                channel = textField("channel")?.uppercase()?.takeIf { it in KNOWN_CHANNELS }
                    ?: "COMMUNITY",
                verifiedAt = textField("verifiedAt")?.trim()?.take(40)?.takeIf {
                    ISO_DATE_OR_INSTANT.matches(it)
                },
                extensions = byId.values.toList(),
            ),
            rejected = rejected,
            duplicatesDropped = duplicates,
            rejectedTotal = rejectedTotal,
        )
    }

    private fun validateEntry(entry: RepoExtensionEntry): String? = when {
        !ExtensionIds.isValid(entry.id) -> "identifiant invalide"
        entry.name.isBlank() -> "nom vide"
        entry.version <= 0 -> "version doit être > 0"
        entry.apiVersion <= 0 -> "apiVersion doit être > 0"
        entry.minAppVersion < 0 -> "minAppVersion négatif"
        !isHttpsOrLocalhost(entry.apkUrl) -> "adresse du paquet non HTTPS"
        entry.apkUrl.length > MAX_URL -> "adresse du paquet trop longue"
        !SHA256_HEX.matches(entry.sha256) -> "empreinte SHA-256 invalide"
        entry.size < 0 || entry.size > MAX_PACKAGE_BYTES -> "taille de paquet hors bornes"
        entry.kind.uppercase() !in KNOWN_KINDS -> "kind inconnu : ${entry.kind.take(24)}"
        entry.types.any { it.uppercase() !in KNOWN_TYPES } ->
            "type hors contrat (anime/films/séries uniquement)"
        else -> null
    }

    /**
     * §chantier-E — validation d'un manifeste de paquet installé/local.
     * L'index était validé, pas le manifeste : un `types : ["MANGA"]` local
     * devenait « ANIME » par repli dans le moteur JS, une version négative
     * créait un dossier `id/-1/`, une permission inconnue disparaissait en
     * silence. Retourne la raison visible, ou null si le manifeste est sain.
     * Un `types` vide reste légitime (pack d'extracteurs).
     */
    fun validateManifest(manifest: ExtensionManifest): String? = when {
        !ExtensionIds.isValid(manifest.id) -> "identifiant d'extension invalide"
        manifest.name.isBlank() -> "nom d'extension vide"
        manifest.version <= 0 -> "version d'extension doit être > 0"
        manifest.apiVersion <= 0 -> "apiVersion d'extension doit être > 0"
        manifest.types.any { it.uppercase() !in KNOWN_TYPES } ->
            "type hors contrat (anime/films/séries uniquement)"
        manifest.permissions.any { it.uppercase() !in KNOWN_PERMISSIONS } ->
            "permission inconnue dans le manifeste"
        manifest.networkHosts.any {
            !HOST_NAME.matches(it.lowercase().trim().removePrefix("*."))
        } -> "hôte réseau secondaire invalide"
        manifest.sourceUrl != null && !isHttpsOrLocalhost(manifest.sourceUrl) ->
            "adresse de source non HTTPS"
        manifest.iconUrl != null && !isHttpsOrLocalhost(manifest.iconUrl) ->
            "adresse d'icône non HTTPS"
        manifest.screenshots.any { !isHttpsOrLocalhost(it) } ->
            "adresse de capture non HTTPS"
        else -> null
    }

    /**
     * HTTPS obligatoire, localhost excepté (développement d'extensions).
     *
     * §fix-sécurité : l'ancienne implémentation testait `startsWith`, donc
     * `http://localhost.evil.com` ou `http://127.0.0.1.evil.com` passaient
     * le filtre et autorisaient un trafic en clair vers un domaine tiers.
     * On analyse désormais l'URI et compare l'hôte exactement (ports
     * autorisés, sous-domaines refusés).
     */
    fun isHttpsOrLocalhost(url: String): Boolean {
        val parsed = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        if (scheme == "https") return true
        if (scheme != "http") return false
        val host = parsed.host?.lowercase() ?: return false
        return host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "[::1]"
    }

    private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")
    private val LANGUAGE_TAG = Regex("^[a-z]{2,3}(-[a-z0-9]{2,8})?$")
    private val HOST_NAME = Regex("^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$")
    private val KNOWN_PERMISSIONS = setOf("INTERNET", "DOWNLOAD", "FILES", "WEBVIEW", "WEBSOCKET")
    private const val MAX_REJECTED_SAMPLES: Int = 50
    private val KNOWN_KINDS = setOf("COMPILED", "DECLARATIVE", "JS", "JAVASCRIPT", "ESX", "JSON")
    private val KNOWN_TYPES = setOf("ANIME", "MOVIE", "SERIES", "OVA", "ONA", "SPECIAL", "OTHER")
    private val KNOWN_CHANNELS = setOf("STABLE", "BETA", "EXPERIMENTAL", "COMMUNITY")
    private val ISO_DATE_OR_INSTANT = Regex("^\\d{4}-\\d{2}-\\d{2}(?:T[^\\s]{1,30})?$")
    private const val MAX_TEXT = 256
    private const val MAX_URL = 2048

    /** Plafond d'entrées lues par index (le corpus réel en compte 197). */
    const val MAX_INDEX_ENTRIES: Int = 2000

    /** Plafond de taille d'un paquet d'extension (corpus réel : ~70 Kio par.js). */
    const val MAX_PACKAGE_BYTES: Long = 32L * 1024 * 1024
}
