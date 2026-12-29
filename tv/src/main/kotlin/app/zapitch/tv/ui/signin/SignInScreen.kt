package app.zapitch.tv.ui.signin

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.pairing.PairingState
import app.zapitch.presentation.signin.SignInField
import app.zapitch.presentation.signin.SignInMethod
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.StartFocus
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.TvTextField
import app.zapitch.tv.ui.pairing.PairingPanel
import app.zapitch.tv.ui.theme.ScreenFrame

@Composable
fun SignInScreen(
    operation: Operation,
    pairing: PairingState,
    onSubmit: (SignInMethod, Map<SignInField, String>) -> Unit,
    onNewCode: () -> Unit,
    onRestore: (() -> Unit)? = null,
    onPair: (() -> Unit)? = null,
    /** The name of a profile that can be brought back. */
    removed: String? = null,
    onBringBack: () -> Unit = {},
) {
    var method by rememberSaveable { mutableStateOf(SignInMethod.Xtream) }
    // Not saveable: these are logins, and saved state can be written to disk unencrypted.
    val inputs = remember { SignInField.entries.associateWith { TextFieldState() } }
    val signIn = remember { FocusRequester() }
    val submit = { onSubmit(method, inputs.mapValues { it.value.text.toString() }) }

    ScreenFrame {
        PairingPanel(pairing, onNewCode, Modifier.width(280.dp).align(Alignment.CenterEnd))
        Column(
            Modifier.width(540.dp).align(Alignment.TopStart),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(R.string.app_name),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(stringResource(R.string.sign_in_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            MethodPicker(method, onPick = { method = it })
            method.fields.forEach { field ->
                val last = field == method.fields.last()
                key(field) {
                    TvTextField(
                        state = inputs.getValue(field),
                        label = stringResource(field.label),
                        keyboardType = field.keyboardType,
                        imeAction = if (last) ImeAction.Done else ImeAction.Next,
                        onDone = submit.takeIf { last },
                    )
                }
            }
            // Not while signing in, or both would add their sources and profiles.
            val idle = operation != Operation.Running
            // Down from a field goes to the nearest button, which would be the second one.
            Row(
                Modifier.focusProperties { onEnter = { signIn.requestFocus() } }.focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = submit,
                    modifier = Modifier.focusRequester(signIn),
                ) { Text(stringResource(R.string.sign_in)) }
                onPair?.let {
                    OutlinedButton(onClick = it, enabled = idle) { Text(stringResource(R.string.pair_start)) }
                }
                onRestore?.let {
                    OutlinedButton(onClick = it, enabled = idle) { Text(stringResource(R.string.backup_restore)) }
                }
            }
            // On a line of its own, as it holds a name.
            removed?.let {
                OutlinedButton(onClick = onBringBack, enabled = idle) {
                    Text(stringResource(R.string.bring_back, it), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            OperationMessage(operation, running = stringResource(R.string.signing_in))
        }
    }
}

@Composable
private fun MethodPicker(
    selected: SignInMethod,
    onPick: (SignInMethod) -> Unit,
) {
    val first = remember { FocusRequester() }
    StartFocus(first)
    Row(Modifier.focusRestorer(first).focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SignInMethod.entries.forEach { method ->
            TvRow(
                title = stringResource(method.label),
                onClick = { onPick(method) },
                modifier =
                    Modifier
                        .weight(1f)
                        .then(if (method == SignInMethod.entries.first()) Modifier.focusRequester(first) else Modifier),
                selected = method == selected,
            )
        }
    }
}

private val SignInField.keyboardType: KeyboardType
    get() =
        when (this) {
            SignInField.Server, SignInField.PlaylistUrl, SignInField.PortalUrl -> KeyboardType.Uri
            SignInField.Password -> KeyboardType.Password
            SignInField.Username, SignInField.Mac -> KeyboardType.Text
        }
