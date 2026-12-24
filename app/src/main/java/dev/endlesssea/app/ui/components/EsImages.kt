package dev.endlesssea.app

import android.content.Context
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * §4 — Images des extensions & des fiches : tout le chargement d'images de l'app
 * passe par CE ImageLoader partagé, jamais par le Coil par défaut.
 *
 * Pourquoi le Coil par défaut échouait : pas d'User-Agent honnête, pas de DNS
 * DoH, pas de cache contrôlé, et surtout aucun fallback visible. Une extension
 * sans image rendait simplement un carré noir silencieux.
 *
 * « Audit images » :
 *  - [VÉRIFICATION] URL : accepte http/https, rejette `javascript:` & co (`safeImageUrl`).
 *  - [VÉRIFICATION] Redirection : Coil suit automatiquement (OkHttp).
 *  - [VÉRIFICATION] Cache : mémoire 32 Mo max 25 % dispo, disque 512 Mo.
 *  - [VÉRIFICATION] Headers : UA EndlessSea sur chaque requête réseau.
 *  - [VÉRIFICATION] Formats : PNG/JPEG/WebP/GIF (Coil bitmap, pas de SVG distant).
 *  - [VÉRIFICATION] Erreur : croix rouge doublée d'un placeholder « vague » vecteur.
 *  - [NON VÉRIFIÉ] URL invalide dans un dépôt tiers : on n'a pas de dépôt réel
 *    pour tester, le fallback doit se déclencher ; le dépôt de démo est servi
 *    depuis Internet Archive (URL publique stable).
 *
 * « Note » DiskCache.Builder existe depuis Coil 2.3. Rétro-compat OK sur API 26.
 */
object EsImages {

    @Volatile
    private var _ok: Boolean = false

    /**
     * Instance unique, créée une seule fois par process.
     *
     * « Piège » `imageLoader` est appelé depuis un composable : sans
     * mémoïsation, chaque recomposition reconstruisait un ImageLoader complet —
     * donc un second `DiskCache` sur LE MÊME répertoire. Coil/okio verrouille ce
     * répertoire : la deuxième instance échoue à ouvrir son journal et TOUTES
     * les images partent en `State.Error` (placeholder partout), pendant que les
     * OkHttpClient et leurs pools de threads s'accumulent.
     */
    @Volatile
    private var instance: ImageLoader? = null

