package app.zapitch.tv.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

private val Pitch = Color(0xFF0E1512)
private val Chalk = Color(0xFFE4ECE7)
private val Lime = Color(0xFFC6F24E)
private val DeepGreen = Color(0xFF141F00)
private val Turf = Color(0xFF1C2823)
private val TurfLight = Color(0xFF2A4034)

private val colors =
    darkColorScheme(
        primary = Lime,
        onPrimary = DeepGreen,
        secondaryContainer = TurfLight,
        onSecondaryContainer = Chalk,
        background = Pitch,
        onBackground = Chalk,
        surface = Pitch,
        onSurface = Chalk,
        surfaceVariant = Turf,
        onSurfaceVariant = Color(0xFFB4C2BA),
        inverseSurface = Color.White,
        inverseOnSurface = Pitch,
        error = Color(0xFFFFB4A8),
    )

@Composable
fun ZapitchTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, shapes = zapitchShapes, typography = zapitchTypography) {
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}

/** The side margin TVs need, because some crop the edges of the picture. */
val screenEdge = 48.dp

/** The margin above and below, for the same reason. */
val screenTop = 27.dp

/** Marks what is live, in the red streaming apps use for it, apart from the accent. */
val liveRed = Color(0xFFE5484D)

/** The margin TVs need, because some crop the edges of the picture. */
fun Modifier.screenMargin(): Modifier = padding(horizontal = screenEdge, vertical = screenTop)

@Composable
fun ScreenFrame(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .screenMargin(),
        content = content,
    )
}
