package app.zapitch.domain.usecase

import app.zapitch.domain.model.Station
import app.zapitch.domain.port.UserLibrary
import kotlinx.coroutines.flow.first

public class ToggleFavorite(
    private val library: UserLibrary,
) {
    /** A station is a favorite in whichever quality it was added, so removing it removes them all. */
    public suspend operator fun invoke(station: Station) {
        val favorites = library.favorites().first()
        val existing = station.variants.filter { it.key in favorites }
        if (existing.isEmpty()) {
            library.setFavorite(station.preferred.key, true)
        } else {
            existing.forEach { library.setFavorite(it.key, false) }
        }
    }
}
