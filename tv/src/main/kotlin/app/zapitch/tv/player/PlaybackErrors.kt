package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import app.zapitch.domain.playback.PlaybackFailure

@OptIn(UnstableApi::class)
internal fun PlaybackException.failure(): PlaybackFailure {
    val status =
        generateSequence<Throwable>(this) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
            ?.responseCode
    return PlaybackFailure.of(status)
}
