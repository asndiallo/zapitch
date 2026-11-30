package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo

/**
 * Reports HTTP errors at once instead of repeating the request, so the app's reconnect policy is the only one
 * deciding. Repeating a refused request can keep a connection-limited account locked out.
 */
@OptIn(UnstableApi::class)
internal class NoHiddenRetries : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorInfo): Long =
        if (loadErrorInfo.exception is HttpDataSource.InvalidResponseCodeException) {
            C.TIME_UNSET
        } else {
            super.getRetryDelayMsFor(loadErrorInfo)
        }
}
