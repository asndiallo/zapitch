package app.zapitch.tv.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.zapitch.domain.model.StreamHeaders
import app.zapitch.domain.playback.ConnectionGate

@OptIn(UnstableApi::class)
internal object StreamSources {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000

    /** By then a connection's own timeouts would have ended it, unless it's stuck. */
    private val gate = ConnectionGate(patienceMillis = (CONNECT_TIMEOUT_MS + READ_TIMEOUT_MS).toLong())

    fun factory(
        context: Context,
        headers: StreamHeaders,
    ): DefaultMediaSourceFactory =
        DefaultMediaSourceFactory(context)
            .setDataSourceFactory(http(headers))
            .setLoadErrorHandlingPolicy(NoHiddenRetries())

    /**
     * How every provider connection is made, by the player or by the live recorder. Each call is a new stream, which
     * connects only once the last one has let go.
     */
    fun http(headers: StreamHeaders): DataSource.Factory {
        val http =
            DefaultHttpDataSource
                .Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
                .setReadTimeoutMs(READ_TIMEOUT_MS)
        headers.userAgent?.let(http::setUserAgent)
        headers.referrer?.let { http.setDefaultRequestProperties(mapOf("Referer" to it)) }
        return GatedDataSource.Factory(http, gate)
    }
}
