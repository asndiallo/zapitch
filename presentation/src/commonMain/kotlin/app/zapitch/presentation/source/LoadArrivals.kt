package app.zapitch.presentation.source

import app.zapitch.domain.model.SourceId
import app.zapitch.domain.usecase.RefreshGuide
import app.zapitch.domain.usecase.RefreshSources
import app.zapitch.presentation.guide.GuideDownloads
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Loads what isn't here yet, at first and for as long as it runs: another device can bring a source, or give one a new
 * login or guide. For while nothing plays, since a large download could disturb a stream.
 */
public class LoadArrivals(
    private val sources: RefreshSources,
    private val guides: RefreshGuide,
    private val channelDownloads: ChannelDownloads,
    private val guideDownloads: GuideDownloads,
) {
    public suspend operator fun invoke(wanted: Set<SourceId>): Unit =
        coroutineScope {
            launch { sources.unloaded(wanted).collectLatest { channelDownloads.startWhenFree(it) } }
            // Again once its channels are here: a guide is only kept for those.
            combine(sources.unloaded(wanted), guides.toLoad()) { channels, guide -> channels to guide }
                .collectLatest { guideDownloads.startWhenFree(wanted) }
        }
}
