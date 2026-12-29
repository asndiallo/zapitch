package app.zapitch.tv.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.GuideDownload
import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.StreamFormat
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.label
import app.zapitch.tv.ui.shell.rememberFocus

@Composable
fun PlaybackPane(
    playback: PlaybackSettings,
    onBuffering: () -> Unit,
    onLivePause: () -> Unit,
    onFormat: () -> Unit,
    onGroupQualities: () -> Unit,
    onGuideDownload: () -> Unit,
    onAutoplayNext: () -> Unit,
    onPicture: () -> Unit,
    onMatchFrameRate: () -> Unit,
    onWhileBrowsing: () -> Unit,
    canMatchFrameRate: Boolean,
    onHomeScreenRow: () -> Unit,
    hasHomeScreenRow: Boolean,
) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        TvRow(
            stringResource(R.string.buffering),
            onBuffering,
            Modifier.rememberFocus("buffering"),
            detail = stringResource(playback.buffering.label),
        )
        TvRow(
            stringResource(R.string.live_pause),
            onLivePause,
            Modifier.rememberFocus("live-pause"),
            detail = stringResource(playback.livePause.label),
            supporting = stringResource(playback.livePause.detail),
        )
        TvRow(
            stringResource(R.string.while_browsing),
            onWhileBrowsing,
            Modifier.rememberFocus("while-browsing"),
            detail =
                playback.whileBrowsing.minutes.let {
                    if (it ==
                        0
                    ) {
                        stringResource(R.string.off)
                    } else {
                        stringResource(R.string.minutes, it)
                    }
                },
            supporting = stringResource(R.string.while_browsing_detail),
        )
        TvRow(
            stringResource(R.string.picture),
            onPicture,
            Modifier.rememberFocus("picture"),
            detail = stringResource(playback.picture.label),
        )
        if (canMatchFrameRate) {
            TvRow(
                stringResource(R.string.match_frame_rate),
                onMatchFrameRate,
                Modifier.rememberFocus("match-frame-rate"),
                detail = stringResource(if (playback.matchFrameRate) R.string.on else R.string.off),
            )
        }
        TvRow(
            stringResource(R.string.group_qualities),
            onGroupQualities,
            Modifier.rememberFocus("group-qualities"),
            detail = stringResource(if (playback.groupQualities) R.string.on else R.string.off),
        )
        TvRow(
            stringResource(R.string.stream_type),
            onFormat,
            Modifier.rememberFocus("format"),
            detail = stringResource(playback.format.label),
        )
        TvRow(
            stringResource(R.string.guide_download),
            onGuideDownload,
            Modifier.rememberFocus("guide-download"),
            detail = stringResource(playback.guideDownload.label),
        )
        TvRow(
            stringResource(R.string.autoplay_next),
            onAutoplayNext,
            Modifier.rememberFocus("autoplay-next"),
            detail = stringResource(if (playback.autoplayNext) R.string.on else R.string.off),
        )
        if (hasHomeScreenRow) {
            TvRow(
                stringResource(R.string.home_screen_row),
                onHomeScreenRow,
                Modifier.rememberFocus("home-screen-row"),
                detail = stringResource(if (playback.homeScreenRow) R.string.on else R.string.off),
                supporting = stringResource(R.string.home_screen_row_detail),
            )
        }
    }
}

private val Buffering.label: Int
    get() =
        when (this) {
            Buffering.Fast -> R.string.buffering_fast
            Buffering.Balanced -> R.string.buffering_balanced
            Buffering.Stable -> R.string.buffering_stable
        }

private val LivePause.label: Int
    get() =
        when (this) {
            LivePause.Always -> R.string.live_pause_always
            LivePause.WhenPaused -> R.string.live_pause_when_paused
            LivePause.Off -> R.string.off
        }

private val LivePause.detail: Int
    get() =
        when (this) {
            LivePause.Always -> R.string.live_pause_always_detail
            LivePause.WhenPaused -> R.string.live_pause_when_paused_detail
            LivePause.Off -> R.string.live_pause_off_detail
        }

private val GuideDownload.label: Int
    get() =
        when (this) {
            GuideDownload.Automatic -> R.string.automatic
            GuideDownload.WhenAsked -> R.string.when_asked
        }

private val StreamFormat.label: Int
    get() =
        when (this) {
            StreamFormat.MpegTs -> R.string.stream_mpeg_ts
            StreamFormat.Hls -> R.string.stream_hls
        }
