package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.ondemand.TitleLook
import app.zapitch.presentation.ondemand.TitleRowsUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.PlaceholderPosters
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.featured.CardRow
import app.zapitch.tv.ui.featured.FeaturedPlace
import app.zapitch.tv.ui.featured.suggestionRows
import app.zapitch.tv.ui.shell.rememberFocus

private const val COLUMNS = 7

/** The focus id of the button that opens every category. */
internal const val ALL_CATEGORIES = "all-categories"

/** What the rows' buttons and cards do. */
class TitleRowsActions(
    val onGroup: (String) -> Unit,
    val onOpen: (Title) -> Unit,
    val onSearch: () -> Unit,
    /** Every category, open at one of them if there is one. */
    val onCategories: (TitleCategory?) -> Unit,
    /** The category row with this index has focus. */
    val onReach: (Int) -> Unit,
    val onLook: (TitleKey?) -> Unit,
)

/** Movies, or shows, in rows to look along: what's new, what's like the last ones watched, then the provider's first categories. */
@Composable
fun TitleRows(
    kind: TitleKind,
    state: TitleRowsUiState,
    look: TitleLook?,
    actions: TitleRowsActions,
) {
    val loading = stringResource(R.string.loading_titles)
    if (state.loading == Operation.Done && state.groups.isEmpty()) {
        SoftText(stringResource(R.string.no_titles))
        return
    }
    val placeholders: @Composable () -> Unit = { PlaceholderPosters(loading, COLUMNS, rows = 1) }
    FeaturedPlace(
        rows = cardRows(kind, state, actions),
        look = look,
        onLook = { key, _ -> actions.onLook(key) },
        onRow = { row ->
            state.rows.indexOfFirst { rowId(it.category) == row.id }.let {
                if (it >=
                    0
                ) {
                    actions.onReach(it)
                }
            }
        },
        controls =
            if (state.groups.isEmpty()) {
                null
            } else {
                { Controls(state, actions) }
            },
        notice = { if (state.loading is Operation.Failed) OperationMessage(state.loading, running = loading) },
        below = { if (state.hasMore || state.loading == Operation.Running) placeholders() },
    )
}

@Composable
private fun cardRows(
    kind: TitleKind,
    state: TitleRowsUiState,
    actions: TitleRowsActions,
): List<CardRow> {
    val about = stringResource(if (kind == TitleKind.Movie) R.string.every_movie else R.string.every_show)
    val newest =
        CardRow(
            "newest",
            stringResource(R.string.recently_added),
            state.newest.map { titleCard(it, actions.onOpen) },
        )
    return listOf(newest) + suggestionRows(state.suggestions, actions.onOpen) +
        state.rows.map { row ->
            val name = GroupPrefix.remove(row.category.name, state.group)
            val posters = row.titles.map { titleCard(it, actions.onOpen) }
            val all = seeAllCard(name, about) { actions.onCategories(row.category) }
            CardRow(rowId(row.category), name, if (row.hasMore) posters + all else posters)
        }
}

private fun rowId(category: TitleCategory) = "row/${category.key.source.value}-${category.key.id}"

@Composable
private fun RowScope.Controls(
    state: TitleRowsUiState,
    actions: TitleRowsActions,
) {
    // Level with the round buttons, which are taller. As narrow as its names, or as wide as there's room for.
    Box(Modifier.weight(1f, fill = false).padding(top = 8.dp)) {
        Segments(
            "group",
            state.groups,
            state.group,
            label = { it },
            onSelect = actions.onGroup,
            fillWidth = false,
        )
    }
    IconAction(
        R.drawable.ic_search,
        stringResource(R.string.search),
        actions.onSearch,
        Modifier.rememberFocus("search"),
    )
    IconAction(
        R.drawable.ic_list,
        stringResource(R.string.all_categories),
        { actions.onCategories(state.rows.firstOrNull()?.category) },
        Modifier.rememberFocus(ALL_CATEGORIES),
    )
}
