package app.zapitch.presentation.ondemand

import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.usecase.GetTitleDetails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

/** More about the title in focus, for the top of the screen. */
public data class TitleLook(
    val key: TitleKey,
    val title: Title? = null,
    val details: TitleDetails? = null,
    val pictureUrl: String? = null,
)

/** The title someone stopped on. Its picture comes first when it's known, and what only the provider says after. */
internal class TitleLooks(
    private val titles: TitleReader,
    private val getDetails: GetTitleDetails,
    scope: CoroutineScope,
) {
    private data class Looking(
        val key: TitleKey,
        val pictureUrl: String?,
    )

    private val looking = MutableStateFlow<Looking?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val look: StateFlow<TitleLook?> =
        looking
            .transformLatest { wanted ->
                if (wanted == null) return@transformLatest emit(null)
                // Moving along a row passes many titles, and each one's details are a request to the provider.
                delay(SETTLE_MILLIS)
                val known = TitleLook(wanted.key, titles.find(wanted.key), pictureUrl = wanted.pictureUrl)
                emit(known)
                try {
                    val details = getDetails(wanted.key)
                    emit(known.copy(details = details, pictureUrl = details.backdropUrl ?: wanted.pictureUrl))
                } catch (_: ProviderException) {
                    // The rows say enough without it, and opening the title says what's wrong.
                }
            }.stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

    /** [key] is null for what isn't a title. [pictureUrl] is its wide picture, if a row has it. */
    fun look(
        key: TitleKey?,
        pictureUrl: String? = null,
    ) {
        looking.value = key?.let { Looking(it, pictureUrl) }
    }

    private companion object {
        const val KEEP_MILLIS = 5_000L
        const val SETTLE_MILLIS = 400L
    }
}
