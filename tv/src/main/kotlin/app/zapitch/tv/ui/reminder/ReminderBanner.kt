package app.zapitch.tv.ui.reminder

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Reminder
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.ActionCard
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.clockTime

/** Over whatever is on screen, the player included, until it's answered. Back dismisses it. */
@Composable
fun ReminderBanner(
    reminder: Reminder,
    nowMillis: Long,
    onWatch: (Reminder) -> Unit,
    onDismiss: (Reminder) -> Unit,
) {
    val time =
        if (nowMillis >= reminder.startMillis) {
            stringResource(R.string.on_now)
        } else {
            stringResource(R.string.starts_at, clockTime(reminder.startMillis))
        }
    val top = with(LocalDensity.current) { 32.dp.roundToPx() }
    ActionCard(
        title = reminder.title,
        detail = "$time  ·  ${reminder.channelName}",
        onDismiss = { onDismiss(reminder) },
        alignment = Alignment.TopCenter,
        offset = IntOffset(0, top),
    ) { first ->
        IconAction(R.drawable.ic_play, stringResource(R.string.watch_channel), { onWatch(reminder) }, first)
        IconAction(R.drawable.ic_close, stringResource(R.string.dismiss), { onDismiss(reminder) })
    }
}
