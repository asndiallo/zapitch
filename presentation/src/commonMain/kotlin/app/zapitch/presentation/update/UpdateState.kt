package app.zapitch.presentation.update

import app.zapitch.domain.model.AppRelease

public data class UpdateState(
    val automatic: Boolean = true,
    /** A newer release, once one is known. */
    val release: AppRelease? = null,
    /** Whether Home offers it. "Later" puts it away until the next check. */
    val offered: Boolean = false,
    val step: UpdateStep = UpdateStep.Idle,
)

public sealed interface UpdateStep {
    public data object Idle : UpdateStep

    public data object Checking : UpdateStep

    public data object UpToDate : UpdateStep

    public data class Downloading(
        val fraction: Float,
    ) : UpdateStep

    /** The TV asks the person to confirm. Zapitch closes as the update installs. */
    public data object Confirming : UpdateStep

    public data class Failed(
        val problem: UpdateProblem,
    ) : UpdateStep
}

/** Wording belongs to each platform. */
public enum class UpdateProblem { Unreachable, Corrupt, SignedByOther, NotNewer, NotAllowed, Failed }
