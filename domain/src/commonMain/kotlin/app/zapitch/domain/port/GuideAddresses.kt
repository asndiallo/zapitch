package app.zapitch.domain.port

import app.zapitch.domain.model.SourceId

/** Guides a source has besides its provider's, in the order they're preferred. */
public interface GuideAddresses {
    public suspend fun of(source: SourceId): List<String>

    public suspend fun save(
        source: SourceId,
        addresses: List<String>,
    )

    public suspend fun remove(source: SourceId)
}
