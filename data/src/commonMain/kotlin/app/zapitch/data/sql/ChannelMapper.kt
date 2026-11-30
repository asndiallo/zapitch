package app.zapitch.data.sql

import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.StreamHeaders
import app.zapitch.domain.model.StreamSpec
import app.zapitch.domain.model.Variant

/** Matches the columns of the channel table. */
internal fun channelOf(
    sourceId: Long,
    id: Long,
    name: String,
    logoUrl: String?,
    guideId: String?,
    archiveDays: Long,
    streamRef: String,
    userAgent: String?,
    referrer: String?,
    @Suppress("UNUSED_PARAMETER") position: Long,
    stem: String?,
    quality: String,
    qualityRank: Long,
) = Channel(
    key = ChannelKey(SourceId(sourceId), id),
    name = name,
    logoUrl = logoUrl,
    guideId = guideId,
    archiveDays = archiveDays.toInt(),
    stream = StreamSpec(streamRef, StreamHeaders(userAgent, referrer)),
    variant = stem?.let { Variant(it, quality, qualityRank.toInt()) },
)
