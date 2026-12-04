package app.zapitch.tv.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Profile
import app.zapitch.presentation.lock.PinUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.MainAction
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvTextField
import app.zapitch.tv.ui.profile.ProfileBadge

/** Asks for [profile]'s PIN, or for a provider password once the PIN is forgotten. */
@Composable
fun PinScreen(
    profile: Profile,
    state: PinUiState,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onForgot: () -> Unit,
    onRecover: (String) -> Unit,
) {
    PinPanel(
        title = stringResource(R.string.pin_for, profile.name),
        typed = state.typed,
        message = state.message(),
        onDigit = onDigit,
        onDelete = onDelete,
        header = { ProfileBadge(profile.name, profile.color, size = 96.dp) },
        below = {
            if (state.canRecover && !state.recovering) {
                MainAction(
                    R.drawable.ic_lock,
                    stringResource(R.string.pin_forgot),
                    stringResource(R.string.pin_forgot),
                    onForgot,
                )
            }
        },
        side = if (state.recovering) ({ Recovery(onRecover) }) else null,
    )
}

@Composable
private fun PinUiState.message(): String? {
    val wait = waitSeconds
    val tries = triesLeft
    return when {
        wait != null -> stringResource(R.string.pin_wait, clock(wait))
        recovering && wrongPassword -> stringResource(R.string.pin_wrong_password)
        tries != null -> pluralStringResource(R.plurals.pin_tries_left, tries, tries)
        else -> null
    }
}

private fun clock(seconds: Long) = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
private fun Recovery(onRecover: (String) -> Unit) {
    val password = rememberTextFieldState()
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { field.requestFocus() }
    val submit = { onRecover(password.text.toString()) }
    Column(
        Modifier.width(420.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        SoftText(stringResource(R.string.pin_recover_hint))
        TvTextField(
            state = password,
            label = stringResource(R.string.provider_password),
            modifier = Modifier.focusRequester(field),
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            onDone = submit,
        )
        MainAction(R.drawable.ic_check, stringResource(R.string.unlock), stringResource(R.string.unlock), submit)
    }
}
