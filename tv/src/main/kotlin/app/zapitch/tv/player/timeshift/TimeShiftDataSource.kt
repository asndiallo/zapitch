package app.zapitch.tv.player.timeshift

import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.RandomAccessFile

/**
 * Reads what a [TimeShiftRecorder] keeps as one stream, segment after segment, waiting at its end for what's next as a
 * connection to the provider would. The player never talks to the provider itself.
 */
@OptIn(UnstableApi::class)
internal class TimeShiftDataSource(
    private val recorder: TimeShiftRecorder,
) : BaseDataSource(false) {
    private var uri: Uri? = null
    private var position = 0L
    private var file: RandomAccessFile? = null
    private var fileSequence = -1L

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        uri = dataSpec.uri
        position = dataSpec.position
        transferStarted(dataSpec)
        // Live: it has no end until the recorder stops.
        return C.LENGTH_UNSET.toLong()
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        val span = recorder.await(position) ?: return C.RESULT_END_OF_INPUT
        val reading = fileFor(span.sequence)
        reading.seek(span.position)
        val read = reading.read(buffer, offset, minOf(length.toLong(), span.length).toInt())
        if (read < 0) return C.RESULT_END_OF_INPUT
        position = span.offset + read
        bytesTransferred(read)
        return read
    }

    /** The open segment file, kept between reads: it stays readable even once the recorder deletes it. */
    private fun fileFor(sequence: Long): RandomAccessFile {
        file?.takeIf { fileSequence == sequence }?.let { return it }
        file?.close()
        return RandomAccessFile(recorder.file(sequence), "r").also {
            file = it
            fileSequence = sequence
        }
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        file?.close()
        file = null
        fileSequence = -1
        if (uri != null) transferEnded()
        uri = null
    }

    class Factory(
        private val recorder: TimeShiftRecorder,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = TimeShiftDataSource(recorder)
    }

    companion object {
        /**
         * A TS file by its name, so the player reads it as it would the provider's stream. A file, which it is, so the
         * player buffers it as what's on the TV rather than what comes from the provider.
         */
        val uri: Uri = "file:///timeshift/live.ts".toUri()
    }
}
