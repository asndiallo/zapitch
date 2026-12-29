package app.zapitch.tv.ui.ondemand

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import app.zapitch.tv.R

/** Null under a minute, and when the length isn't known. */
@Composable
internal fun minutesLeft(millis: Long): String? {
    val minutes = (millis / MILLIS_PER_MINUTE).toInt()
    return if (minutes > 0) pluralStringResource(R.plurals.minutes_left, minutes, minutes) else null
}

private const val MILLIS_PER_MINUTE = 60_000L
