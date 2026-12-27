package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Title
import app.zapitch.tv.ui.component.SectionTitle
import app.zapitch.tv.ui.shell.rememberFocus

/** A titled row of posters. [row] keeps where focus was in each row apart. */
@Composable
internal fun <T> PosterRow(
    heading: String,
    row: String,
    items: List<T>,
    key: (T) -> String,
    poster: @Composable (T, Modifier) -> Unit,
) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(heading)
        LazyRow(
            Modifier.focusRestorer(),
            // Room for a focused poster to grow.
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(items, key = key) { item ->
                Box(Modifier.width(posterWidth)) { poster(item, Modifier.rememberFocus("$row/${key(item)}")) }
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
