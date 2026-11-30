package app.zapitch.tv.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileId
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.rememberFocus

@Composable
fun ProfilesPane(
    profiles: List<Profile>,
    onEdit: (ProfileId) -> Unit,
    onAdd: () -> Unit,
) {
    LazyColumn(Modifier.focusRestorer(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items(profiles, key = { it.id.value }) { profile ->
            TvRow(
                profile.name,
                { onEdit(profile.id) },
                Modifier.rememberFocus("profile/${profile.id.value}"),
                leading = { ProfileBadge(profile.name, profile.color) },
            )
        }
        item("add") { TvRow(stringResource(R.string.add_profile), onAdd, Modifier.rememberFocus("add-profile")) }
    }
}
