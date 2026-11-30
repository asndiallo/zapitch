package app.zapitch.tv.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * Text input for a remote. The frame takes focus while moving around, and OK starts editing. Opening the keyboard
 * on focus would cover the screen while passing by, and closing it implicitly can leave it holding the remote.
 */
@Composable
fun TvTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val frame = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    var highlighted by remember { mutableStateOf(false) }

    val stopEditing = {
        keyboard?.hide()
        frame.requestFocus()
        editing = false
    }
    if (editing) {
        AllowKeyboard()
        LaunchedEffect(Unit) {
            // One frame, so the window accepts the keyboard before the field asks for it.
            withFrameNanos {}
            field.requestFocus()
        }
    }

    Frame(
        state = state,
        label = label,
        highlighted = highlighted,
        modifier =
            modifier
                .fillMaxWidth()
                .focusRequester(frame)
                .onFocusChanged { highlighted = it.hasFocus }
                .onKeyEvent { event ->
                    if (editing || event.key !in okKeys) return@onKeyEvent false
                    // On release, so the keyboard doesn't receive the same press.
                    if (event.type == KeyEventType.KeyUp) editing = true
                    true
                }.focusable(),
    ) {
        EditableText(
            state = state,
            keyboardOptions =
                KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = keyboardType,
                    imeAction = imeAction,
                ),
            onKeyboardAction = {
                stopEditing()
                if (onDone != null) onDone() else focusManager.moveFocus(FocusDirection.Down)
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .focusRequester(field)
                    .focusProperties { canFocus = editing }
                    .onPreviewKeyEvent { event ->
                        val direction = verticalDirection(event.key)
                        when {
                            direction != null -> {
                                if (event.type == KeyEventType.KeyDown) {
                                    stopEditing()
                                    focusManager.moveFocus(direction)
                                }
                                true
                            }

                            event.key == Key.DirectionCenter -> {
                                if (event.type == KeyEventType.KeyUp) keyboard?.show()
                                true
                            }

                            else -> {
                                false
                            }
                        }
                    },
        )
    }
}

@Composable
private fun EditableText(
    state: TextFieldState,
    keyboardOptions: KeyboardOptions,
    onKeyboardAction: KeyboardActionHandler,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface)
    val cursor = SolidColor(scheme.primary)
    if (keyboardOptions.keyboardType == KeyboardType.Password) {
        BasicSecureTextField(
            state = state,
            modifier = modifier,
            textStyle = textStyle,
            cursorBrush = cursor,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
        )
    } else {
        BasicTextField(
            state = state,
            modifier = modifier,
            textStyle = textStyle,
            cursorBrush = cursor,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = TextFieldLineLimits.SingleLine,
        )
    }
}

@Composable
private fun Frame(
    state: TextFieldState,
    label: String,
    highlighted: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .background(scheme.surfaceVariant, shape)
            .border(2.dp, if (highlighted) scheme.inverseSurface else Color.Transparent, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        if (state.text.isEmpty()) Text(label, color = scheme.onSurfaceVariant)
        content()
    }
}

private val okKeys = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)

private fun verticalDirection(key: Key): FocusDirection? =
    when (key) {
        Key.DirectionDown -> FocusDirection.Down
        Key.DirectionUp -> FocusDirection.Up
        else -> null
    }
