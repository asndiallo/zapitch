package app.zapitch.tv.ui.sports

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.TimePrecision
import app.zapitch.presentation.sports.FixtureUiState
import app.zapitch.presentation.sports.TeamChoice
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.theme.ScreenFrame
import coil3.compose.AsyncImage

@Composable
fun FixtureScreen(
    state: FixtureUiState,
    onPlay: (Channel) -> Unit,
    onToggleTeam: (TeamChoice) -> Unit,
) {
    ScreenFrame {
        val fixture = state.fixture
        if (fixture == null) {
            Text(stringResource(R.string.fixture_gone))
            return@ScreenFrame
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(fixture.title, style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val tint = MaterialTheme.colorScheme.onSurfaceVariant
                Icon(painterResource(fixture.sport.icon), contentDescription = null, Modifier.size(20.dp), tint)
                Text(summary(fixture), color = tint)
            }
            if (state.teams.isNotEmpty()) TeamButtons(state.teams, onToggleTeam)
            ChannelChoices(fixture.channels, onPlay)
        }
    }
}

@Composable
private fun TeamButtons(
    teams: List<TeamChoice>,
    onToggle: (TeamChoice) -> Unit,
) {
    val first = remember { FocusRequester() }
    // Unlike a lazy list, a plain row needs to be made a group.
    Row(Modifier.focusRestorer(first).focusGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        teams.forEachIndexed { index, team ->
            OutlinedButton(
                onClick = { onToggle(team) },
                modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
            ) {
                Text(stringResource(if (team.followed) R.string.unfollow else R.string.follow, team.name))
            }
        }
    }
}

@Composable
private fun ChannelChoices(
    channels: List<Channel>,
    onPlay: (Channel) -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(channels, key = { _, it -> "${it.key.source.value}-${it.key.id}" }) { index, channel ->
            TvRow(
                title = channel.name,
                onClick = { onPlay(channel) },
                modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                leading = { AsyncImage(channel.logoUrl, contentDescription = null, Modifier.size(32.dp)) },
            )
        }
    }
}

@Composable
private fun summary(fixture: Fixture): String {
    val parts = listOf(stringResource(fixture.sport.label), fixtureTime(fixture, withDate = true))
    val precise = fixture.start?.precision?.let { it == TimePrecision.Exact } ?: true
    val note = if (precise) emptyList() else listOf(stringResource(R.string.time_unclear))
    return (parts + note).joinToString("  ·  ")
}
