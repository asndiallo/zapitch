package app.zapitch.tv.ui.ondemand

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.tv.material3.MaterialTheme
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest

// No larger than the page shows it: a full-screen picture is the largest image the app holds.
private const val BACKDROP_WIDTH = 1280
private const val BACKDROP_HEIGHT = 720

/** Whether a page has a wide picture behind it. */
internal enum class Backdrop { Waiting, Shown, Missing }

/**
 * The picture behind a title page, faded into the background where the text is. [state] says whether it's shown, so
 * the page can show the poster instead; nothing shows while it loads, so neither one flashes.
 */
@Composable
internal fun rememberBackdrop(
    url: String?,
    detailsKnown: Boolean,
): BackdropHolder =
    remember(url, detailsKnown) {
        BackdropHolder(url, if (url == null && detailsKnown) Backdrop.Missing else Backdrop.Waiting)
    }

internal class BackdropHolder(
    val url: String?,
    initial: Backdrop,
) {
    var state by mutableStateOf(initial)
}

@Composable
internal fun TitleBackdrop(holder: BackdropHolder) {
    val url = holder.url ?: return
    val background = MaterialTheme.colorScheme.background
    val shown = holder.state == Backdrop.Shown
    val alpha by animateFloatAsState(if (shown) 1f else 0f, label = "backdrop")
    Box(Modifier.fillMaxSize().alpha(alpha)) {
        AsyncImage(
            ImageRequest
                .Builder(LocalPlatformContext.current)
                .data(url)
                .size(BACKDROP_WIDTH, BACKDROP_HEIGHT)
                .build(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            onSuccess = {
                // Providers sometimes put a poster here, which would be cropped to a strip.
                val image = it.result.image
                holder.state = if (image.width > image.height) Backdrop.Shown else Backdrop.Missing
            },
            onError = { holder.state = Backdrop.Missing },
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to background,
                    TEXT_SIDE to background.copy(alpha = 0.85f),
                    PICTURE_SIDE to background.copy(alpha = 0.2f),
                    1f to Color.Transparent,
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(FADE_START to Color.Transparent, 1f to background),
            ),
        )
    }
}

private const val TEXT_SIDE = 0.4f
private const val PICTURE_SIDE = 0.7f
private const val FADE_START = 0.5f
