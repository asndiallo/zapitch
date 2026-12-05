package app.zapitch.tv.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.zapitch.tv.player.ondemand.ProgressLine
import app.zapitch.tv.ui.shell.rememberFocus
import app.zapitch.tv.ui.theme.liveRed

data class CardItem(
    val id: String,
    val title: String,
    val detail: String,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val logoUrl: String? = null,
    /** How far through it is, such as a programme on now. */
    val progress: Float? = null,
    /** On now, marked as on live TV. */
    val live: Boolean = false,
)

/** A titled row of cards. [id] keeps the cards of different rows apart. */
@Composable
fun CardRow(
    id: String,
    title: String,
    cards: List<CardItem>,
) {
    if (cards.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium,
        )
        LazyRow(
            Modifier.focusRestorer(),
            // Room for a focused card to grow.
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(cards, key = { it.id }) { TvCard(it, Modifier.rememberFocus("$id/${it.id}")) }
        }
    }
}

@Composable
internal fun TvCard(
    item: CardItem,
    modifier: Modifier,
    /** In a row, cards keep one width; in a grid, they fill their cell. */
    fill: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = item.onClick,
        onLongClick = item.onLongClick,
        modifier =
            modifier
                .then(if (fill) Modifier.fillMaxWidth() else Modifier.width(200.dp))
                .height(100.dp)
                .onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = scheme.surfaceVariant,
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.inverseSurface,
                focusedContentColor = scheme.inverseOnSurface,
            ),
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(item.logoUrl)
                Text(
                    item.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (item.live) Box(Modifier.size(8.dp).background(liveRed, CircleShape))
                Text(
                    item.detail,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            // The accent would vanish on a focused card's light colour.
            item.progress?.let { ProgressLine(it, color = if (focused) LocalContentColor.current else scheme.primary) }
        }
    }
}
