package app.zapitch.tv.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.zapitch.tv.ui.theme.screenMargin

private const val FADE_MILLIS = 200
private val fadeLength = 72.dp

// Text only sits where it's at least this dark, so it can be read over a white picture.
private val readable = Color.Black.copy(alpha = 0.7f)
private val edge = Color.Black.copy(alpha = 0.88f)

/** What's playing on top, controls at the bottom, and a clear picture between them. */
@Composable
internal fun PlayerFrame(
    top: @Composable ColumnScope.() -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
) {
    // Only fades in. Controls that are fading out could still be reached with the remote.
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) { alpha.animateTo(1f, tween(FADE_MILLIS)) }
    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }) {
        Column(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .edgeFade(fromTop = true)
                .padding(bottom = fadeLength)
                .screenMargin(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = top,
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .edgeFade(fromTop = false)
                .padding(top = fadeLength)
                .screenMargin(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = bottom,
        )
    }
}

private fun Modifier.edgeFade(fromTop: Boolean): Modifier =
    drawBehind {
        val fade = (fadeLength.toPx() / size.height).coerceIn(0f, 1f)
        val brush =
            if (fromTop) {
                Brush.verticalGradient(0f to edge, 1f - fade to readable, 1f to Color.Transparent)
            } else {
                Brush.verticalGradient(0f to Color.Transparent, fade to readable, 1f to edge)
            }
        drawRect(brush)
    }
