package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.domain.model.ProfileId
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.pairing.PairingState
import app.zapitch.presentation.pairing.PairingViewModel
import app.zapitch.presentation.signin.SignInField
import app.zapitch.presentation.signin.SignInMethod
import app.zapitch.presentation.signin.SignInViewModel
import app.zapitch.tv.R
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.ui.signin.SignInScreen

/** Signing in by remote or by phone, for the first source and for later ones. */
@Composable
fun SignInRoute(
    container: AppContainer,
    profile: ProfileId?,
    onDone: () -> Unit = {},
    /** When someone tries to sign in, here or from a phone. */
    onSubmit: () -> Unit = {},
    onBringBack: () -> Unit = {},
    /** Null when there are profiles already, as [onPair] is: Settings offers both then. */
    onRestore: (() -> Unit)? = null,
    onPair: (() -> Unit)? = null,
) {
    val firstProfileName = stringResource(R.string.first_profile_name)
    val signIn = viewModel(key = "sign-in") { SignInViewModel(container.core.addSource, profile, firstProfileName) }
    val pairing = viewModel(key = "pairing") { PairingViewModel(container.pairingHost) }
    val operation by signIn.operation.collectAsStateWithLifecycle()
    val pairingState by pairing.state.collectAsStateWithLifecycle()
    val submit = { method: SignInMethod, values: Map<SignInField, String> ->
        onSubmit()
        signIn.submit(method, values)
    }
    val startPairing = { pairing.start { submit(it.method, it.values) } }

    // Listening only while this screen is visible.
    LifecycleStartEffect(Unit) {
        startPairing()
        onStopOrDispose { pairing.stop() }
    }
    LaunchedEffect(operation) {
        if (operation == Operation.Done) onDone()
        // Details sent from a phone can be wrong too, so offer another try.
        if (operation is Operation.Failed && pairingState == PairingState.Received) startPairing()
    }
    // Without a profile, this is where someone lands who removed the last one.
    val removed = container.removedProfiles().takeIf { profile == null }
    val last =
        removed
            ?.choices
            ?.collectAsStateWithLifecycle()
            ?.value
            ?.firstOrNull()
    SignInScreen(
        operation,
        pairingState,
        submit,
        startPairing,
        onRestore,
        onPair,
        removed = last?.name,
        onBringBack = {
            onBringBack()
            last?.let { removed.bringBack(it.id) }
        },
    )
}
