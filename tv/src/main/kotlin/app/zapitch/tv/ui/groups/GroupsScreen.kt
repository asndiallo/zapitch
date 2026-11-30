package app.zapitch.tv.ui.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import app.zapitch.domain.model.CategoryGroup
import app.zapitch.presentation.groups.GroupSection
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.checkedTitle
import app.zapitch.tv.ui.shell.rememberFocus
import app.zapitch.tv.ui.theme.ScreenFrame

private const val WIZARD_COLUMNS = 3
private const val PANE_COLUMNS = 2

@Composable
fun GroupsScreen(
    sections: List<GroupSection>,
    onToggle: (CategoryGroup) -> Unit,
    onShowAll: () -> Unit,
    onDone: () -> Unit,
) {
    val done = remember { FocusRequester() }
    LaunchedEffect(Unit) { done.requestFocus() }

    ScreenFrame {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.groups_title), style = MaterialTheme.typography.headlineMedium)
            Button(onClick = onDone, modifier = Modifier.focusRequester(done)) { Text(stringResource(R.string.done)) }
            GroupsPane(sections, onToggle, onShowAll, columns = WIZARD_COLUMNS)
        }
    }
}

/** Which countries and themes to show. Nothing selected means everything. */
@Composable
fun GroupsPane(
    sections: List<GroupSection>,
    onToggle: (CategoryGroup) -> Unit,
    onShowAll: () -> Unit,
    columns: Int = PANE_COLUMNS,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SoftText(summary(sections.sumOf { section -> section.groups.count { it.selected } }))
        OutlinedButton(onClick = onShowAll, modifier = Modifier.rememberFocus("show-all")) {
            Text(stringResource(R.string.show_everything))
        }
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.focusRestorer(),
            contentPadding = PaddingValues(bottom = 27.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            sections.forEach { section ->
                if (sections.size > 1) {
                    item("source-${section.groups.first().source.value}", span = { GridItemSpan(maxLineSpan) }) {
                        Text(section.sourceName, style = MaterialTheme.typography.titleMedium)
                    }
                }
                items(section.groups, key = { "${it.source.value}-${it.name}" }) { group ->
                    TvRow(
                        title = checkedTitle(group.name, group.selected),
                        onClick = { onToggle(group) },
                        modifier = Modifier.rememberFocus("group/${group.source.value}-${group.name}"),
                        selected = group.selected,
                        detail = group.categoryCount.toString(),
                    )
                }
            }
        }
    }
}

@Composable
private fun summary(selected: Int): String =
    if (selected == 0) {
        stringResource(R.string.groups_all)
    } else {
        pluralStringResource(R.plurals.groups_selected, selected, selected)
    }
