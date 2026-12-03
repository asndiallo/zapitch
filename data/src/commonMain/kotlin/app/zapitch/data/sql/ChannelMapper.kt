package app.zapitch.data.sql

import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.StreamHeaders
import app.zapitch.domain.model.StreamSpec
import app.zapitch.domain.model.Variant

/**
 * Matches the columns of the channel table. A lambda rather than a function, so the position, which only orders
 * queries, can go unnamed.
 */
internal val channelOf:
    (
        Long,
        Long,
        String,
        String?,
        String?,
        Long,
        String,
        String?,
        String?,
        Long,
        String?,
        String,
        Long,
        String?,
    ) -> Channel =
    {
        sourceId,
        id,
        name,
        logoUrl,
        guideId,
        archiveDays,
        streamRef,
        userAgent,
        referrer,
        _,
        stem,
        quality,
        qualityRank,
        catchUp,
        ->
        Channel(
            key = ChannelKey(SourceId(sourceId), id),
            name = name,
            logoUrl = logoUrl,
            guideId = guideId,
            archiveDays = archiveDays.toInt(),
            stream = StreamSpec(streamRef, StreamHeaders(userAgent, referrer), catchUp),
            variant = stem?.let { Variant(it, quality, qualityRank.toInt()) },
        )
    }
