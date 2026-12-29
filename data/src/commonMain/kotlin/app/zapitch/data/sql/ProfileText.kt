package app.zapitch.data.sql

import app.zapitch.domain.model.CopiedProfile

/** How a whole profile is written down. */
public interface ProfileText {
    public fun write(profile: CopiedProfile): String

    /** Null when it's damaged. */
    public fun read(text: String): CopiedProfile?
}
