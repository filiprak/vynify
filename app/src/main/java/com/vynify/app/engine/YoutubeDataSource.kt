package com.vynify.app.engine

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource.HttpDataSourceException
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.datasource.TransferListener
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getVisionOsUserAgent
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.isVisionOsStreamingUrl
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.isWebStreamingUrl

/**
 * Fetches YouTube media the way YouTube's own clients do. Implemented as a wrapper that rewrites each [DataSpec] before handing it
 * to Media3's [DefaultHttpDataSource]:
 *
 * - `videoplayback` URLs get a `&rn=` request counter, and (if [rangeParameterEnabled]) the
 *   requested byte range as a `&range=` query parameter instead of a `Range` header.
 * - Requests are POSTs with the body `x\0`, like official clients.
 * - Web-client URLs get Origin/Referer and fetch metadata headers; visionOS URLs get its UA.
 * - A response that ends before all expected bytes arrived (YouTube sometimes closes it early)
 *   fails the read instead of looking like the end of the media: the player then retries from
 *   where it stopped rather than ending the track early and jumping to the next one.
 * - A stream URL that YouTube refuses (HTTP 403: expired, or cut off after a while) is swapped
 *   for a fresh one from [StreamUrls], and the request made again, while the player keeps
 *   playing what it has buffered. Later requests use the fresh URL.
 */