    /** Brique primaire : ImageLoader partagé — construit une fois, réutilisé ensuite. */
    fun imageLoader(context: Context): ImageLoader {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: build(context.applicationContext).also {
                instance = it
                Coil.setImageLoader(it)
                _ok = true
            }
        }
    }

    private fun build(appContext: Context): ImageLoader {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE)
            as? android.app.ActivityManager
        val isTv = appContext.packageManager.hasSystemFeature(
            android.content.pm.PackageManager.FEATURE_LEANBACK,
        )
        val caches = dev.endlesssea.app.max13f.PerfLogic.imageCaches(
            memoryClassMb = am?.memoryClass ?: 0,
            lowRamDevice = am?.isLowRamDevice == true,
            isTelevision = isTv,
            freeDiskBytes = runCatching { appContext.cacheDir.usableSpace }.getOrDefault(0L),
        )
        return ImageLoader.Builder(appContext)
            // §vignettes-locales : une image de la vidéo sert d'affiche, comme
            // dans un gestionnaire de fichiers (content:// → frame décodée).
            .components {
                add(coil.decode.VideoFrameDecoder.Factory())
            }
            .diskCache {
                // « Piège » Coil 2.x : DiskCache.Builder.build fait
                // checkNotNull(directory) { "directory == null" }. Sans
                //.directory(...), la construction LÈVE une IllegalStateException
                // à la première image demandée — donc AUCUNE image ne s'affiche.
                // Chantier F : tailles dimensionnées par l'appareil
                // (avant 512 Mo/32 Mo fixes : trop pour une box TV).
                DiskCache.Builder()
                    .directory(java.io.File(appContext.cacheDir, "image_cache"))
                    .maxSizeBytes(caches.diskBytes)
                    .build()
            }
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizeBytes(caches.memoryBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                    .build()
            }
            .okHttpClient {
                dev.endlesssea.core.net.HttpClients.baseBuilder()
                    .addInterceptor { chain ->
                        val req = chain.request()
                        var res = chain.proceed(req)
                        // Beaucoup de CDN d'affiches bloquent sans Referer du domaine (anti-hotlink) :
                        // on réessaie une fois avec Referer = origine + Accept image.
                        if (res.code == 401 || res.code == 403 || res.code == 404) {
                            if (req.header("Referer") == null) {
                                res.close()
                                val origin = req.url.scheme + "://" + req.url.host + "/"
                                val retry = req.newBuilder()
                                    .header("Referer", origin)
                                    .header("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
                                    .build()
                                res = chain.proceed(retry)
                            }
                        }
                        res
                    }
                    .build() // UA + DoH + timeouts + anti-hotlink
            }
            .respectCacheHeaders(false) // certains serveurs d'extensions ferment le cache
            .crossfade(true)
            .build()
    }

    /**
     * [VÉRIFICATION] URL — requête HEAD/GET légère contre le client HTTP durci
     * (UA + DoH + repli). `headOnly=true` n'encode jamais le corps.
     *
     * @param url      URL à tester (peut être null/vide)
     * @param headOnly si true, on fait un HEAD ; sinon GET des 64 premiers Ko
     * @param onResult callback — ok=true si HTTP 2xx/3xx final réussi
     */
    fun checkUrl(
        url: String?,
        headOnly: Boolean = false,
        onResult: (ok: Boolean, bytes: ByteArray?) -> Unit,
    ) {
        if (url.isNullOrBlank()) { onResult(false, null); return }
        val safe = safeImageUrl(url) ?: run { onResult(false, null); return }
        // Chantier F : pool borné (2 fils) + client partagé — avant,
        // un Thread et un OkHttpClient neufs par vérification.
        val r: Runnable = Runnable {
            runCatching {
                val client: okhttp3.OkHttpClient = sharedCheckClient
                val rb = okhttp3.Request.Builder()
                    .url(safe)
                    .header("User-Agent", dev.endlesssea.core.net.HttpClients.USER_AGENT)
                if (headOnly) rb.head() else {
                    rb.get()
                    rb.header("Range", "bytes=0-65535")
                }
                client.newCall(rb.build()).execute().use { res: okhttp3.Response ->
                    if (res.isSuccessful) {
                        val bytes: ByteArray? = if (headOnly) null else res.body?.bytes()
                        onResult(true, bytes)
                    } else {
                        onResult(false, null)
                    }
                }
            }.onFailure { onResult(false, null) }
        }
        checkExecutor.execute(r)
    }

    /**
     * Découpe une URL de schéma dangereux. Retourne null si l'URL est vide,
     * non http(s), ou si elle tente un `data:` / `javascript:` (fuite XSS).
     */
    /**
     * Taille de décodage demandée à Coil, bornée (ES-166).
     *
     * Une affiche affichée en 120 dp ne doit pas être décodée en pleine
     * résolution : on demande la taille d'affichage multipliée par la
     * densité, chaque dimension bornée à [MIN_REQUEST_PX]..[MAX_REQUEST_PX].
     * Les entrées invalides (NaN, négatives, densité absurde) retombent sur
     * des valeurs sûres plutôt que de produire une requête de 0 px.
     * Logique pure, testée.
     */
    fun boundedRequestSize(
        widthDp: Float,
        heightDp: Float,
        density: Float = 2f,
        maxPx: Int = MAX_REQUEST_PX,
    ): Pair<Int, Int> {
        val d = if (density.isFinite()) density.coerceIn(0.5f, 4f) else 2f
        val cap = maxPx.coerceIn(MIN_REQUEST_PX, MAX_REQUEST_PX)
        fun dim(dp: Float): Int {
            val px = if (dp.isFinite() && dp > 0f) dp * d else MIN_REQUEST_PX.toFloat()
            return px.toInt().coerceIn(MIN_REQUEST_PX, cap)
        }
        return dim(widthDp) to dim(heightDp)
    }

    private val checkExecutor: java.util.concurrent.ExecutorService =
        java.util.concurrent.Executors.newFixedThreadPool(2) { runnable ->
            Thread(runnable, "es-image-check").apply { isDaemon = true }
        }

    private val sharedCheckClient: okhttp3.OkHttpClient by lazy {
        dev.endlesssea.core.net.HttpClients.baseBuilder().build()
    }

    const val MIN_REQUEST_PX = 64
    const val MAX_REQUEST_PX = 1600

    fun safeImageUrl(url: String?): String? {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // Caractères de contrôle = URL forgée ou tronquée : refus net plutôt
        // qu'une requête Coil vouée à l'échec silencieux.
        if (raw.any { it.code < 0x20 || it.code == 0x7F }) return null
        // Les CDN renvoient souvent des URL protocol-relative (« //cdn/… »)
        // et des chemins avec espaces : normaliser au lieu de perdre
        // l'affiche. Les espaces sont encodés, jamais envoyés tels quels.
        val u = (if (raw.startsWith("//")) "https:$raw" else raw)
            .replace(" ", "%20")
        val lower = u.lowercase()
        return when {
            lower.startsWith("http://") || lower.startsWith("https://") -> u
            // §vignettes-locales : les URI de contenu (SAF / MediaStore) sont
            // décodées localement par VideoFrameDecoder — aucun risque réseau.
            lower.startsWith("content://") || lower.startsWith("file://") -> u
            else -> null
        }
    }
}

