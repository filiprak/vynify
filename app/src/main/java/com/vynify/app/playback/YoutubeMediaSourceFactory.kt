package com.vynify.app.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.DefaultDashChunkSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.vynify.app.diag.DiagLog
import com.vynify.app.diag.LogRedactor
import com.vynify.app.engine.YoutubeDataSource
import java.io.ByteArrayInputStream
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeOtfDashManifestCreator
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeProgressiveDashManifestCreator
import org.schabi.newpipe.extractor.stream.DeliveryMethod

/**
 * Builds media sources for YouTube audio streams:
 * progressive streams are wrapped in a generated DASH manifest (so ExoPlayer fetches small
 * ranges, which YouTube throttles far less), falling back to a plain progressive source.
 * Each item's data sources renew its stream URL when YouTube refuses it ([RenewableStream]).
 */
@UnstableApi
class YoutubeMediaSourceFactory : MediaSource.Factory {

    private val progressiveDataSource = progressiveDataSource(streamUrls = null)

    private var drmProvider: DrmSessionManagerProvider? = null
    private var loadErrorPolicy: LoadErrorHandlingPolicy? = null

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider) = apply {
        drmProvider = provider
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy) = apply {
        loadErrorPolicy = policy
    }

    override fun getSupportedTypes(): IntArray = intArrayOf(C.CONTENT_TYPE_DASH, C.CONTENT_TYPE_OTHER)

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val resolved = ResolvedCache[mediaItem.mediaId]
            ?: return progressive(mediaItem) // e.g. a bare URI; just try to play it
        val audio = resolved.audio
        val itag = audio.itagItem
        val duration = resolved.info.duration
        DiagLog.i(
            TAG,
            "${LogRedactor.trackLabel(resolved.track)}: ${audio.deliveryMethod}, itag ${itag?.id}, " +
                "${audio.format?.name} ${audio.averageBitrate} kbps",
        )

        val streamUrls = RenewableStream(resolved)
        if (itag != null) {
            try {
                val manifest = when (audio.deliveryMethod) {
                    DeliveryMethod.PROGRESSIVE_HTTP ->
                        YoutubeProgressiveDashManifestCreator.fromProgressiveStreamingUrl(audio.content, itag, duration)
                    DeliveryMethod.DASH ->
                        YoutubeOtfDashManifestCreator.fromOtfStreamingUrl(audio.content, itag, duration)
                    else -> null
                }
                if (manifest != null) {
                    val parsed = DashManifestParser().parse(
                        Uri.parse(audio.content),
                        ByteArrayInputStream(manifest.toByteArray()),
                    )
                    val dashDataSource = YoutubeDataSource.Factory(
                        rangeParameterEnabled = true,
                        rnParameterEnabled = true,
                        streamUrls = streamUrls,
                    )
                    return DashMediaSource.Factory(DefaultDashChunkSource.Factory(dashDataSource), dashDataSource)
                        .applyCommon()
                        .createMediaSource(parsed, mediaItem)
                }
            } catch (e: Exception) {
                DiagLog.w(TAG, "DASH manifest generation failed, falling back to progressive", e)
            }
        }
        return progressive(mediaItem.buildUpon().setUri(audio.content).build(), progressiveDataSource(streamUrls))
    }

    private fun progressiveDataSource(streamUrls: YoutubeDataSource.StreamUrls?) =
        YoutubeDataSource.Factory(rangeParameterEnabled = false, rnParameterEnabled = true, streamUrls = streamUrls)

    private fun progressive(item: MediaItem, dataSource: YoutubeDataSource.Factory = progressiveDataSource): MediaSource =
        ProgressiveMediaSource.Factory(dataSource).applyCommon().createMediaSource(item)

    private fun <T : MediaSource.Factory> T.applyCommon(): T = apply {
        drmProvider?.let { setDrmSessionManagerProvider(it) }
        loadErrorPolicy?.let { setLoadErrorHandlingPolicy(it) }
    }

    private companion object {
        const val TAG = "YtMediaSourceFactory"
    }
}
