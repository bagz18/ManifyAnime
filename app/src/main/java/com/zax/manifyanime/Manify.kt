package com.zax.manifyanime

import android.annotation.SuppressLint
import android.app.Application
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.serviceLoaderEnabled
import com.zax.manifyanime.data.Core

class Manify : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        core = Core(this)
        News.plan(this, core.store.news.value)
    }

    /** Posters and avatars. Always still, even when the file could move. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .serviceLoaderEnabled(false)
        .components { add(OkHttpNetworkFetcherFactory()) }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, .2).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("posters")).maxSizeBytes(80L * 1024 * 1024).build() }
        .allowHardware(false) // poster colours are read from the pixels
        .crossfade(160).build()

    /** Comment banners. Shares the disk cache, so a banner is downloaded once whether or not it moves. */
    val moving: ImageLoader by lazy {
        SingletonImageLoader.get(this).newBuilder().components {
            add(OkHttpNetworkFetcherFactory())
            add(if (Build.VERSION.SDK_INT >= 28) AnimatedImageDecoder.Factory() else GifDecoder.Factory())
        }.memoryCache(null).allowHardware(true).build()
    }

    companion object {
        /** Lives as long as the process and holds the application context only. */
        @SuppressLint("StaticFieldLeak")
        lateinit var core: Core
    }
}
