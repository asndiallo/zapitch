package app.zapitch.tv.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

private const val FADE_MILLIS = 200

/**
 * Fades in what just appeared. Nothing ever fades out: what's leaving could still be
 * reached with the remote. Read only as it's drawn, so nothing recomposes per frame.
 */
@Composable
internal fun Modifier.fadeIn(): Modifier {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(alpha) { alpha.animateTo(1f, tween(FADE_MILLIS)) }
    return graphicsLayer { this.alpha = alpha.value }
}
