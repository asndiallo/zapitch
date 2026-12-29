package app.zapitch.tv.ui.featured

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Suggestion
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.SectionTitle
import app.zapitch.tv.ui.ondemand.focusId
import app.zapitch.tv.ui.ondemand.titleCard
import app.zapitch.tv.ui.shell.rememberFocus
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/** What the top of the screen says about the card in focus. */
internal data class Featured(
    val name: String,
    val facts: String,
    val text: String? = null,
    val progress: Float? = null,
    val progressText: String? = null,
)

internal class RowCard(
    val id: String,
    val about: Featured,
    /** Set for a movie or a show, whose page has more to say. */
    val title: TitleKey? = null,
    /** Its wide picture, if already known. */
    val pictureUrl: String? = null,
    val draw: @Composable (Modifier) -> Unit,
)

internal class CardRow(
    val id: String,
    val heading: String,
    val cards: List<RowCard>,
) {
    fun focusId(card: RowCard) = "$id/${card.id}"
}

/** Because of each title watched, others like it. */
@Composable
internal fun suggestionRows(
    suggestions: List<Suggestion>,
    onTitle: (Title) -> Unit,
): List<CardRow> =
    suggestions.map { suggestion ->
        CardRow(
            "because/${suggestion.because.focusId}",
            stringResource(R.string.because_you_watched, suggestion.name),
            suggestion.titles.map { titleCard(it, onTitle) },
        )
    }

/**
 * Rows of cards, the one in focus always at the top, with its heading. All of them are there, so focus finds the next
 * one before it's in view.
 */
@Composable
internal fun CardRows(
    rows: List<CardRow>,
    /** The row in focus. */
    current: String?,
    onFocus: (CardRow, RowCard) -> Unit,
    modifier: Modifier = Modifier,
    /** What holds the place of rows still to come. */
    below: @Composable () -> Unit = {},
) {
    val tops = remember { mutableStateMapOf<String, Int>() }
    val shift = remember { Animatable(0, Int.VectorConverter) }
    LaunchedEffect(current) {
        val top = snapshotFlow { current?.let(tops::get) }.filterNotNull()
        shift.animateTo(top.first())
        // Rows that come or go above the one in focus don't move it.
        top.collect { shift.snapTo(it) }
    }
    Box(modifier.clipToBounds()) {
        Column(
            Modifier
                .fillMaxWidth()
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .offset { IntOffset(0, -shift.value) },
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            rows.filter { it.cards.isNotEmpty() }.forEach { row ->
                // Kept with its focus when a row turns up above it.
                key(row.id) {
                    Column(
                        Modifier.onPlaced { tops[row.id] = it.positionInParent().y.roundToInt() },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SectionTitle(row.heading)
                        LazyRow(
                            Modifier.focusRestorer(),
                            // Room for a focused card to grow.
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(row.cards, key = { it.id }) { card ->
                                card.draw(
                                    Modifier
                                        .rememberFocus(row.focusId(card))
                                        .onFocusChanged { if (it.isFocused) onFocus(row, card) },
                                )
                            }
                        }
                    }
                }
            }
            below()
        }
    }
}
