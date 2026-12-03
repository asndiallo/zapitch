package app.zapitch.tv.player

/** Changes the TV's refresh rate for a frame rate, and gives the choice back to the system. */
interface DisplayModeSwitcher {
    fun switchFor(frameRate: Float)

    fun restore()
}
