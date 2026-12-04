package app.zapitch.tv

import android.app.Application
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.platform.imageLoader
import app.zapitch.tv.player.timeshift.TimeShiftRecorder
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader

class ZapitchApp :
    Application(),
    SingletonImageLoader.Factory {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // Before any player starts, so nothing of this run is mistaken for what a crash left.
        TimeShiftRecorder.clearLeftovers(cacheDir)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoader(context)
}
