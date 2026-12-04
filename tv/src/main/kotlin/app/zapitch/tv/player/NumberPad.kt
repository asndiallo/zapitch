package app.zapitch.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.DigitPad
import app.zapitch.tv.ui.component.SoftText

/** Beside the picture, to type a favorite's number. It waits for Go, since the number's length isn't known. */
@Composable
internal fun NumberPad(
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 32.dp, vertical = 27.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SoftText(stringResource(R.string.favorite_number))
        DigitPad(onDigit, onDelete, onGo = onGo, goLabel = stringResource(R.string.go_to_favorite))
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
