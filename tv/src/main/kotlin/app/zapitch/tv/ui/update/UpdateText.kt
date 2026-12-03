package app.zapitch.tv.ui.update

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.presentation.update.UpdateProblem
import app.zapitch.presentation.update.UpdateStep
import app.zapitch.tv.R
import kotlin.math.roundToInt

/** What's happening, in words, or null when nothing is. */
@Composable
internal fun UpdateStep.text(): String? =
    when (this) {
        UpdateStep.Idle -> null
        UpdateStep.Checking -> stringResource(R.string.update_checking)
        UpdateStep.UpToDate -> stringResource(R.string.update_up_to_date)
        is UpdateStep.Downloading -> stringResource(R.string.update_downloading, (fraction * 100).roundToInt())
        UpdateStep.Confirming -> stringResource(R.string.update_confirming)
        is UpdateStep.Failed -> stringResource(problem.message)
    }

private val UpdateProblem.message: Int
    get() =
        when (this) {
            UpdateProblem.Unreachable -> R.string.update_unreachable
            UpdateProblem.Corrupt -> R.string.update_corrupt
            UpdateProblem.SignedByOther -> R.string.update_signed_by_other
            UpdateProblem.NotNewer -> R.string.update_not_newer
            UpdateProblem.NotAllowed -> R.string.update_not_allowed
            UpdateProblem.Failed -> R.string.update_failed
        }
