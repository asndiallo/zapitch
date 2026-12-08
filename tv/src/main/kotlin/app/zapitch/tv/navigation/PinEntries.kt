package app.zapitch.tv.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.domain.model.Profile
import app.zapitch.presentation.lock.PinPrompt
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.ui.lock.PinScreen

/**
 * Asks for [profile]'s PIN. Back goes from the password back to the PIN, then cancels when there's [onCancel].
 *
 * [overScreen], it's a window of its own, like a card: focus beneath stays where it was and has it again after.
 */
@Composable
internal fun PinEntry(
    container: AppContainer,
    profile: Profile,
    onUnlocked: () -> Unit,
    onCancel: (() -> Unit)?,
    overScreen: Boolean,
) {
    val scope = rememberCoroutineScope()
    // A new prompt for each question, so none is still unlocked from the last one.
    val prompt =
        remember(profile.id) {
            PinPrompt(profile, container.core.checkPin, container.core.recoverPin, container.core.clock, scope)
        }
    val state by prompt.state.collectAsStateWithLifecycle()
    val unlocked by rememberUpdatedState(onUnlocked)
    LaunchedEffect(state.unlocked) { if (state.unlocked) unlocked() }
    val back: (() -> Unit)? = if (state.recovering) prompt::cancelRecovery else onCancel
    val screen =
        @Composable {
            PinScreen(profile, state, prompt::digit, prompt::delete, prompt::startRecovery, prompt::recover)
        }
    if (overScreen) {
        Popup(onDismissRequest = { back?.invoke() }, properties = PopupProperties(focusable = true)) { screen() }
    } else {
        BackHandler(enabled = back != null) { back?.invoke() }
        screen()
    }
}
