package app.zapitch.tv.player

import android.content.Context
import androidx.core.content.ContextCompat
import kotlin.math.abs

/**
 * Whether the screen can change refresh rate at its current size. Boxes over HDMI offer what the TV takes; many TVs
 * with Google TV built in offer one rate and pace video themselves, so matching would do nothing there.
 */
internal fun Context.offersOtherRefreshRates(): Boolean {
    val display = ContextCompat.getDisplayOrDefault(this)
    val current = display.mode
    return display.supportedModes.any {
        it.physicalWidth == current.physicalWidth &&
            it.physicalHeight == current.physicalHeight &&
            abs(it.refreshRate - current.refreshRate) > SAME_RATE_HZ
    }
}

private const val SAME_RATE_HZ = 0.01f
