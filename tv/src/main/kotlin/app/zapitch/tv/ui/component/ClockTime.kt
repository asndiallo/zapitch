package app.zapitch.tv.ui.component

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.zapitch.domain.model.Programme
import java.util.Date

/** In the TV's own time zone and clock style. */
@Composable
internal fun clockTime(epochMillis: Long): String =
    DateFormat.getTimeFormat(LocalContext.current).format(Date(epochMillis))

private const val DATE_FLAGS =
    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or
        DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR

/** The day, such as Tue 3 Dec, in the TV's own language. */
@Composable
internal fun dayDate(epochMillis: Long): String =
    DateUtils.formatDateTime(LocalContext.current, epochMillis, DATE_FLAGS)

/** Such as Sunday, in the TV's own language. */
@Composable
internal fun weekday(epochMillis: Long): String =
    DateUtils.formatDateTime(LocalContext.current, epochMillis, DateUtils.FORMAT_SHOW_WEEKDAY)

@Composable
internal fun timeRange(programme: Programme): String =
    "${clockTime(programme.startMillis)} – ${clockTime(programme.endMillis)}"
