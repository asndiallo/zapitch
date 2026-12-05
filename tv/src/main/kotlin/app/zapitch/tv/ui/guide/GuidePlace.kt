package app.zapitch.tv.ui.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Station
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.guide.GuideTab
import app.zapitch.presentation.guide.GuideUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.ActionCard
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.PlaceTitle
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.timeRange
import app.zapitch.tv.ui.component.weekday
import app.zapitch.tv.ui.shell.rememberFocus

class GuideMoves(
    val up: () -> Boolean,
    val down: () -> Boolean,
    val left: () -> Boolean,
    val right: () -> Boolean,
)

@Composable
fun GuidePlace(
    state: GuideUiState,
    moves: GuideMoves,
    onTab: (GuideTab) -> Unit,
    onRefresh: () -> Unit,
    onPlay: (Station) -> Unit,
    onToggleReminder: () -> Unit,
    onDay: (Int) -> Unit = {},
) {
    var choosing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Header(state, onRefresh, onDay)
        Segments(
            id = "guide",
            options = state.tabs,
            selected = state.tab,
            label = { it.group ?: stringResource(R.string.favorites) },
            onSelect = onTab,
        )
        if (state.rows.isEmpty()) {
            Empty(state)
        } else {
            Details(state)
            GuideGrid(state, moves, onOk = { if (state.selectedIsLater) choosing = true else play(state, onPlay) })
        }
    }
    if (choosing) {
        LaterChoice(
            state,
            onDismiss = { choosing = false },
            onToggleReminder = {
                choosing = false
                onToggleReminder()
            },
            onPlay = {
                choosing = false
                play(state, onPlay)
            },
        )
    }
}

private fun play(
    state: GuideUiState,
    onPlay: (Station) -> Unit,
) = state.row?.station?.let(onPlay)

/** Something later is to be reminded of, though its channel can be watched now. */
@Composable
private fun LaterChoice(
    state: GuideUiState,
    onDismiss: () -> Unit,
    onToggleReminder: () -> Unit,
    onPlay: () -> Unit,
) {
    val programme = state.selected ?: return
    val station = state.row?.station ?: return
    ActionCard(programme.title, "${timeRange(programme)}  ·  ${station.name}", onDismiss) { first ->
        if (state.selectedReminded) {
            IconAction(R.drawable.ic_bell_off, stringResource(R.string.cancel_reminder), onToggleReminder, first)
        } else {
            IconAction(R.drawable.ic_bell, stringResource(R.string.remind_me), onToggleReminder, first)
        }
        IconAction(R.drawable.ic_play, stringResource(R.string.watch_channel), onPlay)
    }
}

@Composable
private fun Header(
    state: GuideUiState,
    onRefresh: () -> Unit,
    onDay: (Int) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { PlaceTitle(stringResource(R.string.guide)) }
        val running = state.download == Operation.Running
        val label = stringResource(if (running) R.string.loading_guide else R.string.refresh)
        if (focused || running) SoftText(label)
        if (state.rows.isNotEmpty() && state.days.size > 1) {
            // Numbers, not days, as options: a day's moment moves every minute, and focus must not.
            Segments(
                id = "day",
                options = state.days.map { it.offset },
                selected = state.day,
                label = { offset -> dayLabel(state, offset) },
                onSelect = onDay,
                fillWidth = false,
            )
        }
        // Not before the rest, or it would be the only thing to focus.
        if (state.loaded) {
            IconAction(
                icon = R.drawable.ic_retry,
                label = stringResource(R.string.refresh),
                onClick = { if (!running) onRefresh() },
                modifier = Modifier.rememberFocus("refresh").onFocusChanged { focused = it.isFocused },
                small = true,
            )
        }
    }
}

@Composable
private fun dayLabel(
    state: GuideUiState,
    offset: Int,
): String =
    when (offset) {
        0 -> stringResource(R.string.today)
        1 -> stringResource(R.string.tomorrow)
        else -> weekday(state.days.first { it.offset == offset }.atMillis)
    }

@Composable
private fun Empty(state: GuideUiState) {
    if (state.download is Operation.Failed) OperationMessage(state.download, running = "")
    if (state.loaded && state.download != Operation.Running) SoftText(stringResource(R.string.guide_empty))
}

/** Always the same height, so the grid stays put. */
@Composable
private fun Details(state: GuideUiState) {
    val programme = state.selected
    Column(Modifier.height(96.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            programme?.title ?: stringResource(R.string.no_information),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
        val station =
            state.row
                ?.station
                ?.name
                .orEmpty()
        SoftText(listOfNotNull(programme?.let { timeRange(it) }, station).joinToString("  ·  "))
        Text(
            programme?.description.orEmpty(),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
