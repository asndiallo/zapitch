package app.zapitch.tv.player

import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.zapitch.domain.model.PictureFit

@OptIn(UnstableApi::class)
@Composable
internal fun VideoSurface(
    player: ExoPlayer?,
    video: VideoOptions,
    /** Without it, the TV's screensaver starts after its usual time. */
    awake: Boolean = true,
) {
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                isFocusable = false
            }
        },
        update = {
            it.player = player
            it.keepScreenOn = awake
            it.resizeMode = video.picture.resizeMode
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize().shapedFor(video.picture),
    )
    if (video.matchFrameRate && player != null) MatchFrameRate(player)
}

/** Only while a player is shown: leaving it gives the refresh rate back to the system. */
@Composable
private fun MatchFrameRate(player: ExoPlayer) {
    val activity = LocalActivity.current ?: return
    DisposableEffect(player, activity) {
        val matcher = FrameRateMatcher(player, WindowModeSwitcher(activity.window))
        onDispose { matcher.release() }
    }
}

@get:OptIn(UnstableApi::class)
internal val PictureFit.resizeMode: Int
    get() =
        when (this) {
            PictureFit.Whole -> AspectRatioFrameLayout.RESIZE_MODE_FIT

            PictureFit.Fill -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM

            // At a given shape the view itself has it, and the video fills it.
            PictureFit.Stretch, PictureFit.SixteenNine, PictureFit.FourThree -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }

private fun Modifier.shapedFor(picture: PictureFit): Modifier =
    when (picture) {
        PictureFit.Whole, PictureFit.Fill, PictureFit.Stretch -> this
        PictureFit.SixteenNine -> wrapContentSize().aspectRatio(16f / 9f)
        PictureFit.FourThree -> wrapContentSize().aspectRatio(4f / 3f)
    }
