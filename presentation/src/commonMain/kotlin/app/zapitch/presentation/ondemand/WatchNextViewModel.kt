package app.zapitch.presentation.ondemand

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.domain.usecase.SuggestTitles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What to go on with once a movie, or a show's last episode, is over. */
public class WatchNextViewModel(
    ended: TitleKey,
    reader: TitleReader,
    getDetails: GetTitleDetails,
    suggest: SuggestTitles,
) : ViewModel() {
    private val _titles = MutableStateFlow<List<Title>?>(null)

    /** Null while they're looked up, and empty when there's nothing to suggest. */
    public val titles: StateFlow<List<Title>?> = _titles.asStateFlow()

    private val looks = TitleLooks(reader, getDetails, viewModelScope)
    public val look: StateFlow<TitleLook?> = looks.look

    init {
        viewModelScope.launch { _titles.value = suggest.after(ended) }
    }

    /** [key] is null for what isn't a title. */
    public fun look(key: TitleKey?): Unit = looks.look(key)
}
