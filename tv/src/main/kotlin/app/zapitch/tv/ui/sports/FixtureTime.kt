package app.zapitch.tv.ui.sports

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.TimePrecision
import app.zapitch.tv.R
import java.util.Date

private const val DATE_FLAGS =
    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or
        DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR

/** The start in the TV's own time zone and clock style. Times a provider left unclear are marked. */
@Composable
internal fun fixtureTime(
    fixture: Fixture,
    withDate: Boolean,
): String {
    val start = fixture.start ?: return stringResource(R.string.on_now)
    val context = LocalContext.current
    val time = DateFormat.getTimeFormat(context).format(Date(start.epochMillis))
    val marked = if (start.precision == TimePrecision.Exact) time else stringResource(R.string.about_time, time)
    if (!withDate) return marked
    return DateUtils.formatDateTime(context, start.epochMillis, DATE_FLAGS) + "  " + marked
}
