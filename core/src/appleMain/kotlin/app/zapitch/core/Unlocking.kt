package app.zapitch.core

import app.zapitch.domain.model.Profile
import app.zapitch.presentation.lock.PinPrompt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel

/** One question for a PIN, held for Swift for as long as it's on screen: [close] it when it goes away. */
public class Unlocking internal constructor(
    public val profile: Profile,
    private val scope: CoroutineScope,
    prompt: (CoroutineScope) -> PinPrompt,
) {
    public val prompt: PinPrompt = prompt(scope)

    public fun close(): Unit = scope.cancel()
}
