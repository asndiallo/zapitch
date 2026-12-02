package app.zapitch.tv.ui.sports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.logoUrl
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.rememberFocus
import coil3.compose.AsyncImage

fun LazyListScope.fixtureRows(
    fixtures: List<Fixture>,
    followed: (Fixture) -> Boolean,
    showDates: Boolean,
    onOpen: (Fixture) -> Unit,
) {
    items(fixtures, key = { "fixture/${it.id}" }) { fixture ->
        val mark = if (followed(fixture)) stringResource(R.string.favorite_mark) else null
        val channels = pluralStringResource(R.plurals.on_channels, fixture.channels.size, fixture.channels.size)
        TvRow(
            title = fixture.title,
            onClick = { onOpen(fixture) },
            modifier = Modifier.rememberFocus("fixture/${fixture.id}"),
            detail = listOfNotNull(mark, channels).joinToString("   "),
            leading = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        fixtureTime(fixture, showDates),
                        Modifier.width(if (showDates) 170.dp else 84.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    // The same space with or without a logo, so titles line up, as in channel lists.
                    AsyncImage(fixture.logoUrl, contentDescription = null, Modifier.size(32.dp))
                }
            },
        )
    }
}
