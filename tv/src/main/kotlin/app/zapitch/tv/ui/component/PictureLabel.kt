package app.zapitch.tv.ui.component

import app.zapitch.domain.model.PictureFit
import app.zapitch.tv.R

/** The same words in Settings and in the players. */
internal val PictureFit.label: Int
    get() =
        when (this) {
            PictureFit.Whole -> R.string.picture_whole
            PictureFit.Fill -> R.string.picture_fill
            PictureFit.Stretch -> R.string.picture_stretch
            PictureFit.SixteenNine -> R.string.picture_sixteen_nine
            PictureFit.FourThree -> R.string.picture_four_three
        }
