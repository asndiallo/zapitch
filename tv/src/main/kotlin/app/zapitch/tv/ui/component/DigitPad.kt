package app.zapitch.tv.ui.component

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.tv.R

/** The remote's number keys, on the top row and on a numeric keypad. */
internal val digitKeys: Map<Int, Int> =
    (0..9).associateBy { KeyEvent.KEYCODE_0 + it } + (0..9).associateBy { KeyEvent.KEYCODE_NUMPAD_0 + it }

/**
 * For remotes without number keys: digits laid out as on a phone, with a way to undo one. [onGo] adds a button to
 * finish, for numbers whose length isn't known.
 */
@Composable
internal fun DigitPad(
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onGo: (() -> Unit)? = null,
    goLabel: String = "",
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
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
            if (onGo != null) {
                IconAction(R.drawable.ic_check, goLabel, onGo)
            } else {
                // Keeps 0 under 8.
                Spacer(Modifier.width(DIGIT_WIDTH))
            }
        }
    }
}

private val DIGIT_WIDTH = 52.dp
