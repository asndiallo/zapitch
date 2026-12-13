package app.zapitch.domain.model

import kotlin.jvm.JvmInline

/** What a profile or a source is called on all of a person's devices, where each device numbers its own. */
@JvmInline
public value class SharedId(
    public val value: String,
)
