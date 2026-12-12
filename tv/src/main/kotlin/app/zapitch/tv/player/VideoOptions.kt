package app.zapitch.tv.player

import app.zapitch.domain.model.PictureFit

/** The ways a TV offers. 16:9 isn't one: it's the shape of the screen, so it would look like [PictureFit.Stretch]. */
internal val tvPictures = PictureFit.entries - PictureFit.SixteenNine

/** The TV's settings for how video is shown, which every player follows. */
data class VideoOptions(
    val picture: PictureFit = PictureFit.Whole,
    val matchFrameRate: Boolean = false,
    /** Moves to the next way to show the picture, and keeps it for everything played after. */
    val onNextPicture: () -> Unit = {},
)
