package app.zapitch.tv.player.ondemand

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Episode
import app.zapitch.presentation.ondemand.UpNext
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.MainAction
import app.zapitch.tv.ui.ondemand.episodeTitle

private const val MILLIS_PER_SECOND = 1_000

/** Offers the next episode as the credits run. [countdownMillis] is null when it won't start on its own. */
@Composable
internal fun UpNextCard(
    next: Episode,
    countdownMillis: Long?,
    playFocus: FocusRequester,
    onPlay: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .width(460.dp)
            .background(Color.Black.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(R.string.up_next),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            episodeTitle(next),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
        countdownMillis?.let { left ->
            // Rounded up, so it never shows "Starts in 0 s" while still waiting.
            val seconds = ((left + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()
            Text(stringResource(R.string.starts_in, seconds), color = Color.LightGray)
            ProgressLine(
                1f - left.toFloat() / UpNext.COUNTDOWN_MILLIS,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(
            Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            MainAction(
                R.drawable.ic_play,
                stringResource(R.string.play_now),
                stringResource(R.string.play_now),
                onPlay,
                Modifier.focusRequester(playFocus),
            )
            IconAction(R.drawable.ic_close, stringResource(R.string.keep_watching), onDismiss)
        }
    }
}
