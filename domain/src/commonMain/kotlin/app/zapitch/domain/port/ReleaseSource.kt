package app.zapitch.domain.port

import app.zapitch.domain.model.AppRelease

public interface ReleaseSource {
    /** The newest published release, or null when there's none that this app can install. */
    public suspend fun latest(): AppRelease?
}
