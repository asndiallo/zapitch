package app.zapitch.tv.player

import app.zapitch.domain.model.PictureFit

/** The TV's settings for how video is shown, which every player follows. */
data class VideoOptions(
    val picture: PictureFit = PictureFit.Whole,
    val matchFrameRate: Boolean = false,
    /** Moves to the next way to show the picture, and keeps it for everything played after. */
    val onNextPicture: () -> Unit = {},
)
