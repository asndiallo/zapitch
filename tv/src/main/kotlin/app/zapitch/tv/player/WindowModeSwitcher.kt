package app.zapitch.tv.player

import android.view.Display
import android.view.Window
import androidx.core.content.ContextCompat
import app.zapitch.domain.playback.DisplayMode
import app.zapitch.domain.playback.DisplayModeChoice

/** Asks for a display mode through the window, which works from Android 6, unlike the newer frame rate hints. */
class WindowModeSwitcher(
    private val window: Window,
) : DisplayModeSwitcher {
    private var switched = false

    override fun switchFor(frameRate: Float) {
        val display = ContextCompat.getDisplayOrDefault(window.context)
        val modes = display.supportedModes.map { it.toDisplayMode() }
        val choice = DisplayModeChoice.forFrameRate(modes, display.mode.toDisplayMode(), frameRate) ?: return
        prefer(choice.id)
        switched = true
    }

    override fun restore() {
        if (!switched) return
        prefer(SYSTEM_CHOICE)
        switched = false
    }

    private fun prefer(modeId: Int) {
        window.attributes = window.attributes.apply { preferredDisplayModeId = modeId }
    }

    private fun Display.Mode.toDisplayMode() = DisplayMode(modeId, physicalWidth, physicalHeight, refreshRate)

    private companion object {
        const val SYSTEM_CHOICE = 0
    }
}
