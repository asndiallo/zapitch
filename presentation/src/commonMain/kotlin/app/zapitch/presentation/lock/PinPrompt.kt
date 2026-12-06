package app.zapitch.presentation.lock

import app.zapitch.domain.model.PinCheck
import app.zapitch.domain.model.Profile
import app.zapitch.domain.port.Clock
import app.zapitch.domain.usecase.CheckPin
import app.zapitch.domain.usecase.PinRules
import app.zapitch.domain.usecase.RecoverPin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * Asks for [profile]'s PIN, checking it as soon as the last digit is typed.
 *
 * Not a view model: it lives exactly as long as the prompt on screen, in its [scope]. One kept for later could still
 * say it's unlocked when the prompt is shown again.
 */
public class PinPrompt(
    private val profile: Profile,
    private val checkPin: CheckPin,
    private val recoverPin: RecoverPin,
    private val clock: Clock,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(PinUiState())
    public val state: StateFlow<PinUiState> = _state.asStateFlow()

    private var digits = ""
    private var busy = false
    private var countdown: Job? = null

    init {
        scope.launch {
            _state.update { it.copy(canRecover = recoverPin.isPossible(profile)) }
            checkPin.blockedUntil(profile.id)?.let(::waitUntil)
        }
    }

    public fun digit(digit: Int) {
        if (busy || _state.value.waitSeconds != null || _state.value.unlocked) return
        digits = (digits + digit).take(PinRules.LENGTH)
        _state.update { it.copy(typed = digits.length) }
        if (digits.length == PinRules.LENGTH) check()
    }

    public fun delete() {
        if (busy) return
        digits = digits.dropLast(1)
        _state.update { it.copy(typed = digits.length) }
    }

    public fun startRecovery(): Unit = _state.update { it.copy(recovering = it.canRecover, wrongPassword = false) }

    public fun cancelRecovery(): Unit = _state.update { it.copy(recovering = false, wrongPassword = false) }

    public fun recover(password: String) {
        if (busy || password.isEmpty()) return
        busy = true
        scope.launch {
            val matches = recoverPin(profile, password)
            busy = false
            if (matches) countdown?.cancel()
            _state.update {
                if (matches) PinUiState(unlocked = true) else it.copy(wrongPassword = true)
            }
        }
    }

    private fun check() {
        val typed = digits
        digits = ""
        busy = true
        scope.launch {
            val result = checkPin(profile.id, typed)
            busy = false
            when (result) {
                PinCheck.Correct -> _state.update { PinUiState(unlocked = true) }
                is PinCheck.Wrong -> _state.update { it.copy(typed = 0, triesLeft = result.triesLeft) }
                is PinCheck.Blocked -> waitUntil(result.untilMillis)
            }
        }
    }

    private fun waitUntil(untilMillis: Long) {
        countdown?.cancel()
        countdown =
            scope.launch {
                while (true) {
                    val left = untilMillis - clock.epochMillis()
                    if (left <= 0) break
                    _state.update { it.copy(typed = 0, triesLeft = null, waitSeconds = (left + 999) / 1000) }
                    delay(minOf(left, SECOND).milliseconds)
                }
                _state.update { it.copy(waitSeconds = null) }
            }
    }

    private companion object {
        const val SECOND = 1_000L
    }
}
