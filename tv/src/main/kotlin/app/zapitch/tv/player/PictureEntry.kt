package app.zapitch.tv.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.label

/** One row in More: each press shows the next way behind the panel, so it's chosen by looking. */
@Composable
internal fun pictureEntry(video: VideoOptions): MoreEntry.Action =
    MoreEntry.Action(
        R.drawable.ic_aspect_ratio,
        stringResource(R.string.picture),
        video.onNextPicture,
        value = stringResource(video.picture.label),
    )
