package app.zapitch.domain.usecase

import app.zapitch.domain.model.ProviderException

/**
 * Loads with [first], and again for as long as another device has changed that meanwhile: what was loaded, or failed
 * to, says nothing about what [now] gives. That's null once the source is gone.
 */
internal suspend fun <T : Any> whileItChanges(
    first: T,
    now: suspend () -> T?,
    load: suspend (T) -> Unit,
) {
    var used = first
    while (true) {
        val failure =
            try {
                load(used)
                null
            } catch (e: ProviderException) {
                e
            }
        val latest = now()
        if (latest == null || latest == used) {
            failure?.let { throw it }
            return
        }
        used = latest
    }
}
