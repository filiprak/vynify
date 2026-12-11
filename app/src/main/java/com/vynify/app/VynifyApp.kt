package com.vynify.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.vynify.app.engine.DownloaderImpl
import com.vynify.app.engine.potoken.PoTokenProviderImpl
import com.vynify.app.settings.FavoritesStore
import com.vynify.app.settings.SettingsStore
import java.util.Locale
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor

class VynifyApp : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        instance = this
        SettingsStore.init(this)
        FavoritesStore.init(this)

        val locale = Locale.getDefault()
        val downloader = DownloaderImpl.init()
        NewPipe.init(
            downloader,
            Localization.fromLocale(locale),
            ContentCountry(locale.country.ifEmpty { "US" })
        )
        // Needed so YouTube serves playable stream URLs
        YoutubeStreamExtractor.setPoTokenProvider(PoTokenProviderImpl)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .crossfade(true)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = { DownloaderImpl.getInstance().client }))
        }
        .build()

    companion object {
        lateinit var instance: VynifyApp
            private set
    }
}
