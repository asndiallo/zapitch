package app.zapitch.tv.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.usecase.PinRules
import app.zapitch.tv.ui.component.DigitPad
import app.zapitch.tv.ui.component.digitKeys
import app.zapitch.tv.ui.theme.ScreenFrame

/**
 * A whole screen for typing a PIN: what it's for on the left, the pad on the right. The remote's number keys type too.
 * [side] replaces the pad, for typing something else.
 */
@Composable
internal fun PinPanel(
    title: String,
    typed: Int,
    message: String?,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    header: @Composable () -> Unit = {},
    below: @Composable () -> Unit = {},
    side: (@Composable () -> Unit)? = null,
) {
    ScreenFrame {
        Box(
            Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                // Only while the pad is shown: a password may contain digits.
                if (side != null) return@onPreviewKeyEvent false
                val key = event.nativeKeyEvent
                val digit = digitKeys[key.keyCode] ?: return@onPreviewKeyEvent false
                if (key.action == android.view.KeyEvent.ACTION_DOWN && key.repeatCount == 0) onDigit(digit)
                true
            },
        ) {
            Row(
                Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(96.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.width(440.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    header()
                    Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    PinDots(typed)
                    Text(
                        message.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        minLines = 2,
                    )
                    below()
                }
                side?.invoke() ?: DigitPad(onDigit, onDelete)
            }
        }
    }
}

@Composable
private fun PinDots(typed: Int) {
    val color = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.semantics { contentDescription = "$typed/${PinRules.LENGTH}" },
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        repeat(PinRules.LENGTH) { index ->
            val dot = Modifier.size(22.dp)
            Box(
                if (index < typed) dot.background(color, CircleShape) else dot.border(2.dp, color, CircleShape),
            )
        }
    }
}
