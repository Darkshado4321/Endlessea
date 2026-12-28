package dev.endlesssea.extensions.loader

import android.content.Context
import android.content.pm.PackageManager
import dalvik.system.PathClassLoader
import dev.endlesssea.extensions.api.EsExtension
import dev.endlesssea.extensions.api.EsRequest
import dev.endlesssea.extensions.api.EsResponse
import dev.endlesssea.extensions.api.ExtensionContext
import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.manifest.ExtensionManifest
import dev.endlesssea.extensions.api.manifest.ManifestParser
import dev.endlesssea.extensions.api.model.API_VERSION
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Installs, verifies and instantiates extensions (docs/en/04).
 *
 * Containers supported :
 *  - `.js` = sandboxed JavaScript provider (executed via [JsProviderEngine] / QuickJS)
 *  - `.esx` = APK-shaped zip (`classes.dex` + `assets/extension.json`, or `assets/provider.json`)
 *  - `.json` = declarative JSON provider (executed via [JsonProviderEngine], zero code execution)
 */
class ExtensionLoader(
    private val context: Context,
    private val http: OkHttpClient,
    private val storeDir: File = File(context.filesDir, "extensions"),
    /** Réglages utilisateur par extension : (id extension) -> map clé/valeur. */
    private val settingsProvider: (String) -> Map<String, String> = { emptyMap() },
    private val analytics: dev.endlesssea.core.analytics.ExtensionAnalyticsTracker? = null,
) {
    private val sharedHttpFacade: HttpFacade by lazy { HttpFacade(http) }

    /** Façade HTTP partagée réutilisant le pool OkHttp/TLS/HTTP2 global de l'application. */
    val sharedHttpClient: ExtensionHttpClient get() = sharedHttpFacade

    @Volatile
    var sharedExtractorResolver: (suspend (url: String, referer: String?) -> List<dev.endlesssea.extensions.api.model.VideoLink>)? = null

    @Volatile
    var sharedExtractorHosts: (suspend () -> List<String>)? = null

    sealed interface InstallResult {
        /**
         * [certSha256]: empreinte du certificat signataire (.esx), à
         * persister pour épingler les mises à jour. Avant, elle n'était
         * jamais remontée : l'épinglage promis ne pouvait pas s'amorcer.
         */
        data class Success(
            val extension: EsExtension,
            val manifest: ExtensionManifest,
            val certSha256: String? = null,
        ) : InstallResult
        data class Rejected(val reason: String) : InstallResult
    }

    private val lenientJson = Json { ignoreUnknownKeys = true; explicitNulls = false }

    /** Downloads [url] (+expected sha256), verifies, instantiates the declared entry point. */
    suspend fun install(
        url: String,
        expectedSha256: String,
        pinnedCertSha256: String?,
        locale: String,
        extensionIdHint: String? = null,
        source: dev.endlesssea.core.analytics.ExtensionInstallSource = dev.endlesssea.core.analytics.ExtensionInstallSource.REPOSITORY,
    ): InstallResult = withContext(Dispatchers.IO) {
        val startedMs = System.currentTimeMillis()
        fun recordFail(id: String?, reason: String, error: Throwable? = null): InstallResult.Rejected {
            analytics?.recordInstall(
                extensionId = id ?: extensionIdHint,
                source = source,
                success = false,
                rawErrorReason = reason,
                throwable = error,
                durationMs = System.currentTimeMillis() - startedMs,
            )
            return reject(reason)
        }

        // §corpus-J : l'empreinte est obligatoire depuis un dépôt — avant,
        // une empreinte vide désactivait silencieusement la vérification.
        if (!SHA256_HEX.matches(expectedSha256.trim())) {
            return@withContext recordFail(extensionIdHint, "empreinte SHA-256 absente ou invalide dans l'index")
        }
        if (!ManifestParser.isHttpsOrLocalhost(url)) {
            return@withContext recordFail(extensionIdHint, "adresse de paquet non HTTPS refusée")
        }
        val bytes = downloadWithRetry(url)
            ?: return@withContext recordFail(extensionIdHint, "téléchargement impossible après plusieurs essais")
        val digest = sha256(bytes)
        if (!digest.equals(expectedSha256.trim(), ignoreCase = true)) {
            return@withContext recordFail(extensionIdHint, "checksum mismatch")
        }

        val isJsonBundle = looksLikeJson(bytes)
        val isJsBundle = !isJsonBundle && looksLikeJs(bytes)
        val ext = when { isJsonBundle -> "json"; isJsBundle -> "js"; else -> "esx" }
        val tmp = File(storeDir, "download-${digest.take(12)}.$ext").apply {
            parentFile?.mkdirs()
            writeBytes(bytes)
        }

        val (parsedPkg, inspectError) = inspectPackageDetailed(tmp)
        if (parsedPkg == null) {
            tmp.delete()
            return@withContext recordFail(extensionIdHint, inspectError ?: "invalid .$ext package")
        }
        val (manifest, cert) = parsedPkg

        ManifestParser.validateManifest(manifest)?.let { problem ->
            tmp.delete()
            return@withContext recordFail(extensionIdHint, problem)
        }
        // §corpus-J : le paquet téléchargé doit être celui que l'index
        // annonçait — sinon un dépôt peut substituer une autre extension
        // (autre nom, autre drapeau NSFW) sous l'entrée affichée.
        if (extensionIdHint != null && manifest.id != extensionIdHint) {
            tmp.delete()
            return@withContext recordFail(
                extensionIdHint,
                "paquet substitué : l'index annonce $extensionIdHint, le fichier déclare ${manifest.id}",
            )
        }
        if (manifest.apiVersion != API_VERSION) {
            tmp.delete()
            return@withContext recordFail(manifest.id, "apiVersion ${manifest.apiVersion} != $API_VERSION")
        }
        // §chantier-E : avant, un paquet sans certificat lisible contournait
        // l'épinglage (`cert != null` dans la condition). Épinglé = exigé.
        if (pinnedCertSha256 != null && (cert == null || !pinnedCertSha256.equals(cert, true))) {
            tmp.delete()
            return@withContext recordFail(
                manifest.id,
                "signataire différent ou illisible (réinstallez volontairement pour accepter)",
            )
        }

        val destDir = File(storeDir, "${manifest.id}/${manifest.version}").apply { mkdirs() }
        val dest = File(destDir, "${manifest.id}.$ext")
        // §corpus-J : réinstallation même version — on garde l'ancien fichier
        // jusqu'à instanciation réussie, sinon un échec laissait une
        // extension installée mais cassée.
        val backup = File(destDir, "${manifest.id}.$ext.bak")
        if (dest.exists()) {
            backup.delete()
            dest.renameTo(backup)
        }
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        if (ext == "esx") dest.setReadOnly()

        runCatching { instantiate(dest, manifest, locale) }.fold(
            onSuccess = {
                backup.delete()
                analytics?.recordInstall(
                    extensionId = manifest.id,
                    source = source,
                    success = true,
                    durationMs = System.currentTimeMillis() - startedMs,
                )
                InstallResult.Success(it, manifest, certSha256 = cert)
            },
            onFailure = {
                dest.delete()
                if (backup.exists()) backup.renameTo(dest)
                recordFail(manifest.id, "load failed: ${it.javaClass.simpleName}", it)
            },
        )
    }

    /**
     * Installe un paquet `.js`, `.esx` ou `.json` LOCAL (choisi via le sélecteur de fichiers).
     */
    suspend fun installLocal(
        src: File,
        locale: String,
        source: dev.endlesssea.core.analytics.ExtensionInstallSource = dev.endlesssea.core.analytics.ExtensionInstallSource.LOCAL_FILE,
    ): InstallResult = withContext(Dispatchers.IO) {
        val startedMs = System.currentTimeMillis()
        fun recordFail(id: String?, reason: String, error: Throwable? = null): InstallResult.Rejected {
            analytics?.recordInstall(
                extensionId = id,
                source = source,
                success = false,
                rawErrorReason = reason,
                throwable = error,
                durationMs = System.currentTimeMillis() - startedMs,
            )
            return reject(reason)
        }

        val (parsedPkg, inspectError) = inspectPackageDetailed(src)
        if (parsedPkg == null) {
            return@withContext recordFail(null, inspectError ?: "paquet invalide (assets/extension.json ou manifeste JSON illisible)")
        }
        val (manifest, cert) = parsedPkg

        ManifestParser.validateManifest(manifest)?.let { problem ->
            return@withContext recordFail(null, problem)
        }
        if (manifest.apiVersion != API_VERSION) {
            return@withContext recordFail(manifest.id, "apiVersion ${manifest.apiVersion} ≠ $API_VERSION (extension incompatible avec cette version de l'app)")
        }

        val rawBytes = runCatching { src.readBytes() }.getOrDefault(ByteArray(0))
        val isJson = looksLikeJson(rawBytes)
        val isJs = !isJson && (src.extension.equals("js", true) || looksLikeJs(rawBytes))
        val ext = when { isJson -> "json"; isJs -> "js"; else -> "esx" }
        val destDir = File(storeDir, "${manifest.id}/${manifest.version}").apply { mkdirs() }
        val dest = File(destDir, "${manifest.id}.$ext")
        // Même sauvegarde/restauration que l'installation depuis un dépôt :
        // avant, le fichier local écrasait l'ancien avant instanciation et
        // un échec laissait une extension installée mais cassée.
        val backup = File(destDir, "${manifest.id}.$ext.bak")
        runCatching {
            if (dest.exists()) {
                backup.delete()
                dest.renameTo(backup)
            }
            src.copyTo(dest, overwrite = true)
            if (ext == "esx") dest.setReadOnly()
        }.getOrElse {
            if (backup.exists() && !dest.exists()) backup.renameTo(dest)
            return@withContext recordFail(manifest.id, "copie impossible : ${it.javaClass.simpleName}", it)
        }

        runCatching { instantiate(dest, manifest, locale) }.fold(
            onSuccess = {
                backup.delete()
                analytics?.recordInstall(
                    extensionId = manifest.id,
                    source = source,
                    success = true,
                    durationMs = System.currentTimeMillis() - startedMs,
                )
                InstallResult.Success(it, manifest, certSha256 = cert)
            },
            onFailure = {
                dest.delete()
                if (backup.exists()) backup.renameTo(dest)
                recordFail(manifest.id, "chargement échoué : ${it.javaClass.simpleName}", it)
            },
        )
    }

    private suspend fun downloadWithRetry(url: String): ByteArray? {
        var retryDelayMs = 350L
        repeat(3) { attempt ->
            val result = try {
                Result.success(downloadOnce(url) { retryDelayMs = it })
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (t: Throwable) {
                Result.failure(t)
            }
            val bytes = result.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) return bytes
            if (result.exceptionOrNull() is IllegalStateException) return null
            if (attempt < 2) delay(retryDelayMs * (attempt + 1))
        }
        return null
    }

    private fun downloadOnce(url: String, onRetryAfter: (Long) -> Unit): ByteArray? {
            val result = runCatching {
                http.newCall(
                    okhttp3.Request.Builder()
                        .url(url)
                        .header("User-Agent", dev.endlesssea.core.net.HttpClients.USER_AGENT)
                        .build(),
                ).execute().use { res ->
                    when {
                        res.isSuccessful -> res.body?.byteStream()?.use { input ->
                            dev.endlesssea.core.net.readBoundedBytes(
                                input,
                                dev.endlesssea.extensions.api.manifest.ManifestParser.MAX_PACKAGE_BYTES,
                            )
                        }
                        res.code == 429 || res.code in 500..599 -> {
                            EngineGuards.retryAfterMs(
                                res.header("Retry-After"),
                                System.currentTimeMillis(),
                            )?.let { onRetryAfter(it.coerceAtMost(5_000L)) }
                            null
                        }
                        else -> throw IllegalStateException("HTTP ${res.code}")
                    }
                }
            }
            return result.getOrThrow()
    }

    private fun reject(reason: String): InstallResult.Rejected {
        dev.endlesssea.core.diag.EsLog.e("Extension", "ExtensionLoader", "Installation refusée", reason.take(300))
        return InstallResult.Rejected(reason)
    }

    /** Re-instantiates a previously installed extension (fast path, no network). */
    fun instantiate(pkgFile: File, manifest: ExtensionManifest, locale: String): EsExtension {
        // §chantier-E : façade liée au manifeste — permission INTERNET
        // réellement appliquée et cookies bornés au domaine déclaré, y
        // compris pour les extensions compilées (avant : façade partagée,
        // `dumpCookies` de n'importe quel hôte).
        val httpFacade = HttpFacade(
            http,
            internetAllowed = manifest.permissions.any { it.equals("INTERNET", true) },
            webSocketAllowed = manifest.permissions.any { it.equals("WEBSOCKET", true) },
            cookieDomain = manifest.sourceUrl?.let { EngineGuards.normalizedHost(it) },
            secondaryHosts = manifest.networkHosts.map { it.lowercase().removePrefix("*.") }.toSet(),
        )
        if (pkgFile.extension.equals("js", ignoreCase = true)) {
            return JsProviderEngine(
                scriptSource = pkgFile.readText(),
                manifest = manifest,
                http = httpFacade,
                settings = settingsProvider(manifest.id),
                sharedExtractorResolver = { url, ref -> sharedExtractorResolver?.invoke(url, ref).orEmpty() },
                sharedExtractorHosts = { sharedExtractorHosts?.invoke().orEmpty() },
            )
        }
        val entry = manifest.entryClass
        if (entry.isNullOrBlank()) {
            val rawRules = readDeclarativeRules(pkgFile)
                ?: error("declarative provider missing rules JSON for ${manifest.id}")
            return JsonProviderEngine(httpFacade).fromJson(rawRules)
        }
        // Android 14+ (API 34+) rejects writable dex/apk files in PathClassLoader (Safer DCL).
        if (pkgFile.canWrite()) pkgFile.setReadOnly()
        val loader = PathClassLoader(pkgFile.absolutePath, EsExtension::class.java.classLoader)
        val clazz = loader.loadClass(entry)
        val ctx = ExtensionContext(httpFacade, File(storeDir, "${manifest.id}/files").apply { mkdirs() }, locale)
            .apply {
                settings = settingsProvider(manifest.id) +
                    mapOf("app.pref_lang" to AppEnv.preferredAudioLang, "app.show_nsfw" to AppEnv.showNsfw.toString())
                cacheDir = File(storeDir, "${manifest.id}/cache").apply { mkdirs() }
            }
        val instance = runCatching {
            clazz.getConstructor(ExtensionContext::class.java).newInstance(ctx)
        }.getOrElse { clazz.getDeclaredConstructor().newInstance() }
        require(instance is EsExtension) { "$entry does not implement EsExtension" }
        return instance
    }

    /** Reads `assets/extension.json` (from `.esx`), `@manifest` (from `.js`), or declarative JSON manifest (from `.json`). */
    fun inspectPackage(pkg: File): Pair<ExtensionManifest, String?>? = inspectPackageDetailed(pkg).first

    /**
     * Inspecte un paquet `.js`, `.json` ou `.esx` et retourne soit `(manifest, certSha256)`,
     * soit `(null, messageExplicite)` pour informer l'utilisateur et le créateur via `EsLog`.
     */
    fun inspectPackageDetailed(pkg: File): Pair<Pair<ExtensionManifest, String?>?, String?> {
        if (!pkg.exists()) return null to "Fichier d'extension introuvable : ${pkg.name}"
        if (pkg.length() > dev.endlesssea.extensions.api.manifest.ManifestParser.MAX_PACKAGE_BYTES) {
            return null to "Paquet trop volumineux (plafond 32 Mio)"
        }
        val rawHead = runCatching { pkg.readBytes() }.getOrElse {
            val reason = "Lecture impossible (${it.javaClass.simpleName})"
            dev.endlesssea.core.diag.EsLog.e("Extension", "ExtensionLoader", reason, pkg.name)
            return null to reason
        }
        if (pkg.extension.equals("js", true) || looksLikeJs(rawHead) || (!looksLikeJson(rawHead) && !looksLikeZip(rawHead))) {
            val text = runCatching { String(rawHead, Charsets.UTF_8) }.getOrNull().orEmpty()
            val error = JsProviderEngine.validateManifestError(text)
            if (error != null) {
                dev.endlesssea.core.diag.EsLog.e("Extension", "ExtensionLoader", "Manifeste .js invalide", "${pkg.name}: $error")
                return null to error
            }
            val parsed = JsProviderEngine.parseManifest(text)
                ?: return null to "Manifeste .js invalide dans ${pkg.name}"
            return (parsed to null) to null
        }
        if (pkg.extension.equals("json", true) || looksLikeJson(rawHead)) {
            return runCatching {
                val raw = String(rawHead, Charsets.UTF_8)
                val rules = lenientJson.decodeFromString<JsonProviderEngine.Rules>(raw)
                val m = rules.manifest
                require(m.id.isNotBlank()) { "Champ manifest.id vide" }
                require(m.name.isNotBlank()) { "Champ manifest.name vide" }
                require(m.version > 0) { "Champ manifest.version doit être > 0" }
                if (rules.catalog.isEmpty() && rules.mainPage == null && rules.search == null && rules.extractors.isEmpty()) {
                    dev.endlesssea.core.diag.EsLog.w(
                        "Extension",
                        m.id,
                        "Extension JSON sans catalogue ni extracteur",
                        "Déclarez catalog, mainPage, search ou extractors pour afficher du contenu.",
                    )
                }
                ExtensionManifest(
                    id = m.id,
                    name = m.name,
                    version = m.version,
                    versionName = "${m.version}.0",
                    apiVersion = m.apiVersion,
                    languages = m.languages,
                    types = m.types,
                    iconUrl = m.iconUrl,
                    nsfw = m.nsfw,
                    entryClass = null,
                    permissions = m.permissions,
                ) to null
            }.fold(
                onSuccess = { it to null },
                onFailure = {
                    val detail = "Manifeste .json invalide : ${it.message?.take(180) ?: it.javaClass.simpleName}"
                    dev.endlesssea.core.diag.EsLog.e("Extension", "ExtensionLoader", "Manifeste JSON illisible", detail)
                    null to detail
                },
            )
        }
        return runCatching {
            ZipFile(pkg).use { zip ->
                val entry = zip.getEntry("assets/extension.json")
                    ?: return@use null to "Archive .esx invalide : assets/extension.json manquant"
                val text = zip.getInputStream(entry).bufferedReader().readText()
                val manifest = ManifestParser.parseManifest(text)
                (manifest to signerDigest(pkg)) to null
            }
        }.getOrElse {
            val detail = "Paquet .esx illisible : ${it.message?.take(180) ?: it.javaClass.simpleName}"
            dev.endlesssea.core.diag.EsLog.e("Extension", "ExtensionLoader", "Paquet .esx illisible", detail)
            null to detail
        }
    }

    private fun readDeclarativeRules(pkgFile: File): String? {
        if (pkgFile.extension.equals("json", true) || runCatching { looksLikeJsonPrefix(pkgFile) }.getOrDefault(false)) {
            return runCatching { pkgFile.readText() }.getOrNull()
        }
        return runCatching {
            ZipFile(pkgFile).use { zip ->
                val entry = zip.getEntry("assets/provider.json") ?: zip.getEntry("assets/extension.json") ?: return null
                zip.getInputStream(entry).bufferedReader().readText()
            }
        }.getOrNull()
    }

    /**
     * Reconnaît un script de provider : le fichier commence par du texte et porte
     * la ligne de manifeste `// @manifest {... }` attendue par le moteur JavaScript.
     * On se limite au début du fichier pour ne pas lire un paquet entier.
     */
    private fun looksLikeJs(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        val head = bytes.take(8 * 1024).toByteArray()
        if (head.any { it == 0.toByte() }) return false            // binaire (.esx = zip)
        val text = runCatching { String(head, Charsets.UTF_8) }.getOrNull() ?: return false
        val trimmed = text.trimStart()
        if (trimmed.startsWith("{") || trimmed.startsWith("PK")) return false
        return JS_MANIFEST_MARKER.containsMatchIn(text) ||
            JS_BLOCK_MANIFEST_MARKER.containsMatchIn(text) ||
            JS_DECL_MANIFEST_MARKER.containsMatchIn(text)
    }

    private fun looksLikeJson(bytes: ByteArray): Boolean {
        for (b in bytes) {
            val ch = b.toInt().toChar()
            if (!ch.isWhitespace()) return ch == '{'
        }
        return false
    }

    private fun looksLikeZip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    private fun looksLikeJsonPrefix(file: File): Boolean = FileInputStream(file).use { input ->
        val buf = ByteArray(64)
        val n = input.read(buf)
        if (n <= 0) return false
        looksLikeJson(buf.copyOf(n))
    }

    private fun signerDigest(pkg: File): String? = runCatching {
        val pm: PackageManager = context.packageManager
        val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(pkg.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                ?.signingInfo?.let { si ->
                    if (si.hasMultipleSigners()) si.apkContentsSigners.firstOrNull()
                    else si.signingCertificateHistory.firstOrNull()
                }
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(pkg.absolutePath, PackageManager.GET_SIGNATURES)
                ?.signatures?.firstOrNull()
        } ?: return null
        val cert = CertificateFactory.getInstance("X509")
            .generateCertificate(info.toByteArray().inputStream()) as X509Certificate
        sha256(cert.encoded)
    }.getOrNull()

    /**
     * HTTP facade des extensions : partage le pont de cookies WebView, injecte des
     * en-têtes navigateur standards et réessaie les erreurs réseau transitoires.
     */
    private class HttpFacade(
        private val client: OkHttpClient,
        private val internetAllowed: Boolean = true,
        private val webSocketAllowed: Boolean = false,
        private val cookieDomain: String? = null,
        private val secondaryHosts: Set<String> = emptySet(),
    ) : ExtensionHttpClient {
        override val userAgent: String = dev.endlesssea.core.net.HttpClients.USER_AGENT

        override suspend fun execute(request: EsRequest): EsResponse = withContext(Dispatchers.IO) {
            if (!internetAllowed) {
                throw IllegalStateException(
                    "permission INTERNET non déclarée dans le manifeste de l'extension",
                )
            }
            if (!EngineGuards.isHttpUrl(request.url)) {
                throw IllegalStateException("adresse de requête invalide ou schéma non http(s)")
            }
            if ((request.body?.size ?: 0) > MAX_REQUEST_BODY_BYTES) {
                throw IllegalStateException("corps de requête trop volumineux")
            }
            val cleanHeaders = EngineGuards.sanitizeHeaders(request.headers)
            val body = request.body?.let { okhttp3.RequestBody.create(null, it) }
            val hasUa = cleanHeaders.keys.any { it.equals("User-Agent", true) }
            val hasAccept = cleanHeaders.keys.any { it.equals("Accept", true) }
            val hasLang = cleanHeaders.keys.any { it.equals("Accept-Language", true) }
            val req = okhttp3.Request.Builder().url(request.url.trim())
                .method(request.method.name, body)
                .apply {
                    if (!hasUa) header("User-Agent", userAgent)
                    if (!hasAccept) header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    if (!hasLang) header("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7")
                    cleanHeaders.forEach { (k, v) -> header(k, v) }
                }
                .build()
            val canRetry = request.method == EsRequest.Method.GET || request.method == EsRequest.Method.HEAD
            for (attempt in 1..3) {
                try {
                    var retryNeeded = false
                    var retryAfterMs: Long? = null
                    val result = client.newCall(req).execute().use { res ->
                        // §corpus-J : page bornée — un hôte cassé/hostile ne
                        // doit pas matérialiser des centaines de Mio en RAM
                        // (le corpus parse ensuite cette chaîne en regex).
                        val textBody = res.body?.byteStream()?.use { input ->
                            dev.endlesssea.core.net.readBoundedText(input, MAX_PAGE_BYTES)
                        }.orEmpty()
                        val isCfChallenge = res.code == 503 && (
                            textBody.contains("cloudflare", ignoreCase = true) ||
                                textBody.contains("cf-chl", ignoreCase = true) ||
                                res.header("cf-mitigated") != null
                            )
                        if (canRetry && attempt < 3 && !isCfChallenge && (res.code == 429 || res.code in 500..504)) {
                            retryNeeded = true
                            retryAfterMs = EngineGuards.retryAfterMs(
                                res.header("Retry-After"),
                                System.currentTimeMillis(),
                            )?.coerceAtMost(5_000L)
                            return@use null
                        }
                        if (res.code >= 500) {
                            dev.endlesssea.core.diag.EsLog.e("Extension", "HttpFacade", "HTTP ${res.code}", recoverable = true)
                        }
                        EsResponse(
                            code = res.code,
                            body = textBody,
                            headers = res.headers.toMultimap().mapValues { it.value.firstOrNull().orEmpty() },
                            finalUrl = res.request.url.toString(),
                        )
                    }
                    if (result != null) return@withContext result
                    if (retryNeeded) delay(retryAfterMs ?: (350L * attempt))
                } catch (e: IOException) {
                    if (canRetry && attempt < 3) {
                        delay(350L * attempt)
                        continue
                    }
                    dev.endlesssea.core.diag.EsLog.e("Extension", "HttpFacade", "Requête extension échouée", e.javaClass.simpleName, recoverable = true)
                    throw e
                } catch (e: Exception) {
                    dev.endlesssea.core.diag.EsLog.e("Extension", "HttpFacade", "Requête extension échouée", e.javaClass.simpleName, recoverable = true)
                    throw e
                }
            }
            throw IOException("Requête extension échouée après 3 tentatives")
        }

        override suspend fun webSocketOnce(
            url: String,
            message: String,
            headers: Map<String, String>,
            maxMessages: Int,
        ): List<String> {
            if (!internetAllowed || !webSocketAllowed) {
                throw IllegalStateException("permission WEBSOCKET non déclarée")
            }
            if (message.toByteArray().size > MAX_WEBSOCKET_MESSAGE_BYTES) {
                throw IllegalStateException("message WebSocket trop volumineux")
            }
            val uri = runCatching { java.net.URI(url.trim()) }.getOrNull()
                ?: throw IllegalStateException("adresse WebSocket invalide")
            val host = uri.host?.lowercase()?.removePrefix("www.")
                ?: throw IllegalStateException("hôte WebSocket absent")
            if (!uri.scheme.equals("wss", true)) {
                throw IllegalStateException("seul le schéma wss est autorisé")
            }
            val allowed = cookieDomain?.let { EngineGuards.hostWithinDomain(host, it) } == true ||
                secondaryHosts.any { EngineGuards.hostWithinDomain(host, it) }
            if (!allowed) {
                throw IllegalStateException("hôte WebSocket non déclaré dans networkHosts")
            }
            val wanted = maxMessages.coerceIn(1, MAX_WEBSOCKET_MESSAGES)
            val cleanHeaders = EngineGuards.sanitizeHeaders(headers)
            val request = Request.Builder().url(url.trim()).apply {
                header("User-Agent", userAgent)
                cleanHeaders.forEach { (key, value) -> header(key, value) }
            }.build()
            return withTimeout(12_000L) {
                suspendCancellableCoroutine { continuation ->
                    val messages = mutableListOf<String>()
                    val finished = AtomicBoolean(false)
                    lateinit var socket: WebSocket
                    fun complete(result: Result<List<String>>) {
                        if (!finished.compareAndSet(false, true)) return
                        if (continuation.isActive) {
                            result.exceptionOrNull()?.let { continuation.resumeWithException(it) }
                                ?: continuation.resume(result.getOrThrow())
                        }
                    }
                    socket = client.newWebSocket(request, object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            if (!webSocket.send(message)) {
                                complete(Result.failure(IOException("envoi WebSocket refusé")))
                            }
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            if (text.toByteArray().size <= MAX_WEBSOCKET_MESSAGE_BYTES) {
                                messages += text
                            }
                            if (messages.size >= wanted) {
                                webSocket.close(1000, "done")
                                complete(Result.success(messages.toList()))
                            }
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            if (messages.isNotEmpty()) complete(Result.success(messages.toList()))
                            else complete(Result.failure(IOException("WebSocket fermé sans réponse")))
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            complete(Result.failure(t))
                        }
                    })
                    continuation.invokeOnCancellation { runCatching { socket.cancel() } }
                }
            }
        }

        override fun dumpCookies(host: String): Map<String, String> {
            // Façade partagée (extracteurs intégrés) : pas de domaine lié.
            // Façade d'extension : cookies du seul domaine déclaré.
            if (cookieDomain != null && !EngineGuards.hostWithinDomain(host, cookieDomain)) {
                return emptyMap()
            }
            return dev.endlesssea.core.net.HttpClients.WebViewCookieJar.dump(host)
        }
    }

    companion object {
        private const val MAX_PAGE_BYTES: Long = 16L * 1024 * 1024
        private const val MAX_REQUEST_BODY_BYTES: Int = 4 * 1024 * 1024
        private const val MAX_WEBSOCKET_MESSAGE_BYTES: Int = 512 * 1024
        private const val MAX_WEBSOCKET_MESSAGES: Int = 20
        private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")

        /** Ligne de manifeste obligatoire en tête d'un script de provider. */
        private val JS_MANIFEST_MARKER = Regex("""^\s*//\s*@manifest\s+\{""", RegexOption.MULTILINE)
        private val JS_BLOCK_MANIFEST_MARKER = Regex("""/\*\s*@manifest\s+\{""")
        private val JS_DECL_MANIFEST_MARKER = Regex("""(?:^|\n)\s*(?:export\s+)?(?:const|let|var)\s+manifest\s*=\s*\{""")

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        fun sha256(file: File): String = FileInputStream(file).use {
            MessageDigest.getInstance("SHA-256").apply {
                val buf = ByteArray(64 * 1024)
                while (true) { val n = it.read(buf); if (n < 0) break; update(buf, 0, n) }
            }.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
