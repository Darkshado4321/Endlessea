package dev.endlesssea.player

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Cache disque partagé (128 Mo LRU) pour les flux HTTP/HTTPS du lecteur Media3.
 * Instance unique par processus pour éviter tout conflit de verrou SimpleCache.
 */
@UnstableApi
internal object EsMediaCache {

    private const val MAX_CACHE_BYTES = 128L * 1024L * 1024L

    @Volatile
    private var cache: SimpleCache? = null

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

    fun wrap(
        context: Context,
        upstream: DataSource.Factory,
        isRemoteHttp: Boolean,
    ): DataSource.Factory {
        if (!isRemoteHttp) return upstream
        val shared = get(context) ?: return upstream
        return CacheDataSource.Factory()
            .setCache(shared)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
}
