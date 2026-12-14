package app.zapitch.presentation.sync

/** Answers the devices this one is paired with, on the same network. */
public interface SyncHost {
    /** Until cancelled. Without a paired device or a network, it waits for one, and nothing listens. */
    public suspend fun serve()
}
