package app.zapitch.domain.port

import app.zapitch.domain.model.AppRelease

public interface UpdateInstaller {
    /**
     * Downloads [release], checks it, and asks the TV to install it, which the person confirms there. Reports the share
     * downloaded, from 0 to 1. Throws an [app.zapitch.domain.model.UpdateException] when it can't.
     */
    public suspend fun install(
        release: AppRelease,
        progress: (Float) -> Unit,
    )
}
