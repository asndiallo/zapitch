package app.zapitch.tv.player

import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import app.zapitch.tv.ui.theme.liveRed

private val lineHeight = 24.dp
private val thin = 5.dp
private val thick = 12.dp
private val track = Color.White.copy(alpha = 0.3f)
private val ahead = Color.White.copy(alpha = 0.4f)

/**
 * How far along playback is, all from 0 to 1. Lime is what was played, from [from]; white, like everywhere, is focus.
 * With [live], what's still to come up to there is lighter, and a red mark says where it is.
 */
@Composable
internal fun SeekLine(
    position: Float,
    focused: Boolean,
    modifier: Modifier = Modifier,
    from: Float = 0f,
    live: Float? = null,
) {
    val played = MaterialTheme.colorScheme.primary
    Spacer(
        modifier.height(lineHeight).drawBehind {
            val height = (if (focused) thick else thin).toPx()
            bar(0f, 1f, height, track)
            live?.let { if (it > position) bar(position, it, height, ahead) }
            bar(from, position, height, played)
            live?.let {
                val mark = Size(3.dp.toPx(), 16.dp.toPx())
                drawRect(liveRed, Offset(it * size.width - mark.width / 2, center.y - mark.height / 2), mark)
            }
            drawCircle(
                if (focused) Color.White else played,
                (if (focused) 12.dp else 7.dp).toPx(),
                Offset(position.coerceIn(0f, 1f) * size.width, center.y),
            )
        },
    )
}

private fun DrawScope.bar(
    from: Float,
    to: Float,
    height: Float,
    color: Color,
) {
    val start = from.coerceIn(0f, 1f) * size.width
    val width = to.coerceIn(0f, 1f) * size.width - start
    if (width <= 0) return
    drawRoundRect(color, Offset(start, center.y - height / 2), Size(width, height), CornerRadius(height / 2))
}

/** A line focus can move to: left and right move through what plays, OK pauses it, and up leaves the controls. */
@Composable
internal fun Modifier.seekKeys(
    label: String,
    onSkip: (forward: Boolean, repeats: Int) -> Unit,
    onPlayPause: () -> Unit,
    onHide: () -> Unit,
): Modifier =
    onOk(onPlayPause)
        .onPreviewKeyEvent { event ->
            val key = event.nativeKeyEvent
            val press = key.action == KeyEvent.ACTION_DOWN
            when (key.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> if (press) onHide()
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (press) onSkip(true, key.repeatCount)
                KeyEvent.KEYCODE_DPAD_LEFT -> if (press) onSkip(false, key.repeatCount)
                else -> return@onPreviewKeyEvent false
            }
            true
        }.semantics { contentDescription = label }
        .focusable()
