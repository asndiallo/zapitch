package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import app.zapitch.domain.playback.PlaybackFailure

/**
 * What arrived isn't a stream or playlist it knows. Providers send a page for a channel that's down, so this is
 * theirs, not the TV's.
 */
private val notVideo =
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED..PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED

/** Media3 numbers decoding and sound output errors, which this TV alone causes, between those and its DRM ones. */
private val unplayable =
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED until PlaybackException.ERROR_CODE_DRM_UNSPECIFIED

@OptIn(UnstableApi::class)
internal fun PlaybackException.failure(): PlaybackFailure {
    if (errorCode in notVideo) return PlaybackFailure.NotVideo
    if (errorCode in unplayable) return PlaybackFailure.Unplayable
    val status =
        generateSequence<Throwable>(this) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
            ?.responseCode
    return PlaybackFailure.of(status)
}
