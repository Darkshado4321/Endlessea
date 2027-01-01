package dev.endlesssea.player

import dev.endlesssea.core.util.Formats

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File
import java.security.MessageDigest

/**
 * Cache disque partagé (128 Mo LRU) pour les flux HTTP/HTTPS du lecteur Media3.
 * Instance unique par processus pour éviter tout conflit de verrou SimpleCache.
 */
@UnstableApi
internal object EsMediaCache {

    private const val MAX_CACHE_BYTES = 128L * 1024L * 1024L

    @Volatile
    private var cache: SimpleCache? = null

    // §optimisation-vitesse : MessageDigest reutilise par thread. Auparavant,
    // [mediaCacheKey] appelait MessageDigest.getInstance("SHA-256") a
    // chaque segment charge avec des headers (lookup du fournisseur Java
    // par segment) — un cout CPU repeté sur des milliers de segments HLS.
    private val digestThreadLocal = ThreadLocal<MessageDigest> {
        MessageDigest.getInstance("SHA-256")
    }

    fun get(context: Context): SimpleCache? {
        cache?.let { return it }
        return synchronized(this) {
            cache ?: runCatching {
                val appCtx = context.applicationContext
                val dir = File(appCtx.cacheDir, "es_media_cache").apply { mkdirs() }
                SimpleCache(
                    dir,
                    LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                    StandaloneDatabaseProvider(appCtx),
                ).also { cache = it }
            }.getOrNull()
        }
    }

    /**
     * Cle de cache : l'URL seule servait les octets d'une source a une autre
     * quand la meme URL exigeait des en-tetes differents (Referer/Cookie).
     * On suffixe une empreinte des en-tetes — jamais leur valeur, qui ne doit
     * pas finir en clair dans la base du cache.
     */
    fun mediaCacheKey(uri: String, headers: Map<String, String>): String {
        if (headers.isEmpty()) return uri
        val canonical = headers.entries
            .sortedBy { it.key.lowercase() }
            .joinToString("\n") { "${it.key.lowercase()}:${it.value}" }
        val digest = Formats.toHexLower(
            digestThreadLocal.get().apply { reset() }
                .digest(canonical.toByteArray(Charsets.UTF_8)),
        ).take(16)
        return "$uri#es-h:$digest"
    }

    fun wrap(
        context: Context,
        upstream: DataSource.Factory,
        isRemoteHttp: Boolean,
        headers: Map<String, String> = emptyMap(),
    ): DataSource.Factory {
        if (!isRemoteHttp) return upstream
        val shared = get(context) ?: return upstream
        return CacheDataSource.Factory()
            .setCache(shared)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory { dataSpec -> mediaCacheKey(dataSpec.key ?: dataSpec.uri.toString(), headers) }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
}
