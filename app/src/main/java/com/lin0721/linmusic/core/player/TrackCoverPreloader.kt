package com.lin0721.linmusic.core.player

import android.content.Context
import coil.Coil
import coil.request.Disposable
import coil.request.ImageRequest

// 提前把封面塞进 Coil 缓存，切歌时直接命中避免空白
class TrackCoverPreloader(private val context: Context) {
    private var lastPreloadedUrl: String? = null
    private var pending: Disposable? = null

    fun preload(coverUrl: String) {
        if (lastPreloadedUrl == coverUrl) return
        pending?.dispose()
        pending = null
        lastPreloadedUrl = coverUrl
        if (coverUrl.isBlank()) return
        val imageRequest = ImageRequest.Builder(context)
            .data(coverUrl)
            .size(1024, 1024)
            .scale(coil.size.Scale.FIT)
            .allowHardware(false)
            .build()
        pending = Coil.imageLoader(context).enqueue(imageRequest)
    }
}
