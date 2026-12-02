package app.zapitch.tv.ui.sports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.Sport
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.TvTextField
import app.zapitch.tv.ui.component.checkedTitle
import app.zapitch.tv.ui.shell.rememberFocus

@Composable
fun FollowsPane(
    follows: Follows,
    onAddTeam: (String) -> Unit,
    onRemoveTeam: (String) -> Unit,
    onToggleSport: (Sport) -> Unit,
) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Sports(follows, onToggleSport, Modifier.weight(1f))
        Teams(follows, onAddTeam, onRemoveTeam, Modifier.weight(1f))
    }
}

@Composable
private fun Sports(
    follows: Follows,
    onToggle: (Sport) -> Unit,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.sports_you_follow), style = MaterialTheme.typography.titleMedium)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(Sport.entries, key = { it.name }) { sport ->
                val followed = sport in follows.sports
                TvRow(
                    title = checkedTitle(stringResource(sport.label), followed),
                    onClick = { onToggle(sport) },
                    modifier = Modifier.rememberFocus("sport/$sport"),
                    selected = followed,
                    leading = { Icon(painterResource(sport.icon), contentDescription = null, Modifier.size(24.dp)) },
                )
            }
        }
    }
}

@Composable
private fun Teams(
    follows: Follows,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier,
) {
    val field = rememberTextFieldState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.teams_you_follow), style = MaterialTheme.typography.titleMedium)
        TvTextField(
            state = field,
            label = stringResource(R.string.add_team),
            imeAction = ImeAction.Done,
            onDone = {
                onAdd(field.text.toString())
                field.clearText()
            },
        )
        if (follows.teams.isNotEmpty()) {
            Text(
                stringResource(R.string.press_to_unfollow),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(follows.teams.sorted(), key = { it }) { team -> TvRow(team, { onRemove(team) }) }
        }
    }
}
