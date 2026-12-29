package app.zapitch.domain.port

import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey

public data class SavedTitleDetails(
    val details: TitleDetails,
    val atEpochMillis: Long,
)

/** What providers said about titles, kept on the device so a page opened before shows at once. */
public interface TitleDetailsStore {
    public suspend fun saved(key: TitleKey): SavedTitleDetails?

    /** May let go of those saved longest ago, to stay within a size. */
    public suspend fun save(
        key: TitleKey,
        details: TitleDetails,
        atEpochMillis: Long,
    )
}
