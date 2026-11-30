package app.zapitch.tv.ui.catchup

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Programme
import app.zapitch.presentation.catchup.CatchUpUiState
import app.zapitch.presentation.common.Operation
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.ScreenFocus
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.shell.rememberFocus
import app.zapitch.tv.ui.theme.ScreenFrame
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val DAY_FLAGS =
    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR

@Composable
fun CatchUpScreen(
    channel: String,
    state: CatchUpUiState,
    onPlay: (Programme) -> Unit,
    onRetry: () -> Unit,
) {
    val failed = state.loading is Operation.Failed
    ScreenFocus(ready = state.programmes.isNotEmpty() || failed) { first ->
        ScreenFrame {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(channel, style = MaterialTheme.typography.headlineMedium)
                OperationMessage(state.loading, running = stringResource(R.string.loading_titles))
                if (failed) {
                    IconAction(
                        R.drawable.ic_retry,
                        stringResource(R.string.try_again),
                        onRetry,
                        Modifier.focusRequester(first),
                    )
                }
                if (state.loading == Operation.Done && state.programmes.isEmpty()) {
                    SoftText(stringResource(R.string.no_recordings))
                }
                Programmes(state.programmes, first, onPlay)
            }
        }
    }
}

@Composable
private fun Programmes(
    programmes: List<Programme>,
    first: FocusRequester,
    onPlay: (Programme) -> Unit,
) {
    LazyColumn(
        Modifier.focusRestorer(),
        contentPadding = PaddingValues(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        programmes.groupBy { it.day }.forEach { (day, own) ->
            item("day/$day") { SoftText(dayName(own.first().startMillis)) }
            rows(own, programmes.first(), first, onPlay)
        }
    }
}

private fun LazyListScope.rows(
    programmes: List<Programme>,
    top: Programme,
    first: FocusRequester,
    onPlay: (Programme) -> Unit,
) = itemsIndexed(programmes, key = { _, it -> it.startMillis }) { _, programme ->
    val start = if (programme == top) Modifier.focusRequester(first) else Modifier
    TvRow(
        title = programme.title,
        onClick = { onPlay(programme) },
        modifier = start.rememberFocus("recording/${programme.startMillis}"),
        detail = stringResource(R.string.minutes, programme.minutes),
        supporting = programme.description,
        leading = { Text(clockTime(programme.startMillis), Modifier.width(84.dp)) },
    )
}

private val Programme.minutes: Int
    get() = ((endMillis - startMillis) / DateUtils.MINUTE_IN_MILLIS).toInt()

/** As the viewer counts days. */
private val Programme.day: LocalDate
    get() = Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault()).toLocalDate()

@Composable
private fun dayName(millis: Long): String =
    if (DateUtils.isToday(millis)) {
        stringResource(R.string.today)
    } else {
        DateUtils.formatDateTime(LocalContext.current, millis, DAY_FLAGS)
    }
