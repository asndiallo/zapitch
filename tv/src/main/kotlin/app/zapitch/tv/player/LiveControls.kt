package app.zapitch.tv.player

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.Station
import app.zapitch.domain.playback.LiveLine
import app.zapitch.presentation.guide.NowNext
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.Logo
import app.zapitch.tv.ui.component.MainAction
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.ondemand.clock
import kotlinx.coroutines.delay

private const val MINUTE_MILLIS = 60_000L

/** As tall as a button, so what's beside it lines up. */
private val buttonHeight = 52.dp

/** The controls that focus can be sent to. */
internal class LiveFocus {
    val line = FocusRequester()
    val play = FocusRequester()
    val list = FocusRequester()
    val star = FocusRequester()
    val more = FocusRequester()

    /**
     * Where focus goes as the controls open. Set along with opening them: the row of buttons forgets its last one while
     * a panel hides it, and would send focus to one of its own choosing.
     */
    var landing: FocusRequester by mutableStateOf(star)
}

internal class LiveActions(
    val onChannels: () -> Unit,
    val onToggleFavorite: () -> Unit,
    val onMore: () -> Unit,
    val onHide: () -> Unit = {},
)

/** What everyone uses, and More for the rest, so the picture stays the point. */
@Composable
internal fun LiveControls(
    station: Station,
    playing: Channel,
    favorite: Boolean,
    guide: NowNext,
    focus: LiveFocus,
    actions: LiveActions,
    /** Its number among the favorites, if it's one. */
    number: Int? = null,
    pause: LivePauseControls = LivePauseControls(),
    /** Channels to switch to, below the buttons. */
    strip: @Composable () -> Unit = {},
) = PlayerFrame(
    top = { StationTitle(station, playing, number) },
    bottom = {
        Showing(guide)
        Line(guide, pause, actions.onHide, Modifier.focusRequester(focus.line))
        Row(
            // Full width, so moving down from anywhere on the line above finds the row.
            Modifier
                .fillMaxWidth()
                .focusRestorer(focus.landing.takeIf { it != focus.line } ?: focus.play)
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PauseButtons(pause, focus.play)
            Spacer(Modifier.weight(1f))
            IconAction(
                R.drawable.ic_list,
                stringResource(R.string.channels),
                actions.onChannels,
                Modifier.focusRequester(focus.list),
            )
            IconAction(
                if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline,
                stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite),
                actions.onToggleFavorite,
                Modifier.focusRequester(focus.star),
            )
            IconAction(
                R.drawable.ic_more,
                stringResource(R.string.more),
                actions.onMore,
                Modifier.focusRequester(focus.more),
            )
        }
        strip()
    },
)

@Composable
private fun PauseButtons(
    pause: LivePauseControls,
    playFocus: FocusRequester,
) {
    if (!pause.state.available) return
    if (pause.state.rewindable) {
        IconAction(R.drawable.ic_back_10, stringResource(R.string.back_10), { pause.onSkip(false, 0) })
    }
    val paused = pause.state.paused
    // One button throughout, so it keeps focus as it changes.
    IconAction(
        if (paused) R.drawable.ic_play else R.drawable.ic_pause,
        stringResource(if (paused) R.string.play else R.string.pause),
        pause.onPlayPause,
        Modifier.focusRequester(playFocus),
    )
    if (pause.state.rewindable) {
        IconAction(R.drawable.ic_forward_10, stringResource(R.string.forward_10), { pause.onSkip(true, 0) })
    }
    val behind = pause.kept()?.behindMillis ?: 0
    if (behind < LivePauseControls.BEHIND_MILLIS) return
    val live = stringResource(R.string.go_live)
    // It goes once it's pressed, so focus moves to its neighbour first.
    MainAction(R.drawable.ic_live, live, live, {
        playFocus.requestFocus()
        pause.onLive()
    })
    Box(Modifier.height(buttonHeight), contentAlignment = Alignment.CenterStart) {
        Text(stringResource(R.string.behind_live, clock(behind)), color = Color.LightGray, maxLines = 1)
    }
}

/** Through the programme, or through what's kept without one. Focus can only move to it when there's somewhere to go. */
@Composable
private fun Line(
    guide: NowNext,
    pause: LivePauseControls,
    onHide: () -> Unit,
    modifier: Modifier,
) {
    val kept = pause.kept()
    val line = LiveLine.of(guide.now?.startMillis, guide.now?.endMillis, System.currentTimeMillis(), kept) ?: return
    var focused by remember { mutableStateOf(false) }
    val seekable =
        if (pause.state.rewindable) {
            modifier
                .onFocusChanged { focused = it.isFocused }
                .seekKeys(stringResource(R.string.position), pause.onSkip, pause.onPlayPause, onHide)
        } else {
            Modifier
        }
    Row(
        seekable.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(clockTime(line.startMillis), color = Color.LightGray)
        SeekLine(line.position, focused, Modifier.weight(1f), line.from, line.live)
        Text(clockTime(line.endMillis), color = Color.LightGray)
    }
}

@Composable
private fun StationTitle(
    station: Station,
    playing: Channel,
    number: Int?,
) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
    Logo(playing.logoUrl ?: station.preferred.logoUrl, 48.dp)
    number?.let { Text("$it", color = Color.White, style = MaterialTheme.typography.headlineSmall) }
    OneLine(station.name, MaterialTheme.typography.headlineSmall, Modifier.weight(1f))
    Text(rememberClock(), color = Color.White, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Showing(guide: NowNext) {
    val now = guide.now
    if (now == null && guide.next == null) return
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f)) {
            now?.let { OneLine(it.title, MaterialTheme.typography.headlineLarge) }
        }
        guide.next?.let {
            Text(
                stringResource(R.string.next_programme, clockTime(it.startMillis), it.title),
                Modifier.weight(NEXT_WEIGHT),
                color = Color.LightGray,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    now?.description?.takeIf { it.isNotBlank() }?.let {
        OneLine(it, MaterialTheme.typography.bodyLarge, color = Color.LightGray)
    }
}

/** What's on now matters more than what's next, so it gets more of the width. */
private const val NEXT_WEIGHT = 0.5f

@Composable
private fun OneLine(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
) = Text(text, modifier, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)

/** The time of day, kept right while it's shown: paused, the controls can stay for long. */
@Composable
private fun rememberClock(): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(now) {
        delay(MINUTE_MILLIS - now % MINUTE_MILLIS)
        now = System.currentTimeMillis()
    }
    return clockTime(now)
}
