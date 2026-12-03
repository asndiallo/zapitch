package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.zapitch.domain.model.PictureFit

@OptIn(UnstableApi::class)
@Composable
internal fun VideoSurface(
    player: Player?,
    picture: PictureFit,
) {
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                isFocusable = false
                keepScreenOn = true
            }
        },
        update = {
            it.player = player
            it.resizeMode = picture.resizeMode
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize(),
    )
}

@get:OptIn(UnstableApi::class)
internal val PictureFit.resizeMode: Int
    get() =
        when (this) {
            PictureFit.Whole -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            PictureFit.Fill -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            PictureFit.Stretch -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
