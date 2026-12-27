@file:OptIn(ExperimentalForeignApi::class)

package app.zapitch.core.player

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSThread
import platform.Foundation.NSUUID
import kotlin.concurrent.Volatile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeptStreamTest {
    private val caches = NSTemporaryDirectory() + "kept-" + NSUUID().UUIDString
    private val files = NSFileManager.defaultManager
    private val folder = "$caches/one"
    private val stream = KeptStream(folder)

    @AfterTest
    fun clear() {
        files.removeItemAtPath(caches, error = null)
    }

    private fun KeptStream.write(bytes: ByteArray) = bytes.usePinned { write(it.addressOf(0), bytes.size) }

    private fun KeptReader.next(count: Int): Pair<Int, ByteArray> {
        val into = ByteArray(count)
        val read = into.usePinned { read(it.addressOf(0), count) }
        return read to into.copyOf(maxOf(read, 0))
    }

    private fun KeptReader.all(): ByteArray {
        var all = ByteArray(0)
        while (true) {
            val (read, bytes) = next(100_000)
            if (read <= 0) return all
            all += bytes
        }
    }

    @Test
    fun whatIsKeptIsReadBackAsOneStream() {
        assertTrue(stream.prepare())
        assertNull(stream.reader(null), "nothing to read yet")
        val bytes = Ts.stream(seconds = 10)
        // In pieces that end anywhere, as they arrive.
        for (piece in bytes.toList().chunked(100_001)) {
            assertEquals(Keeping.Ready, stream.write(piece.toByteArray()))
        }
        assertTrue(stream.finish())
        val read = assertNotNull(stream.reader(0)).all()
        // Each segment starts with the tables again, so they're left out of both.
        assertContentEquals(Ts.frames(bytes), Ts.frames(read))
        assertEquals(9_960, stream.newestMillis)
        assertEquals(0, stream.oldestMillis)
    }

    @Test
    fun goingBackStartsAtTheSegmentBefore() {
        stream.prepare()
        stream.write(Ts.stream(seconds = 20))
        assertEquals(4_000, stream.reader(5_500)?.startMillis)
        assertEquals(0, stream.reader(-3_000)?.startMillis)
    }

    @Test
    fun liveStartsFarEnoughBackToPlayAtOnce() {
        stream.prepare()
        // The newest frame is at 19.96 seconds, in the segment from 18.
        stream.write(Ts.stream(seconds = 20))
        assertEquals(16_000, stream.reader(null)?.startMillis)
        assertEquals(16_000, stream.reader(60_000)?.startMillis, "later than live is live")
    }

    @Test
    fun whatIsNotAStreamToKeepIsSaid() {
        stream.prepare()
        assertEquals(Keeping.Waiting, stream.write("#EXTM3U\n".encodeToByteArray()))
        assertFalse(stream.finish(), "a short playlist never says")
        val other = KeptStream("$caches/two")
        other.prepare()
        assertEquals(Keeping.NotRecordable, other.write(ByteArray(1_000) { 'a'.code.toByte() }))
    }

    @Test
    fun aReaderWaitsForWhatIsNext() {
        stream.prepare()
        val bytes = Ts.stream(seconds = 4)
        stream.write(bytes.copyOf(bytes.size / 2))
        val reader = assertNotNull(stream.reader(0))
        val waiting = Waiting(reader)
        waiting.untilItWaits()
        stream.write(bytes.copyOfRange(bytes.size / 2, bytes.size))
        stream.finish()
        assertContentEquals(Ts.frames(bytes), Ts.frames(waiting.result()))
    }

    @Test
    fun cancellingOrClosingFreesAReader() {
        stream.prepare()
        stream.write(Ts.stream(seconds = 4))
        val first = assertNotNull(stream.reader(0))
        val waiting = Waiting(first)
        waiting.untilItWaits()
        first.cancel()
        waiting.result()
        val second = Waiting(assertNotNull(stream.reader(0)))
        second.untilItWaits()
        stream.close()
        second.result()
        assertEquals(KeptReader.STOPPED, assertNotNull(stream.reader(0)).next(10).first)
    }

    @Test
    fun onlyThirtyMinutesAreKept() {
        stream.prepare()
        for (minute in 0 until 32) stream.write(Ts.stream(seconds = 60, from = minute * 60))
        val oldest = assertNotNull(stream.oldestMillis)
        assertTrue(oldest in 118_000..122_000, "from two minutes in, not $oldest")
        val kept = files.contentsOfDirectoryAtPath(folder, error = null).orEmpty()
        assertTrue(kept.size in 895..905, "${kept.size} files")
        // What had been read before it went carries on from the oldest.
        assertEquals(oldest, stream.reader(0)?.startMillis)
    }

    @Test
    fun deletingLeavesNothing() {
        stream.prepare()
        stream.write(Ts.stream(seconds = 4))
        stream.close()
        stream.delete()
        assertFalse(files.fileExistsAtPath(folder))
    }

    @Test
    fun whatAnEarlierRunLeftIsDeletedAndNothingElse() {
        KeptStreams(caches).next().prepare()
        files.createDirectoryAtPath("$caches/pictures", withIntermediateDirectories = true, null, null)
        val streams = KeptStreams(caches)
        val ours = streams.next()
        ours.prepare()
        streams.clearLeftovers()
        assertEquals(2, files.contentsOfDirectoryAtPath(caches, error = null).orEmpty().size)
        assertTrue(files.fileExistsAtPath("$caches/pictures"))
        assertEquals(Keeping.Ready, ours.write(Ts.stream(seconds = 2)))
    }

    /** Reads all of [reader] on a thread of its own. */
    private class Waiting(
        private val reader: KeptReader,
    ) {
        @Volatile private var read = ByteArray(0)

        @Volatile private var done = false

        init {
            NSThread.detachNewThreadWithBlock {
                while (true) {
                    val into = ByteArray(100_000)
                    val count = into.usePinned { reader.read(it.addressOf(0), into.size) }
                    if (count <= 0) break
                    read += into.copyOf(count)
                }
                done = true
            }
        }

        fun untilItWaits() {
            NSThread.sleepForTimeInterval(0.2)
            assertFalse(done)
        }

        fun result(): ByteArray {
            repeat(200) { if (!done) NSThread.sleepForTimeInterval(0.01) }
            assertTrue(done, "it still waits")
            return read
        }
    }
}

