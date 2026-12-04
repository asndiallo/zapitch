package app.zapitch.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.checkedTitle

/** What the player's More panel lists: what most people never need, out of the way but one button away. */
internal sealed interface MoreEntry {
    /** Does something, and says what it's set to when there's a setting. */
    data class Action(
        val icon: Int,
        val label: String,
        val onClick: () -> Unit,
        val value: String? = null,
    ) : MoreEntry

    /** Names the choices below it. */
    data class Heading(
        val label: String,
    ) : MoreEntry

    data class Choice(
        val label: String,
        val checked: Boolean,
        val onClick: () -> Unit,
    ) : MoreEntry
}

/** Beside the picture, like the other panels, with focus on its first row. Back closes it where it opens. */
@Composable
internal fun MorePanel(
    entries: List<MoreEntry>,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    val firstRow = entries.indexOfFirst { it !is MoreEntry.Heading }
    LazyColumn(
        modifier
            .fillMaxHeight()
            .width(400.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 20.dp, vertical = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(entries) { index, entry ->
            val focus = if (index == firstRow) Modifier.focusRequester(first) else Modifier
            when (entry) {
                is MoreEntry.Action -> {
                    TvRow(entry.label, entry.onClick, focus, detail = entry.value, leading = {
                        Icon(painterResource(entry.icon), contentDescription = null, Modifier.size(24.dp))
                    })
                }

                is MoreEntry.Heading -> {
                    Box(Modifier.padding(top = 10.dp, bottom = 4.dp)) {
                        SoftText(entry.label)
                    }
                }

                is MoreEntry.Choice -> {
                    TvRow(checkedTitle(entry.label, entry.checked), entry.onClick, focus)
                }
            }
        }
    }
}