@UnstableApi
class YoutubeDataSource private constructor(
    private val upstream: DefaultHttpDataSource,
    private val rangeParameterEnabled: Boolean,
    private val rnParameterEnabled: Boolean,
    private val streamUrls: StreamUrls?,
) : DataSource by upstream {

    private var requestNumber = 0L

    /** The request being read, and how many bytes it must deliver ([C.LENGTH_UNSET] if unknown). */
    private var openedSpec: DataSpec? = null
    private var expectedBytes = C.LENGTH_UNSET.toLong()
    private var bytesRead = 0L

    override fun open(dataSpec: DataSpec): Long {
        val requested = dataSpec.uri.toString()
        val url = streamUrls?.takeIf { isStreamingUrl(requested) }?.current() ?: requested
        val opened = try {
            open(dataSpec, url)
        } catch (e: InvalidResponseCodeException) {
            if (e.responseCode != 403 || streamUrls == null || !isStreamingUrl(url)) throw e
            upstream.close()
            val fresh = streamUrls.renew(url) ?: throw e
            open(dataSpec, fresh)
        }
        openedSpec = dataSpec
        bytesRead = 0
        expectedBytes = expectedLength(
            requestedPosition = dataSpec.position,
            requestedLength = dataSpec.length,
            contentRange = upstream.responseHeaders.entries
                .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                ?.value?.firstOrNull(),
        )
        return opened
    }

    /** Opens [dataSpec] from [streamUrl] (its own URL, or a fresh one for the same stream). */
    private fun open(dataSpec: DataSpec, streamUrl: String): Long {
        val request = rewriteRequest(
            url = streamUrl,
            position = dataSpec.position,
            length = dataSpec.length,
            requestNumber = requestNumber,
            rangeParameterEnabled = rangeParameterEnabled,
            rnParameterEnabled = rnParameterEnabled,
        )
        if (request.consumedRequestNumber) requestNumber++
        val url = request.url

        val headers = HashMap(dataSpec.httpRequestHeaders)
        if (isWebStreamingUrl(url)) {
            headers["Origin"] = YOUTUBE_BASE_URL
            headers["Referer"] = YOUTUBE_BASE_URL
            headers["Sec-Fetch-Dest"] = "empty"
            headers["Sec-Fetch-Mode"] = "cors"
            headers["Sec-Fetch-Site"] = "cross-site"
        }
        headers["TE"] = "trailers"
        headers["User-Agent"] = if (isVisionOsStreamingUrl(url)) {
            getVisionOsUserAgent(null)
        } else {
            DownloaderImpl.USER_AGENT
        }

        val rewritten = dataSpec.buildUpon()
            .setUri(Uri.parse(url))
            .setPosition(request.position)
            .setLength(request.length)
            .setHttpMethod(DataSpec.HTTP_METHOD_POST)
            .setHttpBody(POST_BODY)
            .setHttpRequestHeaders(headers)
            .build()
        return upstream.open(rewritten)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = upstream.read(buffer, offset, length)
        if (read == C.RESULT_END_OF_INPUT) {
            if (expectedBytes != C.LENGTH_UNSET.toLong() && bytesRead < expectedBytes) {
                throw HttpDataSourceException(
                    "Stream ended after $bytesRead of $expectedBytes bytes",
                    openedSpec ?: DataSpec(Uri.EMPTY),
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    HttpDataSourceException.TYPE_READ,
                )
            }
        } else {
            bytesRead += read
        }
        return read
    }

    override fun close() {
        openedSpec = null
        expectedBytes = C.LENGTH_UNSET.toLong()
        upstream.close()
    }

    /**
     * The URL of the one stream a [Factory]'s data sources fetch, which can be renewed when
     * YouTube refuses it. Every `videoplayback` request of those data sources is for that stream.
     */
    interface StreamUrls {
        /** The URL to fetch the stream from now: the latest renewed one, else null (as requested). */
        fun current(): String?

        /**
         * A fresh URL for the stream after YouTube refused [refusedUrl], or null to give up (the
         * player then reports the error). Called on a loading thread; may block.
         */
        fun renew(refusedUrl: String): String?
    }

    /**
     * @param streamUrls renews the stream's URL when YouTube refuses it; only for data sources
     *     that fetch a single stream (one media item's)
     */
    class Factory(
        private val rangeParameterEnabled: Boolean,
        private val rnParameterEnabled: Boolean,
        private val transferListener: TransferListener? = null,
        private val streamUrls: StreamUrls? = null,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            val http = DefaultHttpDataSource.Factory()
                .setUserAgent(null) // set per request in open()
                .setAllowCrossProtocolRedirects(true)
                .createDataSource()
            transferListener?.let { http.addTransferListener(it) }
            return YoutubeDataSource(http, rangeParameterEnabled, rnParameterEnabled, streamUrls)
        }
    }

    /** Result of [rewriteRequest]. */
    internal data class RewrittenRequest(
        val url: String,
        val position: Long,
        val length: Long,
        val consumedRequestNumber: Boolean,
    )

    internal companion object {
        const val RN_PARAMETER = "&rn="

        /**
         * Pure URL/range rewriting (see the class doc). Only `videoplayback` URLs are touched.
         * With the range parameter, the returned position/length are reset because the server
         * answers with exactly the requested bytes.
         */
        fun rewriteRequest(
            url: String,
            position: Long,
            length: Long,
            requestNumber: Long,
            rangeParameterEnabled: Boolean,
            rnParameterEnabled: Boolean,
        ): RewrittenRequest {
            if (!isStreamingUrl(url)) {
                return RewrittenRequest(url, position, length, consumedRequestNumber = false)
            }
            var newUrl = url
            var consumed = false
            if (rnParameterEnabled && !url.contains(RN_PARAMETER)) {
                newUrl += RN_PARAMETER + requestNumber
                consumed = true
            }
            if (!rangeParameterEnabled) {
                return RewrittenRequest(newUrl, position, length, consumed)
            }
            val unset = C.LENGTH_UNSET.toLong()
            if (position != 0L || length != unset) {
                newUrl += "&range=$position-" + if (length != unset) "${position + length - 1}" else ""
            }
            return RewrittenRequest(newUrl, 0L, unset, consumed)
        }

        /** Whether [url] fetches media (`/videoplayback`), not e.g. a manifest or a thumbnail. */
        fun isStreamingUrl(url: String): Boolean =
            runCatching { java.net.URI(url).path }.getOrNull().orEmpty().startsWith("/videoplayback")

        /**
         * How many bytes a request for [requestedLength] bytes from [requestedPosition] must
         * deliver: the requested length if bounded, else the rest of the file per the response's
         * [contentRange] (`bytes start-end/total`); [C.LENGTH_UNSET] if unknown.
         */
        fun expectedLength(requestedPosition: Long, requestedLength: Long, contentRange: String?): Long {
            val unset = C.LENGTH_UNSET.toLong()
            if (requestedLength != unset) return requestedLength
            val total = contentRange?.substringAfterLast('/', "")?.trim()?.toLongOrNull() ?: return unset
            return (total - requestedPosition).takeIf { it >= 0 } ?: unset
        }

        const val YOUTUBE_BASE_URL = "https://www.youtube.com"
        val POST_BODY = byteArrayOf(0x78, 0)
    }
}
