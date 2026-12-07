package app.zapitch.tv

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.playback.ConnectionGate
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.tv.player.GatedDataSource
import app.zapitch.tv.player.timeshift.KeptExtractors
import app.zapitch.tv.player.timeshift.TimeShiftDataSource
import app.zapitch.tv.player.timeshift.TimeShiftRecorder
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * The recorder on real streams. `timeshift.ts` is four seconds of a test pattern and a tone, with a keyframe each half
 * second, made with `ffmpeg -f lavfi -i testsrc=size=64x36:rate=24 -f lavfi -i sine=frequency=440:sample_rate=48000
 * -t 4 -pix_fmt yuv420p -c:v libx264 -profile:v baseline -g 12 -b:v 40k -c:a aac -b:a 32k -f mpegts timeshift.ts`.
 */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class TimeShiftRecorderTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val directory = File(TimeShiftRecorder.root(context.cacheDir), "test")
    private val events = mutableListOf<String>()
    private val ready = CountDownLatch(1)
    private val ended = CountDownLatch(1)

    private val listener =
        object : TimeShiftRecorder.Listener {
            override fun onReady() {
                events += "ready"
                ready.countDown()
            }

            override fun onNotRecordable() {
                events += "not recordable"
                ended.countDown()
            }

            override fun onFailed(failure: PlaybackFailure) {
                events += "failed $failure"
                ended.countDown()
            }
        }

    private fun stream(name: String = "timeshift.ts"): ByteArray =
        instrumentation.context.assets
            .open("video/$name")
            .use { it.readBytes() }

    private fun recorder(source: DataSource) = TimeShiftRecorder(directory, source, DataSpec(Uri.EMPTY), listener)

    /** Gives [given]'s bytes, then nothing more until it's closed, as a live channel between packets. */
    private class Live(
        private val given: ByteArrayDataSource,
    ) : DataSource by given {
        constructor(bytes: ByteArray) : this(ByteArrayDataSource(bytes))

        private val closed = CountDownLatch(1)

        @Volatile var opened = false

        override fun open(dataSpec: DataSpec): Long {
            opened = true
            return given.open(dataSpec)
        }

        override fun read(
            buffer: ByteArray,
            offset: Int,
            length: Int,
        ): Int {
            val read = given.read(buffer, offset, length)
            if (read >= 0) return read
            closed.await()
            return read
        }

        override fun close() {
            closed.countDown()
            given.close()
        }
    }

    private fun DataSource.read(
        from: Long,
        count: Int,
    ): ByteArray {
        open(
            DataSpec
                .Builder()
                .setUri(TimeShiftDataSource.uri)
                .setPosition(from)
                .build(),
        )
        val bytes = ByteArray(count)
        var filled = 0
        while (filled < count) filled += read(bytes, filled, count - filled)
        close()
        return bytes
    }

    private fun until(check: () -> Boolean) {
        val until = System.currentTimeMillis() + 5_000
        while (!check() && System.currentTimeMillis() < until) Thread.sleep(20)
        assertTrue(check())
    }

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    /** A player set up as LivePlayer sets one up for what's kept. */
    private fun play(recorder: TimeShiftRecorder): ExoPlayer {
        lateinit var player: ExoPlayer
        onMain {
            player = ExoPlayer.Builder(context).build()
            player.setMediaSource(
                DefaultMediaSourceFactory(TimeShiftDataSource.Factory(recorder), KeptExtractors(recorder))
                    .createMediaSource(MediaItem.fromUri(TimeShiftDataSource.uri)),
            )
            player.prepare()
        }
        return player
    }

    @After
    fun deleteWhatsLeft() {
        directory.deleteRecursively()
    }

    @Test
    fun whatIsNotAnMpegTsIsPlayedDirectlyAndNothingIsKept() {
        val recorder =
            recorder(ByteArrayDataSource("#EXTM3U\n#EXTINF:-1,Channel\nchannel.ts\n".repeat(20).toByteArray()))
        recorder.start()
        assertTrue(ended.await(5, TimeUnit.SECONDS))
        until { !directory.exists() }
        assertEquals(listOf("not recordable"), events)
        recorder.close()
    }

    @Test
    fun whatIsKeptReadsBackAsOneStreamWithEachSegmentAPlaceToSeekTo() {
        val recorder = recorder(Live(stream()))
        recorder.start()
        assertTrue(ready.await(5, TimeUnit.SECONDS))
        // Keyframes come each half second, so the second segment starts at two seconds.
        until { recorder.seekPoint(3_000_000)?.first == 2_000_000L }
        assertEquals(0L to 0L, recorder.seekPoint(0))
        val (_, second) = recorder.seekPoint(3_000_000)!!
        val source = TimeShiftDataSource.Factory(recorder).createDataSource()
        assertArrayEquals(recorder.file(0).readBytes().copyOf(4_096), source.read(from = 0, count = 4_096))
        // Each segment starts with the stream's tables.
        assertArrayEquals(recorder.file(1).readBytes().copyOf(376), source.read(from = second, count = 376))
        assertTrue(recorder.newestMicros in 3_500_000L..4_000_000L)
        assertEquals(listOf("ready"), events)
        recorder.close()
        until { !directory.exists() }
    }

    @Test
    fun aPlayerSeeksInWhatIsKeptAndKeepsItsTime() {
        val recorder = recorder(Live(stream()))
        recorder.start()
        until { recorder.newestMicros > 3_500_000 }
        val player = play(recorder)
        onMain { player.seekTo(2_500) }
        val position = AtomicReference<Long>()
        until {
            onMain { position.set(if (player.playbackState == Player.STATE_READY) player.currentPosition else -1) }
            position.get() >= 0
        }
        onMain { player.release() }
        recorder.close()
        until { !directory.exists() }
        // It plays from the keyframe before, at two seconds, rather than from the start.
        assertTrue("${position.get()}", position.get() in 2_000L..2_600L)
    }

    @Test
    fun everyLanguageOfAChannelIsStillThereWhenPlayedFromWhatIsKept() {
        // English and French sound, as in TrackChoiceTest.
        val recorder = recorder(Live(stream("languages-a.ts")))
        recorder.start()
        assertTrue(ready.await(5, TimeUnit.SECONDS))
        val player = play(recorder)
        val languages = AtomicReference(emptyList<String>())
        until {
            onMain {
                languages.set(
                    player.currentTracks.groups
                        .filter { it.type == C.TRACK_TYPE_AUDIO }
                        .flatMap { group -> (0 until group.length).mapNotNull { group.getTrackFormat(it).language } },
                )
            }
            languages.get().size == 2
        }
        onMain { player.release() }
        recorder.close()
        // The recorder deletes what it kept on its own thread: cleaning up alongside it would race.
        until { !directory.exists() }
        assertEquals(listOf("en", "fr"), languages.get().map { it.take(2) }.sorted())
    }

    @Test
    fun aStreamThatEndsHasBeenDroppedAndWhatWasKeptGoes() {
        val recorder = recorder(ByteArrayDataSource(stream()))
        recorder.start()
        assertTrue(ended.await(5, TimeUnit.SECONDS))
        assertEquals("failed ${PlaybackFailure.Interrupted}", events.last())
        until { !directory.exists() }
        recorder.close()
    }

    @Test
    fun aReadOfWhatIsNotWrittenWaitsUntilThePlayerLetsGoOrTheRecorderCloses() {
        val recorder = recorder(Live(stream()))
        recorder.start()
        assertTrue(ready.await(5, TimeUnit.SECONDS))
        // The player cancels a read by interrupting its thread.
        val (cancelled, cancelFailure) = waitingRead(recorder)
        cancelled.interrupt()
        cancelled.join(1_000)
        assertTrue("${cancelFailure.get()}", cancelFailure.get() is InterruptedIOException)
        val (closing, closeFailure) = waitingRead(recorder)
        recorder.close()
        closing.join(1_000)
        assertTrue("${closeFailure.get()}", closeFailure.get() is IOException)
        until { !directory.exists() }
    }

    private fun waitingRead(recorder: TimeShiftRecorder): Pair<Thread, AtomicReference<Throwable?>> {
        val failure = AtomicReference<Throwable?>()
        val source = TimeShiftDataSource.Factory(recorder).createDataSource()
        val thread = Thread { failure.set(runCatching { source.read(from = 1L shl 40, count = 1) }.exceptionOrNull()) }
        thread.start()
        Thread.sleep(300)
        assertTrue(thread.isAlive)
        return thread to failure
    }

    @Test
    fun aNewRecordingConnectsOnlyOnceTheLastHasLetGoOfItsConnection() {
        val gate = ConnectionGate(patienceMillis = 30_000)
        val first = recorder(GatedDataSource(Live(stream()), gate, Any()))
        first.start()
        assertTrue(ready.await(5, TimeUnit.SECONDS))
        val second = Live(stream())
        val next =
            TimeShiftRecorder(
                File(directory.parentFile, "next"),
                GatedDataSource(second, gate, Any()),
                DataSpec(Uri.EMPTY),
                listener,
            )
        next.start()
        Thread.sleep(500)
        assertFalse(second.opened)
        first.close()
        until { second.opened }
        next.close()
    }
}
