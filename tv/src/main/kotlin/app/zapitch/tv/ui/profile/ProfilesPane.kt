package app.zapitch.tv.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Profile
import app.zapitch.presentation.profile.RemovedChoice
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.SectionTitle
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.rememberFocus

@Composable
fun ProfilesPane(
    profiles: List<Profile>,
    onEdit: (Profile) -> Unit,
    onAdd: () -> Unit,
    removed: List<RemovedChoice> = emptyList(),
    onBringBack: (RemovedChoice) -> Unit = {},
) {
    val memory = LocalFocusMemory.current
    LazyColumn(Modifier.focusRestorer(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items(profiles, key = { it.id.value }) { profile ->
            TvRow(
                profile.name,
                { onEdit(profile) },
                Modifier.rememberFocus("profile/${profile.id.value}"),
                leading = { ProfileBadge(profile.name, profile.color, locked = profile.hasPin) },
            )
        }
        item("add") { TvRow(stringResource(R.string.add_profile), onAdd, Modifier.rememberFocus("add-profile")) }
        if (removed.isNotEmpty()) {
            item("removed") {
                Box(Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp)) {
                    SectionTitle(stringResource(R.string.removed_profiles))
                }
            }
        }
        items(removed, key = { "removed/${it.id.value}" }) { profile ->
            TvRow(
                stringResource(R.string.bring_back, profile.name),
                {
                    // This row goes, and focus with it.
                    memory.returnTo("add-profile")
                    onBringBack(profile)
                },
                Modifier.rememberFocus("removed/${profile.id.value}"),
                detail = pluralStringResource(R.plurals.bring_back_days, profile.daysLeft, profile.daysLeft),
                leading = { ProfileBadge(profile.name, profile.color) },
            )
        }
    }
}
