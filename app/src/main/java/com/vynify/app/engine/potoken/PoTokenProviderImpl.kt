package com.vynify.app.engine.potoken

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.vynify.app.VynifyApp
import com.vynify.app.BuildConfig
import com.vynify.app.diag.DiagLog
import io.reactivex.rxjava3.core.Single
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.InnertubeClientRequestInfo
import org.schabi.newpipe.extractor.services.youtube.PoTokenProvider
import org.schabi.newpipe.extractor.services.youtube.PoTokenResult
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper

object PoTokenProviderImpl : PoTokenProvider {
    val TAG = PoTokenProviderImpl::class.simpleName ?: "PoTokenProvider"
    private val webViewSupported by lazy {
        try {
            android.webkit.CookieManager.getInstance()
            true
        } catch (_: Throwable) {
            false
        }
    }
    private var webViewBadImpl = false // whether the system has a bad WebView implementation

    private object WebPoTokenGenLock
    private var webPoTokenVisitorData: String? = null
    private var webPoTokenStreamingPot: String? = null
    private var webPoTokenGenerator: PoTokenGenerator? = null

    override fun getWebClientPoToken(videoId: String): PoTokenResult? {
        if (!webViewSupported || webViewBadImpl) {
            return null
        }

        try {
            return getWebClientPoToken(videoId = videoId, forceRecreate = false)
        } catch (e: RuntimeException) {
            // RxJava's Single wraps exceptions into RuntimeErrors, so we need to unwrap them here
            when (val cause = e.cause) {
                is BadWebViewException -> {
                    DiagLog.e(TAG, "Could not obtain poToken because WebView is broken", e)
                    webViewBadImpl = true
                    return null
                }

                null -> throw e

                else -> throw cause // includes PoTokenException
            }
        }
    }

    /**
     * @param forceRecreate whether to force the recreation of [webPoTokenGenerator], to be used in
     * case the current [webPoTokenGenerator] threw an error last time
     * [PoTokenGenerator.generatePoToken] was called
     */
    private fun getWebClientPoToken(videoId: String, forceRecreate: Boolean): PoTokenResult {
        // just a helper class since Kotlin does not have builtin support for 4-tuples
        data class Quadruple<T1, T2, T3, T4>(val t1: T1, val t2: T2, val t3: T3, val t4: T4)

        val (poTokenGenerator, visitorData, streamingPot, hasBeenRecreated) =
            synchronized(WebPoTokenGenLock) {
                val shouldRecreate = webPoTokenGenerator == null || forceRecreate ||
                    webPoTokenGenerator!!.isExpired()

                if (shouldRecreate) {
                    val innertubeClientRequestInfo = InnertubeClientRequestInfo.ofWebClient()
                    innertubeClientRequestInfo.clientInfo.clientVersion =
                        YoutubeParsingHelper.getClientVersion()

                    webPoTokenVisitorData = YoutubeParsingHelper.getVisitorDataFromInnertube(
                        innertubeClientRequestInfo,
                        NewPipe.getPreferredLocalization(),
                        NewPipe.getPreferredContentCountry(),
                        YoutubeParsingHelper.getYouTubeHeaders(),
                        YoutubeParsingHelper.YOUTUBEI_V1_URL,
                        null,
                        false
                    )
                    // close the current webPoTokenGenerator on the main thread
                    webPoTokenGenerator?.let { closeOnMainThread(it) }
                    // Until the new one is fully set up, so a failure recreates it next time
                    webPoTokenGenerator = null

                    // create a new webPoTokenGenerator
                    val generator = PoTokenWebView
                        .newPoTokenGenerator(VynifyApp.instance).await(GENERATOR_TIMEOUT_S)

                    // The streaming poToken needs to be generated exactly once before generating
                    // any other (player) tokens.
                    webPoTokenStreamingPot = try {
                        generator.generatePoToken(webPoTokenVisitorData!!).await(TOKEN_TIMEOUT_S)
                    } catch (e: Throwable) {
                        closeOnMainThread(generator)
                        throw e
                    }
                    webPoTokenGenerator = generator
                }

                return@synchronized Quadruple(
                    webPoTokenGenerator!!,
                    webPoTokenVisitorData!!,
                    webPoTokenStreamingPot!!,
                    shouldRecreate
                )
            }

        val playerPot = try {
            // Not using synchronized here, since poTokenGenerator would be able to generate
            // multiple poTokens in parallel if needed. The only important thing is for exactly one
            // visitorData/streaming poToken to be generated before anything else.
            poTokenGenerator.generatePoToken(videoId).await(TOKEN_TIMEOUT_S)
        } catch (throwable: Throwable) {
            if (hasBeenRecreated) {
                // the poTokenGenerator has just been recreated (and possibly this is already the
                // second time we try), so there is likely nothing we can do
                throw throwable
            } else {
                // retry, this time recreating the [webPoTokenGenerator] from scratch;
                // this might happen for example if the app goes in the background and the WebView
                // content is lost
                DiagLog.e(TAG, "Failed to obtain poToken, retrying", throwable)
                return getWebClientPoToken(videoId = videoId, forceRecreate = true)
            }
        }

        if (BuildConfig.DEBUG) {
            Log.d(
                TAG,
                "poToken for $videoId: playerPot=$playerPot, " +
                    "streamingPot=$streamingPot, visitor_data=$visitorData"
            )
        }

        return PoTokenResult(visitorData, playerPot, streamingPot)
    }

    private fun closeOnMainThread(generator: PoTokenGenerator) {
        Handler(Looper.getMainLooper()).post { generator.close() }
    }

    /**
     * Like [Single.blockingGet] (same exceptions), but gives up after [seconds]: the generator is
     * called under [WebPoTokenGenLock], so a WebView that never answers would otherwise hang every
     * later stream resolution, and the player's loading state with it. The abandoned [Single] is
     * not disposed, so a late result or error is simply dropped.
     */
    private fun <T : Any> Single<T>.await(seconds: Long): T {
        try {
            return toFuture().get(seconds, TimeUnit.SECONDS)
        } catch (e: ExecutionException) {
            when (val cause = e.cause) {
                is RuntimeException -> throw cause
                is Error -> throw cause
                else -> throw RuntimeException(cause)
            }
        } catch (_: TimeoutException) {
            throw RuntimeException(PoTokenException("No poToken after $seconds s"))
        }
    }

    /** Creating a generator loads the WebView and fetches BotGuard's challenge. */
    private const val GENERATOR_TIMEOUT_S = 30L
    private const val TOKEN_TIMEOUT_S = 15L
}
