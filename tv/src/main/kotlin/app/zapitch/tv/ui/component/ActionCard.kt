package app.zapitch.tv.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * A card over the screen with a few buttons, that Back closes. It's a window of its own, so whatever had focus
 * beneath keeps it and has it again once the card goes.
 */
@Composable
internal fun ActionCard(
    title: String,
    detail: String,
    onDismiss: () -> Unit,
    alignment: Alignment = Alignment.Center,
    offset: IntOffset = IntOffset.Zero,
    buttons: @Composable RowScope.(first: Modifier) -> Unit,
) {
    val first = remember { FocusRequester() }
    Popup(
        alignment = alignment,
        offset = offset,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            Modifier
                .widthIn(min = 360.dp, max = 640.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                title,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge,
            )
            SoftText(detail)
            Row(
                Modifier.padding(top = 8.dp).focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) { buttons(Modifier.focusRequester(first)) }
        }
        // In the card's own composition, so its buttons are there to take focus.
        LaunchedEffect(Unit) { first.requestFocus() }
    }
}