/**
 * Image placeholder « vague » — dessin vectoriel inline, pas de ressource externe.
 * Utilisé comme fallback en attendant le chargement réel.
 */
@Composable
fun EsImagePlaceholder(modifier: Modifier = Modifier, tint: Color? = null) {
    // §couleurs (conversation 3) : le placeholder suit la palette (accent),
    // plus de bleu figé.
    val tint = tint ?: MaterialTheme.colorScheme.primary
    // Cercle + trait « vague » stylés — 100 % vectoriel inline, zéro asset réseau.
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width.coerceAtLeast(1f)
            drawCircle(
                color = tint.copy(alpha = 0.35f),
                radius = w * 0.12f,
                center = androidx.compose.ui.geometry.Offset(w * 0.5f, size.height * 0.42f),
            )
            drawLine(
                color = tint.copy(alpha = 0.55f),
                start = androidx.compose.ui.geometry.Offset(w * 0.28f, size.height * 0.62f),
                end = androidx.compose.ui.geometry.Offset(w * 0.72f, size.height * 0.52f),
                strokeWidth = 6f,
            )
        }
    }
}

/**
 * Wrapper AsyncImage « durci » — à utiliser PARTOUT au lieu d'AsyncImage brut.
 *
 * - URL purgée via [safeImageUrl]
 * - placeholder « vague » visible pendant le chargement
 * - croix rouge + message FR si l'URL renvoie 404/403/500
 * - gestion du re-wrap Coil (recomposition rapide, rotation, etc.)
 */
@Composable
fun SafeAsyncImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    placeholderModifier: Modifier = Modifier,
    contentScale: androidx.compose.ui.layout.ContentScale = androidx.compose.ui.layout.ContentScale.Fit,
    /**
     * Taille d'affichage approximative, quand l'appelant la connaît (carte,
     * vignette) : la requête Coil est bornée à cette taille × densité au
     * lieu de décoder l'image source en pleine résolution. Null = borne
     * généreuse adaptée aux fonds plein écran, jamais l'illimité.
     */
    targetWidthDp: Float? = null,
    targetHeightDp: Float? = null,
) {
    val context = LocalContextOfImages.current
    // §chantier-L/F : URL améliorée d'abord (miniature remontée / démesurée
    // réduite), originale en repli si la première échoue.
    val candidates = androidx.compose.runtime.remember(url) {
        val safe = EsImages.safeImageUrl(url)
        if (safe == null) {
            emptyList()
        } else {
            dev.endlesssea.app.refplus.ArtworkUrl.urlsAEssayer(safe)
                .mapNotNull { EsImages.safeImageUrl(it) }
                .distinct()
                .ifEmpty { listOf(safe) }
        }
    }
    var attempt by androidx.compose.runtime.remember(url) {
        androidx.compose.runtime.mutableIntStateOf(0)
    }
    val safeUrl = candidates.getOrNull(attempt)
    val loader = androidx.compose.runtime.remember(context) { EsImages.imageLoader(context) }
    // Chantier F : économie de données partagée (UN écouteur pour
    // toute l'app) — avant, chaque image affichée enregistrait le sien.
    val dataSaver = DataSaverState.remember(context)
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val crossfadeMs = dev.endlesssea.app.ui.motion.LocalAppMotion.current.duration(180)
    // Requête mémoïsée : reconstruite seulement si l'URL ou la taille change,
    // pas à chaque recomposition de l'écran qui l'affiche.
    val request = androidx.compose.runtime.remember(
        context, safeUrl, dataSaver, targetWidthDp, targetHeightDp, density, crossfadeMs,
    ) {
        val (reqW, reqH) = when {
            dataSaver -> 480 to 720
            targetWidthDp != null && targetHeightDp != null ->
                EsImages.boundedRequestSize(targetWidthDp, targetHeightDp, density)
            else -> EsImages.boundedRequestSize(800f, 800f, density)
        }
        ImageRequest.Builder(context)
            .data(safeUrl) // null → Coil part direct en Empty → placeholder
            .size(reqW, reqH)
            // Clé mémoire dimensionnée : une vignette et une bannière de la
            // même URL ne se partagent plus le même bitmap (flou ou énorme).
            .memoryCacheKey(
                dev.endlesssea.app.ui.components.EsSurfaceLogic
                    .imageMemoryCacheKey(safeUrl, reqW, reqH),
            )
            .crossfade(crossfadeMs)
            .build()
    }
    var loadState by androidx.compose.runtime.remember(safeUrl) {
        androidx.compose.runtime.mutableStateOf<coil.compose.AsyncImagePainter.State>(
            coil.compose.AsyncImagePainter.State.Empty,
        )
    }
    androidx.compose.foundation.layout.Box(modifier = modifier) {
        // Chantier F : AsyncImage + callbacks d'état au lieu de
        // SubcomposeAsyncImage (sous-composition par carte, coûteuse
        // dans les grilles/carrousels TV). Rendu et replis inchangés.
        coil.compose.AsyncImage(
            model = request,
            contentDescription = contentDescription,
            imageLoader = loader,
            modifier = Modifier.matchParentSize(),
            contentScale = contentScale,
            onLoading = { loadState = it },
            onSuccess = { loadState = it },
            onError = {
                loadState = it
                if (attempt < candidates.lastIndex) attempt += 1
            },
        )
        when (loadState) {
            is coil.compose.AsyncImagePainter.State.Error ->
                EsImagePlaceholder(
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxSize().then(placeholderModifier),
                )
            is coil.compose.AsyncImagePainter.State.Loading,
            is coil.compose.AsyncImagePainter.State.Empty ->
                EsImagePlaceholder(
                    modifier = Modifier.fillMaxSize().then(placeholderModifier),
                )
            else -> Unit
        }
    }
}

