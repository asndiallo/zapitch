package app.zapitch.tv.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileId
import app.zapitch.tv.R
import app.zapitch.tv.ui.theme.ScreenFrame

@Composable
fun ProfilePickerScreen(
    profiles: List<Profile>,
    onPick: (ProfileId) -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }

    ScreenFrame {
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            Text(stringResource(R.string.who_is_watching), style = MaterialTheme.typography.headlineLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                itemsIndexed(profiles, key = { _, profile -> profile.id.value }) { index, profile ->
                    Surface(
                        onClick = { onPick(profile.id) },
                        modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                    ) {
                        Column(
                            Modifier.width(150.dp).padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // A kids profile is free to enter.
                            ProfileBadge(
                                profile.name,
                                profile.color,
                                size = 96.dp,
                                locked =
                                    profile.hasPin && !profile.kids,
                            )
                            Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
