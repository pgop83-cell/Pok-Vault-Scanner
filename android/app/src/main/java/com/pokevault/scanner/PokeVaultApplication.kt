package com.pokevault.scanner

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.pokevault.scanner.ui.Sfx

/** Configura Coil para que las animaciones se muevan. */
class PokeVaultApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        Sfx.init(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
        }
        .crossfade(true)
        .build()
}
