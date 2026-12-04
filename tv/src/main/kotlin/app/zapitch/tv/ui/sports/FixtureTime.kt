package app.zapitch.tv.ui.sports

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.TimePrecision
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.component.dayDate

/** The start in the TV's own time zone and clock style. Times a provider left unclear are marked. */
@Composable
internal fun fixtureTime(
    fixture: Fixture,
    withDate: Boolean,
): String {
    val start = fixture.start ?: return stringResource(R.string.on_now)
    val time = clockTime(start.epochMillis)
    val marked = if (start.precision == TimePrecision.Exact) time else stringResource(R.string.about_time, time)
    if (!withDate) return marked
    return dayDate(start.epochMillis) + "  " + marked
}
