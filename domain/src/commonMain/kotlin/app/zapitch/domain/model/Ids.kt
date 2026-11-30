package app.zapitch.domain.model

import kotlin.jvm.JvmInline

@JvmInline
public value class SourceId(
    public val value: Long,
)

@JvmInline
public value class ProfileId(
    public val value: Long,
)

/** Providers number their own channels, so an id is only unique within its source. */
public data class ChannelKey(
    val source: SourceId,
    val id: Long,
)

public data class CategoryKey(
    val source: SourceId,
    val id: String,
)
