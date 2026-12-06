package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import app.zapitch.domain.playback.PlaybackFailure

/** Media3 numbers reading and decoding errors, which this TV alone causes, below its DRM ones. */
private val unplayable =
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED until
        PlaybackException.ERROR_CODE_DRM_UNSPECIFIED

@OptIn(UnstableApi::class)
internal fun PlaybackException.failure(): PlaybackFailure {
    if (errorCode in unplayable) return PlaybackFailure.Unplayable
    val status =
        generateSequence<Throwable>(this) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
            ?.responseCode
    return PlaybackFailure.of(status)
}
