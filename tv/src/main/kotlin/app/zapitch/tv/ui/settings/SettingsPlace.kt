package app.zapitch.tv.ui.settings

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.PlaceTitle
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.rememberFocus

enum class SettingsTopic(
    val label: Int,
) {
    Profiles(R.string.profiles),
    Sources(R.string.sources),
    Countries(R.string.countries_and_themes),
    Follows(R.string.teams_and_sports),
    Playback(R.string.playback),
    Devices(R.string.other_devices),
    About(R.string.about),
}

/** Topics on the left, one topic's settings on the right. */
@Composable
fun SettingsPlace(
    topic: SettingsTopic,
    onTopic: (SettingsTopic) -> Unit,
    pane: @Composable (SettingsTopic) -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PlaceTitle(stringResource(R.string.settings))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            val shown = remember { FocusRequester() }
            LazyColumn(
                // Back from another screen there's no topic to return to: the one whose settings are open, not the
                // one level with the setting the user was on.
                Modifier.width(230.dp).focusRestorer(shown),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(SettingsTopic.entries, key = { it.name }) { entry ->
                    TvRow(
                        title = stringResource(entry.label),
                        onClick = { onTopic(entry) },
                        modifier =
                            Modifier
                                .rememberFocus("topic/$entry")
                                .then(if (entry == topic) Modifier.focusRequester(shown) else Modifier),
                        selected = entry == topic,
                    )
                }
            }
            EnterAtTop { pane(topic) }
        }
    }
}

/** Entering from the side starts at the first setting, not at the one nearest the topic. */
@Composable
private fun EnterAtTop(content: @Composable () -> Unit) {
    val first = remember { FocusRequester() }
    val memory = LocalFocusMemory.current
    Box(
        Modifier
            .fillMaxSize()
            // Coming back from another screen goes to where the user was instead.
            .focusProperties { onEnter = { if (!memory.restoring) first.requestFocus(FocusDirection.Enter) } }
            .focusGroup(),
    ) {
        Box(Modifier.fillMaxSize().focusRequester(first).focusGroup()) { content() }
    }
}
