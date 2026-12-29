package app.zapitch.tv.player.ondemand

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.presentation.ondemand.WatchUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.component.minuteClock
import app.zapitch.tv.ui.ondemand.episodeTitle
import app.zapitch.tv.ui.ondemand.facts
import app.zapitch.tv.ui.ondemand.minutesLeft
import app.zapitch.tv.ui.theme.fadeIn
import app.zapitch.tv.ui.theme.screenMargin

/** Its text keeps to the left, over the darkest part. */
private val textWidth = 560.dp

private val shade =
    Brush.horizontalGradient(
        0f to Color.Black.copy(alpha = 0.9f),
        0.6f to Color.Black.copy(alpha = 0.7f),
        1f to Color.Black.copy(alpha = 0.4f),
    )

/**
 * What's being watched, over the dimmed picture, once a pause has lasted. For whoever comes into the room, or comes
 * back to it. Any key brings the buttons back.
 */
@Composable
internal fun PauseScreen(
    state: WatchUiState,
    positionMillis: Long,
    durationMillis: Long,
    speed: Float,
) = Box(
    Modifier
        .fillMaxSize()
        .fadeIn()
        .background(shade)
        .screenMargin(),
    contentAlignment = Alignment.CenterStart,
) {
    Column(Modifier.width(textWidth), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Line(state.name, MaterialTheme.typography.displaySmall, maxLines = 2)
        val episode = state.episode
        val facts = episode?.let { episodeTitle(it) } ?: state.title?.let { facts(it, state.details) }
        if (!facts.isNullOrEmpty()) Line(facts, MaterialTheme.typography.titleMedium)
        (episode?.plot ?: state.details?.plot)?.takeIf { it.isNotBlank() }?.let {
            Line(it, MaterialTheme.typography.bodyLarge, maxLines = 4)
        }
        val left = durationMillis - positionMillis
        if (durationMillis > 0 && left > 0) {
            ProgressLine(
                positionMillis.toFloat() / durationMillis,
                Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.primary,
            )
            val endsAt = stringResource(R.string.ends_at, clockTime(minuteClock() + (left / speed).toLong()))
            Line(listOfNotNull(minutesLeft(left), endsAt).joinToString("  ·  "), MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun Line(
    text: String,
    style: TextStyle,
    maxLines: Int = 1,
) = Text(text, color = Color.White, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = style)
