package com.vynify.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.vynify.app.diag.DiagLog
import com.vynify.app.engine.DownloaderImpl
import com.vynify.app.engine.potoken.PoTokenProviderImpl
import com.vynify.app.settings.FavoritesMigration
import com.vynify.app.settings.FiltersStore
import com.vynify.app.settings.PlaylistStore
import com.vynify.app.settings.SettingsStore
import java.util.Locale
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor

class VynifyApp : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        instance = this
        DiagLog.init(this, "Started Vynify ${BuildConfig.VERSION_NAME}")
        SettingsStore.init(this)
        FiltersStore.init(this)
        PlaylistStore.init(this)
        FavoritesMigration.init(this)

        val locale = Locale.getDefault()
        val downloader = DownloaderImpl.init()
        NewPipe.init(
            downloader,
            Localization.fromLocale(locale),
            ContentCountry(locale.country.ifEmpty { "US" })
        )
        // Needed so YouTube serves playable stream URLs
        YoutubeStreamExtractor.setPoTokenProvider(PoTokenProviderImpl)

        // Old favorite albums become a playlist once their tracklists can be fetched
        MainScope().launch {
            SettingsStore.discogsToken.collect { FavoritesMigration.run() }
        }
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