/**
 * Image bornée sans sous-composition (chantier F) : AsyncImage +
 * placeholder superposé selon l'état. Décorative par défaut
 * (contentDescription null) : le libellé de la carte porte le titre.
 */
@Composable
fun EsBoundedImage(
    model: ImageRequest,
    modifier: Modifier = Modifier,
    contentScale: androidx.compose.ui.layout.ContentScale =
        androidx.compose.ui.layout.ContentScale.Crop,
    contentDescription: String? = null,
) {
    var state by androidx.compose.runtime.remember(model) {
        androidx.compose.runtime.mutableStateOf<coil.compose.AsyncImagePainter.State>(
            coil.compose.AsyncImagePainter.State.Empty,
        )
    }
    androidx.compose.foundation.layout.Box(modifier = modifier) {
        coil.compose.AsyncImage(
            model = model,
            contentDescription = contentDescription,
            modifier = Modifier.matchParentSize(),
            contentScale = contentScale,
            onLoading = { state = it },
            onSuccess = { state = it },
            onError = { state = it },
        )
        when (state) {
            is coil.compose.AsyncImagePainter.State.Error -> EsImagePlaceholder(
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxSize(),
            )
            is coil.compose.AsyncImagePainter.State.Loading,
            is coil.compose.AsyncImagePainter.State.Empty ->
                EsImagePlaceholder(modifier = Modifier.fillMaxSize())
            else -> Unit
        }
    }
}

/**
 * État « économie de données » partagé : un seul écouteur de
 * préférences pour toutes les images, lecture initiale unique.
 */
private object DataSaverState {
    private val state = androidx.compose.runtime.mutableStateOf(false)
    @Volatile private var registered = false

    @Composable
    fun remember(context: Context): Boolean {
        if (!registered) {
            synchronized(this) {
                if (!registered) {
                    val prefs = context.applicationContext.getSharedPreferences(
                        "endless_sea_prefs", Context.MODE_PRIVATE,
                    )
                    state.value = prefs.getBoolean("dl_data_saver", false)
                    prefs.registerOnSharedPreferenceChangeListener { p, key ->
                        if (key == "dl_data_saver") {
                            state.value = p.getBoolean(key, false)
                        }
                    }
                    registered = true
                }
            }
        }
        return state.value
    }
}

/** Simple accès au Context dans un composable (utilisé par SafeAsyncImage). */
private object LocalContextOfImages {
    val current: Context
        @Composable get() = androidx.compose.ui.platform.LocalContext.current
}
