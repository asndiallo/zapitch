package app.zapitch.tv.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.zapitch.domain.model.StreamHeaders

@OptIn(UnstableApi::class)
internal object StreamSources {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000

    fun factory(
        context: Context,
        headers: StreamHeaders,
    ): DefaultMediaSourceFactory =
        DefaultMediaSourceFactory(context)
            .setDataSourceFactory(http(headers))
            .setLoadErrorHandlingPolicy(NoHiddenRetries())

    /** How every provider connection is made, by the player or by the live recorder. */
    fun http(headers: StreamHeaders): DefaultHttpDataSource.Factory {
        val http =
            DefaultHttpDataSource
                .Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
                .setReadTimeoutMs(READ_TIMEOUT_MS)
        headers.userAgent?.let(http::setUserAgent)
        headers.referrer?.let { http.setDefaultRequestProperties(mapOf("Referer" to it)) }
        return http
    }
}
