package com.nabd.app.data

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Shared disk cache & prefetcher for Media3 ExoPlayer so video feeds load and swipe rapidly.
 */
@OptIn(UnstableApi::class)
object NabdVideoCache {
    private const val CACHE_DIR_NAME = "nabd_video_cache"
    private const val MAX_CACHE_BYTES = 128L * 1024L * 1024L
    private const val PREFETCH_BYTES = 768L * 1024L

    @Volatile
    private var cache: SimpleCache? = null

    fun getCache(context: Context): SimpleCache {
        return cache ?: synchronized(this) {
            cache ?: SimpleCache(
                File(context.applicationContext.cacheDir, CACHE_DIR_NAME),
                LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                StandaloneDatabaseProvider(context.applicationContext),
            ).also { cache = it }
        }
    }

    fun dataSourceFactory(context: Context): DataSource.Factory {
        val appContext = context.applicationContext
        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(10_000)
            .setAllowCrossProtocolRedirects(true)
        val upstreamFactory = DefaultDataSource.Factory(appContext, httpFactory)
        return CacheDataSource.Factory()
            .setCache(getCache(appContext))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    suspend fun prefetchVideo(context: Context, video: VideoItem) {
        if (video.isPhoto || video.sourceType != SourceType.REMOTE || video.source.isBlank()) return
        withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            runCatching {
                val uri = Uri.parse(video.source)
                val cacheFactory = dataSourceFactory(context) as CacheDataSource.Factory
                val cacheDataSource = cacheFactory.createDataSourceForDownloading()
                val dataSpec = DataSpec.Builder()
                    .setUri(uri)
                    .setLength(PREFETCH_BYTES)
                    .build()
                CacheWriter(cacheDataSource, dataSpec, null, null).cache()
            }
        }
    }
}
