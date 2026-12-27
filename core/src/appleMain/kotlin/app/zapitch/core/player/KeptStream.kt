@file:OptIn(ExperimentalForeignApi::class)

package app.zapitch.core.player

import app.zapitch.domain.timeshift.RecordingRules
import app.zapitch.domain.timeshift.Segment
import app.zapitch.domain.timeshift.SegmentSink
import app.zapitch.domain.timeshift.TimeShiftWindow
import app.zapitch.domain.timeshift.TsSegmenter
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.plus
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.Foundation.NSCondition
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSFileSystemSize
import platform.Foundation.NSNumber
import platform.posix.O_CREAT
import platform.posix.O_RDONLY
import platform.posix.O_TRUNC
import platform.posix.O_WRONLY
import platform.posix.close
import platform.posix.memcpy
import platform.posix.open
import platform.posix.pread
import platform.posix.unlink
import platform.posix.write

/** What [KeptStream.write] made of what it was given. */
public enum class Keeping {
    /** Nothing can be played yet. */
    Waiting,

    /** There's something to play. */
    Ready,

    /** It isn't an MPEG-TS, or the disk is full: it's to be played directly instead. */
    NotRecordable,
}

/**
 * A live channel as it's kept in [folder], in segments read as one stream: the Mac's side of what `TimeShiftRecorder`
 * is on Android. Whoever holds the connection writes to it from one thread; [KeptReader]s read on others, waiting at
 * its end for what's next as a connection to the provider would.
 */
