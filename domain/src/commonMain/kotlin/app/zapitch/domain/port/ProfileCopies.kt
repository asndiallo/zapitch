package app.zapitch.domain.port

import app.zapitch.domain.model.CopiedProfile

/** Every profile with all it chose, at once. */
public interface ProfileCopies {
    public suspend fun read(): List<CopiedProfile>

    /** Erases the profiles there are and puts [profiles] in their place, all or nothing. */
    public suspend fun replaceWith(profiles: List<CopiedProfile>)
}
