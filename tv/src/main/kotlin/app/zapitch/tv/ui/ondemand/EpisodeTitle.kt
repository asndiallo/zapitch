package app.zapitch.tv.ui.ondemand

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Progress
import app.zapitch.tv.R

private const val SECONDS_PER_MINUTE = 60

@Composable
internal fun episodeCode(
    season: Int,
    number: Int,
): String = stringResource(R.string.episode_code, season, number)

@Composable
internal fun episodeTitle(episode: Episode): String {
    val code = episodeCode(episode.season, episode.number)
    return if (episode.name.isEmpty()) code else stringResource(R.string.episode_title, code, episode.name)
}

/** Whether an episode was watched, where it was left, or else how long it is. */
@Composable
internal fun episodeDetail(
    episode: Episode,
    progress: Progress?,
): String? =
    when {
        progress?.finished == true -> {
            stringResource(R.string.watched)
        }

        progress?.started == true -> {
            stringResource(R.string.resume_at, clock(progress))
        }

        else -> {
            episode.durationSeconds
                ?.takeIf { it >= SECONDS_PER_MINUTE }
                ?.let { minutes(it) }
        }
    }

@Composable
internal fun minutes(seconds: Int): String =
    stringResource(
        R.string.minutes,
        (seconds + SECONDS_PER_MINUTE / 2) / SECONDS_PER_MINUTE,
    )

/** A position or a length, as minutes and seconds, with hours when there are any. */
internal fun clock(millis: Long): String = DateUtils.formatElapsedTime(millis / DateUtils.SECOND_IN_MILLIS)

internal fun clock(progress: Progress?): String = clock(progress?.positionMillis ?: 0)
