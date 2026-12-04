package app.zapitch.tv.player.timeshift

import android.os.Handler
import android.os.Looper
import android.os.StatFs
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.timeshift.Segment
import app.zapitch.domain.timeshift.SegmentSink
import app.zapitch.domain.timeshift.TimeShiftWindow
import app.zapitch.domain.timeshift.TsSegmenter
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Holds the provider connection for a live channel and keeps what arrives in [directory], as segments a player reads
 * through [TimeShiftDataSource]. Up to [MAX_MILLIS] are kept, less when the TV is short of space.
 *
 * It reads on a thread of its own and tells [listener] on the main thread what happened. A player asking for what
 * isn't written yet waits for it. [close] ends the connection and deletes everything it kept. Its connection opens only
 * once the last recorder's has closed, whichever player started it, so there's never more than one.
 */
@OptIn(UnstableApi::class)
internal class TimeShiftRecorder(
    private val directory: File,
    private val source: DataSource,
    private val spec: DataSpec,
    private val listener: Listener,
) {
    interface Listener {
        /** Something is kept to play. */
        fun onReady()

        /** The stream isn't an MPEG-TS, or there's no room for it, so it's to be played directly instead. */
        fun onNotRecordable()

        fun onFailed(failure: PlaybackFailure)
    }

    /**
     * Bytes of the stream that can be read now: [length] of them from byte [offset] of the stream, which is [position]
     * in segment [sequence]'s file.
     */
    class Span(
        val offset: Long,
        val sequence: Long,
        val position: Long,
        val length: Long,
    )

    private val main = Handler(Looper.getMainLooper())

    /** Guards the window and what's written, and wakes readers waiting for more. */
    private val lock = ReentrantLock()
    private val more = lock.newCondition()
    private val window = TimeShiftWindow(MAX_MILLIS)
    private val retired = ArrayDeque<Segment>()

    /** How much of the stream is on disk, counted from its start: readers can have all of it. */
    private var written = 0L
    private var finished = false

    @Volatile private var closed = false

    /** Where the newest frame is, from the start of the stream as a player times it: what's live. */
    @Volatile var newestMicros: Long = 0
        private set

    private val thread = Thread(::run, "timeshift").apply { isDaemon = true }
    private var previous: TimeShiftRecorder? = null

    /** On the main thread, like every recorder's, so each knows the one before. */
    fun start() {
        previous = latest
        latest = this
        thread.start()
    }

    /** Ends the connection and deletes the segments, without waiting. */
    fun close() {
        if (closed) return
        closed = true
        // Unblocks a read in progress. The thread deletes the files once it's out.
        runCatching { source.close() }
        lock.withLock { more.signalAll() }
    }

    /** Where to read from to play from [micros]: a segment's start time and its byte in the stream. */
    fun seekPoint(micros: Long): Pair<Long, Long>? =
        lock.withLock {
            window.seekPoint(micros)?.let {
                it.startMicros to
                    it.offset
            }
        }

    /** Where what's live starts: the newest segment's start time. */
    fun liveMicros(): Long? = lock.withLock { window.newest()?.startMicros }

    /**
     * What can be read from byte [offset] of the stream, waiting for it to be written: null once the stream has
     * ended there. What's no longer kept is read from the oldest that is. A reader that's let go, or a recorder that
     * closes, ends the wait with an error.
     */
    fun await(offset: Long): Span? =
        lock.withLock {
            while (written <= offset) {
                if (closed) throw IOException("Closed")
                if (finished) return null
                try {
                    more.await()
                } catch (interrupted: InterruptedException) {
                    // The player cancels a read by interrupting it.
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException().apply { initCause(interrupted) }
                }
            }
            val segment = window.segmentAt(offset) ?: window.oldest() ?: throw IOException("Nothing kept")
            val from = maxOf(offset, segment.offset)
            val end = if (segment.bytes > 0) segment.offset + segment.bytes else written
            Span(from, segment.sequence, from - segment.offset, minOf(end, written) - from)
        }

    fun file(sequence: Long): File = File(directory, "$sequence$EXTENSION")

    private fun run() {
        previous?.thread?.join()
        previous = null
        try {
            directory.mkdirs()
            if (spaceFor() < MIN_BYTES) {
                post { listener.onNotRecordable() }
                return
            }
            // Closed while waiting for the last connection to end: this one never opens.
            if (closed) return
            source.open(spec)
            record()
        } catch (error: IOException) {
            if (!closed) post { listener.onFailed(error.failure()) }
        } finally {
            runCatching { source.close() }
            lock.withLock {
                finished = true
                more.signalAll()
            }
            delete(directory)
        }
    }

    private fun record() {
        val buffer = ByteArray(BUFFER)
        val head = readFully(buffer, SNIFF)
        if (head < SNIFF || buffer[0] != SYNC || buffer[PACKET] != SYNC) {
            post { listener.onNotRecordable() }
            return
        }
        val writer = Writer()
        val segmenter = TsSegmenter(writer, targetMillis = TARGET_MILLIS)
        var read = head
        while (read >= 0 && !closed) {
            segmenter.write(buffer, 0, read)
            newestMicros = segmenter.newestMicros
            writer.flush()
            read = source.read(buffer, 0, buffer.size)
        }
        segmenter.finish()
        writer.flush()
        // A live stream that ends has been dropped by the server.
        if (!closed) post { listener.onFailed(PlaybackFailure.Interrupted) }
    }

    private fun readFully(
        buffer: ByteArray,
        length: Int,
    ): Int {
        var filled = 0
        while (filled < length && !closed) {
            val read = source.read(buffer, filled, length - filled)
            if (read < 0) break
            filled += read
        }
        return filled
    }

    /** Free space it may use: what it has plus what's free, less what the TV needs to keep working. */
    private fun spaceFor(): Long {
        // StatFs fails on a folder that's gone, as this one is once it closes: any folder above it is the same disk.
        val existing = generateSequence(directory) { it.parentFile }.firstOrNull { it.exists() } ?: return 0
        val stat = StatFs(existing.path)
        val margin = maxOf(MIN_FREE_BYTES, stat.totalBytes / 10)
        return stat.availableBytes - margin + lock.withLock { window.bytes }
    }

    private fun post(action: () -> Unit) {
        main.post { if (!closed) action() }
    }

    /** Writes each segment to its own file, so the oldest can go as a whole. */
    private inner class Writer : SegmentSink {
        private var sequence = 0L
        private var output: OutputStream? = null
        private var bytes = 0L

        /** Where the stream is up to, written or still buffered. */
        private var offset = 0L

        override fun start(startMicros: Long) {
            bytes = 0
            output = BufferedOutputStream(file(sequence).outputStream(), BUFFER)
            lock.withLock { window.open(sequence, startMicros, offset) }
        }

        override fun write(
            bytes: ByteArray,
            offset: Int,
            length: Int,
        ) {
            output?.write(bytes, offset, length)
            this.bytes += length
            this.offset += length
        }

        override fun end(durationMillis: Long) {
            output?.close()
            output = null
            // Closing deletes everything anyway.
            val space = if (closed) Long.MAX_VALUE else spaceFor()
            val gone = lock.withLock { window.close(durationMillis, bytes, space) }
            sequence++
            // A player may still be reading what just left the window, so files go a little later.
            retired.addAll(gone)
            while (retired.size > RETIRED_KEPT) file(retired.removeFirst().sequence).delete()
        }

        /** Puts what's buffered on disk, where readers can have it. */
        fun flush() {
            output?.flush()
            val first =
                lock.withLock {
                    val first = written == 0L && offset > 0
                    written = offset
                    more.signalAll()
                    first
                }
            if (first) post { listener.onReady() }
        }
    }

    private fun IOException.failure(): PlaybackFailure =
        PlaybackFailure.of((this as? HttpDataSource.InvalidResponseCodeException)?.responseCode)

    companion object {
        const val MAX_MILLIS = 30 * 60 * 1_000L

        /** Segments of about two seconds, which is how finely a pause can be rewound. */
        private const val TARGET_MILLIS = 2_000L
        private const val EXTENSION = ".ts"
        private const val PACKET = 188
        private const val SNIFF = PACKET * 2
        private const val SYNC: Byte = 0x47
        private const val BUFFER = 64 * 1024
        private const val RETIRED_KEPT = 3

        /** Less than about a minute of HD isn't worth pausing with. */
        private const val MIN_BYTES = 64L * 1024 * 1024
        private const val MIN_FREE_BYTES = 512L * 1024 * 1024

        private val count = AtomicInteger()
        private var latest: TimeShiftRecorder? = null

        /** Where every recording goes, so what a crash left behind can be found and deleted. */
        fun root(cache: File) = File(cache, "timeshift")

        /**
         * Unlike deleteRecursively, which throws when a folder goes while it walks, skips what's already gone: Android, or
         * the person in Settings, can clear the cache at any moment.
         */
        private fun delete(file: File) {
            file.listFiles()?.forEach(::delete)
            file.delete()
        }

        /** A directory no other recording of this run uses, even one still being deleted. */
        fun newDirectory(cache: File) = File(root(cache), "${count.incrementAndGet()}")

        /**
         * Deletes what an earlier run left, if it ended without cleaning up. Called as the app starts, before any
         * recording: the directory is moved aside at once and deleted in the background.
         */
        fun clearLeftovers(cache: File) {
            val recordings = root(cache)
            if (!recordings.exists()) return
            val gone = File(cache, "timeshift-gone-${System.nanoTime()}")
            if (recordings.renameTo(gone)) Thread({ delete(gone) }, "timeshift-cleanup").start()
        }
    }
}
