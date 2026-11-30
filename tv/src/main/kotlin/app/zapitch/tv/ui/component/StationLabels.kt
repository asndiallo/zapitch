package app.zapitch.tv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.Station
import app.zapitch.tv.R

private const val SEPARATOR = "  ·  "

/** The station's resolutions, best first, or null when there's nothing to choose. */
@Composable
internal fun qualitySummary(station: Station): String? {
    if (station.variants.size < 2) return null
    val unstated = stringResource(R.string.quality_unstated)
    return station.variants
        .map { channel -> channel.label.substringBefore(' ').ifEmpty { unstated } }
        .distinct()
        .joinToString(SEPARATOR)
}

@Composable
internal fun qualityLabel(channel: Channel): String =
    channel.label.ifEmpty { stringResource(R.string.quality_unstated) }

private val Channel.label: String
    get() = variant?.label.orEmpty()
