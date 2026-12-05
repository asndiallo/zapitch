package app.zapitch.tv.ui.guide

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.Programme
import app.zapitch.presentation.guide.GuideCursor
import app.zapitch.presentation.guide.GuideRow
import app.zapitch.presentation.guide.GuideUiState
import app.zapitch.tv.R
import app.zapitch.tv.player.onOk
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.shell.rememberFocus
import coil3.compose.AsyncImage

private val channelWidth = 180.dp
private val rowHeight = 46.dp
private val gap = 3.dp

/** One thing to focus, which moves its own cursor. Cells differ in width, so moving between them would jump about. */
@Composable
internal fun GuideGrid(
    state: GuideUiState,
    moves: GuideMoves,
    onOk: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var timesHeight by remember { mutableIntStateOf(0) }
    val nowColor = MaterialTheme.colorScheme.primary
    val list = rememberLazyListState()
    LaunchedEffect(state.cursor.row, state.tab) {
        // One row above stays visible, to show there is one.
        list.animateScrollToItem((state.cursor.row - 1).coerceAtLeast(0))
    }
    val description =
        listOfNotNull(state.row?.station?.name, state.selected?.title).joinToString(", ")
    Column(
        Modifier
            .fillMaxSize()
            .rememberFocus("grid")
            .onFocusChanged { focused = it.isFocused }
            .onOk(onOk)
            .onKeyEvent { event ->
                val key = event.nativeKeyEvent
                val move =
                    when (key.keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP -> moves.up
                        KeyEvent.KEYCODE_DPAD_DOWN -> moves.down
                        KeyEvent.KEYCODE_DPAD_LEFT -> moves.left
                        KeyEvent.KEYCODE_DPAD_RIGHT -> moves.right
                        else -> return@onKeyEvent false
                    }
                // Unhandled, the key moves focus out of the grid.
                key.action == KeyEvent.ACTION_DOWN && move()
            }.semantics { contentDescription = description }
            .focusable()
            .drawWithContent {
                drawContent()
                nowLine(state, list.firstVisibleItemIndex, timesHeight.toFloat(), nowColor)
            },
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        Times(state.cursor.windowStartMillis, Modifier.onSizeChanged { timesHeight = it.height })
        LazyColumn(
            Modifier.fillMaxSize().clearAndSetSemantics {},
            state = list,
            userScrollEnabled = false,
            contentPadding = PaddingValues(bottom = 200.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            itemsIndexed(state.rows, key = { _, it -> it.station.id }) { index, row ->
                val here = index == state.cursor.row
                GuideLine(row, state, selected = state.selected.takeIf { here }, here = here, focused = focused)
            }
        }
    }
}

/** Over the programmes, from the times down to the last row, while now is in the window. */
private fun DrawScope.nowLine(
    state: GuideUiState,
    firstRow: Int,
    top: Float,
    color: Color,
) {
    val fraction = (state.nowMillis - state.cursor.windowStartMillis).toFloat() / GuideCursor.WINDOW_MILLIS
    if (fraction < 0f || fraction >= 1f) return
    val left = (channelWidth + gap).toPx()
    val x = left + fraction * (size.width - left)
    val rows = (state.rows.size - firstRow).coerceAtLeast(0)
    val bottom = minOf(size.height, top + rows * (rowHeight + gap).toPx())
    drawLine(color, Offset(x, top), Offset(x, bottom), strokeWidth = 2.dp.toPx())
    drawCircle(color, radius = 4.dp.toPx(), center = Offset(x, top))
}

@Composable
private fun Times(
    windowStart: Long,
    modifier: Modifier,
) {
    Row(modifier.padding(start = channelWidth + gap)) {
        repeat((GuideCursor.WINDOW_MILLIS / GuideCursor.STEP_MILLIS).toInt()) { step ->
            Text(
                clockTime(windowStart + step * GuideCursor.STEP_MILLIS),
                Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun GuideLine(
    row: GuideRow,
    state: GuideUiState,
    selected: Programme?,
    here: Boolean,
    focused: Boolean,
) {
    Row(Modifier.fillMaxWidth().height(rowHeight), horizontalArrangement = Arrangement.spacedBy(gap)) {
        ChannelCell(row, GroupPrefix.remove(row.station.name, state.tab?.group), here)
        Row(Modifier.weight(1f).fillMaxHeight()) {
            val start = state.cursor.windowStartMillis
            val end = start + GuideCursor.WINDOW_MILLIS
            var time = start
            row.programmes.filter { it.endMillis > start && it.startMillis < end }.forEach { programme ->
                val from = maxOf(programme.startMillis, start)
                val to = minOf(programme.endMillis, end)
                Gap(from - time)
                ProgrammeCell(
                    programme,
                    to - from,
                    isOn = programme.isOn(state.nowMillis),
                    highlighted = focused && programme == selected,
                    reminded = state.isReminded(row.station, programme),
                )
                time = to
            }
            Gap(end - time)
        }
    }
}

@Composable
private fun ChannelCell(
    row: GuideRow,
    name: String,
    here: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .width(channelWidth)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(if (here) scheme.secondaryContainer else scheme.background)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(row.station.preferred.logoUrl, contentDescription = null, Modifier.size(28.dp))
        Text(
            name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun RowScope.ProgrammeCell(
    programme: Programme,
    millis: Long,
    isOn: Boolean,
    highlighted: Boolean,
    reminded: Boolean,
) {
    if (millis <= 0) return
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .weight(millis.toFloat())
            .fillMaxHeight()
            .padding(end = gap)
            .clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    highlighted -> scheme.inverseSurface
                    isOn -> scheme.secondaryContainer
                    else -> scheme.surfaceVariant
                },
            ).padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val color = if (highlighted) scheme.inverseOnSurface else scheme.onSurface
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (reminded) {
                Icon(
                    painterResource(R.drawable.ic_bell),
                    contentDescription = stringResource(R.string.reminders),
                    Modifier.size(16.dp),
                    tint = color,
                )
            }
            Text(
                programme.title,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun RowScope.Gap(millis: Long) {
    if (millis > 0) Box(Modifier.weight(millis.toFloat()))
}
