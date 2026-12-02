package app.zapitch.tv.ui.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme

private const val TURN_MILLIS = 1_000
private const val ARC_DEGREES = 100f

/** A turning lime arc, for waiting that has no length to show. [label] says what is happening, unless text nearby does. */
@Composable
internal fun LoadingRing(
    label: String?,
    modifier: Modifier = Modifier,
) {
    val color = MaterialTheme.colorScheme.primary
    val turning = rememberInfiniteTransition(label = "loading")
    val angle by turning.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(TURN_MILLIS, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    val described = label?.let { Modifier.semantics { contentDescription = it } } ?: Modifier
    Canvas(modifier.size(72.dp).then(described)) {
        val width = 6.dp.toPx()
        val inset = width / 2
        val box = Size(size.width - width, size.height - width)
        val ring = Stroke(width, cap = StrokeCap.Round)
        drawArc(Color.White.copy(alpha = 0.2f), 0f, 360f, useCenter = false, Offset(inset, inset), box, style = ring)
        drawArc(color, angle - 90f, ARC_DEGREES, useCenter = false, Offset(inset, inset), box, style = ring)
    }
}
