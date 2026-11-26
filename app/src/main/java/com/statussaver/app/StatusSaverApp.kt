package com.statussaver.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.allowRgb565
import coil3.video.VideoFrameDecoder

class StatusSaverApp : Application(), SingletonImageLoader.Factory {

    /**
     * One shared loader: thumbnails are decoded at the size they're drawn, RGB_565 halves memory for
     * grid tiles, and the memory cache keeps already-decoded video frames so scrolling back is instant.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .allowRgb565(true)
            .build()
}
