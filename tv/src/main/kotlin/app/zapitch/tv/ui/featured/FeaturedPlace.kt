package app.zapitch.tv.ui.featured

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.TitleKey
import app.zapitch.presentation.ondemand.TitleLook
import app.zapitch.tv.player.ondemand.ProgressLine
import app.zapitch.tv.ui.ondemand.TitleBackdrop
import app.zapitch.tv.ui.ondemand.facts
import app.zapitch.tv.ui.ondemand.rememberBackdrop
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.overPlaceMargins
import app.zapitch.tv.ui.shell.placeStart

/** How much of the screen the card in focus gets, above the rows. */
private val featuredHeight = 226.dp

/** Its text keeps to the left, over the darkest part of the picture. */
private val featuredWidth = 500.dp

/** Beside a long name rather than over it. */
private val controlsWidth = 316.dp

/** Rows of cards, under more about the one in focus and over its picture. There's no title: the menu marks the place. */
@Composable
internal fun FeaturedPlace(
    rows: List<CardRow>,
    look: TitleLook?,
    /** A card took focus: its title and wide picture, or nulls for anything but a movie or a show. */
    onLook: (TitleKey?, String?) -> Unit,
    onRow: (CardRow) -> Unit = {},
    /** Buttons at the top right, one press up from the first row. */
    controls: (@Composable RowScope.() -> Unit)? = null,
    /** Over the foot of the card in focus, so it comes and goes without moving the rows. */
    notice: @Composable () -> Unit = {},
    /** What holds the place of rows still to come. */
    below: @Composable () -> Unit = {},
    /** From the left edge of the screen, which its picture reaches. */
    margin: Dp = placeStart,
) {
    val shown = rows.filter { it.cards.isNotEmpty() }
    var focusedRow by rememberSaveable { mutableStateOf<String?>(null) }
    var focused by rememberSaveable { mutableStateOf<String?>(null) }
    // By name rather than the card itself, which changes as programmes do.
    val row = shown.firstOrNull { it.id == focusedRow } ?: shown.firstOrNull()
    val card = row?.cards?.firstOrNull { it.id == focused } ?: row?.cards?.firstOrNull()
    val known = look?.takeIf { it.key == card?.title }
    val memory = LocalFocusMemory.current
    val rowsFocus = remember { FocusRequester() }
    val controlsFocus = remember { FocusRequester() }
    val hasRows = shown.isNotEmpty()
    // Someone came before there were rows, and hasn't pressed anything since.
    var early by remember { mutableStateOf(false) }
    LaunchedEffect(hasRows) {
        if (!hasRows) return@LaunchedEffect
        // The posters are there from the next frame on.
        withFrameNanos {}
        if (early) rowsFocus.requestFocus()
        early = false
    }
    Box(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown) early = false
                false
            }
            // The cards come first, though the buttons are above them.
            .focusProperties {
                onEnter = {
                    if (!memory.restoring) {
                        if (hasRows) {
                            rowsFocus.requestFocus()
                        } else {
                            early = true
                        }
                    }
                }
            }.focusGroup(),
    ) {
        Box(Modifier.fillMaxSize().overPlaceMargins(margin)) {
            known?.pictureUrl?.let { TitleBackdrop(rememberBackdrop(it, detailsKnown = true)) }
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.height(featuredHeight).width(featuredWidth)) {
                card?.let { FeaturedCard(it.about, known) }
                Box(Modifier.align(Alignment.BottomStart).padding(bottom = 8.dp)) { notice() }
            }
            CardRows(
                shown,
                row?.id,
                onFocus = { inRow, it ->
                    focusedRow = inRow.id
                    focused = it.id
                    onRow(inRow)
                    onLook(it.title, it.pictureUrl)
                },
                Modifier
                    .weight(1f)
                    .focusRequester(rowsFocus)
                    .focusProperties {
                        // Straight up from the first poster is the menu's side of the screen.
                        onExit = {
                            if (controls != null && requestedFocusDirection == FocusDirection.Up) {
                                controlsFocus.requestFocus()
                            }
                        }
                    }.focusRestorer()
                    .focusGroup(),
                below,
            )
        }
        controls?.let {
            Row(
                Modifier
                    .align(Alignment.TopEnd)
                    .width(controlsWidth)
                    .focusRequester(controlsFocus)
                    .focusProperties {
                        onExit = {
                            if (hasRows && requestedFocusDirection == FocusDirection.Down) rowsFocus.requestFocus()
                        }
                    }.focusRestorer()
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) { it() }
        }
    }
}

/** The card in focus, larger. A screen reader has already said the card, so it skips this. */
@Composable
private fun FeaturedCard(
    about: Featured,
    look: TitleLook?,
) = Column(Modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
        about.name,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.displaySmall,
    )
    val facts = look?.title?.let { facts(it, look.details) } ?: about.facts
    if (facts.isNotEmpty()) Text(facts, maxLines = 1, overflow = TextOverflow.Ellipsis)
    (look?.details?.plot ?: about.text)?.takeIf { it.isNotBlank() }?.let {
        Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
    }
    about.progress?.let {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ProgressLine(it, Modifier.width(166.dp), color = MaterialTheme.colorScheme.primary)
            about.progressText?.let { left -> Text(left, style = MaterialTheme.typography.titleSmall) }
        }
    }
}
