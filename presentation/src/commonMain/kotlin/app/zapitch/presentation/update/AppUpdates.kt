package app.zapitch.presentation.update

import app.zapitch.domain.model.AppRelease
import app.zapitch.domain.model.UpdateException
import app.zapitch.domain.port.UpdateInstaller
import app.zapitch.domain.port.UpdatePreferences
import app.zapitch.domain.usecase.CheckForUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Belongs to the app, so a download goes on while the person moves between screens. */
public class AppUpdates(
    private val check: CheckForUpdate,
    private val installer: UpdateInstaller,
    private val preferences: UpdatePreferences,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(UpdateState(automatic = preferences.automatic.value))
    public val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var work: Job? = null

    init {
        preferences.automatic.onEach { on -> _state.update { it.copy(automatic = on) } }.launchIn(scope)
    }

    /** For when nothing is playing, like guide downloads. */
    public fun checkIfDue(): Unit =
        start {
            check.ifDue()?.let { release -> _state.update { it.copy(release = release, offered = true) } }
        }

    public fun checkNow(): Unit =
        start {
            _state.update { it.copy(step = UpdateStep.Checking) }
            val release = check.now()
            _state.update {
                it.copy(
                    release = release,
                    step =
                        if (release ==
                            null
                        ) {
                            UpdateStep.UpToDate
                        } else {
                            UpdateStep.Idle
                        },
                )
            }
        }

    public fun install() {
        val release = _state.value.release ?: return
        start { download(release) }
    }

    /** Puts the offer away, and stops a download, or the wait for the TV's confirmation. */
    public fun later() {
        val step = _state.value.step
        if (step is UpdateStep.Downloading || step == UpdateStep.Confirming) work?.cancel()
        _state.update { it.copy(offered = false, step = UpdateStep.Idle) }
    }

    public fun toggleAutomatic(): Unit = preferences.setAutomatic(!preferences.automatic.value)

    private suspend fun download(release: AppRelease) {
        _state.update { it.copy(step = UpdateStep.Downloading(0f)) }
        installer.install(release) { fraction ->
            _state.update { state ->
                state.copy(step = if (fraction >= 1f) UpdateStep.Confirming else UpdateStep.Downloading(fraction))
            }
        }
        // Zapitch is usually closed by now. If it isn't, the TV kept the current version.
        _state.update { it.copy(step = UpdateStep.Idle) }
    }

    /** One thing at a time: a second press while checking or downloading does nothing. */
    private fun start(block: suspend () -> Unit) {
        if (work?.isActive == true) return
        work =
            scope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: UpdateException) {
                    _state.update { it.copy(step = e.toStep()) }
                } catch (_: Exception) {
                    // An update is never worth closing the app over.
                    _state.update { it.copy(step = UpdateStep.Failed(UpdateProblem.Failed)) }
                }
            }
    }

    private fun UpdateException.toStep(): UpdateStep =
        when (this) {
            is UpdateException.Declined -> UpdateStep.Idle
            is UpdateException.Unreachable -> UpdateStep.Failed(UpdateProblem.Unreachable)
            is UpdateException.UnexpectedResponse -> UpdateStep.Failed(UpdateProblem.Unreachable)
            is UpdateException.Corrupt -> UpdateStep.Failed(UpdateProblem.Corrupt)
            is UpdateException.SignedByOther -> UpdateStep.Failed(UpdateProblem.SignedByOther)
            is UpdateException.NotNewer -> UpdateStep.Failed(UpdateProblem.NotNewer)
            is UpdateException.NotAllowed -> UpdateStep.Failed(UpdateProblem.NotAllowed)
            is UpdateException.Failed -> UpdateStep.Failed(UpdateProblem.Failed)
        }
}
