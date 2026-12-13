package app.zapitch.tv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.Station
import app.zapitch.presentation.common.resolutions
import app.zapitch.tv.R

private const val SEPARATOR = "  ·  "

/** The station's resolutions, best first, or null when there's nothing to choose. */
@Composable
internal fun qualitySummary(station: Station): String? {
    val unstated = stringResource(R.string.quality_unstated)
    return station
        .resolutions()
        .ifEmpty { return null }
        .joinToString(SEPARATOR) { it.ifEmpty { unstated } }
}

@Composable
internal fun qualityLabel(channel: Channel): String =
    channel.variant
        ?.label
        .orEmpty()
        .ifEmpty { stringResource(R.string.quality_unstated) }
