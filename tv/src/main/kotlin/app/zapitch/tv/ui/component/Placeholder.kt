package app.zapitch.tv.ui.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private const val PULSE_MILLIS = 900
private const val APPEAR_MILLIS = 150
private const val FAINT = 0.06f
private const val BRIGHT = 0.14f

/** Text lengths that vary like real names, so the shapes read as rows and not as a pattern. */
private val WIDTHS = floatArrayOf(0.42f, 0.3f, 0.36f, 0.24f, 0.33f, 0.4f)

/**
 * How light placeholders are now. One pulse for a whole screen, read only as they're drawn, so it redraws them without
 * recomposing anything.
 */
@Composable
internal fun rememberPlaceholderPulse(): State<Float> =
    rememberInfiniteTransition(label = "placeholder").animateFloat(
        initialValue = FAINT,
        targetValue = BRIGHT,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )

/** The shape of something still to come, lit by [pulse]. */
internal fun Modifier.placeholder(
    pulse: State<Float>,
    corner: Dp = 6.dp,
): Modifier =
    drawBehind {
        drawRoundRect(Color.White.copy(alpha = pulse.value), cornerRadius = CornerRadius(corner.toPx()))
    }

/**
 * Shows [content] only once a wait has lasted [APPEAR_MILLIS]: most reads end sooner, and a grey flash would be worse
 * than the moment of nothing it replaces.
 */
@Composable
private fun AfterAMoment(content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(APPEAR_MILLIS.milliseconds)
        shown = true
    }
    if (shown) content()
}

/** Rows like [TvRow]'s, with a picture of [picture] on the left unless null, while what [label] says is happening. */
@Composable
internal fun PlaceholderRows(
    label: String,
    modifier: Modifier = Modifier,
    count: Int = 5,
    picture: DpSize? = DpSize(32.dp, 32.dp),
) = AfterAMoment {
    val pulse = rememberPlaceholderPulse()
    Column(modifier.semantics { contentDescription = label }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(count) { row ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                picture?.let { Box(Modifier.size(it).placeholder(pulse, corner = 4.dp)) }
                Box(
                    Modifier
                        .fillMaxWidth(
                            WIDTHS[row % WIDTHS.size] +
                                if (picture ==
                                    null
                                ) {
                                    0.3f
                                } else {
                                    0f
                                },
                        ).height(18.dp)
                        .placeholder(pulse),
                )
            }
        }
    }
}

/** Cards like [StationTiles]', at least [minWidth] wide and as many as fit across, while what [label] says is happening. */
@Composable
internal fun PlaceholderTiles(
    label: String,
    modifier: Modifier = Modifier,
    minWidth: Dp = 170.dp,
    height: Dp = 100.dp,
    rows: Int = 3,
) = AfterAMoment {
    val pulse = rememberPlaceholderPulse()
    val gap = 14.dp
    BoxWithConstraints(
        modifier.padding(start = 6.dp, top = 8.dp, end = 6.dp).semantics { contentDescription = label },
    ) {
        val columns = maxOf(1, ((maxWidth + gap) / (minWidth + gap)).toInt())
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            repeat(rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(columns) { Box(Modifier.weight(1f).height(height).placeholder(pulse, corner = 10.dp)) }
                }
            }
        }
    }
}

/** [lines] lines of text, the last one short, while what [label] says is happening. */
@Composable
internal fun PlaceholderLines(
    label: String,
    lines: Int,
    modifier: Modifier = Modifier,
) = AfterAMoment {
    val pulse = rememberPlaceholderPulse()
    Column(modifier.semantics { contentDescription = label }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(lines) { line ->
            Box(Modifier.fillMaxWidth(if (line == lines - 1) 0.6f else 1f).height(16.dp).placeholder(pulse))
        }
    }
}

/**
 * The place of a button that comes once something is known, such as Play. Shown at once, unlike the others: it's the
 * button's place rather than a flash, and keeps the buttons beside it from moving when it comes.
 */
@Composable
internal fun PlaceholderButton(modifier: Modifier = Modifier) {
    val pulse = rememberPlaceholderPulse()
    // As wide as Play with an episode code: its width varies with what it says, and this is its usual.
    Box(modifier.size(118.dp, 48.dp).placeholder(pulse, corner = 24.dp))
}

/** A row of pills like [Segments]', holding its place so what's below doesn't move when the real one comes. */
@Composable
internal fun PlaceholderSegments(
    modifier: Modifier = Modifier,
    count: Int = 3,
) = AfterAMoment {
    val pulse = rememberPlaceholderPulse()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { Box(Modifier.size(56.dp, 32.dp).placeholder(pulse, corner = 16.dp)) }
    }
}

/** Rows of cards like [CardRow]'s, each under a heading, while what [label] says is happening. */
@Composable
internal fun PlaceholderCardRows(
    label: String,
    modifier: Modifier = Modifier,
    rows: Int = 3,
    cards: Int = 6,
) = AfterAMoment {
    val pulse = rememberPlaceholderPulse()
    Column(modifier.semantics { contentDescription = label }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(rows) { row ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.width(120.dp + 40.dp * (row % 2)).height(22.dp).placeholder(pulse))
                // Cards past the screen's edge are simply clipped, as a real row's are.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    repeat(cards) { Box(Modifier.size(200.dp, 100.dp).placeholder(pulse, corner = 10.dp)) }
                }
            }
        }
    }
}

/** Posters like [TitleGrid]'s, [columns] to a row, while what [label] says is happening. */
@Composable
internal fun PlaceholderPosters(
    label: String,
    columns: Int,
    modifier: Modifier = Modifier,
    rows: Int = 2,
    padding: PaddingValues = PaddingValues(start = 6.dp, top = 8.dp, end = 6.dp),
) = AfterAMoment {
    val pulse = rememberPlaceholderPulse()
    Column(
        modifier.padding(padding).semantics { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        repeat(rows) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(columns) { column ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(POSTER_RATIO).placeholder(pulse, corner = 10.dp))
                        Spacer(Modifier.height(2.dp))
                        Box(
                            Modifier
                                .fillMaxWidth(WIDTHS[(row * columns + column) % WIDTHS.size] + 0.4f)
                                .height(14.dp)
                                .placeholder(pulse),
                        )
                    }
                }
            }
        }
    }
}

private const val POSTER_RATIO = 2f / 3f
