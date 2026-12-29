package app.zapitch.domain.port

import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.HomeScreenEntry
import app.zapitch.domain.model.ProfileId

/** The row of things to go on with on the device's home screen, outside the app. Holds only the app's own entries. */
public interface HomeScreenRow {
    public suspend fun entries(): List<HomeScreenEntry>

    /** In place of [replacing], when it's the same title further on. */
    public suspend fun put(
        profile: ProfileId,
        item: ContinueItem,
        replacing: HomeScreenEntry?,
    )

    public suspend fun remove(entry: HomeScreenEntry)
}