/** Just enough MPEG-TS to be kept: 25 frames a second of video, with a keyframe each second. */
private object Ts {
    private const val PACKET = 188
    private const val FRAMES = 25

    fun stream(
        seconds: Int,
        from: Int = 0,
    ): ByteArray {
        val packets = mutableListOf(pat, pmt)
        for (frame in from * FRAMES until (from + seconds) * FRAMES) {
            packets += frame(frame * 3_600L, key = frame % FRAMES == 0)
        }
        val all = ByteArray(packets.size * PACKET)
        packets.forEachIndexed { index, packet -> packet.copyInto(all, index * PACKET) }
        return all
    }

    /** [stream] without its tables. */
    fun frames(stream: ByteArray): ByteArray =
        stream
            .toList()
            .chunked(PACKET)
            .filter { it[1].toInt() and 0x1F == 1 && it[2].toInt() == 0 }
            .flatten()
            .toByteArray()

    private val pat = packet(0x40, 0, 0x10, 0, 0, 0xB0, 13, 0, 1, 0xC1, 0, 0, 0, 1, 0xF0, 0, 1, 2, 3, 4)

    private val pmt =
        packet(
            0x50,
            0,
            0x10,
            0,
            2,
            0xB0,
            18,
            0,
            1,
            0xC1,
            0,
            0,
            0xE1,
            0,
            0xF0,
            0,
            0x1B,
            0xE1,
            0,
            0xF0,
            0,
            1,
            2,
            3,
            4,
        )

    private fun frame(
        pts: Long,
        key: Boolean,
    ) = packet(
        0x41,
        0,
        0x30,
        1,
        if (key) 0x40 else 0,
        0,
        0,
        1,
        0xE0,
        0,
        0,
        0x80,
        0x80,
        5,
        0x21 or ((pts shr 29).toInt() and 0x0E),
        (pts shr 22).toInt() and 0xFF,
        ((pts shr 14).toInt() and 0xFE) or 1,
        (pts shr 7).toInt() and 0xFF,
        ((pts shl 1).toInt() and 0xFE) or 1,
    )

    private fun packet(vararg start: Int): ByteArray {
        val out = ByteArray(PACKET) { 0xFF.toByte() }
        out[0] = 0x47
        start.forEachIndexed { index, value -> out[index + 1] = value.toByte() }
        return out
    }
}
