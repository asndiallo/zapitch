package app.zapitch.tv.player.timeshift

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.TsExtractor

/**
 * Reads what a [TimeShiftRecorder] keeps with the same MPEG-TS reader, set up the same way, as a channel played
 * directly, so every language and subtitle is there. Only where to seek comes from the recorder, which knows where
 * each segment starts: a stream still being written can't be searched for times.
 */
@OptIn(UnstableApi::class, ExperimentalApi::class)
internal class KeptExtractors(
    private val recorder: TimeShiftRecorder,
    private val defaults: DefaultExtractorsFactory = DefaultExtractorsFactory(),
) : ExtractorsFactory {
    override fun createExtractors(): Array<Extractor> =
        defaults
            .createExtractors()
            .filterIsInstance<TsExtractor>()
            .map { Kept(it, recorder) }
            .toTypedArray()

    // Transcoding text tracks, which Media3 is removing, is left alone: it's on by default both here and where it's set.
    override fun setSubtitleParserFactory(subtitleParserFactory: SubtitleParser.Factory): ExtractorsFactory {
        defaults.setSubtitleParserFactory(subtitleParserFactory)
        return this
    }

    override fun experimentalSetCodecsToParseWithinGopSampleDependencies(codecFlags: Int): ExtractorsFactory {
        defaults.experimentalSetCodecsToParseWithinGopSampleDependencies(codecFlags)
        return this
    }

    override fun setParseHagcMetadata(parseHagcMetadata: Boolean): ExtractorsFactory {
        defaults.setParseHagcMetadata(parseHagcMetadata)
        return this
    }

    private class Kept(
        private val ts: Extractor,
        private val recorder: TimeShiftRecorder,
    ) : Extractor {
        override fun sniff(input: ExtractorInput): Boolean = ts.sniff(input)

        override fun init(output: ExtractorOutput) {
            ts.init(
                object : ExtractorOutput {
                    override fun track(
                        id: Int,
                        type: Int,
                    ): TrackOutput = output.track(id, type)

                    override fun endTracks() = output.endTracks()

                    // The reader can't seek in a stream with no end, so it would say so: the recorder's points stand.
                    override fun seekMap(seekMap: SeekMap) {}
                },
            )
            output.seekMap(Points(recorder))
        }

        override fun read(
            input: ExtractorInput,
            seekPosition: PositionHolder,
        ): Int = ts.read(input, seekPosition)

        override fun seek(
            position: Long,
            timeUs: Long,
        ) = ts.seek(position, timeUs)

        override fun release() = ts.release()

        override fun getUnderlyingImplementation(): Extractor = ts
    }

    /** Each segment's start, where a keyframe is. Live, so with no length. */
    private class Points(
        private val recorder: TimeShiftRecorder,
    ) : SeekMap {
        override fun isSeekable(): Boolean = true

        override fun getDurationUs(): Long = C.TIME_UNSET

        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            val (micros, offset) = recorder.seekPoint(timeUs) ?: return SeekMap.SeekPoints(SeekPoint.START)
            return SeekMap.SeekPoints(SeekPoint(micros, offset))
        }
    }
}