public class KeptStream(
    private val folder: String,
) {
    /** Guards the window and what's written, and wakes readers waiting for more. */
    private val state = NSCondition()
    private val window = TimeShiftWindow(RecordingRules.MAX_MILLIS)
    private var written = 0L
    private var newest = 0L
    private var finished = false
    private var closed = false

    private val files = Files()
    private val segmenter = TsSegmenter(files, RecordingRules.TARGET_MILLIS)
    private val incoming = ByteArray(BUFFER)
    private var sniffed = 0
    private var recognised = false

    /** Makes the folder. False when there's no room to keep anything worth pausing with. */
    public fun prepare(): Boolean {
        val made =
            NSFileManager.defaultManager.createDirectoryAtPath(
                folder,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
        return made && space() >= RecordingRules.MIN_BYTES
    }

    /** Keeps the next [length] bytes of the stream, at [bytes]. */
    public fun write(
        bytes: COpaquePointer,
        length: Int,
    ): Keeping {
        var done = 0
        while (done < length) {
            val count = minOf(length - done, incoming.size - sniffed)
            incoming.usePinned {
                memcpy(it.addressOf(sniffed), bytes.reinterpret<ByteVar>() + done, count.convert())
            }
            done += count
            val filled = sniffed + count
            if (!recognised) {
                sniffed = filled
                if (filled < RecordingRules.SNIFF_BYTES) continue
                if (!RecordingRules.isMpegTs(incoming, filled)) return Keeping.NotRecordable
                recognised = true
                sniffed = 0
            }
            segmenter.write(incoming, 0, filled)
            files.flush()
        }
        if (files.failed) return Keeping.NotRecordable
        return locked {
            newest = segmenter.newestMicros
            if (written > 0) Keeping.Ready else Keeping.Waiting
        }
    }

    /** The stream has stopped: readers get what's left, and then its end. True if it was ever one it can keep. */
    public fun finish(): Boolean {
        segmenter.finish()
        files.flush()
        locked {
            finished = true
            state.broadcast()
        }
        return recognised
    }

    /** Frees every reader. Nothing can be read afterwards. */
    public fun close(): Unit =
        locked {
            closed = true
            state.broadcast()
        }

    /** Deletes everything it kept, once nothing writes to it. */
    public fun delete() {
        files.close()
        NSFileManager.defaultManager.removeItemAtPath(folder, error = null)
    }

    /** Where the newest frame is, from the stream's start: what's live. */
    public val newestMillis: Long get() = locked { newest } / MICROS

    /** Where the oldest that's still kept starts, or null before anything is. */
    public val oldestMillis: Long? get() = locked { window.oldest() }?.let { it.startMicros / MICROS }

    /**
     * Reads from the last segment that starts at or before [millis], or before what's live when that's null or later.
     * Null before anything is kept.
     */
    public fun reader(millis: Long?): KeptReader? {
        val segment =
            locked {
                // A player needs a moment's worth to start with, or it waits for the provider to send it.
                val live = maxOf(newest - LIVE_MICROS, 0)
                window.seekPoint(minOf(millis?.times(MICROS) ?: live, live))
            } ?: return null
        return Reader(segment)
    }

    private inline fun <T> locked(action: () -> T): T {
        state.lock()
        try {
            return action()
        } finally {
            state.unlock()
        }
    }

    private fun path(sequence: Long) = "$folder/$sequence.ts"

    /** Free space it may use, as [RecordingRules.usableBytes] says. */
    private fun space(): Long {
        val disk = NSFileManager.defaultManager.attributesOfFileSystemForPath(folder, error = null) ?: return 0
        val free = (disk[NSFileSystemFreeSize] as? NSNumber)?.longLongValue ?: return 0
        val total = (disk[NSFileSystemSize] as? NSNumber)?.longLongValue ?: return 0
        return RecordingRules.usableBytes(free, total, locked { window.bytes })
    }

    /** Writes each segment to its own file, so the oldest can go as a whole. */
    private inner class Files : SegmentSink {
        private val buffer = ByteArray(BUFFER)
        private var filled = 0
        private var file = NO_FILE
        private var sequence = 0L
        private var bytes = 0L

        /** Where the stream is up to, written or still in [buffer]. */
        private var offset = 0L

        /** A write failed, as when the disk is full. */
        var failed = false
            private set

        override fun start(startMicros: Long) {
            bytes = 0
            file = open(path(sequence), O_WRONLY or O_CREAT or O_TRUNC, OWNER_ONLY)
            if (file < 0) failed = true
            locked { window.open(sequence, startMicros, offset) }
        }

        override fun write(
            bytes: ByteArray,
            offset: Int,
            length: Int,
        ) {
            if (filled + length > buffer.size) put()
            bytes.copyInto(buffer, filled, offset, offset + length)
            filled += length
            this.bytes += length
            this.offset += length
        }

        override fun end(durationMillis: Long) {
            put()
            close()
            val space = space()
            val gone = locked { window.close(durationMillis, bytes, space) }
            sequence++
            // One that's being read stays readable until its reader is done with it.
            for (segment in gone) unlink(path(segment.sequence))
        }

        /** Puts what's in [buffer] on disk, where readers can have it. */
        fun flush() {
            put()
            if (failed) return
            locked {
                written = offset
                state.broadcast()
            }
        }

        fun close() {
            if (file >= 0) close(file)
            file = NO_FILE
        }

        private fun put() {
            var done = 0
            buffer.usePinned {
                while (done < filled && !failed) {
                    val count = write(file, it.addressOf(done), (filled - done).convert())
                    if (count <= 0) failed = true else done += count.toInt()
                }
            }
            filled = 0
        }
    }

    private inner class Reader(
        start: Segment,
    ) : KeptReader {
        override val startMillis = start.startMicros / MICROS
        private var position = start.offset
        private var file = NO_FILE
        private var sequence = -1L
        private var cancelled = false

        override fun read(
            target: COpaquePointer,
            count: Int,
        ): Int {
            val at: Long
            val available: Long
            state.lock()
            try {
                while (written <= position) {
                    if (closed || cancelled) return KeptReader.STOPPED
                    if (finished) return 0
                    state.wait()
                }
                if (closed || cancelled) return KeptReader.STOPPED
                // What's no longer kept is read from the oldest that is.
                val segment = window.segmentAt(position) ?: window.oldest() ?: return KeptReader.STOPPED
                position = maxOf(position, segment.offset)
                // Opened before the lock is let go of, or it could be deleted meanwhile.
                if (sequence != segment.sequence) {
                    closeFile()
                    file = open(path(segment.sequence), O_RDONLY)
                    if (file < 0) return KeptReader.STOPPED
                    sequence = segment.sequence
                }
                val end = if (segment.bytes > 0) segment.offset + segment.bytes else written
                at = position - segment.offset
                available = minOf(end, written) - position
            } finally {
                state.unlock()
            }
            val read = pread(file, target, minOf(count.toLong(), available).convert(), at)
            if (read <= 0) return KeptReader.STOPPED
            position += read
            return read.toInt()
        }

        override fun cancel(): Unit =
            locked {
                cancelled = true
                state.broadcast()
            }

        override fun close() = closeFile()

        private fun closeFile() {
            if (file >= 0) close(file)
            file = NO_FILE
        }
    }

    public companion object {
        private const val BUFFER = 64 * 1024
        private const val MICROS = 1_000L
        private const val LIVE_MICROS = 2_000_000L
        private const val NO_FILE = -1
        private const val OWNER_ONLY = 0x180
    }
}

/** Reads a [KeptStream] from one place on. Used from one thread, but for [cancel]. */
public interface KeptReader {
    /** Where it starts, from the start of the stream. */
    public val startMillis: Long

    /** At most [count] bytes into [target]: 0 once the stream has ended, [STOPPED] when no more can be had. */
    public fun read(
        target: COpaquePointer,
        count: Int,
    ): Int

    /** Frees whoever waits in [read]. */
    public fun cancel()

    /** Once nothing reads any more. */
    public fun close()

    public companion object {
        public const val STOPPED: Int = -1
    }
}
