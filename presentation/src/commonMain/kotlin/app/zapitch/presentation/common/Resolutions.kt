package app.zapitch.presentation.common

import app.zapitch.domain.model.Station

/**
 * The station's resolutions for its row, best first: empty when there's nothing to choose, and "" for one the provider
 * doesn't state.
 */
public fun Station.resolutions(): List<String> =
    if (variants.size < 2) {
        emptyList()
    } else {
        variants
            .map {
                it.variant
                    ?.label
                    .orEmpty()
                    .substringBefore(' ')
            }.distinct()
    }
