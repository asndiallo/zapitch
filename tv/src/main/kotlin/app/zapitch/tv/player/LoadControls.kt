package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import app.zapitch.domain.playback.BufferPlan

/**
 * How every player buffers: [streaming] from the provider, [local] from the TV's storage, and never more memory than
 * [BufferPlan.MAX_BYTES]. Media3 tells them apart by the address, which for what the TV keeps is a file.
 */
@OptIn(UnstableApi::class)
internal fun loadControl(
    streaming: BufferPlan,
    local: BufferPlan = streaming,
): LoadControl =
    DefaultLoadControl
        .Builder()
        .setBufferDurationsMsForStreaming(streaming.minMs, streaming.maxMs, streaming.startMs, streaming.resumeMs)
        .setBufferDurationsMsForLocalPlayback(local.minMs, local.maxMs, local.startMs, local.resumeMs)
        .setTargetBufferBytes(BufferPlan.MAX_BYTES)
        .setPrioritizeTimeOverSizeThresholdsForStreaming(false)
        .setPrioritizeTimeOverSizeThresholdsForLocalPlayback(false)
        .build()
