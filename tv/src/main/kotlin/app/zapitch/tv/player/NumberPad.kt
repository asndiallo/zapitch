package app.zapitch.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TextAction

/** For remotes without number keys: digits laid out as on a phone, with a way to undo one and to go. */
@Composable
internal fun NumberPad(
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Column(
        modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 32.dp, vertical = 27.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SoftText(stringResource(R.string.favorite_number))
        listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { digit ->
                    TextAction(
                        "$digit",
                        { onDigit(digit) },
                        if (digit ==
                            1
                        ) {
                            Modifier.focusRequester(first)
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
            IconAction(R.drawable.ic_close, stringResource(R.string.delete_digit), onDelete)
            TextAction("0", { onDigit(0) })
            IconAction(R.drawable.ic_check, stringResource(R.string.go_to_favorite), onGo)
        }
    }
}

/** What's being typed, in the corner as TVs show it, or that no favorite has that number. */
@Composable
internal fun TypedNumber(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    modifier
        .background(
            Color.Black.copy(alpha = 0.75f),
            RoundedCornerShape(16.dp),
        ).padding(horizontal = 24.dp, vertical = 12.dp),
    color = Color.White,
    style = MaterialTheme.typography.displaySmall,
)
