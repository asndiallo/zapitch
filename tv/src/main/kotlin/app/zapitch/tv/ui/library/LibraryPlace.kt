package app.zapitch.tv.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.presentation.library.LibraryShelf
import app.zapitch.presentation.library.LibraryUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.PlaceTitle
import app.zapitch.tv.ui.component.RemoveAction
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.StationList
import app.zapitch.tv.ui.component.StationMove
import app.zapitch.tv.ui.ondemand.TitleGrid

private const val COLUMNS = 7

@Composable
fun LibraryPlace(
    state: LibraryUiState,
    lastPlayed: ChannelKey?,
    onShelf: (LibraryShelf) -> Unit,
    onPlay: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    onTitle: (TitleKey) -> Unit,
    history: HistoryActions,
    onMoveFavorite: (station: Station, up: Boolean) -> Unit = { _, _ -> },
    myList: MyListActions = MyListActions({}, {}),
) {
    var moving by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<String?>(null) }
    val canMove = state.shelf == LibraryShelf.Favorites && state.stations.size > 1
    LaunchedEffect(canMove) {
        if (!canMove) {
            moving = false
            picked = null
        }
    }
    BackHandler(moving) {
        if (picked != null) picked = null else moving = false
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PlaceTitle(stringResource(R.string.library))
        Shelves(state, onShelf, history.onClear) { onHint ->
            // With the filter, even for one title, so the shelves don't move when choosing a kind.
            if (state.showsMyListTools) {
                HintedAction(R.drawable.ic_sort, stringResource(state.order.label), myList.onNextOrder, onHint)
            }
            if (canMove) {
                HintedAction(
                    if (moving) R.drawable.ic_check else R.drawable.ic_swap_vert,
                    stringResource(if (moving) R.string.done else R.string.move_favorites),
                    onClick = {
                        moving = !moving
                        picked = null
                    },
                    onHint,
                )
            }
        }
        if (state.showsMyListTools) {
            Segments(
                "kind",
                listOf(null, TitleKind.Movie, TitleKind.Show),
                state.kind,
                label = { stringResource(it.label) },
                onSelect = myList.onKind,
                fillWidth = false,
            )
        }
        if (state.loaded && state.isEmpty) SoftText(stringResource(state.emptyText))
        if (moving) SoftText(stringResource(if (picked == null) R.string.move_pick else R.string.move_up_down))
        when (state.shelf) {
            LibraryShelf.Favorites -> {
                val move =
                    if (moving) StationMove(picked, onPick = { picked = it?.id }, onMove = onMoveFavorite) else null
                StationList(state.stations, state.shelf, lastPlayed, onPlay, onToggleFavorite, move = move)
            }

            LibraryShelf.MyList -> {
                TitleGrid(state.titles, state.shelf, COLUMNS, onOpen = { onTitle(it.key) })
            }

            LibraryShelf.History -> {
                HistoryList(state, onPlay, onTitle, history.onForgetStation, history.onForgetTitle)
            }
        }
    }
}

class MyListActions(
    /** Null for both. */
    val onKind: (TitleKind?) -> Unit,
    val onNextOrder: () -> Unit,
)

/** A small button whose name shows beside the shelves while it has focus. */
@Composable
private fun HintedAction(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    onHint: (String?) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused, label) { onHint(label.takeIf { focused }) }
    DisposableEffect(Unit) { onDispose { onHint(null) } }
    IconAction(
        icon = icon,
        label = label,
        onClick = onClick,
        modifier = Modifier.onFocusChanged { focused = it.isFocused },
        small = true,
    )
}

class HistoryActions(
    val onForgetStation: (Station) -> Unit,
    val onForgetTitle: (TitleKey) -> Unit,
    val onClear: () -> Unit,
)

@Composable
private fun Shelves(
    state: LibraryUiState,
    onShelf: (LibraryShelf) -> Unit,
    onClear: () -> Unit,
    actions: @Composable (onHint: (String?) -> Unit) -> Unit,
) {
    var hint by remember { mutableStateOf<String?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Segments(
                "shelf",
                LibraryShelf.entries,
                state.shelf,
                label = { stringResource(it.label) },
                onSelect = onShelf,
            )
        }
        hint?.let { SoftText(it) }
        if (state.shelf == LibraryShelf.History && !state.isEmpty) {
            RemoveAction(stringResource(R.string.clear_all), onClear, onHint = { hint = it })
        }
        actions { hint = it }
    }
}

private val LibraryShelf.label: Int
    get() =
        when (this) {
            LibraryShelf.Favorites -> R.string.favorites
            LibraryShelf.MyList -> R.string.my_list
            LibraryShelf.History -> R.string.history
        }

private val LibraryUiState.showsMyListTools: Boolean
    get() = shelf == LibraryShelf.MyList && (titles.isNotEmpty() || kind != null)

private val TitleKind?.label: Int
    get() =
        when (this) {
            null -> R.string.my_list_all
            TitleKind.Movie -> R.string.movies
            TitleKind.Show -> R.string.shows
        }

private val MyListOrder.label: Int
    get() =
        when (this) {
            MyListOrder.Added -> R.string.sorted_added
            MyListOrder.Name -> R.string.sorted_name
            MyListOrder.Year -> R.string.sorted_year
            MyListOrder.Rating -> R.string.sorted_rating
        }

private val LibraryUiState.emptyText: Int
    get() =
        when {
            shelf != LibraryShelf.MyList -> shelf.emptyText
            kind == TitleKind.Movie -> R.string.my_list_no_movies
            kind == TitleKind.Show -> R.string.my_list_no_shows
            else -> shelf.emptyText
        }

private val LibraryShelf.emptyText: Int
    get() =
        when (this) {
            LibraryShelf.Favorites -> R.string.favorites_empty
            LibraryShelf.MyList -> R.string.my_list_empty
            LibraryShelf.History -> R.string.history_empty
        }
