package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Title
import app.zapitch.tv.ui.component.SectionTitle
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.rememberFocus

/**
 * A titled row of posters. [row] keeps where focus was in each row apart. It's entered at its first poster, the best
 * one, rather than at the nearest to something wide above it, and later where focus was.
 */
@Composable
internal fun <T> PosterRow(
    heading: String,
    row: String,
    items: List<T>,
    key: (T) -> String,
    poster: @Composable (T, Modifier) -> Unit,
) {
    if (items.isEmpty()) return
    val first = remember { FocusRequester() }
    // Coming back from another screen goes to the poster that was opened instead.
    val entered = if (LocalFocusMemory.current.restoring) FocusRequester.Default else first
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(heading)
        LazyRow(
            Modifier.focusRestorer(entered),
            // Room for a focused poster to grow.
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
                val remembered = Modifier.rememberFocus("$row/${key(item)}")
                Box(Modifier.width(posterWidth)) {
                    poster(item, if (index == 0) remembered.focusRequester(first) else remembered)
                }
            }
        }
    }
}

internal val posterWidth = 112.dp

/** A titled row of movies and shows, each opening its page. */
@Composable
internal fun TitleRow(
    heading: String,
    row: String,
    titles: List<Title>,
    onOpen: (Title) -> Unit,
) = PosterRow(heading, row, titles, { it.key.focusId }) { title, modifier ->
    PosterCard(title.name, title.posterUrl, summary(title), onClick = { onOpen(title) }, modifier = modifier)
}
