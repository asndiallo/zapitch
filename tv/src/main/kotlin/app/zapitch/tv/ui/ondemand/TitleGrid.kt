package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.rememberFocus

/** [listKey] says which list this is, so another one starts at its top. */
@Composable
internal fun TitleGrid(
    titles: List<Title>,
    listKey: Any?,
    columns: Int,
    onOpen: (Title) -> Unit,
) {
    val state = rememberLazyGridState()
    val memory = LocalFocusMemory.current
    LaunchedEffect(listKey) { if (!memory.restoring) state.scrollToItem(0) }
    LazyVerticalGrid(
        GridCells.Fixed(columns),
        Modifier.fillMaxSize().focusRestorer(),
        state = state,
        // Room for a focused poster to grow.
        contentPadding = PaddingValues(start = 6.dp, top = 8.dp, end = 6.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(titles, key = { it.key.focusId }) { title ->
            PosterCard(
                name = title.name,
                posterUrl = title.posterUrl,
                detail = summary(title),
                onClick = { onOpen(title) },
                modifier = Modifier.rememberFocus(title.key.focusId),
            )
        }
    }
}

internal val TitleKey.focusId: String
    get() = "title/${source.value}-$kind-$id"

internal fun summary(title: Title): String =
    listOfNotNull(title.year?.toString(), title.quality.ifEmpty { null }).joinToString("  ·  ")
