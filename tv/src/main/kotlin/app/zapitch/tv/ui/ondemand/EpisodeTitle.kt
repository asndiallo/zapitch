package app.zapitch.tv.ui.ondemand

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.domain.model.Episode
import app.zapitch.tv.R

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
